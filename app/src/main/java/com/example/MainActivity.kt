package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.data.UpscaleViewModel
import com.example.remote.EclipseRemoteManager
import com.example.service.NotificationHelper
import com.example.ui.UpscaleXApp
import com.example.updater.AppUpdateChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: UpscaleViewModel by viewModels()

    private val _pendingOpenTab = MutableStateFlow<String?>(null)
    private val pendingOpenTab: StateFlow<String?> = _pendingOpenTab.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        // Initialize Eclipse Core immediately (loads cache synchronously, refreshes async)
        EclipseRemoteManager.init(viewModel.prefs)

        // Perform silent startup update check
        AppUpdateChecker.checkForUpdates(viewModel.prefs, manual = false)

        // Handle notification tap target on cold start
        handleNotificationIntent(intent)

        setContent {
            UpscaleXApp(
                viewModel = viewModel,
                pendingOpenTab = pendingOpenTab,
                onConsumePendingOpenTab = { _pendingOpenTab.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val target = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_TAB)
        if (!target.isNullOrBlank()) {
            _pendingOpenTab.value = target
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_TAB)
        }
    }

    override fun onResume() {
        super.onResume()
        // Throttled ON_RESUME checks (max once per 10 minutes)
        EclipseRemoteManager.refreshOnResumeIfStale()
        AppUpdateChecker.checkOnResumeIfStale(viewModel.prefs)
        AppUpdateChecker.refreshInstallPermissionState(this)
    }
}
