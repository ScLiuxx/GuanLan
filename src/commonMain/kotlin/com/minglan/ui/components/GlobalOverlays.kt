package com.minglan.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.Market
import com.minglan.model.OrderSide
import com.minglan.model.OrderType
import com.minglan.motion.MingLanMotion
import com.minglan.state.AppState
import com.minglan.state.PickerMode
import com.minglan.state.TicketRequest
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.SeedColorOptions
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatCny
import com.minglan.util.formatPct
import com.minglan.util.tradingTimeLabel
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun GlobalOverlays(
    appState: AppState,
    backdrop: Backdrop,
) {
    val market = appState.market
    val trading = appState.trading
    val finance = LocalFinanceColors.current

    // 1. 快速交易底部弹窗
    var lastQuickReq by remember { mutableStateOf<TicketRequest?>(null) }
    if (appState.quickTradeRequest != null) lastQuickReq = appState.quickTradeRequest

    GlassBottomSheet(
        show = appState.quickTradeRequest != null,
        onDismissRequest = { appState.quickTradeRequest = null },
        backdrop = backdrop,
        title = lastQuickReq?.let { req ->
            val s = market.stocks[req.code]
            "交易下单 · ${s?.name ?: req.code}"
        },
        sheetMaxWidth = 620.dp,
        defaultWindowInsetsPadding = true,
    ) { innerPadding ->
        lastQuickReq?.let { req ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 22.dp),
            ) {
                OrderTicketPanel(
                    appState = appState,
                    initialCode = req.code,
                    initialSide = req.side,
                    initialPrice = req.price,
                    initialType = req.type,
                    prefillSeq = req.seq,
                    onSwitchStock = {
                        appState.pickerSourceQuick = true
                        appState.pickerMode = PickerMode.SELECT_FOR_TRADE
                    },
                    closeSheetOnSuccess = true,
                    onSideChange = { appState.lastTradeSide = it },
                )
            }
        }
    }

    // 2. 选股 / 自选管理弹窗（放在快速交易之后以层叠于其上）；全市场搜索改用 Miuix GlassSearchOverlay
    var lastPickerMode by remember { mutableStateOf<PickerMode?>(null) }
    if (appState.pickerMode != null) lastPickerMode = appState.pickerMode

    GlassBottomSheet(
        show = appState.pickerMode != null && appState.pickerMode != PickerMode.SELECT_DETAIL,
        onDismissRequest = { appState.pickerMode = null },
        backdrop = backdrop,
        title = when (lastPickerMode) {
            PickerMode.SELECT_FOR_TRADE -> "选择交易标的"
            PickerMode.MANAGE_WATCHLIST -> "管理自选股（点击加星/移除）"
            else -> null
        },
        sheetMaxWidth = 660.dp,
        defaultWindowInsetsPadding = true,
    ) { innerPadding ->
        val queryState = remember { TextFieldState("") }
        val query = queryState.text.toString()
        var mktFilter by remember { mutableStateOf("全部") }
        // 每次重新打开选股/搜索弹窗时清空上次的关键词与市场筛选，避免残留干扰
        LaunchedEffect(appState.pickerMode) {
            if (appState.pickerMode != null) {
                queryState.setTextAndPlaceCursorAtEnd("")
                mktFilter = "全部"
            }
        }

        val mode = lastPickerMode ?: PickerMode.SELECT_DETAIL
        val filtered = market.stocks.values.filter { s ->
            val matchesQ = query.isBlank() || s.name.contains(query, ignoreCase = true) || s.code.contains(query, ignoreCase = true) || s.sector.contains(query, ignoreCase = true)
            val matchesM = when (mktFilter) {
                "沪A" -> s.market == com.minglan.model.Market.SH
                "深A" -> s.market == com.minglan.model.Market.SZ
                "港股" -> s.market == com.minglan.model.Market.HK
                "美股" -> s.market == com.minglan.model.Market.US
                "自选" -> market.watchlist.contains(s.code)
                else -> true
            }
            matchesQ && matchesM
        }.sortedWith(
            compareByDescending<com.minglan.model.Stock> { market.watchlist.contains(it.code) }
                .thenByDescending { it.totalCapYi }
        )

        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxWidth()
                .animateContentSize(animationSpec = MingLanMotion.SizeStandard),
        ) {
            TextField(
                state = queryState,
                modifier = Modifier.fillMaxWidth(),
                label = "搜索名称 / 代码 / 板块",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                cornerRadius = 12.dp,
                leadingIcon = {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        TextButton(
                            text = "清空",
                            onClick = { queryState.setTextAndPlaceCursorAtEnd("") },
                            minWidth = 44.dp,
                            minHeight = 28.dp,
                            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                } else null,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("全部", "沪A", "深A", "港股", "美股", "自选").forEach { label ->
                    FilterChip(
                        label = label,
                        selected = mktFilter == label,
                        onClick = { mktFilter = label },
                        fontSize = 12,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                if (filtered.isEmpty()) {
                    item(key = "search_empty") {
                        EmptyState(
                            symbol = MiuixIcons.Symbol.Search,
                            title = "未找到匹配的标的",
                            description = "试试其他名称 / 代码 / 板块关键词，或切换上方市场筛选",
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
                items(filtered, key = { it.code }) { s ->
                    val watched = market.watchlist.contains(s.code)
                    Surface(
                        onClick = {
                            when (mode) {
                                PickerMode.MANAGE_WATCHLIST -> appState.toggleWatch(s.code)
                                PickerMode.SELECT_FOR_TRADE -> {
                                    if (appState.pickerSourceQuick) {
                                        val req = appState.quickTradeRequest
                                        appState.updateQuickTrade(
                                            code = s.code,
                                            side = appState.lastTradeSide,
                                            price = null,
                                            type = req?.type ?: OrderType.LIMIT,
                                        )
                                    } else {
                                        appState.fillTradeTicket(s.code, appState.lastTradeSide)
                                    }
                                    appState.pickerMode = null
                                }
                                PickerMode.SELECT_DETAIL -> {
                                    appState.pickerMode = null
                                    appState.openDetail(s.code)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = rememberSquircleShape(RoundedCornerShape(12.dp)),
                        color = Color.Transparent,
                        shadowElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = s.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    MarketTag(s.market.shortLabel, s.code)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text("${s.code} · ${s.sector}", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TabularNums)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(s.price.fixed(s.decimals), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = changeColor(s.changePct, finance), style = TabularNums)
                                Text(formatPct(s.changePct), fontSize = 11.sp, color = changeColor(s.changePct, finance), style = TabularNums)
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = { appState.toggleWatch(s.code) },
                                minWidth = 32.dp,
                                minHeight = 32.dp,
                            ) {
                                Symbol(
                                    symbol = if (watched) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites,
                                    contentDescription = if (watched) "移出自选" else "加入自选",
                                    modifier = Modifier.size(19.dp),
                                    tint = if (watched) finance.gold else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. 指数分时弹窗
    var lastIdxId by remember { mutableStateOf<String?>(null) }
    if (appState.selectedIndexId != null) lastIdxId = appState.selectedIndexId

    GlassBottomSheet(
        show = appState.selectedIndexId != null,
        onDismissRequest = { appState.selectedIndexId = null },
        backdrop = backdrop,
        title = market.indices.firstOrNull { it.id == lastIdxId }?.name ?: "指数详情",
        sheetMaxWidth = 680.dp,
    ) { innerPadding ->
        val iq = market.indices.firstOrNull { it.id == lastIdxId }
        if (iq != null) {
            Column(modifier = Modifier.padding(innerPadding).fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(iq.price.fixed(2), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = changeColor(iq.changePct, finance))
                        Text(
                            "${if (iq.changePct >= 0) "+" else ""}${iq.changeAmount.fixed(2)}  (${formatPct(iq.changePct)})",
                            fontSize = 13.sp,
                            color = changeColor(iq.changePct, finance),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        if (appState.settings.useRealData && market.realConnected) "同步于 ${market.lastRealSyncLabel}" else "更新时间 ${tradingTimeLabel(market.simMinute)}",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                if (appState.settings.useRealData && market.realConnected && !market.realIntradayLoaded.contains(iq.id)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(size = 24.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("正在从腾讯财经同步指数分时…", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                } else {
                    IntradayChart(
                        points = iq.points,
                        prevClose = iq.prevClose,
                        decimals = 2,
                        midLabel = when (iq.market) {
                            Market.HK -> "12:00/13:00"
                            Market.US -> "12:45 ET"
                            else -> "11:30/13:00"
                        },
                        endLabel = when (iq.market) {
                            Market.HK -> "16:00"
                            Market.US -> "16:00 ET"
                            else -> "15:00"
                        },
                    )
                }
            }
        }
    }

    // 4. 偏好设置底部弹窗
    GlassBottomSheet(
        show = appState.showSettings,
        onDismissRequest = { appState.showSettings = false },
        backdrop = backdrop,
        title = "偏好设置",
        sheetMaxWidth = 640.dp,
        defaultWindowInsetsPadding = true,
    ) { innerPadding ->
        val s = appState.settings
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            SettingGroupTitle("外观与涨跌配色")
            Card(
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OverlayDropdownPreference(
                    items = listOf("跟随系统", "浅色模式", "深色模式"),
                    selectedIndex = s.darkMode.coerceIn(0, 2),
                    title = "外观模式",
                    onSelectedIndexChange = { idx -> appState.updateSettings { it.copy(darkMode = idx) } },
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SwitchPreference(
                    checked = s.useMonet,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(useMonet = v) } },
                    title = "Monet 动态取色",
                    summary = "基于下方种子色衍生 Miuix 色彩体系（关闭则使用明澜品牌蓝）",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("主题种子色", fontSize = 16.sp, color = MiuixTheme.colorScheme.onSurface)
                        val seedName = SeedColorOptions.getOrNull(s.seedColorIndex)?.first ?: SeedColorOptions.first().first
                        Text(seedName, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        SeedColorOptions.forEachIndexed { idx, (name, color) ->
                            val selected = s.seedColorIndex == idx
                            Surface(
                                onClick = { appState.updateSettings { it.copy(seedColorIndex = idx) } },
                                modifier = Modifier.size(38.dp).semantics { contentDescription = "主题种子色 $name" },
                                shape = CircleShape,
                                color = Color.Transparent,
                                shadowElevation = 0.dp,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(
                                            border = if (selected) BorderStroke(2.5.dp, MiuixTheme.colorScheme.primary) else BorderStroke(1.dp, Color.Transparent),
                                            shape = CircleShape,
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(color),
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SwitchPreference(
                    checked = s.redUp,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(redUp = v) } },
                    title = "红涨绿跌",
                    summary = "开启为中国 A股习惯（红涨绿跌），关闭为港美股习惯（绿涨红跌）",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
            }

            SettingGroupTitle("行情与交易规则")
            Card(
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SwitchPreference(
                    checked = s.useRealData,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(useRealData = v) } },
                    title = "真实行情数据（腾讯财经）",
                    summary = "接入腾讯公开接口的真实报价、分时、五档与日K；交易撮合仍为本地模拟盘。网络不可达时自动回退模拟行情",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                if (s.useRealData) {
                    val statusSummary = when {
                        market.realConnected -> "${market.realStatusText} · 更新于 ${market.lastRealSyncLabel}"
                        else -> market.realStatusText
                    }
                    BasicComponent(
                        title = "行情源状态",
                        summary = statusSummary,
                        insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                    )
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                }
                SwitchPreference(
                    checked = s.liveEnabled,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(liveEnabled = v) } },
                    title = "实时行情推送",
                    summary = "关闭后暂停行情刷新，便于静态复盘",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                if (!s.useRealData) {
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    OverlayDropdownPreference(
                        items = listOf("标准（1.4 秒/笔）", "快速（0.7 秒/笔）", "极速（0.3 秒/笔）"),
                        selectedIndex = s.speedIndex.coerceIn(0, 2),
                        title = "模拟行情刷新速度",
                        onSelectedIndexChange = { idx -> appState.updateSettings { it.copy(speedIndex = idx) } },
                        insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                    )
                }
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SwitchPreference(
                    checked = s.showSparklines,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(showSparklines = v) } },
                    title = "列表显示迷你走势图",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SwitchPreference(
                    checked = s.tPlusOne,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(tPlusOne = v) } },
                    title = "A股 T+1 交易制度",
                    summary = "开启后当日买入的 A股需下一交易日才能卖出",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SwitchPreference(
                    checked = s.confirmOrder,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(confirmOrder = v) } },
                    title = "下单前二次确认",
                    summary = "提交委托前弹出玻璃确认框核对要素",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SwitchPreference(
                    checked = s.hideAssets,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(hideAssets = v) } },
                    title = "隐藏资产金额",
                    summary = "隐私保护模式：以 **** 遮罩资金与市值",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
            }

            SettingGroupTitle("交互与返回")
            Card(
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SwitchPreference(
                    checked = s.predictiveBack,
                    onCheckedChange = { v -> appState.updateSettings { it.copy(predictiveBack = v) } },
                    title = "预测性返回",
                    summary = "开启后边缘侧滑与系统返回可 1:1 跟手预览上一页；关闭后触发时直接执行一镜到底收起",
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
            }

            SettingGroupTitle("账户管理")
            Card(
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ArrowPreference(
                    title = "交易日日结",
                    summary = "结束当日交易并推进至下一交易日",
                    onClick = { appState.showSettleDialog = true },
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                ArrowPreference(
                    title = "导出交割单 CSV",
                    summary = "导出全部委托、成交与资金流水",
                    onClick = { appState.exportCsv() },
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                ArrowPreference(
                    title = "重置模拟账户",
                    summary = "重设初始资金并清空交易记录",
                    onClick = { appState.showResetDialog = true },
                    insideMargin = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Card(
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("明澜智投 Pro v1.6.0 · 极致流畅度优化 · 模拟交易终端", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(
                    "UI 与动效基于 Miuix 0.9.5-rc07（Glass 毛玻璃、GlassSearchOverlay 全屏搜索、PullToRefresh 下拉刷新、Badge 徽标、ScrollBar、Squircle 连续圆角、Folme 弹簧物理、miuix-nav 一镜到底、Variable Symbol 动态字重）· Compose Multiplatform（Android / Web Wasm）。\n行情来自腾讯财经公开接口（分时/日K/五档受免费源覆盖范围限制），交易撮合、持仓与资讯快讯为本地模拟，仅用于学习与模拟练习，不构成任何投资建议。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    lineHeight = 18.sp,
                )
            }
        }
    }

    // 5. 委托确认对话框
    GlassDialog(
        show = appState.orderConfirm != null,
        onDismissRequest = { appState.orderConfirm = null },
        backdrop = backdrop,
        title = "确认模拟委托",
        summary = "请核对以下委托要素，确认后立即提交撮合引擎",
    ) {
        val p = appState.orderConfirm
        if (p != null) {
            val st = market.stocks[p.code]
            if (st == null) {
                GlassDialogButton(
                    modifier = Modifier.fillMaxWidth(),
                    role = GlassDialogButtonRole.Normal,
                    onClick = { appState.orderConfirm = null },
                ) {
                    Text("标的已不可用，关闭", style = MiuixTheme.textStyles.button)
                }
            } else {
                val f = trading.feeBreakdown(st, p.side, p.price, p.qty)
                val estAmount = p.price * p.qty * st.fxToCny
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "${if (p.side == OrderSide.BUY) "买入" else "卖出"}  ${st.name}（${st.code}）",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (p.side == OrderSide.BUY) finance.up else finance.down,
                    )
                    Spacer(Modifier.height(10.dp))
                    ConfirmLine("委托方式", p.type.label)
                    ConfirmLine("委托价格", if (p.type == OrderType.MARKET) "市价（参考 ${st.price.fixed(st.decimals)}）" else p.price.fixed(st.decimals))
                    ConfirmLine("委托数量", "${p.qty} 股")
                    ConfirmLine("预估金额", formatCny(estAmount))
                    ConfirmLine("预估税费", formatCny(f.total))
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassDialogButton(
                            modifier = Modifier.weight(1f),
                            role = GlassDialogButtonRole.Normal,
                            onClick = { appState.orderConfirm = null },
                        ) {
                            Text("取消", style = MiuixTheme.textStyles.button)
                        }
                        GlassDialogButton(
                            modifier = Modifier.weight(1f),
                            role = GlassDialogButtonRole.Primary,
                            onClick = {
                                appState.orderConfirm = null
                                val ok = appState.executeOrder(p.code, p.side, p.type, p.price, p.qty)
                                // 仅当委托成功受理时才收起快速交易弹窗；失败时保留面板便于修改后重试
                                if (ok && appState.quickTradeRequest != null) appState.quickTradeRequest = null
                            },
                        ) {
                            Text("确认下单", style = MiuixTheme.textStyles.button)
                        }
                    }
                }
            }
        }
    }

    // 6. 交易日日结确认弹窗
    GlassDialog(
        show = appState.showSettleDialog,
        onDismissRequest = { appState.showSettleDialog = false },
        backdrop = backdrop,
        title = "执行交易日日结？",
        summary = "当前时间 ${tradingTimeLabel(market.simMinute)}（第 ${market.dayIndex} 交易日）。日结将撤销未成交挂单、解冻全部 T+1 股份、记录当日净值曲线，并自动跳至下一交易日开盘。",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            GlassDialogButton(
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Normal,
                onClick = { appState.showSettleDialog = false },
            ) {
                Text("暂不日结", style = MiuixTheme.textStyles.button)
            }
            GlassDialogButton(
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Primary,
                onClick = {
                    appState.showSettleDialog = false
                    appState.showSettings = false
                    appState.settleNextDay(false)
                },
            ) {
                Text("确认日结", style = MiuixTheme.textStyles.button)
            }
        }
    }

    // 7. 重置模拟账户弹窗
    GlassDialog(
        show = appState.showResetDialog,
        onDismissRequest = { appState.showResetDialog = false },
        backdrop = backdrop,
        title = "重置模拟账户",
        summary = "历史委托、持仓与资产曲线将被清空并重新开始。",
    ) {
        var capital by remember(appState.showResetDialog) { mutableStateOf(1_000_000.0) }
        var seed by remember(appState.showResetDialog) { mutableStateOf(true) }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("选择初始本金", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(100_000.0 to "10万", 500_000.0 to "50万", 1_000_000.0 to "100万", 5_000_000.0 to "500万").forEach { (v, label) ->
                    FilterChip(label = label, selected = capital == v, onClick = { capital = v }, modifier = Modifier.weight(1f), fontSize = 12)
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchPreference(
                checked = seed,
                onCheckedChange = { seed = it },
                title = "注入示例持仓组合",
                summary = "附带示例初始持仓、历史净值曲线与成交记录，开箱即体验",
                insideMargin = PaddingValues(horizontal = 0.dp, vertical = 12.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Normal,
                    onClick = { appState.showResetDialog = false },
                ) {
                    Text("取消", style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Destructive,
                    onClick = {
                        appState.showSettings = false
                        appState.resetAccount(capital, seed)
                    },
                ) {
                    Text("确认重置", style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    // 8. 全屏玻璃搜索（Miuix GlassSearchOverlay，替换原搜索底部弹窗）
    GlobalSearchOverlay(appState)
}

@OptIn(ExperimentalScrollBarApi::class)
@Composable
private fun GlobalSearchOverlay(appState: AppState) {
    val market = appState.market
    val open = appState.pickerMode == PickerMode.SELECT_DETAIL
    val queryState = remember { TextFieldState("") }
    var mktFilter by remember { mutableStateOf("全部") }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()

    LaunchedEffect(open) {
        if (open) {
            mktFilter = "全部"
            queryState.setTextAndPlaceCursorAtEnd("")
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(0)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 桌面端将搜索胶囊与结果列表收束到 1040dp 居中，移动端保持通栏
        val sideInset = ((maxWidth - 1040.dp) / 2).coerceAtLeast(0.dp)
        val contentPad = sideInset + 14.dp

        GlassSearchOverlay(
            expanded = open,
            onDismissRequest = {
                if (appState.pickerMode == PickerMode.SELECT_DETAIL) appState.pickerMode = null
            },
            modifier = Modifier.fillMaxSize(),
            horizontalInsetsModifier = Modifier.padding(horizontal = sideInset),
            label = "搜索名称 / 代码 / 板块",
            queryState = queryState,
        ) { query ->
            val filtered by remember(query, mktFilter, market.watchlist.size, market.stocks.size) {
                derivedStateOf {
                    market.stocks.values.filter { s ->
                        val matchesQ = query.isBlank() ||
                            s.name.contains(query, ignoreCase = true) ||
                            s.code.contains(query, ignoreCase = true) ||
                            s.sector.contains(query, ignoreCase = true)
                        val matchesM = when (mktFilter) {
                            "沪A" -> s.market == com.minglan.model.Market.SH
                            "深A" -> s.market == com.minglan.model.Market.SZ
                            "港股" -> s.market == com.minglan.model.Market.HK
                            "美股" -> s.market == com.minglan.model.Market.US
                            "自选" -> market.watchlist.contains(s.code)
                            else -> true
                        }
                        matchesQ && matchesM
                    }.sortedWith(
                        compareByDescending<com.minglan.model.Stock> { market.watchlist.contains(it.code) }
                            .thenByDescending { it.totalCapYi },
                    )
                }
            }

            // 顶部留出搜索胶囊（状态栏 + 44dp 输入条 + 上下 4dp 内边距）与少量呼吸间距
            Spacer(Modifier.height(statusTop + 60.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = contentPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("全部", "沪A", "深A", "港股", "美股", "自选").forEach { label ->
                    FilterChip(
                        label = label,
                        selected = mktFilter == label,
                        onClick = { mktFilter = label },
                        fontSize = 12,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                EmptyState(
                    symbol = MiuixIcons.Symbol.Search,
                    title = "未找到匹配的标的",
                    description = "试试其他名称 / 代码 / 板块关键词，或切换上方市场筛选",
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScrollBar(state = listState),
                    contentPadding = PaddingValues(start = contentPad, end = contentPad, top = 6.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filtered, key = { it.code }) { s ->
                        SearchResultRow(
                            appState = appState,
                            stock = s,
                            onClick = {
                                appState.pickerMode = null
                                appState.openDetail(s.code)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    appState: AppState,
    stock: com.minglan.model.Stock,
    onClick: () -> Unit,
) {
    val market = appState.market
    val finance = LocalFinanceColors.current
    val watched = market.watchlist.contains(stock.code)

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = rememberSquircleShape(RoundedCornerShape(14.dp)),
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stock.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    MarketTag(stock.market.shortLabel, stock.code)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${stock.code} · ${stock.sector}",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TabularNums,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stock.price.fixed(stock.decimals),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = changeColor(stock.changePct, finance),
                    style = TabularNums,
                )
                Text(
                    formatPct(stock.changePct),
                    fontSize = 11.sp,
                    color = changeColor(stock.changePct, finance),
                    style = TabularNums,
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { appState.toggleWatch(stock.code) },
                minWidth = 32.dp,
                minHeight = 32.dp,
            ) {
                Symbol(
                    symbol = if (watched) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites,
                    contentDescription = if (watched) "移出自选" else "加入自选",
                    modifier = Modifier.size(19.dp),
                    tint = if (watched) finance.gold else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun SettingGroupTitle(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun ConfirmLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface, style = TabularNums)
    }
}
