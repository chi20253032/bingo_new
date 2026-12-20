package io.github.chi20253032.bingo.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.data.ThemeMode
import io.github.chi20253032.bingo.data.ThemeStyle

/** Same presets as the web theme sheet. */
val SEED_PRESETS = listOf(0xFF6750A4, 0xFF0B57D0, 0xFF146C2E, 0xFFB3261E, 0xFFC2185B, 0xFFE8710A, 0xFF00696D, 0xFF5C5F00)

val supportsWallpaperColor: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun BingoTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val seeded = rememberDynamicColorScheme(
        seedColor = Color(settings.seed),
        isDark = dark,
        style = when (settings.style) {
            ThemeStyle.TONAL -> PaletteStyle.TonalSpot
            ThemeStyle.VIBRANT -> PaletteStyle.Vibrant
            ThemeStyle.EXPRESSIVE -> PaletteStyle.Expressive
        },
    )
    val scheme = if (settings.useWallpaperColor && supportsWallpaperColor) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else seeded
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), content = content)
}
