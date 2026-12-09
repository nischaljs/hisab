package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KhataRed = Color(0xFFB3202A)
private val KhataRedNight = Color(0xFFE5535B)

private val LightColors = lightColorScheme(
    primary = KhataRed,
    background = Color(0xFFFFFDF8),
    surface = Color(0xFFFFFDF8),
)

private val DarkColors = darkColorScheme(
    primary = KhataRedNight,
    background = Color(0xFF15120F),
    surface = Color(0xFF15120F),
)

@Composable
fun HisabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
