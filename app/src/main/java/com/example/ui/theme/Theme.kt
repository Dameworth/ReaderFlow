package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.ReadingThemeMode

private val FlowLightColors = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = Color.White,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = SecondaryLight,
    onTertiary = Color.White,
    tertiaryContainer = SecondaryContainerLight,
    onTertiaryContainer = PaperInk,
    background = PaperBackground,
    onBackground = PaperInk,
    surface = PaperBackground,
    onSurface = PaperInk,
    surfaceVariant = PaperSurface,
    onSurfaceVariant = PaperInkMuted,
    surfaceContainerLowest = PaperSurfaceLowest,
    surfaceContainerLow = PaperBackground,
    surfaceContainer = PaperSurface,
    surfaceContainerHigh = PaperSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDDDDDF),
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
    error = ErrorLight,
    onError = Color.White
)

private val FlowSepiaColors = FlowLightColors.copy(
    primary = SepiaAccent,
    onPrimary = Color(0xFFFAF5EC),
    primaryContainer = Color(0xFFE0D1B8),
    onPrimaryContainer = SepiaInk,
    secondary = SepiaInkMuted,
    secondaryContainer = Color(0xFFE6D9C3),
    onSecondaryContainer = SepiaInk,
    background = SepiaBackground,
    onBackground = SepiaInk,
    surface = SepiaBackground,
    onSurface = SepiaInk,
    surfaceVariant = SepiaSurface,
    onSurfaceVariant = SepiaInkMuted,
    surfaceContainer = SepiaSurface,
    surfaceContainerHigh = Color(0xFFE2D5BE),
    surfaceContainerLow = SepiaBackground,
    surfaceContainerLowest = Color(0xFFFAF3E6),
    surfaceContainerHighest = Color(0xFFD8C8AC),
    outline = Color(0xFFBBA888),
    outlineVariant = Color(0xFFD8C8AC)
)

private val FlowNightColors = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnPrimaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = SecondaryDark,
    onTertiary = OnPrimaryDark,
    tertiaryContainer = SecondaryContainerDark,
    onTertiaryContainer = NightInk,
    background = NightBackground,
    onBackground = NightInk,
    surface = NightBackground,
    onSurface = NightInk,
    surfaceVariant = NightSurface,
    onSurfaceVariant = NightInkMuted,
    surfaceContainerLowest = NightSurfaceLowest,
    surfaceContainerLow = Color(0xFF151619),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2E3036),
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
    error = ErrorDark,
    onError = Color(0xFF3A0A08)
)

private val FlowAmoledColors = FlowNightColors.copy(
    background = AmoledBackground,
    onBackground = AmoledInk,
    surface = AmoledBackground,
    onSurface = AmoledInk,
    surfaceVariant = AmoledSurface,
    onSurfaceVariant = AmoledInkMuted,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = Color(0xFF070708),
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledSurfaceHigh,
    surfaceContainerHighest = Color(0xFF232429),
    outlineVariant = AmoledOutlineVariant
)

private val FlowSageColors = FlowLightColors.copy(
    primary = SageAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E2D8),
    onPrimaryContainer = SageInk,
    secondary = SageInkMuted,
    secondaryContainer = Color(0xFFDCE7DD),
    onSecondaryContainer = SageInk,
    background = SageBackground,
    onBackground = SageInk,
    surface = SageBackground,
    onSurface = SageInk,
    surfaceVariant = SageSurface,
    onSurfaceVariant = SageInkMuted,
    surfaceContainerLowest = Color(0xFFF5F9F5),
    surfaceContainerLow = SageBackground,
    surfaceContainer = SageSurface,
    surfaceContainerHigh = Color(0xFFD8E3D8),
    surfaceContainerHighest = Color(0xFFCDDACD),
    outline = Color(0xFFA9BDAE),
    outlineVariant = Color(0xFFCCDACC)
)

private val FlowSkyColors = FlowLightColors.copy(
    primary = SkyAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0DFEF),
    onPrimaryContainer = SkyInk,
    secondary = SkyInkMuted,
    secondaryContainer = Color(0xFFDCE6F1),
    onSecondaryContainer = SkyInk,
    background = SkyBackground,
    onBackground = SkyInk,
    surface = SkyBackground,
    onSurface = SkyInk,
    surfaceVariant = SkySurface,
    onSurfaceVariant = SkyInkMuted,
    surfaceContainerLowest = Color(0xFFF5F8FC),
    surfaceContainerLow = SkyBackground,
    surfaceContainer = SkySurface,
    surfaceContainerHigh = Color(0xFFD6E1EE),
    surfaceContainerHighest = Color(0xFFCBD8E7),
    outline = Color(0xFFA8B9CE),
    outlineVariant = Color(0xFFCAD6E5)
)

private val FlowDuskColors = FlowNightColors.copy(
    primary = DuskAccent,
    onPrimary = DuskBackground,
    primaryContainer = Color(0xFF233247),
    onPrimaryContainer = DuskInk,
    secondary = Color(0xFFC2CEE0),
    secondaryContainer = DuskSurfaceHigh,
    onSecondaryContainer = DuskInk,
    background = DuskBackground,
    onBackground = DuskInk,
    surface = DuskBackground,
    onSurface = DuskInk,
    surfaceVariant = DuskSurface,
    onSurfaceVariant = DuskInkMuted,
    surfaceContainerLowest = Color(0xFF0E131A),
    surfaceContainerLow = Color(0xFF171E29),
    surfaceContainer = DuskSurface,
    surfaceContainerHigh = DuskSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2D3A4E),
    outline = DuskOutline,
    outlineVariant = Color(0xFF253142)
)

