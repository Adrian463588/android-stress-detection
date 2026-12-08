package com.stressdetector.mobile.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Semantic palette for the local-first companion. Feature screens use MaterialTheme roles first. */
@Suppress("MagicNumber")
object AppPalette {
    val Primary = Color(0xFF52CFB7)
    val Secondary = Color(0xFF64B5F6)
    val Background = Color(0xFF0B121A)
    val Surface = Color(0xFF151F29)
    val SurfaceElevated = Color(0xFF1E2C3A)
    val TextPrimary = Color(0xFFEDF2F5)
    val TextSecondary = Color(0xFF9FB0BC)
    val Error = Color(0xFFF87171)
    val Warning = Color(0xFFE0A83E)
}

object AppSpacing {
    val Micro = 4.dp
    val Screen = 16.dp
    val Section = 24.dp
    val Compact = 8.dp
    val Small = 12.dp
    val Medium = 16.dp
    val Large = 24.dp
    val ExtraLarge = 32.dp
    val ReadableContent = 1120.dp
}

data class AppMotionSpec(val enabled: Boolean) {
    fun duration(milliseconds: Int): Int = if (enabled) milliseconds else 0
    fun crossfadeDuration(milliseconds: Int): Int = if (enabled) milliseconds else REDUCED_FADE_MS.coerceAtMost(milliseconds)

    companion object {
        const val INSTANT_MS = 100
        const val STATE_MS = 200
        const val REDUCED_FADE_MS = 120
    }
}

val LocalAppMotion = staticCompositionLocalOf { AppMotionSpec(enabled = true) }

@Immutable
data class AppClinicalColors(
    val physiological: Color,
    val acoustic: Color,
    val marker: Color,
    val thermal: Color,
    val recording: Color,
    val surfaceSubtle: Color,
    val borderSubtle: Color,
    val prv: Color = physiological,
    val prvChart: Color = physiological,
    val physiologicalChart: Color = physiological,
    val acousticChart: Color = acoustic,
    val thermalChart: Color = thermal
)

@Suppress("MagicNumber")
internal val DarkClinicalColors = AppClinicalColors(
    physiological = AppPalette.Primary,
    acoustic = AppPalette.Secondary,
    marker = AppPalette.Warning,
    thermal = AppPalette.Warning,
    recording = AppPalette.Error,
    surfaceSubtle = Color(0xFF101924),
    borderSubtle = Color(0xFF2A3B4C),
    prv = Color(0xFFA992E2),
    prvChart = Color(0xFFA992E2),
    physiologicalChart = AppPalette.Primary,
    acousticChart = AppPalette.Secondary,
    thermalChart = AppPalette.Warning
)

@Suppress("MagicNumber")
internal val LightClinicalColors = AppClinicalColors(
    physiological = Color(0xFF087F70),
    acoustic = Color(0xFF1D6FA8),
    marker = Color(0xFF9A6700),
    thermal = Color(0xFF9A6700),
    recording = Color(0xFFC62828),
    surfaceSubtle = Color(0xFFEAEFF3),
    borderSubtle = Color(0xFFCBD6DD),
    prv = Color(0xFF674EB0),
    prvChart = Color(0xFF8B70CD),
    physiologicalChart = Color(0xFF0D9488),
    acousticChart = Color(0xFF2784C7),
    thermalChart = Color(0xFFC18A27)
)

val LocalClinicalColors = staticCompositionLocalOf { DarkClinicalColors }

val MaterialTheme.clinicalColors: AppClinicalColors
    @Composable
    get() = LocalClinicalColors.current

@Suppress("MagicNumber")
private val AppColorScheme = darkColorScheme(
    primary = AppPalette.Primary,
    onPrimary = Color(0xFF062620),
    primaryContainer = Color(0xFF173F3A),
    onPrimaryContainer = Color(0xFFA9EFE0),
    secondary = AppPalette.Secondary,
    onSecondary = AppPalette.Background,
    secondaryContainer = Color(0xFF173F3A),
    onSecondaryContainer = Color(0xFFA9EFE0),
    background = AppPalette.Background,
    surface = AppPalette.Surface,
    surfaceVariant = AppPalette.SurfaceElevated,
    surfaceContainerLowest = Color(0xFF09111A),
    surfaceContainerLow = Color(0xFF101924),
    surfaceContainer = AppPalette.Surface,
    surfaceContainerHigh = AppPalette.SurfaceElevated,
    surfaceContainerHighest = Color(0xFF253647),
    onBackground = AppPalette.TextPrimary,
    onSurface = AppPalette.TextPrimary,
    onSurfaceVariant = AppPalette.TextSecondary,
    outline = Color(0xFF2A3B4C),
    outlineVariant = Color(0xFF223140),
    error = AppPalette.Error,
    onError = AppPalette.Background
)

