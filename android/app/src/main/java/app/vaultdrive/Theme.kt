package app.vaultdrive

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val AccentBlue = Color(0xFF2AABEE)
val AccentViolet = Color(0xFF7C5CFF)
val SuccessGreen = Color(0xFF12B76A)
val WarningAmber = Color(0xFFF79009)
val DangerCoral = Color(0xFFF04438)

@Composable
fun VaultDriveTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = AccentBlue, secondary = AccentViolet,
        background = Color(0xFF070B14), surface = Color(0xFF111827),
        surfaceVariant = Color(0xFF16233A), onBackground = Color(0xFFF8FAFC),
        onSurface = Color(0xFFF8FAFC), onSurfaceVariant = Color(0xFF98A2B3),
        outline = Color(0xFF243044)
    ) else lightColorScheme(
        primary = AccentBlue, secondary = AccentViolet,
        background = Color(0xFFF4F6FB), surface = Color.White,
        surfaceVariant = Color(0xFFEEF4FF), onBackground = Color(0xFF101828),
        onSurface = Color(0xFF101828), onSurfaceVariant = Color(0xFF667085),
        outline = Color(0xFFE6EAF2)
    )
    MaterialTheme(colorScheme = scheme, typography = Typography(
        headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
        titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
        bodyMedium = TextStyle(fontSize = 14.sp),
        bodySmall = TextStyle(fontSize = 12.sp)
    ), content = content)
}
