/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.iriswu

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.FcitxApplication
import org.fcitx.fcitx5.android.daemon.FcitxDaemon
import timber.log.Timber
import java.io.File

/**
 * 小鸢吴语输入法Android版设置项集合。
 *
 * 默认值：
 * - 默认输入方案 = 吴语混合腔（wugniu_suwu）
 * - 默认汉字标准 = 吴语汉字（reset: 1，与 schema 一致）
 * - 拼音文默认汉字注释 = 有汉字注释（lumozy_comment reset: 0，与 schema 一致）
 * - 兼容吴语协会拼音与 11 个变体合并开关 = 全部打开
 * - u 韵变体 = 兼容（schema 现行处理）
 * - 注拼音字数 = 1
 */
data class IrisWuSettings(
    val defaultSchemaIndex: Int = 0,
    val chineseStandardIndex: Int = 1,
    val associationPinyin: Boolean = true,
    val jianTuan: Boolean = true,
    val ganGuan: Boolean = true,
    val qiuQuan: Boolean = true,
    val daDang: Boolean = true,
    val zouJiu: Boolean = true,
    val liLyu: Boolean = true,
    val maMo: Boolean = true,
    val guoGuo: Boolean = true,
    val waMai: Boolean = true,
    val siShu: Boolean = true,
    val uenAbbrev: Boolean = true,
    val uRhymeVariantIndex: Int = 4,
    val spellingHints: Int = 1,
    val dedicatedApostropheKey: Boolean = true,
    val keyboardLayoutIndex: Int = 0,
    val lumozyAutoCap: Boolean = true,
    val lumozyAutoSpace: Boolean = true,
    val lumozySmartSpaceFix: Boolean = true,
    val lumozyPunctEatSpace: Boolean = true,
    val lumozyDefaultComment: Boolean = true
) {
    fun normalized(): IrisWuSettings = copy(
        defaultSchemaIndex = defaultSchemaIndex.coerceIn(0, 1),
        chineseStandardIndex = chineseStandardIndex.coerceIn(0, 6),
        uRhymeVariantIndex = uRhymeVariantIndex.coerceIn(0, 4),
        spellingHints = spellingHints.coerceIn(0, 10),
        keyboardLayoutIndex = keyboardLayoutIndex.coerceIn(0, 1)
    )

    fun needsRimeDeploy(other: IrisWuSettings): Boolean =
        associationPinyin != other.associationPinyin ||
            jianTuan != other.jianTuan ||
            ganGuan != other.ganGuan ||
            qiuQuan != other.qiuQuan ||
            daDang != other.daDang ||
            zouJiu != other.zouJiu ||
            liLyu != other.liLyu ||
            maMo != other.maMo ||
            guoGuo != other.guoGuo ||
            waMai != other.waMai ||
            siShu != other.siShu ||
            uenAbbrev != other.uenAbbrev ||
            uRhymeVariantIndex != other.uRhymeVariantIndex ||
            spellingHints != other.spellingHints

    fun hasSameRimeConfig(other: IrisWuSettings): Boolean =
        needsRimeDeploy(other) ||
            chineseStandardIndex != other.chineseStandardIndex ||
            lumozyDefaultComment != other.lumozyDefaultComment
}

object IrisWuSettingsStore {
    const val SCHEMA_NAME_SUWU = "吳語（混合腔）"
    const val SCHEMA_NAME_LUMOZY = "吳語（拼音文）"

    const val KEY_DEDICATED_APOSTROPHE = "irisWu.dedicatedApostropheKey"
    const val KEY_KEYBOARD_LAYOUT_INDEX = "irisWu.keyboardLayoutIndex"
    const val KEY_LUMOZY_AUTO_CAP = "irisWu.lumozyAutoCap"
    const val KEY_LUMOZY_AUTO_SPACE = "irisWu.lumozyAutoSpace"
    const val KEY_LUMOZY_SMART_SPACE_FIX = "irisWu.lumozySmartSpaceFix"
    const val KEY_LUMOZY_PUNCT_EAT_SPACE = "irisWu.lumozyPunctEatSpace"
    const val KEY_LUMOZY_DEFAULT_COMMENT = "irisWu.lumozyDefaultComment"
    const val LUMOZY_COMMENT_ACTION_NAME = "fcitx-rime-wugniu_lumozy-lumozy_comment"