private val FlowForestColors = FlowNightColors.copy(
    primary = ForestAccent,
    onPrimary = ForestBackground,
    primaryContainer = Color(0xFF21362D),
    onPrimaryContainer = ForestInk,
    secondary = Color(0xFFBBD0C4),
    secondaryContainer = ForestSurfaceHigh,
    onSecondaryContainer = ForestInk,
    background = ForestBackground,
    onBackground = ForestInk,
    surface = ForestBackground,
    onSurface = ForestInk,
    surfaceVariant = ForestSurface,
    onSurfaceVariant = ForestInkMuted,
    surfaceContainerLowest = Color(0xFF0C1310),
    surfaceContainerLow = Color(0xFF141E1A),
    surfaceContainer = ForestSurface,
    surfaceContainerHigh = ForestSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2A3E35),
    outline = ForestOutline,
    outlineVariant = Color(0xFF21312A)
)

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Immutable
data class ReaderSurfacePalette(
    val pageBackground: Color,
    val pageText: Color,
    val pageMuted: Color,
    val pageAccent: Color,
    val chromeBackground: Color,
    val divider: Color,
    val isDark: Boolean
)

val LocalReaderPalette = staticCompositionLocalOf {
    ReaderSurfacePalette(
        pageBackground = NightBackground,
        pageText = NightInk,
        pageMuted = NightInkMuted,
        pageAccent = PrimaryDark,
        chromeBackground = NightSurface,
        divider = NightOutline,
        isDark = true
    )
}

fun readerPaletteFor(mode: ReadingThemeMode): ReaderSurfacePalette = when (mode) {
    ReadingThemeMode.PAPER -> ReaderSurfacePalette(
        pageBackground = PaperBackground,
        pageText = PaperInk,
        pageMuted = PaperInkMuted,
        pageAccent = PrimaryLight,
        chromeBackground = PaperSurfaceLowest,
        divider = PaperOutline,
        isDark = false
    )
    ReadingThemeMode.SEPIA -> ReaderSurfacePalette(
        pageBackground = SepiaBackground,
        pageText = SepiaInk,
        pageMuted = SepiaInkMuted,
        pageAccent = SepiaAccent,
        chromeBackground = Color(0xFFEDE2CE),
        divider = Color(0xFFBBA888),
        isDark = false
    )
    ReadingThemeMode.SAGE -> ReaderSurfacePalette(
        pageBackground = SageBackground,
        pageText = SageInk,
        pageMuted = SageInkMuted,
        pageAccent = SageAccent,
        chromeBackground = SageSurface,
        divider = Color(0xFFA9BDAE),
        isDark = false
    )
    ReadingThemeMode.SKY -> ReaderSurfacePalette(
        pageBackground = SkyBackground,
        pageText = SkyInk,
        pageMuted = SkyInkMuted,
        pageAccent = SkyAccent,
        chromeBackground = SkySurface,
        divider = Color(0xFFA8B9CE),
        isDark = false
    )
    ReadingThemeMode.NIGHT -> ReaderSurfacePalette(
        pageBackground = NightBackground,
        pageText = NightInk,
        pageMuted = NightInkMuted,
        pageAccent = PrimaryDark,
        chromeBackground = NightSurface,
        divider = NightOutline,
        isDark = true
    )
    ReadingThemeMode.DUSK -> ReaderSurfacePalette(
        pageBackground = DuskBackground,
        pageText = DuskInk,
        pageMuted = DuskInkMuted,
        pageAccent = DuskAccent,
        chromeBackground = DuskSurface,
        divider = DuskOutline,
        isDark = true
    )
    ReadingThemeMode.FOREST -> ReaderSurfacePalette(
        pageBackground = ForestBackground,
        pageText = ForestInk,
        pageMuted = ForestInkMuted,
        pageAccent = ForestAccent,
        chromeBackground = ForestSurface,
        divider = ForestOutline,
        isDark = true
    )
    ReadingThemeMode.AMOLED -> ReaderSurfacePalette(
        pageBackground = AmoledBackground,
        pageText = AmoledInk,
        pageMuted = AmoledInkMuted,
        pageAccent = Color.White,
        chromeBackground = AmoledSurface,
        divider = Color(0xFF33353D),
        isDark = true
    )
}

@Composable
fun FolioTheme(
    themeMode: ReadingThemeMode = ReadingThemeMode.NIGHT,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ReadingThemeMode.PAPER -> FlowLightColors
        ReadingThemeMode.SEPIA -> FlowSepiaColors
        ReadingThemeMode.SAGE -> FlowSageColors
        ReadingThemeMode.SKY -> FlowSkyColors
        ReadingThemeMode.NIGHT -> FlowNightColors
        ReadingThemeMode.DUSK -> FlowDuskColors
        ReadingThemeMode.FOREST -> FlowForestColors
        ReadingThemeMode.AMOLED -> FlowAmoledColors
    }
    val readerPalette = readerPaletteFor(themeMode)

    CompositionLocalProvider(LocalReaderPalette provides readerPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FolioShapes,
            content = content
        )
    }
}
