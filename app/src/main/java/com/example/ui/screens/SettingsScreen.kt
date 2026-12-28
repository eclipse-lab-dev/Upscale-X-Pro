package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.engine.EsrganModelSpec
import com.example.engine.ModelDownloadManager
import com.example.engine.ModelDownloadState
import com.example.remote.EclipseRemoteConfig
import com.example.remote.EclipseSyncStatus
import com.example.ui.components.AppLauncherIcon
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.SolidGlassDialog
import com.example.ui.theme.UpscaleThemeMode
import com.example.ui.theme.upscaleColors

@Composable
fun SettingsScreen(
    themeMode: UpscaleThemeMode,
    reduceMotion: Boolean,
    appOpenAnimation: Boolean,
    cloudWorkerUrl: String,
    cloudWorkerToken: String,
    remoteConfig: EclipseRemoteConfig,
    eclipseSyncStatus: EclipseSyncStatus,
    modelStates: Map<EsrganModelSpec, ModelDownloadState>,
    selectedOnnxModelId: String,
    onSelectModel: (EsrganModelSpec) -> Unit,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestBatteryOptimizationSettings: () -> Unit,
    onSelectTheme: (UpscaleThemeMode) -> Unit,
    onToggleReduceMotion: (Boolean) -> Unit,
    onToggleAppOpenAnimation: (Boolean) -> Unit,
    onSaveCloudWorker: (String, String) -> Unit,
    onDownloadModel: (EsrganModelSpec) -> Unit,
    onCancelModelDownload: (EsrganModelSpec) -> Unit,
    onDeleteModel: (EsrganModelSpec) -> Unit,
    onOpenDynamicLabs: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onRefreshEclipseCore: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCloudDialog by remember { mutableStateOf(false) }

    val effectiveCloudUrl = cloudWorkerUrl.ifBlank {
        remoteConfig.remoteVars[EclipseRemoteConfig.VAR_CLOUD_API_URL].orEmpty()
    }
    val bottomDockPadding = 116.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomDockPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Appearance, AI models, Cloud Worker, and updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance Section
            item {
                SettingsSectionHeader("Appearance")
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Dark Theme",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UpscaleThemeMode.entries.forEach { mode ->
                                val selected = mode == themeMode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("theme_option_${mode.storageKey}")
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            if (selected) {
                                                androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f)
                                            } else {
                                                androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f)
                                            }
                                        )
                                        .border(
                                            0.8.dp,
                                            if (selected) {
                                                androidx.compose.ui.graphics.Color.White.copy(alpha = 0.42f)
                                            } else {
                                                androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)
                                            },
                                            RoundedCornerShape(18.dp)
                                        )
                                        .clickable { onSelectTheme(mode) }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = mode.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = androidx.compose.ui.graphics.Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }

                        SettingsSwitchRow(
                            title = "Reduce Motion",
                            subtitle = "Minimize animations and transitions",
                            checked = reduceMotion,
                            onCheckedChange = onToggleReduceMotion,
                            testTag = "switch_reduce_motion"
                        )
                        SettingsSwitchRow(
                            title = "App Open Animation",
                            subtitle = "Play glowing launch animation once per cold start",
                            checked = appOpenAnimation,
                            onCheckedChange = onToggleAppOpenAnimation,
                            testTag = "switch_app_open_animation"
                        )
                    }
                }
            }

            // AI Models Section (ready for Prompt 2)
            item {
                SettingsSectionHeader("AI Models")
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Real-ESRGAN ONNX Runtime Models",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        EsrganModelSpec.entries.forEach { spec ->
                            val remoteUrl = remoteConfig.remoteVars[spec.remoteVarKey]
                                .orEmpty()
                                .trim()
                                .ifBlank { spec.defaultUrl }
                            val state = modelStates[spec] ?: ModelDownloadState.NotDownloaded
                            ModelDownloadRow(
                                spec = spec,
                                isSelected = spec.id == selectedOnnxModelId,
                                remoteUrlConfigured = remoteUrl.startsWith("https://"),
                                state = state,
                                onSelect = { onSelectModel(spec) },
                                onDownload = { onDownloadModel(spec) },
                                onCancel = { onCancelModelDownload(spec) },
                                onDelete = { onDeleteModel(spec) }
                            )
                        }
                    }
                }
            }

            // Cloud Worker Endpoint & Token
            item {
                SettingsSectionHeader("Cloud Worker")
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { showCloudDialog = true }
                        .testTag("settings_cloud_worker_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Worker Endpoint & API Token",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = effectiveCloudUrl.ifBlank { "Not configured (tap to set custom worker URL)" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Background Processing / Battery Optimization Helper
            item {
                SettingsSectionHeader("Background Processing")
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_background_processing_card"),
                    borderColor = if (isIgnoringBatteryOptimizations) {
                        MaterialTheme.upscaleColors.success.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.upscaleColors.warning.copy(alpha = 0.45f)
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        (if (isIgnoringBatteryOptimizations) {
                                            MaterialTheme.upscaleColors.success
                                        } else {
                                            MaterialTheme.upscaleColors.warning
                                        }).copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isIgnoringBatteryOptimizations) {
                                        Icons.Outlined.BatteryChargingFull
                                    } else {
                                        Icons.Outlined.BatteryAlert
                                    },
                                    contentDescription = "Battery optimization status",
                                    tint = if (isIgnoringBatteryOptimizations) {
                                        MaterialTheme.upscaleColors.success
                                    } else {
                                        MaterialTheme.upscaleColors.warning
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isIgnoringBatteryOptimizations) {
                                        "Unrestricted (Recommended)"
                                    } else {
                                        "Optimized (May pause long upscales)"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isIgnoringBatteryOptimizations) {
                                        "UpscaleX Pro can finish long background exports reliably."
                                    } else {
                                        "Recommended on Android / HyperOS to prevent background throttling."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!isIgnoringBatteryOptimizations) {
                            Button(
                                onClick = onRequestBatteryOptimizationSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_allow_background_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Allow Background")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onRequestBatteryOptimizationSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_battery_settings_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Open Battery Settings")
                            }
                        }
                    }
                }
            }

            // Dynamic Labs entry (shown ONLY when at least one module is enabled in Eclipse Core)
            if (remoteConfig.enabledModules.isNotEmpty()) {
                item {
                    SettingsSectionHeader("Labs")
                    Spacer(modifier = Modifier.height(8.dp))
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { onOpenDynamicLabs() }
                            .testTag("settings_dynamic_labs_card"),
                        borderColor = MaterialTheme.upscaleColors.accentGlow.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.upscaleColors.accentGlow.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Science,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dynamic Labs",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${remoteConfig.enabledModules.size} active Eclipse Core ${if (remoteConfig.enabledModules.size == 1) "module" else "modules"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Updates & Eclipse Core Actions
            item {
                SettingsSectionHeader("Updates & Remote Control")
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionRow(
                            title = "Check for Updates",
                            subtitle = "Current version: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                            icon = Icons.Outlined.SystemUpdate,
                            onClick = onCheckForUpdates,
                            testTag = "settings_check_updates_button"
                        )
                        ActionRow(
                            title = "Refresh Eclipse Core",
                            subtitle = "Status: ${syncStatusLabel(eclipseSyncStatus)} • App ID: ${EclipseRemoteConfig.APP_ID}",
                            icon = Icons.Outlined.Refresh,
                            onClick = onRefreshEclipseCore,
                            testTag = "settings_refresh_eclipse_button"
                        )
                    }
                }
            }

            // About Card
            item {
                SettingsSectionHeader("About")
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AppLauncherIcon(
                            size = 52.dp,
                            cornerRadius = 15.dp,
                            contentDescription = stringResource(R.string.app_name)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.about_credit),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }

    if (showCloudDialog) {
        var urlDraft by remember(cloudWorkerUrl) { mutableStateOf(cloudWorkerUrl) }
        var tokenDraft by remember(cloudWorkerToken) { mutableStateOf(cloudWorkerToken) }

        SolidGlassDialog(onDismissRequest = { showCloudDialog = false }) {
            Text(
                text = "Cloud Worker Settings",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Optional HTTPS endpoint and bearer token for offloading 4x video upscaling jobs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                label = { Text("Worker Endpoint URL") },
                placeholder = { Text("https://worker.example.com/upscale") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_worker_url_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = tokenDraft,
                onValueChange = { tokenDraft = it },
                label = { Text("API Token (optional)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_worker_token_input")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showCloudDialog = false },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSaveCloudWorker(urlDraft, tokenDraft)
                        showCloudDialog = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_cloud_worker_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ModelDownloadRow(
    spec: EsrganModelSpec,
    isSelected: Boolean,
    remoteUrlConfigured: Boolean,
    state: ModelDownloadState,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (isSelected) {
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)
                } else {
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.05f)
                }
            )
            .border(
                width = 0.8.dp,
                color = if (isSelected) {
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.40f)
                } else {
                    androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)
                },
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { onSelect() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = spec.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.upscaleColors.pillActiveBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.upscaleColors.pillActiveContent
                            )
                        }
                    }
                }
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText = when (state) {
                    ModelDownloadState.NotDownloaded -> if (remoteUrlConfigured) {
                        if (isSelected) "Active • Auto-downloads on upscale" else "Tap to select • Ready to download"
                    } else {
                        "URL not set in Eclipse Core (${spec.remoteVarKey})"
                    }
                    is ModelDownloadState.Downloading -> {
                        if (state.totalBytes > 0L) {
                            "Downloading ${ModelDownloadManager.formatMb(state.downloadedBytes)} / ${ModelDownloadManager.formatMb(state.totalBytes)}"
                        } else {
                            "Downloading ${ModelDownloadManager.formatMb(state.downloadedBytes)}"
                        }
                    }
                    is ModelDownloadState.Downloaded -> "Downloaded • ${ModelDownloadManager.formatMb(state.sizeBytes)}"
                    is ModelDownloadState.Error -> state.message
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (state) {
                        is ModelDownloadState.Downloaded -> MaterialTheme.upscaleColors.success
                        is ModelDownloadState.Error -> MaterialTheme.upscaleColors.errorAccent
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            when (state) {
                is ModelDownloadState.Downloading -> {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_model_${spec.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Cancel")
                    }
                }
                is ModelDownloadState.Downloaded -> {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_model_${spec.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete ${spec.displayName}",
                            tint = MaterialTheme.upscaleColors.errorAccent
                        )
                    }
                }
                else -> {
                    OutlinedButton(
                        onClick = onDownload,
                        enabled = remoteUrlConfigured,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("download_model_${spec.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Download")
                    }
                }
            }
        }

        if (state is ModelDownloadState.Downloading) {
            if (state.progress >= 0f) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.background
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.background
                )
            }
        }
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun syncStatusLabel(status: EclipseSyncStatus): String = when (status) {
    EclipseSyncStatus.IDLE -> "Idle"
    EclipseSyncStatus.SYNCING -> "Syncing..."
    EclipseSyncStatus.SYNCED -> "Synced"
    EclipseSyncStatus.CACHED -> "Cached"
    EclipseSyncStatus.OFFLINE -> "Offline"
}
