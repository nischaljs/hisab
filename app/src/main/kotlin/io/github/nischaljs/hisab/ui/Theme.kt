package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFFB3202A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFBE3E2),
    onPrimaryContainer = Color(0xFF5C0A10),
    secondary = Color(0xFF6B5E57),
    secondaryContainer = Color(0xFFEFE6E1),
    onSecondaryContainer = Color(0xFF1E1A17),
    background = Color(0xFFFFFBF7),
    surface = Color(0xFFFFFBF7),
    surfaceContainerLow = Color(0xFFFBF3EE),
    surfaceContainer = Color(0xFFF6ECE6),
    surfaceContainerHigh = Color(0xFFF1E5DE),
    onSurface = Color(0xFF1E1A17),
    onSurfaceVariant = Color(0xFF615851),
    outlineVariant = Color(0xFFE5D8D0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE5535B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A2224),
    onPrimaryContainer = Color(0xFFF4DCDA),
    secondary = Color(0xFFD7C3B9),
    secondaryContainer = Color(0xFF2F2926),
    onSecondaryContainer = Color(0xFFEDE0DA),
    background = Color(0xFF161210),
    surface = Color(0xFF161210),
    surfaceContainerLow = Color(0xFF1E1916),
    surfaceContainer = Color(0xFF231D1A),
    surfaceContainerHigh = Color(0xFF2D2724),
    onSurface = Color(0xFFEDE0DA),
    onSurfaceVariant = Color(0xFFC4B8B0),
    outlineVariant = Color(0xFF4A413C),
)

private val base = Typography()

private val HisabType = base.copy(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 26.sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

val moneyStyle: TextStyle
    @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)

val incomeColor: Color
    @Composable @ReadOnlyComposable get() = if (isSystemInDarkTheme()) Color(0xFF7DD3A0) else Color(0xFF1B7A43)

@Composable
fun HisabTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, typography = HisabType) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}
