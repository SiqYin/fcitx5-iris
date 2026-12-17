/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.graphics.drawable.DrawerArrowDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.fragment.NavHostFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.BuildConfig
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.databinding.ActivityMainBinding
import org.fcitx.fcitx5.android.input.update.UpdateChecker
import org.fcitx.fcitx5.android.input.update.UpdateNotifier
import org.fcitx.fcitx5.android.iriswu.IrisWuL10n
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.ui.setup.SetupActivity
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import org.fcitx.fcitx5.android.utils.parcelable
import org.fcitx.fcitx5.android.utils.startActivity
import splitties.dimensions.dp
import splitties.views.topPadding
import timber.log.Timber

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private lateinit var navController: NavController

    private var updateCheckJob: Job? = null
    private var updateDialog: AlertDialog? = null
    private var notificationPermissionDialog: AlertDialog? = null
    private var lastUpdateActionAtMs: Long = 0L
    private var pendingUpdateResult: UpdateChecker.Result? = null

    override fun attachBaseContext(newBase: Context) {
        val sysCfg = android.content.res.Resources.getSystem().configuration
        val targetLocale = IrisWuL10n.resolveAppLocale(sysCfg)
        val cfg = Configuration(newBase.resources.configuration)
        cfg.setLocale(targetLocale)
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val binding = ActivityMainBinding.inflate(layoutInflater)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val statusBars = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())
            val navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = navBars.left
                rightMargin = navBars.right
            }
            binding.toolbar.topPadding = statusBars.top
            windowInsets
        }
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        // always show toolbar back arrow icon
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        navController = binding.navHostFragment.getFragment<NavHostFragment>().navController
        navController.graph = SettingsRoute.createGraph(navController)
        viewModel.toolbarTitle.observe(this) {
            supportActionBar!!.title = it
        }
        viewModel.toolbarShadow.observe(this) {
            binding.toolbar.elevation = dp(if (it) 4f else 0f)
        }
        navController.addOnDestinationChangedListener { _, dest, _ ->
            dest.label?.let { viewModel.setToolbarTitle(it.toString()) }
            if (dest.hasRoute<SettingsRoute.Theme>()) {
                viewModel.disableToolbarShadow()
            } else {
                viewModel.enableToolbarShadow()
            }
        }
        processIntent(intent)
        checkNotificationPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        processIntent(intent)
    }

    override fun onSupportNavigateUp(): Boolean {
        // prevent navigate up when child fragment has enabled `OnBackPressedCallback`
        if (onBackPressedDispatcher.hasEnabledCallbacks()) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        // "minimize" the activity if we can't go back
        return navController.navigateUp() || super.onSupportNavigateUp() || moveTaskToBack(false)
    }

    private fun processIntent(intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_MAIN -> if (SetupActivity.shouldShowUp()) {
                startActivity<SetupActivity>()
            }
            Intent.ACTION_VIEW -> intent.data?.let {
                AlertDialog.Builder(this)
                    .setTitle(R.string.pinyin_dict)
                    .setMessage(R.string.whether_import_dict)
                    .setNegativeButton(android.R.string.cancel) { _, _ -> }
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        navController.popBackStack(SettingsRoute.Index, false)
                        navController.navigateWithAnim(SettingsRoute.PinyinDict(it))
                    }
                    .show()
            }
            Intent.ACTION_RUN -> {
                val route = intent.parcelable<SettingsRoute>(EXTRA_SETTINGS_ROUTE) ?: return
                navController.popBackStack(SettingsRoute.Index, false)
                navController.navigateWithAnim(route)
            }
        }
    }

    private var needNotifications by AppPrefs.getInstance().internal.needNotifications

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                needNotifications = true
                return
            }
            // do not ask again if user denied the request
            if (!needNotifications) return
            // always show a dialog to explain why we need notification permission,
            // regardless of `shouldShowRequestPermissionRationale(...)`
            notificationPermissionDialog = AlertDialog.Builder(this)
                .setIconAttribute(android.R.attr.alertDialogIcon)
                .setTitle(R.string.notification_permission_title)
                .setMessage(R.string.notification_permission_message)
                .setNegativeButton(R.string.i_do_not_need_it) { _, _ ->
                    // do not ask again if user denied the request
                    needNotifications = false
                }
                .setPositiveButton(R.string.grant_permission) { _, _ ->
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
                }
                .setOnDismissListener {
                    notificationPermissionDialog = null
                    maybeShowPendingUpdateDialog()
                }
                .show()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 0) return
        // do not ask again if user denied the request
        needNotifications = grantResults.getOrNull(0) == PackageManager.PERMISSION_GRANTED
        if (needNotifications) {
            pendingUpdateResult?.let { pushUpdateNotificationIfNeeded(it) }
        }
        maybeShowPendingUpdateDialog()
    }

    override fun onStart() {
        super.onStart()
        checkAppUpdateOnOpen()
    }

    private fun checkAppUpdateOnOpen() {
        if (SetupActivity.shouldShowUp()) return
        updateCheckJob?.cancel()
        updateCheckJob = lifecycleScope.launch {
            val result = runCatching { UpdateChecker.fetchLatestAvailable() }.getOrNull() ?: return@launch
            if (isFinishing || isDestroyed) return@launch
            pendingUpdateResult = result
            pushUpdateNotificationIfNeeded(result)
            maybeShowPendingUpdateDialog()
        }
    }

    private fun pushUpdateNotificationIfNeeded(result: UpdateChecker.Result) {
        if (!UpdateChecker.shouldNotify(result.latestVersion)) return
        if (!UpdateNotifier.canNotify()) return
        runCatching {
            UpdateNotifier.show(this, result.latestVersion, result.pageUrl)
            UpdateChecker.markNotified(result.latestVersion)
        }.onFailure { Timber.w(it, "failed to post app update notification") }
    }

    private fun maybeShowPendingUpdateDialog() {
        if (isFinishing || isDestroyed) return
        if (updateDialog?.isShowing == true || notificationPermissionDialog?.isShowing == true) return
        if (lastUpdateActionAtMs > 0L && SystemClock.elapsedRealtime() - lastUpdateActionAtMs < 30_000L) return
        val result = pendingUpdateResult ?: return
        if (!UpdateChecker.shouldShowDialog(result.latestVersion)) return

        val lang = IrisWuL10n.resolveLanguage(resources.configuration)
        updateDialog = AlertDialog.Builder(this)
            .setTitle(IrisWuL10n.updateDialogTitle(lang))
            .setMessage(IrisWuL10n.updateDialogMessage(result.latestVersion, lang))
            .setPositiveButton(IrisWuL10n.updateActionNow(lang)) { _, _ ->
                lastUpdateActionAtMs = SystemClock.elapsedRealtime()
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.pageUrl)))
                }.onFailure {
                    Timber.w(it, "Failed to open release page")
                }
            }
            .setNegativeButton(IrisWuL10n.updateActionLater(lang)) { _, _ ->
                UpdateChecker.markDismissed(result.latestVersion)
                UpdateNotifier.cancel(this)
                pendingUpdateResult = null
            }
            .setOnDismissListener {
                updateDialog = null
            }
            .show()
    }

    override fun onStop() {
        viewModel.fcitx.runIfReady {
            save()
        }
        super.onStop()
    }

    override fun onDestroy() {
        updateCheckJob?.cancel()
        updateDialog?.dismiss()
        notificationPermissionDialog?.dismiss()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SETTINGS_ROUTE = "${BuildConfig.APPLICATION_ID}.EXTRA_SETTINGS_ROUTE"
    }

}
