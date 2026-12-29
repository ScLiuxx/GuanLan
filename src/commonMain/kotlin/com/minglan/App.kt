package com.minglan

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.OrderStatus
import com.minglan.motion.MingLanMotion
import com.minglan.motion.PulseClockProvider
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
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.PI
import kotlin.math.cos
import kotlin.time.TimeSource
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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

        // 全局共享脉冲时钟：所有呼吸点 / 图表光晕共用同一个无限动画，消费方仅在绘制阶段读取相位
        PulseClockProvider {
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
                                    GlassNavigationItem(
                                        icon = MiuixIcons.Symbol.CurrencyConversion.toImageVector(480f),
                                        label = "交易",
                                        badge = { PendingOrderBadge(appState) },
                                    ),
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
                                            animationSpec = MingLanMotion.OffsetStandard,
                                            initialOffsetX = { (it * 0.14f * dir).toInt() },
                                        ) + fadeIn(MingLanMotion.Standard)) togetherWith
                                            (slideOutHorizontally(
                                                animationSpec = MingLanMotion.OffsetStandard,
                                                targetOffsetX = { (-it * 0.12f * dir).toInt() },
                                            ) + fadeOut(MingLanMotion.Snappy))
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
}

/** 导航栏「交易」徽标：显示当前挂单数量，复用 Miuix Badge 组件。 */
@Composable
private fun PendingOrderBadge(appState: AppState) {
    val pending = appState.trading.orders.count { it.status == OrderStatus.PENDING }
    if (pending > 0) {
        Badge {
            Text(
                text = if (pending > 99) "99+" else pending.toString(),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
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

    // 低频环境时钟：12s / 15s 的极慢漂移按 40ms 步进量化（约 25fps），
    // 大幅降低全屏径向渐变的刷新频率；状态只在绘制阶段读取，不触发任何重组。
    val drift1 = remember { mutableFloatStateOf(0f) }
    val drift2 = remember { mutableFloatStateOf(0.2f) }
    LaunchedEffect(Unit) {
        val start = TimeSource.Monotonic.markNow()
        while (true) {
            delay(40)
            val t = start.elapsedNow().inWholeMilliseconds / 1000.0
            drift1.floatValue = (0.5 - 0.5 * cos(t * 2.0 * PI / 12.0)).toFloat()
            drift2.floatValue = (0.2 + 0.75 * (0.5 - 0.5 * cos(t * 2.0 * PI / 15.0))).toFloat()
        }
    }

    val alpha1 = if (isDark) 0.22f else 0.14f
    val alpha2 = if (isDark) 0.16f else 0.10f

    Canvas(
        onDraw = {},
        modifier = Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val r1 = w.coerceAtLeast(h) * 0.55f
            // 预构建径向渐变着色器，逐帧仅平移绘制，避免每帧重新创建 Shader
            val brush1 = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = alpha1), Color.Transparent),
                center = Offset.Zero,
                radius = r1,
            )
            val brush2 = Brush.radialGradient(
                colors = listOf(intraday.copy(alpha = alpha2), Color.Transparent),
                center = Offset.Zero,
                radius = r1 * 0.85f,
            )
            val brush3 = Brush.radialGradient(
                colors = listOf(up.copy(alpha = alpha2 * 0.7f), Color.Transparent),
                center = Offset.Zero,
                radius = r1 * 0.7f,
            )
            onDrawBehind {
                val d1 = drift1.floatValue
                val d2 = drift2.floatValue
                val c1x = w * (0.15f + d1 * 0.25f)
                val c1y = h * 0.12f
                translate(c1x, c1y) {
                    drawCircle(brush = brush1, radius = r1, center = Offset.Zero)
                }
                val c2x = w * (0.88f - d2 * 0.2f)
                val c2y = h * (0.42f + d1 * 0.15f)
                translate(c2x, c2y) {
                    drawCircle(brush = brush2, radius = r1 * 0.85f, center = Offset.Zero)
                }
                val c3x = w * (0.45f + d2 * 0.2f)
                val c3y = h * 0.95f
                translate(c3x, c3y) {
                    drawCircle(brush = brush3, radius = r1 * 0.7f, center = Offset.Zero)
                }
            }
        },
    )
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