    /** 键盘内可切换的两个吴语方案（顺序与 schema_list 一致） */
    val schemaIds = listOf("wugniu_suwu", "wugniu_lumozy")

    /** fcitx5-rime schema 菜单里对应的显示名（RimeSchemaList.name） */
    val schemaDisplayNames = listOf(SCHEMA_NAME_SUWU, SCHEMA_NAME_LUMOZY)

    /** 汉字标准七个选项的 Rime option 名（与 wugniu_suwu.schema.yaml 的 options 一一对应） */
    val chineseStandardOptionNames = listOf(
        "noop", "varients_wy", "variants_hk", "trad_tw", "varients_jp", "simplification", "varients_sy"
    )

    private object Keys {
        const val DEFAULT_SCHEMA_INDEX = "irisWu.defaultSchemaIndex"
        const val CHINESE_STANDARD_INDEX = "irisWu.chineseStandardIndex"
        const val ASSOCIATION_PINYIN = "irisWu.associationPinyin"
        const val JIAN_TUAN = "irisWu.jianTuan"
        const val GAN_GUAN = "irisWu.ganGuan"
        const val QIU_QUAN = "irisWu.qiuQuan"
        const val DA_DANG = "irisWu.daDang"
        const val ZOU_JIU = "irisWu.zouJiu"
        const val LI_LYU = "irisWu.liLyu"
        const val MA_MO = "irisWu.maMo"
        const val GUO_GUO = "irisWu.guoGuo"
        const val WA_MAI = "irisWu.waMai"
        const val SI_SHU = "irisWu.siShu"
        const val UEN_ABBREV = "irisWu.uenAbbrev"
        const val U_RHYME_VARIANT_INDEX = "irisWu.uRhymeVariantIndex"
        const val SPELLING_HINTS = "irisWu.spellingHints"
        const val SESSION_DEFAULTS_VERSION = "irisWu.sessionDefaultsVersion"
        const val STANDARD_DEFAULT_FIXED_V113 = "irisWu.standardDefaultFixedV113"
    }

    private fun prefs(): SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(
            FcitxApplication.getInstance().directBootAwareContext
        )

