package com.kedao.timetable.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val KedaoLightColors = lightColorScheme(
    primary = Color(0xFF006B5F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9CF2E2),
    onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A635E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E1),
    onSecondaryContainer = Color(0xFF06201C),
    tertiary = Color(0xFF8B5000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCBE),
    onTertiaryContainer = Color(0xFF2D1600),
    background = Color(0xFFF5FBF8),
    onBackground = Color(0xFF171D1B),
    surface = Color(0xFFF5FBF8),
    onSurface = Color(0xFF171D1B),
    surfaceVariant = Color(0xFFDBE5E1),
    onSurfaceVariant = Color(0xFF3F4946),
    outline = Color(0xFF6F7976),
    outlineVariant = Color(0xFFBEC9C5),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2C3230),
    inverseOnSurface = Color(0xFFEDF2EF),
    inversePrimary = Color(0xFF80D5C7),
    surfaceDim = Color(0xFFD5DBD8),
    surfaceBright = Color(0xFFF5FBF8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5F2),
    surfaceContainer = Color(0xFFE9EFEC),
    surfaceContainerHigh = Color(0xFFE3EAE6),
    surfaceContainerHighest = Color(0xFFDDE4E0),
)

val KedaoDarkColors = darkColorScheme(
    primary = Color(0xFF80D5C7),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005047),
    onPrimaryContainer = Color(0xFF9CF2E2),
    secondary = Color(0xFFB1CCC6),
    onSecondary = Color(0xFF1C3531),
    secondaryContainer = Color(0xFF324B47),
    onSecondaryContainer = Color(0xFFCCE8E1),
    tertiary = Color(0xFFFFB86B),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6A3C00),
    onTertiaryContainer = Color(0xFFFFDCBE),
    background = Color(0xFF0E1513),
    onBackground = Color(0xFFDDE4E0),
    surface = Color(0xFF0E1513),
    onSurface = Color(0xFFDDE4E0),
    surfaceVariant = Color(0xFF3F4946),
    onSurfaceVariant = Color(0xFFBEC9C5),
    outline = Color(0xFF889390),
    outlineVariant = Color(0xFF3F4946),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFDDE4E0),
    inverseOnSurface = Color(0xFF2C3230),
    inversePrimary = Color(0xFF006B5F),
    surfaceDim = Color(0xFF0E1513),
    surfaceBright = Color(0xFF343B38),
    surfaceContainerLowest = Color(0xFF090F0E),
    surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1B2120),
    surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF303634),
)

data class CoursePalette(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
)

val LightCoursePalettes = listOf(
    CoursePalette(Color(0xFFDCE8FF), Color(0xFF14315F), Color(0xFF4F7BE8)),
    CoursePalette(Color(0xFFD6F5E5), Color(0xFF0F3D2F), Color(0xFF2FA676)),
    CoursePalette(Color(0xFFFFE8C2), Color(0xFF4C3200), Color(0xFFD18A00)),
    CoursePalette(Color(0xFFFFDDE5), Color(0xFF551E2E), Color(0xFFE05A7A)),
    CoursePalette(Color(0xFFEADFFF), Color(0xFF33214F), Color(0xFF8B62D9)),
    CoursePalette(Color(0xFFD2F0F6), Color(0xFF0E3D48), Color(0xFF2A9DB2)),
    CoursePalette(Color(0xFFFFE1D2), Color(0xFF522618), Color(0xFFE1734B)),
    CoursePalette(Color(0xFFE6F2C4), Color(0xFF303F0B), Color(0xFF7FA022)),
)

val DarkCoursePalettes = listOf(
    CoursePalette(Color(0xFF1E3357), Color(0xFFD9E5FF), Color(0xFF9DBBFF)),
    CoursePalette(Color(0xFF123D2F), Color(0xFFB5F2D7), Color(0xFF7ADBB5)),
    CoursePalette(Color(0xFF47350D), Color(0xFFFFE1AE), Color(0xFFF3C164)),
    CoursePalette(Color(0xFF541F2E), Color(0xFFFFD8E0), Color(0xFFFFAFC1)),
    CoursePalette(Color(0xFF352550), Color(0xFFEADCFF), Color(0xFFCBB8FF)),
    CoursePalette(Color(0xFF123B44), Color(0xFFC3EDF5), Color(0xFF7FD5E6)),
    CoursePalette(Color(0xFF512A1D), Color(0xFFFFDBCB), Color(0xFFFFB495)),
    CoursePalette(Color(0xFF33450D), Color(0xFFDFF0B7), Color(0xFFBAD584)),
)

val LocalKedaoDarkTheme = staticCompositionLocalOf { false }

@Composable
fun coursePalette(index: Int): CoursePalette {
    val palettes = if (LocalKedaoDarkTheme.current) DarkCoursePalettes else LightCoursePalettes
    val safeIndex = ((index % palettes.size) + palettes.size) % palettes.size
    return palettes[safeIndex]
}
