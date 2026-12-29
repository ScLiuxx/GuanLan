package com.minglan.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

data class FinanceColors(
    val up: Color,
    val down: Color,
    val flat: Color,
    val upSoft: Color,
    val downSoft: Color,
    val flatSoft: Color,
    val gold: Color,
    val intradayLine: Color,
    val ma5: Color,
    val ma10: Color,
    val ma20: Color,
    val isDark: Boolean,
    val redUp: Boolean,
)

val LocalFinanceColors = staticCompositionLocalOf {
    FinanceColors(
        up = Color(0xFFE8453C), down = Color(0xFF149B63), flat = Color(0xFF7A8194),
        upSoft = Color(0x1AE8453C), downSoft = Color(0x1A149B63), flatSoft = Color(0x147A8194),
        gold = Color(0xFFE59A23), intradayLine = Color(0xFF2B6DEB),
        ma5 = Color(0xFFF5A623), ma10 = Color(0xFF3B9CFF), ma20 = Color(0xFFB36BFF),
        isDark = false, redUp = true,
    )
}

val LocalIsDarkMingLan = compositionLocalOf { false }

val SeedColorOptions = listOf(
    "曜石蓝" to Color(0xFF3482FF),
    "翡翠青" to Color(0xFF00A88F),
    "暮山紫" to Color(0xFF7C4DFF),
    "琥珀橙" to Color(0xFFFF8A1E),
    "蔷薇红" to Color(0xFFE91E63),
    "苍岭绿" to Color(0xFF36B37E),
)

fun TextStyles.withFontFamily(fontFamily: FontFamily): TextStyles = copy(
    main = main.copy(fontFamily = fontFamily),
    paragraph = paragraph.copy(fontFamily = fontFamily),
    body1 = body1.copy(fontFamily = fontFamily),
    body2 = body2.copy(fontFamily = fontFamily),
    button = button.copy(fontFamily = fontFamily),
    footnote1 = footnote1.copy(fontFamily = fontFamily),
    footnote2 = footnote2.copy(fontFamily = fontFamily),
    headline1 = headline1.copy(fontFamily = fontFamily),
    headline2 = headline2.copy(fontFamily = fontFamily),
    subtitle = subtitle.copy(fontFamily = fontFamily),
    title1 = title1.copy(fontFamily = fontFamily),
    title2 = title2.copy(fontFamily = fontFamily),
    title3 = title3.copy(fontFamily = fontFamily),
    title4 = title4.copy(fontFamily = fontFamily),
)

private fun brandLightColors() = lightColorScheme(
    primary = Color(0xFF2F6BFF),
    onPrimary = Color.White,
    primaryVariant = Color(0xFF2F6BFF),
    tertiaryContainer = Color(0xFFEAF1FF),
    onTertiaryContainer = Color(0xFF2F6BFF),
    background = Color(0xFFF2F4F8),
    onBackground = Color(0xFF14171F),
    onBackgroundVariant = Color(0xFF7A8194),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14171F),
    surfaceVariant = Color(0xFFF5F7FA),
    surfaceContainer = Color(0xFFFFFFFF),
    onSurfaceContainer = Color(0xFF14171F),
    surfaceContainerHigh = Color(0xFFF3F5F9),
    surfaceContainerHighest = Color(0xFFEAEDF4),
    onSurfaceSecondary = Color(0xFF5B6272),
    onSurfaceVariantSummary = Color(0xFF8A91A3),
    onSurfaceVariantActions = Color(0xFF2F6BFF),
    outline = Color(0xFFE6E9F0),
    dividerLine = Color(0xFFEDF0F5),
    secondaryVariant = Color(0xFFF1F3F8),
    onSecondaryVariant = Color(0xFF2A2F3D),
    secondaryContainer = Color(0xFFF2F4F8),
    onSecondaryContainer = Color(0xFF7A8194),
)

