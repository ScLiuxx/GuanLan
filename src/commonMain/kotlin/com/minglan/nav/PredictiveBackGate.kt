package com.minglan.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/**
 * 预测性返回开关：
 * - 开启时透传环境 Dispatcher，交由 miuix-nav 的 PredictiveBackHandler 提供 1:1 跟手预览；
 * - 关闭时让 NavDisplay 的预测性会话处理器脱离事件源，同时在原父级 Dispatcher 注册仅响应
 *   完成回调（onBackCompleted）的离散返回处理器，保证松手后仍走标准收起动画且不会误退出应用。
 */
@Composable
fun PredictiveBackGate(
    enabled: Boolean,
    backEnabled: Boolean,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val parentOwner = LocalNavigationEventDispatcherOwner.current
    if (enabled) {
        content()
    } else {
        val isolatedOwner = remember {
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher: NavigationEventDispatcher = NavigationEventDispatcher()
            }
        }
        CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides isolatedOwner) {
            content()
        }
        val dispatcher = parentOwner?.navigationEventDispatcher
        if (dispatcher != null) {
            val handler = remember(dispatcher) {
                DiscreteBackHandler(isBackEnabled = false)
            }
            SideEffect {
                handler.onBackAction = onBack
                handler.isBackEnabled = backEnabled
            }
            DisposableEffect(dispatcher, handler) {
                dispatcher.addHandler(handler)
                onDispose { handler.remove() }
            }
        }
    }
}

private class DiscreteBackHandler(isBackEnabled: Boolean) : NavigationEventHandler<NavigationEventInfo>(
    initialInfo = NavigationEventInfo.None,
    isBackEnabled = isBackEnabled,
    isForwardEnabled = false,
) {
    var onBackAction: () -> Unit = {}

    override fun onBackStarted(event: NavigationEvent) = Unit

    override fun onBackProgressed(event: NavigationEvent) = Unit

    override fun onBackCompleted() = onBackAction()
}