    fun registerPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs().registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs().unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun load(): IrisWuSettings {
        val p = prefs()
        val def = IrisWuSettings()
        if (!p.getBoolean(Keys.STANDARD_DEFAULT_FIXED_V113, false)) {
            val savedStd = if (p.contains(Keys.CHINESE_STANDARD_INDEX)) {
                p.getInt(Keys.CHINESE_STANDARD_INDEX, def.chineseStandardIndex)
            } else {
                def.chineseStandardIndex
            }
            p.edit {
                putBoolean(Keys.STANDARD_DEFAULT_FIXED_V113, true)
                if (savedStd == 3) {
                    // 修复 v1.1.1/v1.1.2 滑轨竖向滚动误触中心段（index 3 = 台湾正体）的遗留偏移，回归出厂默认「吴语汉字（1）」
                    putInt(Keys.CHINESE_STANDARD_INDEX, def.chineseStandardIndex)
                    putLong(
                        Keys.SESSION_DEFAULTS_VERSION,
                        p.getLong(Keys.SESSION_DEFAULTS_VERSION, 0L) + 1L
                    )
                }
            }
        }
        return IrisWuSettings(
            defaultSchemaIndex = p.getInt(Keys.DEFAULT_SCHEMA_INDEX, def.defaultSchemaIndex),
            chineseStandardIndex = p.getInt(Keys.CHINESE_STANDARD_INDEX, def.chineseStandardIndex),
            associationPinyin = p.getBoolean(Keys.ASSOCIATION_PINYIN, def.associationPinyin),
            jianTuan = p.getBoolean(Keys.JIAN_TUAN, def.jianTuan),
            ganGuan = p.getBoolean(Keys.GAN_GUAN, def.ganGuan),
            qiuQuan = p.getBoolean(Keys.QIU_QUAN, def.qiuQuan),
            daDang = p.getBoolean(Keys.DA_DANG, def.daDang),
            zouJiu = p.getBoolean(Keys.ZOU_JIU, def.zouJiu),
            liLyu = p.getBoolean(Keys.LI_LYU, def.liLyu),
            maMo = p.getBoolean(Keys.MA_MO, def.maMo),
            guoGuo = p.getBoolean(Keys.GUO_GUO, def.guoGuo),
            waMai = p.getBoolean(Keys.WA_MAI, def.waMai),
            siShu = p.getBoolean(Keys.SI_SHU, def.siShu),
            uenAbbrev = p.getBoolean(Keys.UEN_ABBREV, def.uenAbbrev),
            uRhymeVariantIndex = p.getInt(Keys.U_RHYME_VARIANT_INDEX, def.uRhymeVariantIndex),
            spellingHints = p.getInt(Keys.SPELLING_HINTS, def.spellingHints),
            dedicatedApostropheKey = p.getBoolean(KEY_DEDICATED_APOSTROPHE, def.dedicatedApostropheKey),
            keyboardLayoutIndex = p.getInt(KEY_KEYBOARD_LAYOUT_INDEX, def.keyboardLayoutIndex),
            lumozyAutoCap = p.getBoolean(KEY_LUMOZY_AUTO_CAP, def.lumozyAutoCap),
            lumozyAutoSpace = p.getBoolean(KEY_LUMOZY_AUTO_SPACE, def.lumozyAutoSpace),
            lumozySmartSpaceFix = p.getBoolean(KEY_LUMOZY_SMART_SPACE_FIX, def.lumozySmartSpaceFix),
            lumozyPunctEatSpace = p.getBoolean(KEY_LUMOZY_PUNCT_EAT_SPACE, def.lumozyPunctEatSpace),
            lumozyDefaultComment = p.getBoolean(KEY_LUMOZY_DEFAULT_COMMENT, def.lumozyDefaultComment)
        ).normalized()
    }

    fun save(settings: IrisWuSettings) {
        val s = settings.normalized()
        val prev = load()
        val sessionDefaultsChanged =
            prev.defaultSchemaIndex != s.defaultSchemaIndex ||
                prev.chineseStandardIndex != s.chineseStandardIndex ||
                prev.lumozyDefaultComment != s.lumozyDefaultComment
        prefs().edit {
            putInt(Keys.DEFAULT_SCHEMA_INDEX, s.defaultSchemaIndex)
            putInt(Keys.CHINESE_STANDARD_INDEX, s.chineseStandardIndex)
            putBoolean(Keys.ASSOCIATION_PINYIN, s.associationPinyin)
            putBoolean(Keys.JIAN_TUAN, s.jianTuan)
            putBoolean(Keys.GAN_GUAN, s.ganGuan)
            putBoolean(Keys.QIU_QUAN, s.qiuQuan)
            putBoolean(Keys.DA_DANG, s.daDang)
            putBoolean(Keys.ZOU_JIU, s.zouJiu)
            putBoolean(Keys.LI_LYU, s.liLyu)
            putBoolean(Keys.MA_MO, s.maMo)
            putBoolean(Keys.GUO_GUO, s.guoGuo)
            putBoolean(Keys.WA_MAI, s.waMai)
            putBoolean(Keys.SI_SHU, s.siShu)
            putBoolean(Keys.UEN_ABBREV, s.uenAbbrev)
            putInt(Keys.U_RHYME_VARIANT_INDEX, s.uRhymeVariantIndex)
            putInt(Keys.SPELLING_HINTS, s.spellingHints)
            putBoolean(KEY_DEDICATED_APOSTROPHE, s.dedicatedApostropheKey)
            putInt(KEY_KEYBOARD_LAYOUT_INDEX, s.keyboardLayoutIndex)
            putBoolean(KEY_LUMOZY_AUTO_CAP, s.lumozyAutoCap)
            putBoolean(KEY_LUMOZY_AUTO_SPACE, s.lumozyAutoSpace)
            putBoolean(KEY_LUMOZY_SMART_SPACE_FIX, s.lumozySmartSpaceFix)
            putBoolean(KEY_LUMOZY_PUNCT_EAT_SPACE, s.lumozyPunctEatSpace)
            putBoolean(KEY_LUMOZY_DEFAULT_COMMENT, s.lumozyDefaultComment)
            if (sessionDefaultsChanged) {
                putLong(
                    Keys.SESSION_DEFAULTS_VERSION,
                    prefs().getLong(Keys.SESSION_DEFAULTS_VERSION, 0L) + 1L
                )
            }
        }
    }

