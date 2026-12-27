package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.UpscaleViewModel
import com.example.engine.AmbientColorPair
import com.example.remote.DynamicLabsScreen
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseRemoteManager
import com.example.remote.EclipseSyncStatus
import com.example.remote.ForceUpdateGate
import com.example.remote.MaintenanceGate
import com.example.service.NotificationHelper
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
import kotlinx.coroutines.flow.StateFlow

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"
}

@Composable
fun UpscaleXApp(
    viewModel: UpscaleViewModel,
    pendingOpenTab: StateFlow<String?>,
    onConsumePendingOpenTab: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val reduceMotion by viewModel.reduceMotion.collectAsStateWithLifecycle()
    val appOpenAnimation by viewModel.appOpenAnimation.collectAsStateWithLifecycle()
    val cloudWorkerUrl by viewModel.cloudWorkerUrl.collectAsStateWithLifecycle()
    val cloudWorkerToken by viewModel.cloudWorkerToken.collectAsStateWithLifecycle()
    val studioState by viewModel.studioState.collectAsStateWithLifecycle()
    val queueJobs by viewModel.queueJobs.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
    val selectedOnnxModelId by viewModel.selectedOnnxModelId.collectAsStateWithLifecycle()
    val activeProgress by viewModel.activeProgress.collectAsStateWithLifecycle()
    val selectedVideoAmbient by viewModel.selectedVideoAmbient.collectAsStateWithLifecycle()
    val activeJobAmbient by viewModel.activeJobAmbient.collectAsStateWithLifecycle()
    val requestedTab by pendingOpenTab.collectAsStateWithLifecycle()

    val remoteConfig by EclipseRemoteManager.config.collectAsState()
    val eclipseSyncStatus by EclipseRemoteManager.syncStatus.collectAsState()
    val updateState by AppUpdateChecker.state.collectAsState()
    val showUpdateSheet by AppUpdateChecker.showSheet.collectAsState()

    var currentRoute by rememberSaveable { mutableStateOf(Routes.HOME) }
    var showDynamicLabs by rememberSaveable { mutableStateOf(false) }

    // Smoothly transition ambient Aurora mesh colors based on selected video (Home) or active job (Queue)
    val targetAmbient = when {
        currentRoute == Routes.HOME && selectedVideoAmbient != null -> selectedVideoAmbient!!
        currentRoute == Routes.QUEUE && activeJobAmbient != null -> activeJobAmbient!!
        else -> AmbientColorPair.DefaultAurora
    }
    val ambientAnimDuration = if (reduceMotion) 0 else 900
    val ambientPrimary by animateColorAsState(
        targetValue = targetAmbient.primary,
        animationSpec = tween(durationMillis = ambientAnimDuration, easing = FastOutSlowInEasing),
        label = "live_ambient_primary"
    )
    val ambientSecondary by animateColorAsState(
        targetValue = targetAmbient.secondary,
        animationSpec = tween(durationMillis = ambientAnimDuration, easing = FastOutSlowInEasing),
        label = "live_ambient_secondary"
    )

    val pulseFraction = if (reduceMotion) {
        0.5f
    } else {
        val infinitePulse = rememberInfiniteTransition(label = "aurora_ambient_pulse")
        val value by infinitePulse.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "aurora_pulse_fraction"
        )
        value
    }

    // Track battery optimization status and refresh whenever user returns from Settings
    var isIgnoringBatteryOpt by remember {
        mutableStateOf(isBatteryOptimizationIgnored(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBatteryOpt = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Android 13+ runtime POST_NOTIFICATIONS launcher requested once when starting first job
    var pendingJobAfterPermission by rememberSaveable { mutableStateOf<String?>(null) }
    var hasPromptedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val jobId = pendingJobAfterPermission
        pendingJobAfterPermission = null
        if (jobId != null) {
            viewModel.startJob(jobId)
        }
    }

    val startJobWithPermissionCheck: (String) -> Unit = { jobId ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.canPostNotifications(context) &&
            !hasPromptedNotificationPermission
        ) {
            hasPromptedNotificationPermission = true
            pendingJobAfterPermission = jobId
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startJob(jobId)
        }
    }

    val openBatteryOptimizationSettings: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }.onFailure {
                viewModel.emitMessage("Unable to open system battery settings.")
            }
        }
    }

    // Handle notification deep-link tab routing (History or Queue)
    LaunchedEffect(requestedTab) {
        when (requestedTab) {
            NotificationHelper.TAB_QUEUE -> {
                showDynamicLabs = false
                currentRoute = Routes.QUEUE
                onConsumePendingOpenTab()
            }
            NotificationHelper.TAB_HISTORY -> {
                showDynamicLabs = false
                currentRoute = Routes.HISTORY
                onConsumePendingOpenTab()
            }
            null -> Unit
            else -> onConsumePendingOpenTab()
        }
    }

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

                        AmbientGlowBackground(
                            ambientPrimary = ambientPrimary,
                            ambientSecondary = ambientSecondary,
                            pulseFraction = pulseFraction
                        ) {
                            Scaffold(
                                containerColor = Color.Transparent,
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                snackbarHost = {
                                    SnackbarHost(
                                        hostState = snackbarHostState,
                                        modifier = Modifier
                                            .windowInsetsPadding(WindowInsets.navigationBars)
                                            .padding(bottom = if (useRail) 12.dp else 82.dp)
                                    )
                                }
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (useRail) {
                                        NavigationRail(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .windowInsetsPadding(WindowInsets.safeDrawing),
                                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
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
                                                reduceMotion = reduceMotion,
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
                                                    if (viewModel.addSelectedVideoToQueue()) {
                                                        currentRoute = Routes.QUEUE
                                                    }
                                                },
                                                onOpenQueue = { currentRoute = Routes.QUEUE },
                                                onOpenSettings = { currentRoute = Routes.SETTINGS },
                                                selectedOnnxModelId = selectedOnnxModelId
                                            )

                                            Routes.HISTORY -> HistoryScreen(
                                                items = historyEntries,
                                                onPlay = viewModel::playHistoryEntry,
                                                onShare = viewModel::shareHistoryEntry,
                                                onDelete = viewModel::deleteHistoryItem,
                                                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                                            )

                                            Routes.QUEUE -> QueueScreen(
                                                jobs = queueJobs,
                                                activeProgress = activeProgress,
                                                ambientPrimary = ambientPrimary,
                                                ambientSecondary = ambientSecondary,
                                                pulseFraction = pulseFraction,
                                                isIgnoringBatteryOptimizations = isIgnoringBatteryOpt,
                                                onRequestBatteryOptimizationSettings = openBatteryOptimizationSettings,
                                                onStartJob = startJobWithPermissionCheck,
                                                onCancelOrRemove = viewModel::cancelOrRemoveJob,
                                                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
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
                                                selectedOnnxModelId = selectedOnnxModelId,
                                                onSelectModel = viewModel::selectOnnxModel,
                                                isIgnoringBatteryOptimizations = isIgnoringBatteryOpt,
                                                onRequestBatteryOptimizationSettings = openBatteryOptimizationSettings,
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
                                                },
                                                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating frosted glass capsule dock overlaid above the bottom safe area
                            if (!useRail) {
                                LiquidGlassBottomBar(
                                    items = navItems,
                                    selectedRoute = currentRoute,
                                    onSelect = { currentRoute = it },
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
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
                    ?.toLongOrNull() ?: 1450L
            )
        }
    }
}

private fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}
