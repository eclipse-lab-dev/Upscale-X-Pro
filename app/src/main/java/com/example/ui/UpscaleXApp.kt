package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.UpscaleViewModel
import com.example.remote.DynamicLabsScreen
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import com.example.remote.EclipseSyncStatus
import com.example.remote.ForceUpdateGate
import com.example.remote.MaintenanceGate
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.LaunchSplashOverlay
import com.example.ui.components.LiquidGlassBottomBar
import com.example.ui.components.NavTabItem
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.UpscaleTheme
import com.example.updater.AppUpdateChecker
import com.example.updater.UpdateBottomSheet

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"
}

@Composable
fun UpscaleXApp(viewModel: UpscaleViewModel) {
    val context = LocalContext.current

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val reduceMotion by viewModel.reduceMotion.collectAsStateWithLifecycle()
    val appOpenAnimation by viewModel.appOpenAnimation.collectAsStateWithLifecycle()
    val cloudWorkerUrl by viewModel.cloudWorkerUrl.collectAsStateWithLifecycle()
    val cloudWorkerToken by viewModel.cloudWorkerToken.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val queueJobs by viewModel.queueJobs.collectAsStateWithLifecycle()
    val historyVideos by viewModel.historyVideos.collectAsStateWithLifecycle()
    val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
    val activeProgress by viewModel.activeProgress.collectAsStateWithLifecycle()

    val remoteConfig by EclipseRemoteManager.config.collectAsState()
    val eclipseSyncStatus by EclipseRemoteManager.syncStatus.collectAsState()
    val updateState by AppUpdateChecker.state.collectAsState()
    val showUpdateSheet by AppUpdateChecker.showSheet.collectAsState()

    var currentRoute by rememberSaveable { mutableStateOf(Routes.HOME) }
    var showDynamicLabs by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back button from non-Home tabs returns to Home
    if (currentRoute != Routes.HOME && !showDynamicLabs) {
        BackHandler { currentRoute = Routes.HOME }
    }

    val navItems = remember(queueJobs.size) {
        listOf(
            NavTabItem(
                route = Routes.HOME,
                label = "Home",
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home
            ),
            NavTabItem(
                route = Routes.HISTORY,
                label = "History",
                selectedIcon = Icons.Rounded.History,
                unselectedIcon = Icons.Outlined.History
            ),
            NavTabItem(
                route = Routes.QUEUE,
                label = "Queue",
                selectedIcon = Icons.Rounded.Queue,
                unselectedIcon = Icons.Outlined.Queue,
                badgeCount = queueJobs.size
            ),
            NavTabItem(
                route = Routes.SETTINGS,
                label = "Settings",
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings
            )
        )
    }

    UpscaleTheme(
        themeMode = themeMode,
        reduceMotion = reduceMotion
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                remoteConfig.maintenanceMode -> {
                    MaintenanceGate(
                        message = remoteConfig.maintenanceMessage,
                        isSyncing = eclipseSyncStatus == EclipseSyncStatus.SYNCING,
                        onRetry = {
                            EclipseRemoteManager.refreshAsync(force = true) { ok ->
                                viewModel.emitMessage(
                                    if (ok) "Eclipse Core refreshed" else "Unable to reach remote config"
                                )
                            }
                        }
                    )
                }

                EclipseRemoteManager.isForceUpdateRequired() -> {
                    ForceUpdateGate(
                        minVersionCode = remoteConfig.minVersionCode,
                        updateUrl = remoteConfig.updateUrl,
                        onCheckInAppUpdate = {
                            AppUpdateChecker.checkForUpdates(viewModel.prefs, manual = true)
                        }
                    )
                }

                showDynamicLabs -> {
                    DynamicLabsScreen(
                        modules = remoteConfig.enabledModules,
                        onBack = { showDynamicLabs = false }
                    )
                }

                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 700.dp

                        AmbientGlowBackground {
                            Scaffold(
                                containerColor = Color.Transparent,
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                                bottomBar = {
                                    if (!useRail) {
                                        LiquidGlassBottomBar(
                                            items = navItems,
                                            selectedRoute = currentRoute,
                                            onSelect = { currentRoute = it }
                                        )
                                    }
                                }
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                        .windowInsetsPadding(WindowInsets.statusBars)
                                ) {
                                    if (useRail) {
                                        NavigationRail(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .windowInsetsPadding(WindowInsets.safeDrawing),
                                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                        ) {
                                            navItems.forEach { item ->
                                                val selected = item.route == currentRoute
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = { currentRoute = item.route },
                                                    icon = {
                                                        Icon(
                                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                            contentDescription = item.label
                                                        )
                                                    },
                                                    label = { Text(item.label) }
                                                )
                                            }
                                        }
                                    }

                                    Crossfade(
                                        targetState = currentRoute,
                                        animationSpec = tween(if (reduceMotion) 0 else 200),
                                        modifier = Modifier.weight(1f),
                                        label = "tab_crossfade"
                                    ) { route ->
                                        when (route) {
                                            Routes.HOME -> HomeScreen(
                                                studioState = studioState,
                                                remoteConfig = remoteConfig,
                                                queueCount = queueJobs.size,
                                                onVideoPicked = viewModel::onVideoPicked,
                                                onClearVideo = viewModel::clearSelectedVideo,
                                                onToggle4xBoost = viewModel::toggle4xBoost,
                                                onToggleHdQuality = viewModel::toggleHdQuality,
                                                onToggleAiEnhancement = viewModel::toggleAiEnhancement,
                                                onToggleFastProcessing = viewModel::toggleFastProcessing,
                                                onSelectEngine = viewModel::setEngine,
                                                onSelectScale = viewModel::setScale,
                                                onSelectProfile = viewModel::setProfile,
                                                onSelectCodec = viewModel::setCodec,
                                                onAddToQueue = {
                                                    viewModel.addSelectedVideoToQueue()
                                                },
                                                onOpenQueue = { currentRoute = Routes.QUEUE },
                                                onOpenSettings = { currentRoute = Routes.SETTINGS }
                                            )

                                            Routes.HISTORY -> HistoryScreen(
                                                items = historyVideos,
                                                onPlay = viewModel::playCompletedVideo,
                                                onShare = viewModel::shareCompletedVideo,
                                                onDelete = viewModel::deleteHistoryItem
                                            )

                                            Routes.QUEUE -> QueueScreen(
                                                jobs = queueJobs,
                                                activeProgress = activeProgress,
                                                onStartJob = viewModel::startJob,
                                                onCancelOrRemove = viewModel::cancelOrRemoveJob
                                            )

                                            Routes.SETTINGS -> SettingsScreen(
                                                themeMode = themeMode,
                                                reduceMotion = reduceMotion,
                                                appOpenAnimation = appOpenAnimation,
                                                cloudWorkerUrl = cloudWorkerUrl,
                                                cloudWorkerToken = cloudWorkerToken,
                                                remoteConfig = remoteConfig,
                                                eclipseSyncStatus = eclipseSyncStatus,
                                                modelStates = modelStates,
                                                onSelectTheme = viewModel::setThemeMode,
                                                onToggleReduceMotion = viewModel::setReduceMotion,
                                                onToggleAppOpenAnimation = viewModel::setAppOpenAnimation,
                                                onSaveCloudWorker = viewModel::setCloudWorkerConfig,
                                                onDownloadModel = viewModel::downloadModel,
                                                onCancelModelDownload = viewModel::cancelModelDownload,
                                                onDeleteModel = viewModel::deleteModel,
                                                onOpenDynamicLabs = { showDynamicLabs = true },
                                                onCheckForUpdates = {
                                                    AppUpdateChecker.checkForUpdates(viewModel.prefs, manual = true)
                                                },
                                                onRefreshEclipseCore = {
                                                    EclipseRemoteManager.refreshAsync(force = true) { ok ->
                                                        viewModel.emitMessage(
                                                            if (ok) {
                                                                "Eclipse Core synced"
                                                            } else {
                                                                "Using cached/default config (remote unavailable)"
                                                            }
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Root-level opaque sideload update bottom sheet
            if (showUpdateSheet) {
                UpdateBottomSheet(
                    state = updateState,
                    onDismiss = { AppUpdateChecker.dismissSheet() },
                    onStartDownload = { info -> AppUpdateChecker.startDownload(context, info) },
                    onCancelDownload = { AppUpdateChecker.cancelDownload() },
                    onRetry = { info ->
                        if (info != null) {
                            AppUpdateChecker.startDownload(context, info)
                        } else {
                            AppUpdateChecker.checkForUpdates(viewModel.prefs, manual = true)
                        }
                    }
                )
            }

            // Non-blocking cold-start launch animation overlay (plays once per process launch)
            LaunchSplashOverlay(
                localEnabled = appOpenAnimation,
                remoteEnabled = remoteConfig.featureFlags[EclipseRemoteConfig.FLAG_SPLASH_ANIMATION] ?: true,
                reduceMotion = reduceMotion,
                durationMs = remoteConfig.remoteVars[EclipseRemoteConfig.VAR_SPLASH_DURATION_MS]
                    ?.toLongOrNull() ?: 1200L
            )
        }
    }
}
