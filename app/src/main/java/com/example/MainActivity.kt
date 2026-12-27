package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.data.UpscaleViewModel
import com.example.remote.EclipseRemoteManager
import com.example.ui.UpscaleXApp
import com.example.updater.AppUpdateChecker

class MainActivity : ComponentActivity() {

    private val viewModel: UpscaleViewModel by viewModels()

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

        setContent {
            UpscaleXApp(viewModel = viewModel)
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
