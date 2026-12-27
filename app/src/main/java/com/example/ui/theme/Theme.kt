package com.example.ui.theme

import androidx.compose.runtime.Composable

/**
 * Compatibility wrapper forwarding to UpscaleTheme.
 */
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    UpscaleTheme(
        themeMode = UpscaleThemeMode.OBSIDIAN_BLUE,
        reduceMotion = false,
        content = content
    )
}
