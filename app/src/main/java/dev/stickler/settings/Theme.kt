package dev.stickler.settings

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import dev.stickler.stickler

@Composable
fun SticklerTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs by context.stickler.settings.values.collectAsState(PreferencesSnapshot())
    val dark = prefs.theme == Theme.DARK || prefs.theme == Theme.SYSTEM && isSystemInDarkTheme()
    val scheme =
        if (Build.VERSION.SDK_INT >= 31 && prefs.dynamic) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (dark)
            darkColorScheme(
                primary = Color(0xffffb1c2),
                onPrimary = Color(0xff67002b),
                primaryContainer = Color(0xff79002e),
            )
        else
            lightColorScheme(
                primary = Color(0xffb41549),
                primaryContainer = Color(0xffffd9e2),
                onPrimaryContainer = Color(0xff45041a),
            )
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        val window = (context as? android.app.Activity)?.window ?: return@SideEffect
        val bars = androidx.core.view.WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
