package com.pocketcoder.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pocketcoder.app.data.model.ThemeMode
import com.pocketcoder.app.domain.CodeHighlighter

@Immutable
data class PocketColors(
    val codeBackground: Color,
    val codeBorder: Color,
    val diffAddedBg: Color,
    val diffAddedText: Color,
    val diffAddedBar: Color,
    val diffRemovedBg: Color,
    val diffRemovedText: Color,
    val diffRemovedBar: Color,
    val diffHunkBg: Color,
    val diffHunkText: Color,
    val accentBlue: Color,
    val accentGreen: Color,
    val accentAmber: Color,
    val subtleText: Color,
    val syntax: CodeHighlighter.SyntaxColors
)

val LocalPocketColors = staticCompositionLocalOf {
    DarkPocketColors
}

val DarkPocketColors = PocketColors(
    codeBackground = Color(0xFF0A0E14),
    codeBorder = Color(0xFF28303D),
    diffAddedBg = Color(0xFF122B1E),
    diffAddedText = Color(0xFF7EE787),
    diffAddedBar = Color(0xFF3FB950),
    diffRemovedBg = Color(0xFF311619),
    diffRemovedText = Color(0xFFFFA198),
    diffRemovedBar = Color(0xFFF85149),
    diffHunkBg = Color(0xFF162235),
    diffHunkText = Color(0xFF79C0FF),
    accentBlue = Color(0xFF58A6FF),
    accentGreen = Color(0xFF3FB950),
    accentAmber = Color(0xFFD29922),
    subtleText = Color(0xFF8B949E),
    syntax = CodeHighlighter.SyntaxColors(
        keyword = Color(0xFFFF7B72),
        string = Color(0xFFA5D6FF),
        comment = Color(0xFF7D8590),
        number = Color(0xFF79C0FF),
        annotationOrKey = Color(0xFFD2A8FF)
    )
)

val LightPocketColors = PocketColors(
    codeBackground = Color(0xFFF6F8FA),
    codeBorder = Color(0xFFD0D7DE),
    diffAddedBg = Color(0xFFE6FFEC),
    diffAddedText = Color(0xFF116329),
    diffAddedBar = Color(0xFF2DA44E),
    diffRemovedBg = Color(0xFFFFEBE9),
    diffRemovedText = Color(0xFF82071E),
    diffRemovedBar = Color(0xFFCF222E),
    diffHunkBg = Color(0xFFDDF4FF),
    diffHunkText = Color(0xFF0550AE),
    accentBlue = Color(0xFF0969DA),
    accentGreen = Color(0xFF1A7F37),
    accentAmber = Color(0xFF9A6700),
    subtleText = Color(0xFF57606A),
    syntax = CodeHighlighter.SyntaxColors(
        keyword = Color(0xFFCF222E),
        string = Color(0xFF0A3069),
        comment = Color(0xFF6E7781),
        number = Color(0xFF0550AE),
        annotationOrKey = Color(0xFF8250DF)
    )
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFE07A5F),
    onPrimary = Color(0xFF1A0A06),
    primaryContainer = Color(0xFF3B2019),
    onPrimaryContainer = Color(0xFFFFDDD4),
    secondary = Color(0xFF58A6FF),
    onSecondary = Color(0xFF061B33),
    secondaryContainer = Color(0xFF16283D),
    onSecondaryContainer = Color(0xFFC8E1FF),
    tertiary = Color(0xFF3FB950),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF0D1117),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF161B22),
    onSurfaceVariant = Color(0xFF9DA7B3),
    surfaceContainerLowest = Color(0xFF0A0E14),
    surfaceContainerLow = Color(0xFF11161D),
    surfaceContainer = Color(0xFF161B22),
    surfaceContainerHigh = Color(0xFF1C222B),
    surfaceContainerHighest = Color(0xFF232A35),
    outline = Color(0xFF30363D),
    outlineVariant = Color(0xFF21262D),
    error = Color(0xFFF85149),
    onError = Color(0xFFFFFFFF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFC2593E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE5DE),
    onPrimaryContainer = Color(0xFF43160B),
    secondary = Color(0xFF0969DA),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDF4FF),
    onSecondaryContainer = Color(0xFF032F62),
    tertiary = Color(0xFF1A7F37),
    background = Color(0xFFF6F8FA),
    onBackground = Color(0xFF1F2328),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F2328),
    surfaceVariant = Color(0xFFECEFF3),
    onSurfaceVariant = Color(0xFF57606A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F8FA),
    surfaceContainer = Color(0xFFF0F2F5),
    surfaceContainerHigh = Color(0xFFE8ECEF),
    surfaceContainerHighest = Color(0xFFDCE1E7),
    outline = Color(0xFFD0D7DE),
    outlineVariant = Color(0xFFE1E6EB),
    error = Color(0xFFCF222E),
    onError = Color(0xFFFFFFFF)
)

private val PocketTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun PocketCoderTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val pocketColors = if (isDark) DarkPocketColors else LightPocketColors

    CompositionLocalProvider(LocalPocketColors provides pocketColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PocketTypography,
            content = content
        )
    }
}
