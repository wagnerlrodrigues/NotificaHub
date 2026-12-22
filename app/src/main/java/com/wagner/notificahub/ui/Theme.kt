package com.wagner.notificahub.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0F766E),
    secondary = Color(0xFF0E7490),
    tertiary = Color(0xFFB45309)
)
private val Dark = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    secondary = Color(0xFF22D3EE),
    tertiary = Color(0xFFFBBF24)
)

@Composable
fun NotificaHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content
    )
}
