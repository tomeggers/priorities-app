package nz.ac.canterbury.seng303.priorities.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Primary            = Color(0xFF1A1A2E)   // Deep navy – hero card backgrounds
val Accent             = Color(0xFF6C63FF)   // Vibrant indigo/purple – CTAs, active states
val PrimaryGradientEnd = Color(0xFF16213E)   // Dark navy — bottom of hero card gradient

val Success        = Color(0xFF10B981)   // Emerald – complete / low-priority
val Danger         = Color(0xFFEF4444)   // Red – overdue / high-priority / error
val Warning        = Color(0xFFF59E0B)   // Amber – medium-priority / warnings

val StreakOrange    = Color(0xFFFF6B35)   // Fire streak icon

val NeglectedAccent = Color(0xFFF59E0B)  // Amber icon / label

val Indigo         = Color(0xFF6366F1)
val Purple         = Color(0xFF8B5CF6)

data class AppColors(
    val background: Color,
    val backgroundGradientEnd: Color,
    val surface: Color,
    val accentLight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val disabledText: Color,
    val divider: Color,
    val neglectedBg: Color,
    val neglectedText: Color
)

val LightAppColors = AppColors(
    background            = Color(0xFFF5F3FF),
    backgroundGradientEnd = Color(0xFFEDE9FE),
    surface               = Color(0xFFFFFFFF),
    accentLight           = Color(0xFFEEEDFF),
    textPrimary           = Color(0xFF1A1A2E),
    textSecondary         = Color(0xFF6B7280),
    disabledText          = Color(0xFF9CA3AF),
    divider               = Color(0xFFE5E7EB),
    neglectedBg           = Color(0xFFFFFBEB),
    neglectedText         = Color(0xFF92400E)
)

val DarkAppColors = AppColors(
    background            = Color(0xFF0E0E1A),
    backgroundGradientEnd = Color(0xFF1A1035),
    surface               = Color(0xFF1C1B2E),
    accentLight           = Color(0xFF2A2850),
    textPrimary           = Color(0xFFF0EEFF),
    textSecondary         = Color(0xFFA0A4B8),
    disabledText          = Color(0xFF5C6070),
    divider               = Color(0xFF2A2840),
    neglectedBg           = Color(0xFF1F1A0A),
    neglectedText         = Color(0xFFFBD38D)
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

val Background: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.background

val BackgroundGradientEnd: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.backgroundGradientEnd

val Surface: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.surface

val AccentLight: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.accentLight

val TextPrimary: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.textSecondary

val DisabledText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.disabledText

val Divider: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.divider

val NeglectedBg: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.neglectedBg

val NeglectedText: Color
    @Composable @ReadOnlyComposable
    get() = LocalAppColors.current.neglectedText
