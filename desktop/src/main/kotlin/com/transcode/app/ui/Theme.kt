package com.transcode.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Brand = Color(0xFFE5383B)

@Composable
fun MediaGrabTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFFFFB3AE), onPrimary = Color(0xFF68000B), secondary = Brand)
    } else {
        lightColorScheme(primary = Brand, secondary = Color(0xFF775653))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
