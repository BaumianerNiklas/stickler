package me.baumian.stickler.settings

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.baumian.stickler.stickler

internal val Paper = Color(0xFFFFFAF3)
internal val Ink = Color(0xFF131317)
internal val Night = Color(0xFF171921)
private val Cobalt = Color(0xFF092CDE)

private val day =
    lightColorScheme(
        primary = Cobalt,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE4FF),
        onPrimaryContainer = Color(0xFF071A78),
        secondary = Cobalt,
        secondaryContainer = Color(0xFFFFE799),
        onSecondaryContainer = Ink,
        surface = Paper,
        onSurface = Ink,
        background = Paper,
        onBackground = Ink,
        surfaceVariant = Color(0xFFEDE7DF),
        onSurfaceVariant = Color(0xFF54514E),
        surfaceContainerLow = Paper,
        surfaceContainer = Paper,
        surfaceContainerHigh = Paper,
        outlineVariant = Color(0xFFD3CEC5),
        surfaceTint = Color.Transparent,
    )
private val night =
    darkColorScheme(
        primary = Color(0xFFACBFFF),
        onPrimary = Color(0xFF061764),
        primaryContainer = Color(0xFF203787),
        onPrimaryContainer = Color(0xFFEEF1FF),
        secondary = Color(0xFFACBFFF),
        secondaryContainer = Color(0xFF584818),
        onSecondaryContainer = Color(0xFFFFE799),
        surface = Night,
        onSurface = Paper,
        background = Night,
        onBackground = Paper,
        surfaceVariant = Color(0xFF2C303C),
        onSurfaceVariant = Color(0xFFD2D3DD),
        surfaceContainerLow = Night,
        surfaceContainer = Night,
        surfaceContainerHigh = Color(0xFF232633),
        outlineVariant = Color(0xFF454855),
        surfaceTint = Color.Transparent,
    )

private fun heading(size: Int) =
    TextStyle(
        fontSize = size.sp,
        lineHeight = (size + 5).sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.018 * size).sp,
    )

private val typography =
    Typography(
        headlineLarge = heading(36),
        headlineMedium = heading(30),
        headlineSmall = heading(24),
        titleLarge = heading(22),
        titleMedium = heading(18),
        labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
    )

@Composable
fun SticklerTheme(overlay: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs by context.stickler.settings.values.collectAsState(PreferencesSnapshot())
    val dark = prefs.theme == Theme.DARK || (prefs.theme == Theme.SYSTEM && isSystemInDarkTheme())
    val scheme =
        if (Build.VERSION.SDK_INT >= 31 && prefs.dynamic) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (dark) night else day
    val view = LocalView.current
    SideEffect {
        val window = (context as android.app.Activity).window
        // The translucent share window leaves the dimmed source app behind the bars.
        window.isNavigationBarContrastEnforced = false
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark && !overlay
            isAppearanceLightNavigationBars = !dark && !overlay
        }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        shapes = Shapes(large = RoundedCornerShape(14.dp), extraLarge = RoundedCornerShape(18.dp)),
        content = content,
    )
}