    fun bumpSessionDefaultsVersion() {
        prefs().edit {
            putLong(
                Keys.SESSION_DEFAULTS_VERSION,
                prefs().getLong(Keys.SESSION_DEFAULTS_VERSION, 0L) + 1L
            )
        }
    }

    fun sessionDefaultsVersion(): Long = prefs().getLong(Keys.SESSION_DEFAULTS_VERSION, 0L)

    fun defaultSchemaId(): String =
        schemaIds[load().defaultSchemaIndex.coerceIn(0, schemaIds.lastIndex)]

    fun defaultSchemaDisplayName(): String =
        schemaDisplayNames[load().defaultSchemaIndex.coerceIn(0, schemaDisplayNames.lastIndex)]

    fun defaultChineseStandardActionName(settings: IrisWuSettings = load()): String {
        val s = settings.normalized()
        if (s.defaultSchemaIndex != 0) return ""
        val opt = chineseStandardOptionNames[s.chineseStandardIndex]
        return "fcitx-rime-wugniu_suwu-$opt"
    }

    fun expectedLumozyCommentPrefix(settings: IrisWuSettings = load()): String =
        if (settings.lumozyDefaultComment) "有註釋" else "無註釋"
}

/**
 * 拼写运算（speller/algebra）生成器。
 *
 * 规则行与 wugniu_suwu.schema.yaml 原文件逐行对应，仅按开关增删：
 * - 「容差 au => ao」「容差 ao => oa」永不启用（App 不提供开关）
 * - 「容差 oe => eo」由本生成器默认启用（schema 文件中保持注释原样，不改动）
 * - 其余固定行（简拼、c组声母加 i、介音主元音顺序相调等）原样启用
 */
