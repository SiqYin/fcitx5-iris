/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.input.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.utils.appContext
import org.json.JSONObject
import timber.log.Timber
import java.net.HttpURLConnection
import java.net.URL

/**
 * 更新检测：查 GitHub Releases 最新版，与当前 versionName 比较。
 *
 * 语义：
 *  - 打开 App（每次回到前台）或输入法周期性检查最新版；无更新或网络异常静默。
 *  - [updateDismissedFor] 记录用户在应用内点击「暂不更新」的版本号：
 *    在该版本期间，应用内弹窗与系统通知均不再打扰；一旦出现更高版本则重新提醒。
 *  - [updateNotifiedFor] 记录已发送过系统通知的版本号：
 *    同一版本系统通知只推一次；应用内弹窗则在用户点击「暂不更新」前每次打开都提醒。
 */
object UpdateChecker {

    /** 仓库坐标：写死，避免被降级攻击改指向 */
    private const val OWNER = "SiqYin"
    private const val REPO = "fcitx5-iris"

    private const val RELEASES_PREFIX = "https://github.com/$OWNER/$REPO/releases/"

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    /** 「更新」按钮打开的页面 */
    const val RELEASES_PAGE = "https://github.com/$OWNER/$REPO/releases/latest"

    data class Result(val latestVersion: String, val pageUrl: String)

    /**
     * 拉取线上最新正式 Release（不受已通知/已忽略状态过滤）。
     *
     * @return 若线上版本严格高于当前安装版本则返回 [Result]，否则或网络失败时返回 null。
     */
    suspend fun fetchLatestAvailable(): Result? = withContext(Dispatchers.IO) {
        val current = currentVersionName()
        if (current.isEmpty()) return@withContext null
        val fetched = runCatching { fetchLatestRelease() }.getOrElse {
            Timber.d(it, "UpdateChecker: fetch failed")
            return@withContext null
        } ?: return@withContext null
        if (!isNewer(fetched.latestVersion, current)) return@withContext null
        Timber.i("UpdateChecker: $current -> ${fetched.latestVersion} available")
        fetched
    }

    /**
     * 兼容保留（供输入法服务调用）：存在新版本且未对该版本发过通知/忽略时返回 [Result]。
     */
    suspend fun checkForUpdate(): Result? =
        fetchLatestAvailable()?.takeIf { shouldNotify(it.latestVersion) }

    fun shouldShowDialog(version: String): Boolean =
        AppPrefs.getInstance().internal.updateDismissedFor.getValue() != version

    fun shouldNotify(version: String): Boolean {
        val internal = AppPrefs.getInstance().internal
        return internal.updateNotifiedFor.getValue() != version &&
            internal.updateDismissedFor.getValue() != version
    }

    /**
     * 当前安装的 versionName（形如 `1.1.2`）。
     *
     * 取 PackageManager 而不是 BuildConfig：前者就是 APK 清单里的值，
     * 与 Release tag 严格对应，且不受构建期 git 状态影响。
     */
    private fun currentVersionName(): String = runCatching {
        appContext.packageManager
            .getPackageInfo(appContext.packageName, 0)
            .versionName
            .orEmpty()
            .trim()
    }.getOrElse { "" }

    /** 记下「已经发过系统通知」的版本号 */
    fun markNotified(version: String) {
        AppPrefs.getInstance().internal.updateNotifiedFor.setValue(version)
    }

    /** 用户在弹窗点击「暂不更新」：该版本期间弹窗与通知均不再提示，直到出现更高版本 */
    fun markDismissed(version: String) {
        val internal = AppPrefs.getInstance().internal
        internal.updateDismissedFor.setValue(version)
        internal.updateNotifiedFor.setValue(version)
    }

    /**
     * 优先走 GitHub REST API `/releases/latest`，若遇限流或非 200 则回退检查
     * `https://github.com/SiqYin/fcitx5-iris/releases/latest` 的 302 Location 头。
     */
    private fun fetchLatestRelease(): Result? {
        fetchFromApi()?.let { return it }
        return fetchFromRedirect()
    }

    private fun fetchFromApi(): Result? {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "IrisWuAndroid/${currentVersionName()}")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                Timber.d("UpdateChecker: API HTTP ${conn.responseCode}")
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            val rawTag = obj.optString("tag_name", "").trim()
            val version = rawTag.removePrefix("v").removePrefix("V").trim()
            if (version.isEmpty()) return null
            val htmlUrl = obj.optString("html_url", "").trim()
            val pageUrl = if (htmlUrl.startsWith(RELEASES_PREFIX)) {
                htmlUrl
            } else {
                "${RELEASES_PREFIX}tag/$rawTag"
            }
            return Result(version, pageUrl)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromRedirect(): Result? {
        val conn = (URL(RELEASES_PAGE).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "IrisWuAndroid/${currentVersionName()}")
        }
        try {
            val code = conn.responseCode
            if (code !in 300..399) {
                Timber.d("UpdateChecker: redirect HTTP $code")
                return null
            }
            val location = conn.getHeaderField("Location").orEmpty().trim()
            val tagMarker = "/releases/tag/"
            val idx = location.indexOf(tagMarker)
            if (idx < 0) return null
            val rawTag = location.substring(idx + tagMarker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim()
            val version = rawTag.removePrefix("v").removePrefix("V").trim()
            if (version.isEmpty()) return null
            val pageUrl = if (location.startsWith(RELEASES_PREFIX)) {
                location
            } else {
                "${RELEASES_PREFIX}tag/$rawTag"
            }
            return Result(version, pageUrl)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 语义化版本比较：`a` 是否比 `b` 新。
     *
     * 规则：
     *  - 先各自剥离 v 前缀；
     *  - 只比较**数字段**（`.1.2` 部分），预发布/构建后缀（`-2-gabc`、`-rc1`、`+meta`）不参与；
     *    贪心地逐段比数字，段数不同时缺的补 0（1.0.1 > 1.0）。
     */
    internal fun isNewer(a: String, b: String): Boolean {
        val pa = numericSegments(a)
        val pb = numericSegments(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val na = pa.getOrNull(i) ?: 0
            val nb = pb.getOrNull(i) ?: 0
            if (na != nb) return na > nb
        }
        return false
    }

    /** 取版本号里前导的数字段，例如 `v1.0.0-3-gabc` → [1, 0, 0] */
    private fun numericSegments(v: String): List<Int> {
        val core = v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
        return core.split('.').mapNotNull { it.trim().toIntOrNull() }
    }
}
