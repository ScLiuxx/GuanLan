package com.minglan

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.InternalComposeApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.ComposeViewport
import com.minglan.platform.PlatformBridge
import com.minglan.theme.withFontFamily
import com.minglan.webfont.installOnDemandWebFonts
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val DEFAULT_FONT_CSS_URL = "https://i02.appmifile.com/i18n/fonts/MiSans/vf/index.css"

@OptIn(ExperimentalComposeUiApi::class, InternalComposeApi::class)
fun main() {
    ComposeViewport(
        viewportContainerId = "composeApp",
        configure = { enableBrowserWindowInsets = true },
    ) {
        val fontFamilyResolver = LocalFontFamilyResolver.current
        val scope = rememberCoroutineScope()
        var miSansFamily by remember { mutableStateOf<FontFamily?>(null) }

        DisposableEffect(DEFAULT_FONT_CSS_URL, fontFamilyResolver, scope) {
            val handle = installOnDemandWebFonts(
                cssUrl = DEFAULT_FONT_CSS_URL,
                resolver = fontFamilyResolver,
                scope = scope,
                onLatinFamilyLoaded = { family -> miSansFamily = family },
            )
            onDispose { handle.close() }
        }

        val baseTextStyles = MiuixTheme.textStyles
        val textStyles = remember(miSansFamily, baseTextStyles) {
            miSansFamily?.let { baseTextStyles.withFontFamily(it) } ?: baseTextStyles
        }

        LaunchedEffect(Unit) {
            withFrameNanos {}
            withFrameNanos {}
            PlatformBridge.finishLoadingOverlay()
        }

        MingLanApp(textStyles = textStyles)
    }
}
