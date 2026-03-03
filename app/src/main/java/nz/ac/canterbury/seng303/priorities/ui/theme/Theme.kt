package nz.ac.canterbury.seng303.priorities.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

enum class ThemePreference { SYSTEM, LIGHT, DARK }

data class ThemeController(
    val preference:    ThemePreference,
    val setPreference: (ThemePreference) -> Unit
)

val LocalThemeController = staticCompositionLocalOf {
    ThemeController(ThemePreference.SYSTEM) { }
}

private val M3DarkColorScheme = darkColorScheme(
    primary      = Accent,
    onPrimary    = Color.White,
    secondary    = DarkAppColors.textSecondary,
    tertiary     = Primary,
    background   = DarkAppColors.background,
    surface      = DarkAppColors.surface,
    onBackground = DarkAppColors.textPrimary,
    onSurface    = DarkAppColors.textPrimary
)

private val M3LightColorScheme = lightColorScheme(
    primary      = Accent,
    onPrimary    = Color.White,
    secondary    = LightAppColors.textSecondary,
    tertiary     = LightAppColors.accentLight,
    background   = LightAppColors.background,
    surface      = LightAppColors.surface,
    onBackground = LightAppColors.textPrimary,
    onSurface    = LightAppColors.textPrimary
)

@Composable
fun PrioritiesTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    // Dynamic colour disabled so the custom palette is always applied
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT  -> false
        ThemePreference.DARK   -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> M3DarkColorScheme
        else      -> M3LightColorScheme
    }

    val appColors = if (darkTheme) DarkAppColors else LightAppColors

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = Typography,
            content     = content
        )
    }
}
