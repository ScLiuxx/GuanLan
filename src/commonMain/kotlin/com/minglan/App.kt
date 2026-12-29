package com.minglan

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.minglan.nav.AppRoute
import com.minglan.nav.PredictiveBackGate
import com.minglan.state.AppState
import com.minglan.state.MainTab
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.MingLanTheme
import com.minglan.ui.components.GlobalOverlays
import com.minglan.ui.screens.InsightsScreen
import com.minglan.ui.screens.MarketScreen
import com.minglan.ui.screens.PortfolioScreen
import com.minglan.ui.screens.StockDetailScreen
import com.minglan.ui.screens.TradeScreen
import com.minglan.ui.screens.WatchlistScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AiSummary
import top.yukonga.miuix.kmp.icon.symbol.CurrencyConversion
import top.yukonga.miuix.kmp.icon.symbol.DigitalStatistics
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Starred
import top.yukonga.miuix.kmp.icon.symbol.Wallet
import top.yukonga.miuix.kmp.nav.core.NavCornerClipMode
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavEntryBuilder
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles

@Composable
fun MingLanApp(textStyles: TextStyles = MiuixTheme.textStyles) {
    val appState = remember { AppState.createInitial() }

    MingLanTheme(
        darkModeIndex = appState.settings.darkMode,
        useMonet = appState.settings.useMonet,
        seedColorIndex = appState.settings.seedColorIndex,
        redUp = appState.settings.redUp,
        textStyles = textStyles,
    ) {
        val backdrop = rememberLayerBackdrop()
        val finance = LocalFinanceColors.current

        // 全局消息队列 -> Miuix Snackbar
        LaunchedEffect(Unit) {
            while (true) {
                if (appState.pendingToasts.isNotEmpty()) {
                    val msg = appState.pendingToasts.removeAt(0)
                    appState.snackbarHostState.showSnackbar(
                        message = msg,
                        withDismissAction = false,
                        duration = SnackbarDuration.Short,
                    )
                } else {
                    delay(150)
                }
            }
        }

        // 腾讯真实行情轮询循环（与下方撮合循环并行）
        LaunchedEffect(Unit) {
            appState.runRealDataLoop()
        }

        // 行情驱动与模拟撮合循环：真实模式仅按真实价格撮合限价单与更新净值，不注入随机价格
        LaunchedEffect(Unit) {
            while (true) {
                val s = appState.settings
                delay(when (s.speedIndex) { 1 -> 700L; 2 -> 300L; else -> 1400L })
                if (appState.settings.liveEnabled) {
                    if (appState.settings.useRealData && appState.market.realConnected) {
                        appState.doRealMarketTick()
                    } else {
                        appState.doTick()
                    }
                }
            }
        }

        val safeInsets = WindowInsets.safeDrawing.asPaddingValues()

        // Miuix 官方一镜到底导航栈（miuix-nav）：与业务 detailCode 双向同步
        val backStack = rememberNavBackStack<AppRoute>(AppRoute.Main)

        LaunchedEffect(appState.detailCode) {
            val code = appState.detailCode
            if (code == null) {
                while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
            } else {
                val dest = AppRoute.StockDetail(code)
                if (backStack.lastOrNull() != dest) {
                    if (backStack.contains(dest)) {
                        while (backStack.size > 1 && backStack.lastOrNull() != dest) {
                            backStack.removeAt(backStack.lastIndex)
                        }
                    } else {
                        backStack.add(dest)
                    }
                }
            }
        }

        LaunchedEffect(backStack) {
            snapshotFlow { (backStack.lastOrNull() as? AppRoute.StockDetail)?.code }.collect { code ->
                if (appState.detailCode != code) {
                    appState.detailCode = code
                }
            }
        }

        Scaffold(
            containerColor = MiuixTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(appState.snackbarHostState) },
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 桌面端 Esc 逐层关闭最上层浮层（确认框 → 快捷下单 → 指数/选股/搜索 → 对话框 → 设置）
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            dismissTopOverlay(appState)
                        } else {
                            false
                        }
                    },
            ) {
                // 1. 纯背景采样层（所有 Glass 组件通过 backdrop 采样这里，避免自采样）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .background(MiuixTheme.colorScheme.background),
                ) {
                    AmbientAuroraBackground()
                }

                // 2. 官方一镜到底导航宿主：源卡片与详情页处于同一 NavDisplay 内，支持原位展开/收回、侧滑与预测性返回
                val predictiveBack = appState.settings.predictiveBack
                val anyOverlayOpen = appState.showSettings ||
                    appState.showResetDialog ||
                    appState.showSettleDialog ||
                    appState.pickerMode != null ||
                    appState.selectedIndexId != null ||
                    appState.quickTradeRequest != null ||
                    appState.orderConfirm != null

                val navContent: NavEntryBuilder.() -> Unit = remember(predictiveBack, appState, backdrop) {
                    {
                        entry<AppRoute.Main> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val isWide = maxWidth >= 1000.dp
                            val railOffset = 264.dp

                            val navItems = remember {
                                listOf(
                                    GlassNavigationItem(icon = MiuixIcons.Symbol.DigitalStatistics.toImageVector(480f), label = "行情"),
                                    GlassNavigationItem(icon = MiuixIcons.Symbol.Starred.toImageVector(480f), label = "自选"),
                                    GlassNavigationItem(icon = MiuixIcons.Symbol.CurrencyConversion.toImageVector(480f), label = "交易"),
                                    GlassNavigationItem(icon = MiuixIcons.Symbol.Wallet.toImageVector(480f), label = "资产"),
                                    GlassNavigationItem(icon = MiuixIcons.Symbol.AiSummary.toImageVector(480f), label = "复盘"),
                                )
                            }
                            val settingsItems = remember {
                                listOf(
                                    GlassNavigationItem(icon = MiuixIcons.Symbol.Settings.toImageVector(460f), label = "设置"),
                                )
                            }

                            val pagePadding = PaddingValues(
                                top = safeInsets.calculateTopPadding() + 4.dp,
                                bottom = if (isWide) 28.dp else safeInsets.calculateBottomPadding() + 96.dp,
                                start = 14.dp,
                                end = 14.dp,
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = if (isWide) railOffset else 0.dp),
                            ) {
                                AnimatedContent(
                                    targetState = appState.currentTab,
                                    transitionSpec = {
                                        val forward = targetState > initialState
                                        val dir = if (forward) 1 else -1
                                        (slideInHorizontally(
                                            animationSpec = GlassMotion.springOf(damping = 1f, response = 0.32f),
                                            initialOffsetX = { (it * 0.14f * dir).toInt() },
                                        ) + fadeIn(GlassMotion.springOf(damping = 1f, response = 0.26f))) togetherWith
                                            (slideOutHorizontally(
                                                animationSpec = GlassMotion.springOf(damping = 1f, response = 0.28f),
                                                targetOffsetX = { (-it * 0.12f * dir).toInt() },
                                            ) + fadeOut(GlassMotion.springOf(damping = 1f, response = 0.18f)))
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    label = "mainTabSwitch",
                                ) { tab ->
                                    when (tab) {
                                        MainTab.MARKET.ordinal -> MarketScreen(appState, backdrop, pagePadding)
                                        MainTab.WATCHLIST.ordinal -> WatchlistScreen(appState, pagePadding)
                                        MainTab.TRADE.ordinal -> TradeScreen(appState, backdrop, pagePadding)
                                        MainTab.PORTFOLIO.ordinal -> PortfolioScreen(appState, backdrop, pagePadding)
                                        else -> InsightsScreen(appState, backdrop, pagePadding)
                                    }
                                }
                            }

                            if (isWide) {
                                val railState = rememberGlassNavigationRailState(initialExpanded = true)
                                GlassNavigationRail(
                                    items = navItems,
                                    selectedIndex = appState.currentTab,
                                    onSelect = { idx -> if (idx in 0..4) appState.currentTab = idx else appState.showSettings = true },
                                    backdrop = backdrop,
                                    modifier = Modifier.fillMaxSize(),
                                    state = railState,
                                    secondaryItems = settingsItems,
                                    showToggle = false,
                                    defaultWindowInsetsPadding = false,
                                    collapsedTop = 12.dp,
                                    expandedWidth = 236.dp,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxSize()
                                        .padding(bottom = safeInsets.calculateBottomPadding() + 12.dp),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    GlassNavigationBar(
                                        items = navItems,
                                        selectedIndex = appState.currentTab,
                                        onSelect = { idx -> appState.currentTab = idx },
                                        backdrop = backdrop,
                                        defaultWindowInsetsPadding = false,
                                    )
                                }
                            }
                        }
                    }

                        entry<AppRoute.StockDetail>(
                            swipeDismiss = if (predictiveBack) NavSwipeDirection.LeftToRight else NavSwipeDirection.None,
                        ) { route ->
                            StockDetailScreen(
                                code = route.code,
                                appState = appState,
                                backdrop = backdrop,
                                onClose = { backStack.removeLastOrNull() },
                            )
                        }
                    }
                }

                PredictiveBackGate(
                    enabled = predictiveBack,
                    backEnabled = backStack.size > 1 && !anyOverlayOpen,
                    onBack = { backStack.removeLastOrNull() },
                ) {
                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier.fillMaxSize(),
                        onBack = { backStack.removeLastOrNull() },
                        transition = NavTransitions.expansion(
                            containerColor = MiuixTheme.colorScheme.background,
                            cornerRadius = 28.dp,
                        ),
                        effects = NavDisplayEffects(
                            enableCornerClip = true,
                            cornerClipRadius = rememberNavSystemCornerRadius(),
                            cornerClipMode = NavCornerClipMode.All,
                            dimAmount = 0.32f,
                            blockInputDuringTransition = true,
                            backdropColor = MiuixTheme.colorScheme.background,
                        ),
                        content = navContent,
                    )
                }

                // 4. 全局玻璃弹窗与底部弹窗
                GlobalOverlays(appState = appState, backdrop = backdrop)
            }
        }
    }
}