@Suppress("MagicNumber")
private val AppLightColorScheme = lightColorScheme(
    primary = Color(0xFF087F70),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFECE7),
    onPrimaryContainer = Color(0xFF064E45),
    secondary = Color(0xFF1D6FA8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFECE7),
    onSecondaryContainer = Color(0xFF064E45),
    background = Color(0xFFF7F9FA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEAEFF3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F6F8),
    surfaceContainer = Color(0xFFECF1F4),
    surfaceContainerHigh = Color(0xFFE3EAEF),
    surfaceContainerHighest = Color(0xFFDAE3EA),
    onBackground = Color(0xFF14242D),
    onSurface = Color(0xFF14242D),
    onSurfaceVariant = Color(0xFF4B5D68),
    outline = Color(0xFFCBD6DD),
    outlineVariant = Color(0xFFE1E8ED),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF)
)

@Suppress("MagicNumber")
private val AppTypography = Typography(
    displayMedium = TextStyle(
        fontSize = 40.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.5).sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.15).sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.15.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.25.sp,
        fontWeight = FontWeight.Medium
    )
)

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

fun TextStyle.monoTabular(): TextStyle = copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
@Suppress("FunctionNaming")
fun StressDetectorTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val animationScale by remember(context) {
        mutableStateOf(
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
            }.getOrDefault(1f)
        )
    }
    val motion = remember(animationScale) { AppMotionSpec(animationScale > 0f) }
    val colorScheme = if (darkTheme) AppColorScheme else AppLightColorScheme
    val clinicalColors = if (darkTheme) DarkClinicalColors else LightClinicalColors
    CompositionLocalProvider(
        LocalAppMotion provides motion,
        LocalClinicalColors provides clinicalColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

fun readableContentWidth(maxWidth: Dp): Dp = maxWidth.coerceAtMost(AppSpacing.ReadableContent)

internal object ClinicalSwitchPalette {
    val DarkCheckedThumb = Color(0xFF062620)
    val DarkCheckedTrack = AppPalette.Primary
    val DarkUncheckedThumb = Color(0xFFD5E1EA)
    val DarkUncheckedTrack = Color(0xFF1D2C3A)
    val DarkUncheckedBorder = Color(0xFF7B93A6)
    val LightCheckedThumb = Color(0xFFFFFFFF)
    val LightCheckedTrack = Color(0xFF087F70)
    val LightUncheckedThumb = Color(0xFF3E525E)
    val LightUncheckedTrack = Color(0xFFE2E9EE)
    val LightUncheckedBorder = Color(0xFF5C707D)
}

@Composable
@Suppress("MagicNumber")
fun clinicalSwitchColors(): SwitchColors {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) {
        SwitchDefaults.colors(
            checkedThumbColor = ClinicalSwitchPalette.DarkCheckedThumb,
            checkedTrackColor = ClinicalSwitchPalette.DarkCheckedTrack,
            checkedBorderColor = ClinicalSwitchPalette.DarkCheckedTrack,
            uncheckedThumbColor = ClinicalSwitchPalette.DarkUncheckedThumb,
            uncheckedTrackColor = ClinicalSwitchPalette.DarkUncheckedTrack,
            uncheckedBorderColor = ClinicalSwitchPalette.DarkUncheckedBorder,
            disabledCheckedThumbColor = ClinicalSwitchPalette.DarkCheckedThumb.copy(alpha = 0.6f),
            disabledCheckedTrackColor = ClinicalSwitchPalette.DarkCheckedTrack.copy(alpha = 0.42f),
            disabledUncheckedThumbColor = ClinicalSwitchPalette.DarkUncheckedThumb.copy(alpha = 0.45f),
            disabledUncheckedTrackColor = ClinicalSwitchPalette.DarkUncheckedTrack.copy(alpha = 0.45f),
            disabledUncheckedBorderColor = ClinicalSwitchPalette.DarkUncheckedBorder.copy(alpha = 0.45f)
        )
    } else {
        SwitchDefaults.colors(
            checkedThumbColor = ClinicalSwitchPalette.LightCheckedThumb,
            checkedTrackColor = ClinicalSwitchPalette.LightCheckedTrack,
            checkedBorderColor = ClinicalSwitchPalette.LightCheckedTrack,
            uncheckedThumbColor = ClinicalSwitchPalette.LightUncheckedThumb,
            uncheckedTrackColor = ClinicalSwitchPalette.LightUncheckedTrack,
            uncheckedBorderColor = ClinicalSwitchPalette.LightUncheckedBorder,
            disabledCheckedThumbColor = ClinicalSwitchPalette.LightCheckedThumb.copy(alpha = 0.7f),
            disabledCheckedTrackColor = ClinicalSwitchPalette.LightCheckedTrack.copy(alpha = 0.42f),
            disabledUncheckedThumbColor = ClinicalSwitchPalette.LightUncheckedThumb.copy(alpha = 0.45f),
            disabledUncheckedTrackColor = ClinicalSwitchPalette.LightUncheckedTrack.copy(alpha = 0.45f),
            disabledUncheckedBorderColor = ClinicalSwitchPalette.LightUncheckedBorder.copy(alpha = 0.45f)
        )
    }
}