object IrisWuSpellingAlgebra {
    fun lines(raw: IrisWuSettings): List<String> {
        val s = raw.normalized()
        val l = mutableListOf<String>()

        // xform - 改写（不共存）
        l.add("xform/^([bcdfghjklpqstvwxyz])$/\$1_/")
        l.add("xform/\\d//")

        // 兼容吳語協會式拼音
        if (s.associationPinyin) {
            l.add("derive/q/h/")
            l.add("derive/gni(?=[nqh]|\\d|\\b)/nyi/")
            l.add("derive/gni(?=[aoue])/ny/")
            l.add("derive/er/r/")
        }

        // 尖團弗分
        if (s.jianTuan) {
            l.add("derive/ts(h?)i/c\$1i/")
            l.add("derive/^(s|z)i/\$1hi/")
        }
        // 干官弗分
        if (s.ganGuan) {
            l.add("derive/uoe/oe/")
            l.add("derive/woe/ghoe/")
        }
        // 求拳弗分
        if (s.qiuQuan) {
            l.add("derive/(?<=[yi])eu/oe/")
        }
        // 打黨弗分
        if (s.daDang) {
            l.add("derive/aon/an/")
            l.add("derive/an/aon/")
        }
        // 走酒弗分
        if (s.zouJiu) {
            l.add("derive/ieu/eu/")
        }
        // 李旅弗分
        if (s.liLyu) {
            l.add("derive/(?<=[szhl])iu/i/")
        }
        // 麻摩弗分
        if (s.maMo) {
            l.add("derive/mu/mo/")
        }
        // 郭國弗分
        if (s.guoGuo) {
            l.add("derive/ueq/oq/")
            l.add("derive/weq/ghoq/")
        }

        // u韻變體 + wu音變體（滑块五档）
        when (s.uRhymeVariantIndex) {
            0 -> {
                // 依苏州：pu phu mu fu vu 不变；tu..zu + wu -> -ou / ghou
                l.add("derive/(?<=[tdnlkghngsz])u(?=$)/ou/")
                l.add("derive/wu/ghou/")
            }
            1 -> {
                // 依评弹音：全部（含 pu..vu）转为 -ou，wu -> ghou
                l.add("derive/(?<=[pmfvtdnlkghngsz])u(?=$)/ou/")
                l.add("derive/wu/ghou/")
            }
            2 -> {
                // 依苏沪混合腔：tu..zu 转为 -ou，wu 不变
                l.add("derive/(?<=[tdnlkghngsz])u(?=$)/ou/")
            }
            3 -> {
                // 依上海：均不变
            }
            else -> {
                // 兼容：schema 现行处理，两条规则完全启用
                l.add("derive/u/ou/")
                l.add("derive/wu/ghou/")
            }
        }

        // 襪麥弗分
        if (s.waMai) {
            l.add("derive/ae(?=q|h)/a/")
        }
        // 司書弗分
        if (s.siShu) {
            l.add("derive/(?<=[szh])yu/y/")
        }

        // 簡拼
        l.add("abbrev/^([a-z]).+\$/\$1/")
        l.add("abbrev/^([pmtnlszckg]h|gn|ng|tsh?|dz).+\$/\$1/")
        // uen韻簡拼
        if (s.uenAbbrev) {
            l.add("derive/uen/un/")
        }
        // 容差 au => ao（永不启用）
        // c組聲母後自動加i
        l.add("derive/^(c|j|gn|[csz]h)i(?=[aoue])/\$1/")
        // 容差 介音、主元音順序相調
        l.add("derive/^(.+)([iu])([aeou])([euonqh])\$/\$1\$3\$2\$4/")
        // 容差 oe => eo（默认启用）
        l.add("derive/oe/eo/")
        // 容差 ao => oa（永不启用）

        return l
    }
}

/**
 * 方案定制文件写入器。
 * 将 wugniu_suwu.custom.yaml 写入 <extData>/data/rime/ 供 librime 部署编译。
 */
object IrisWuRimeConfigWriter {
    const val HEADER_PREFIX = "# 小鸢吴语输入法Android版：本文件由 App 根据设置自动生成"
    const val CUSTOM_FILE_NAME = "wugniu_suwu.custom.yaml"
    const val LUMOZY_CUSTOM_FILE_NAME = "wugniu_lumozy.custom.yaml"

    fun rimeUserDir(context: Context = FcitxApplication.getInstance().directBootAwareContext): File {
        val extData = context.getExternalFilesDir(null) ?: context.filesDir
        return File(extData, "data/rime")
    }

    fun isAutoGenerated(file: File): Boolean {
        if (!file.isFile) return false
        return runCatching {
            file.bufferedReader().use { it.readLine()?.startsWith(HEADER_PREFIX) == true }
        }.getOrDefault(false)
    }