@Composable
private fun AmbientAuroraBackground() {
    val finance = LocalFinanceColors.current
    val primary = MiuixTheme.colorScheme.primary
    val intraday = finance.intradayLine
    val up = finance.up
    val isDark = finance.isDark

    val transition = rememberInfiniteTransition(label = "aurora")
    val drift1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(12000), RepeatMode.Reverse),
        label = "drift1",
    )
    val drift2 by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.95f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(15000), RepeatMode.Reverse),
        label = "drift2",
    )

    val alpha1 = if (isDark) 0.22f else 0.14f
    val alpha2 = if (isDark) 0.16f else 0.10f

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val r1 = (w.coerceAtLeast(h) * 0.55f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = alpha1), Color.Transparent),
                center = Offset(w * (0.15f + drift1 * 0.25f), h * 0.12f),
                radius = r1,
            ),
            radius = r1,
            center = Offset(w * (0.15f + drift1 * 0.25f), h * 0.12f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(intraday.copy(alpha = alpha2), Color.Transparent),
                center = Offset(w * (0.88f - drift2 * 0.2f), h * (0.42f + drift1 * 0.15f)),
                radius = r1 * 0.85f,
            ),
            radius = r1 * 0.85f,
            center = Offset(w * (0.88f - drift2 * 0.2f), h * (0.42f + drift1 * 0.15f)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(up.copy(alpha = alpha2 * 0.7f), Color.Transparent),
                center = Offset(w * (0.45f + drift2 * 0.2f), h * 0.95f),
                radius = r1 * 0.7f,
            ),
            radius = r1 * 0.7f,
            center = Offset(w * (0.45f + drift2 * 0.2f), h * 0.95f),
        )
    }
}

/** 关闭当前最上层浮层，返回是否消费了本次 Esc。 */
private fun dismissTopOverlay(appState: AppState): Boolean = when {
    appState.orderConfirm != null -> {
        appState.orderConfirm = null
        true
    }
    appState.quickTradeRequest != null -> {
        appState.quickTradeRequest = null
        true
    }
    appState.selectedIndexId != null -> {
        appState.selectedIndexId = null
        true
    }
    appState.pickerMode != null -> {
        appState.pickerMode = null
        true
    }
    appState.showResetDialog -> {
        appState.showResetDialog = false
        true
    }
    appState.showSettleDialog -> {
        appState.showSettleDialog = false
        true
    }
    appState.showSettings -> {
        appState.showSettings = false
        true
    }
    else -> false
}
