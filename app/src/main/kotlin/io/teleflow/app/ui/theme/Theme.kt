package io.teleflow.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.teleflow.core.models.ThemePreference

object TeleFlowColors {
    val TealPrimary = Color(0xFF0D9488)
    val TealLight = Color(0xFF2DD4BF)
    val Slate950 = Color(0xFF0B1120)
    val Slate900 = Color(0xFF0F172A)
    val Slate800 = Color(0xFF1E293B)
    val Slate700 = Color(0xFF334155)
    val Slate200 = Color(0xFFE2E8F0)
    val Slate100 = Color(0xFFF1F5F9)
    val Slate50 = Color(0xFFF8FAFC)
    val SkyAccent = Color(0xFF0284C7)
    val GreenSuccess = Color(0xFF16A34A)
    val AmberWarn = Color(0xFFD97706)
    val RedError = Color(0xFFDC2626)
}

private val DarkColors = darkColorScheme(
    primary = TeleFlowColors.TealLight,
    onPrimary = TeleFlowColors.Slate950,
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF38BDF8),
    onSecondary = TeleFlowColors.Slate950,
    background = TeleFlowColors.Slate950,
    onBackground = TeleFlowColors.Slate100,
    surface = TeleFlowColors.Slate900,
    onSurface = TeleFlowColors.Slate100,
    surfaceVariant = TeleFlowColors.Slate800,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = TeleFlowColors.Slate700,
    error = Color(0xFFF87171)
)

private val LightColors = lightColorScheme(
    primary = TeleFlowColors.TealPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF134E4A),
    secondary = TeleFlowColors.SkyAccent,
    onSecondary = Color.White,
    background = TeleFlowColors.Slate50,
    onBackground = TeleFlowColors.Slate900,
    surface = Color.White,
    onSurface = TeleFlowColors.Slate900,
    surfaceVariant = TeleFlowColors.Slate100,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = TeleFlowColors.RedError
)

private val TeleFlowTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

val CodeTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 19.sp
)

@Composable
fun TeleFlowTheme(
    preference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (preference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = TeleFlowTypography,
        content = content
    )
}