    fun customYamlText(raw: IrisWuSettings): String {
        val s = raw.normalized()
        return buildString {
            append(HEADER_PREFIX).append("，请勿手工修改\n")
            append("patch:\n")
            append("  speller/algebra:\n")
            for (line in IrisWuSpellingAlgebra.lines(s)) {
                append("    - '").append(line).append("'\n")
            }
            append("  translator/spelling_hints: ").append(s.spellingHints).append('\n')
            append("  switches/@3/reset: ").append(s.chineseStandardIndex).append('\n')
        }
    }

    fun lumozyCustomYamlText(raw: IrisWuSettings): String {
        val s = raw.normalized()
        // wugniu_lumozy.schema.yaml switches[1] is lumozy_comment (0 = 有註釋, 1 = 無註釋)
        val resetVal = if (s.lumozyDefaultComment) 0 else 1
        return buildString {
            append(HEADER_PREFIX).append("，请勿手工修改\n")
            append("patch:\n")
            append("  switches/@1/reset: ").append(resetVal).append('\n')
        }
    }

    private fun writeAtomic(dir: File, fileName: String, content: String): File {
        val target = File(dir, fileName)
        val tmp = File(dir, "$fileName.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
        return target
    }

    fun writeUserConfig(
        settings: IrisWuSettings,
        rimeDir: File = rimeUserDir()
    ): File {
        rimeDir.mkdirs()
        writeAtomic(rimeDir, LUMOZY_CUSTOM_FILE_NAME, lumozyCustomYamlText(settings))
        return writeAtomic(rimeDir, CUSTOM_FILE_NAME, customYamlText(settings))
    }
}

/**
 * Rime 方案后台自动部署器：修改拼音变体或注拼音字数后防抖自动重部署，无需人工点击。
 */
object IrisWuAutoDeployer {
    private const val CLIENT_NAME = "IrisWuAutoDeployer"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var debounceJob: Job? = null
    private var deploying = false
    private var redeployPending = false
    private val callbacks = mutableListOf<(Boolean) -> Unit>()

    fun scheduleDeploy(debounceMs: Long = 500L) {
        synchronized(lock) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(debounceMs)
                startOrQueueDeployLocked()
            }
        }
    }

    fun flushIfPending() {
        val hadPending = synchronized(lock) {
            val active = debounceJob?.isActive == true
            if (active) {
                debounceJob?.cancel()
                debounceJob = null
            }
            active
        }
        if (hadPending) {
            startOrQueueDeployLocked()
        }
    }

    fun deployNow(onComplete: ((Boolean) -> Unit)? = null) {
        synchronized(lock) {
            debounceJob?.cancel()
            debounceJob = null
            if (onComplete != null) {
                callbacks.add(onComplete)
            }
        }
        startOrQueueDeployLocked()
    }

    private fun startOrQueueDeployLocked() {
        synchronized(lock) {
            if (deploying) {
                redeployPending = true
                return
            }
            deploying = true
        }
        scope.launch { runDeployLoop() }
    }

    private suspend fun runDeployLoop() {
        while (true) {
            val ok = runCatching {
                IrisWuRimeConfigWriter.writeUserConfig(IrisWuSettingsStore.load())
                val conn = FcitxDaemon.connect(CLIENT_NAME)
                try {
                    conn.runOnReady {
                        deployRime()
                    }
                } finally {
                    FcitxDaemon.disconnect(CLIENT_NAME)
                }
            }.onFailure {
                Timber.w(it, "IrisWuAutoDeployer: deploy failed")
            }.isSuccess

            var more = false
            val doneCallbacks: List<(Boolean) -> Unit>
            synchronized(lock) {
                if (redeployPending) {
                    redeployPending = false
                    more = true
                    doneCallbacks = emptyList()
                } else {
                    deploying = false
                    doneCallbacks = callbacks.toList()
                    callbacks.clear()
                }
            }
            if (doneCallbacks.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    doneCallbacks.forEach { it(ok) }
                }
            }
            if (!more) return
        }
    }
}
