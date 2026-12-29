package id.mahdan.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFF0E4F55),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6E6),
    onPrimaryContainer = Color(0xFF06363B),
    secondary = Color(0xFF8A5A12),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E3BF),
    onSecondaryContainer = Color(0xFF4A2F05),
    error = Color(0xFFA6352A),
    onError = Color.White,
    errorContainer = Color(0xFFF9DDD8),
    onErrorContainer = Color(0xFF5E1610),
    background = Color(0xFFFBF9F4),
    onBackground = Color(0xFF172123),
    surface = Color(0xFFFBF9F4),
    onSurface = Color(0xFF172123),
    surfaceVariant = Color(0xFFECE8DD),
    onSurfaceVariant = Color(0xFF4F5859),
    surfaceContainerLow = Color(0xFFF5F1E8),
    surfaceContainer = Color(0xFFF1EDE2),
    surfaceContainerHigh = Color(0xFFECE8DD),
    surfaceContainerHighest = Color(0xFFE6E1D3),
    outline = Color(0xFF7D8584),
    outlineVariant = Color(0xFFD8D3C5),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FD0D2),
    onPrimary = Color(0xFF00363B),
    primaryContainer = Color(0xFF1B4A4F),
    onPrimaryContainer = Color(0xFFCFE6E6),
    secondary = Color(0xFFE9BE74),
    onSecondary = Color(0xFF432C00),
    secondaryContainer = Color(0xFF523A0F),
    onSecondaryContainer = Color(0xFFF6E3BF),
    error = Color(0xFFF2AFA5),
    onError = Color(0xFF5E1610),
    errorContainer = Color(0xFF6E241B),
    onErrorContainer = Color(0xFFF9DDD8),
    background = Color(0xFF101617),
    onBackground = Color(0xFFE4E7E4),
    surface = Color(0xFF101617),
    onSurface = Color(0xFFE4E7E4),
    surfaceVariant = Color(0xFF2A3334),
    onSurfaceVariant = Color(0xFFB6BFBE),
    surfaceContainerLow = Color(0xFF171F20),
    surfaceContainer = Color(0xFF1B2425),
    surfaceContainerHigh = Color(0xFF242E2F),
    surfaceContainerHighest = Color(0xFF2E3839),
    outline = Color(0xFF879190),
    outlineVariant = Color(0xFF364142),
)

private val Type = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(lineHeight = 25.sp),
    )
}

/** Penghitung waktu: angka berlebar sama supaya tidak bergoyang. */
val TimerStyle = TextStyle(fontSize = 64.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum")

@Composable
fun MahdanTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
}