private fun brandDarkColors() = darkColorScheme(
    primary = Color(0xFF4B8CFF),
    onPrimary = Color.White,
    primaryVariant = Color(0xFF4B8CFF),
    tertiaryContainer = Color(0xFF1E2E52),
    onTertiaryContainer = Color(0xFF7BB0FF),
    background = Color(0xFF111318),
    onBackground = Color(0xFFF0F2F7),
    onBackgroundVariant = Color(0xFF858C9F),
    surface = Color(0xFF181B22),
    onSurface = Color(0xFFF0F2F7),
    surfaceVariant = Color(0xFF232732),
    surfaceContainer = Color(0xFF1A1D25),
    onSurfaceContainer = Color(0xFFF0F2F7),
    surfaceContainerHigh = Color(0xFF252934),
    surfaceContainerHighest = Color(0xFF2C3140),
    onSurfaceSecondary = Color(0xFFB5BAC8),
    onSurfaceVariantSummary = Color(0xFF858C9F),
    onSurfaceVariantActions = Color(0xFF6DA2FF),
    outline = Color(0xFF2D3240),
    dividerLine = Color(0xFF252933),
    secondaryVariant = Color(0xFF262B36),
    onSecondaryVariant = Color(0xFFE8EBF2),
    secondaryContainer = Color(0xFF232732),
    onSecondaryContainer = Color(0xFF858C9F),
)

@Composable
fun MingLanTheme(
    darkModeIndex: Int = 0,
    useMonet: Boolean = false,
    seedColorIndex: Int = 0,
    redUp: Boolean = true,
    textStyles: TextStyles = MiuixTheme.textStyles,
    content: @Composable () -> Unit,
) {
    val isDark = when (darkModeIndex) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val seed = SeedColorOptions.getOrElse(seedColorIndex.coerceIn(0, SeedColorOptions.lastIndex)) { SeedColorOptions.first() }.second

    val lightColors = remember { brandLightColors() }
    val darkColors = remember { brandDarkColors() }

    val controller = remember(darkModeIndex, useMonet, seed, isDark) {
        if (useMonet) {
            val mode = when (darkModeIndex) {
                1 -> ColorSchemeMode.MonetLight
                2 -> ColorSchemeMode.MonetDark
                else -> ColorSchemeMode.MonetSystem
            }
            ThemeController(colorSchemeMode = mode, keyColor = seed, isDark = isDark)
        } else {
            ThemeController(
                colorSchemeMode = if (isDark) ColorSchemeMode.Dark else ColorSchemeMode.Light,
                lightColors = lightColors,
                darkColors = darkColors,
            )
        }
    }

    val redLight = Color(0xFFE8453C)
    val greenLight = Color(0xFF149B63)
    val redDark = Color(0xFFFF6158)
    val greenDark = Color(0xFF2BCB85)

    val finance = remember(isDark, redUp) {
        val up = if (redUp) (if (isDark) redDark else redLight) else (if (isDark) greenDark else greenLight)
        val down = if (redUp) (if (isDark) greenDark else greenLight) else (if (isDark) redDark else redLight)
        FinanceColors(
            up = up,
            down = down,
            flat = if (isDark) Color(0xFF9AA1B2) else Color(0xFF7A8194),
            upSoft = up.copy(alpha = if (isDark) 0.16f else 0.11f),
            downSoft = down.copy(alpha = if (isDark) 0.16f else 0.11f),
            flatSoft = Color(0x147A8194),
            gold = if (isDark) Color(0xFFF0B95E) else Color(0xFFE59A23),
            intradayLine = if (isDark) Color(0xFF62A4FF) else Color(0xFF2B6DEB),
            ma5 = if (isDark) Color(0xFFFFC15E) else Color(0xFFF5A623),
            ma10 = if (isDark) Color(0xFF5EB1FF) else Color(0xFF3B9CFF),
            ma20 = if (isDark) Color(0xFFCC9BFF) else Color(0xFFB36BFF),
            isDark = isDark,
            redUp = redUp,
        )
    }

    CompositionLocalProvider(
        LocalFinanceColors provides finance,
        LocalIsDarkMingLan provides isDark,
    ) {
        MiuixTheme(
            controller = controller,
            textStyles = textStyles,
            content = content,
        )
    }
}

@Composable
fun isAppInDarkTheme(): Boolean = LocalIsDarkMingLan.current

fun changeColor(change: Double, finance: FinanceColors): Color = when {
    change > 0.0001 -> finance.up
    change < -0.0001 -> finance.down
    else -> finance.flat
}

fun changeSoftColor(change: Double, finance: FinanceColors): Color = when {
    change > 0.0001 -> finance.upSoft
    change < -0.0001 -> finance.downSoft
    else -> finance.flatSoft
}
