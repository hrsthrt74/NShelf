package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.MochiLargeTitleScaffold
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.theme.MochiTheme

/** 页面标题。大标题、顶栏折叠后的小标题、量高度都要用它，所以只留一份。 */
private const val TITLE = "传输"

/**
 * 插图最少要占这么高才画。
 *
 * 横屏这类竖向特别矮的窗口里，插图那一块只剩一百来 dp：图会被压成一条，
 * 挤在标题和按钮之间反而更乱。这时候宁可不画 —— 这一页的重点是下面那两颗按钮。
 */
private val ILLUSTRATION_MIN_HEIGHT = 220.dp

/**
 * 传输页。
 *
 * 版式：中间一张插图（水平撑满、在余下的空间里竖直居中），操作按钮贴底。
 *
 * 这里只剩两个入口：开面板（扫码 / 看进度）和设置。
 * 连接状态、下载进度、本次内容和失败原因全部搬进了 [TransferSheet] ——
 * 同一件事只在面板里说一遍，页面就不再摆一行「已连接 / 未连接」的常驻状态条：
 * 那一行要么和面板里的话重复，要么得跟着状态改口径，两处迟早写歪。
 *
 * 「WLAN 没开就先送系统面板」「VPN 在跑先问一句」这两道关也不在这里：它们由调用方
 * （应用层）统一处理，因为扫码还有一个「WLAN 刚打开就自动弹面板」的入口，
 * 两处各写一遍容易只改一边（VPN 提醒就是这么漏掉的）。
 */
@Composable
fun TransferPage(
    state: TransferUiState,
    onScan: () -> Unit,
    onOpenSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    /** 打开帮助中心（三条帮助的目录）。按钮贴在「设置」左边 */
    onOpenHelp: () -> Unit,
    onRefresh: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    // 这一批还在跑（连着的、正在读列表、正在下载）：按钮改叫「查看传输进度」。
    // 两种情况点开的都是同一块面板，区别只是面板里此刻该显示相机还是状态。
    val hasActivity = state.busy || state.downloading || state.session != null

    val density = LocalDensity.current
    // 只是拿来读滚动容器的可见高度，滚动本身由脚手架管
    val scroll = rememberScrollState()
    val textMeasurer = rememberTextMeasurer()

    MochiLargeTitleScaffold(
        title = TITLE,
        scrollState = scroll,
        // 显式写出来：下面算正文高度时要减掉同一个值，不能一边吃默认值一边自己猜
        contentSpacing = MochiListDefaults.SectionSpacing,
        actions = {
            MochiBarIconButton(onClick = onRefresh, contentKey = "transfer.refresh") {
                MochiIonicon("refresh", contentDescription = "重新检查连接")
            }
        },
    ) {
        // 正文可见高度 = 滚动容器量出来的高度 − 它自己给状态栏 / 顶栏 / 标签栏留的边
        // − 大标题占的那一行 − 大标题和正文之间的段间距。
        //
        // 为什么要自己减：大标题脚手架把正文塞进一个可滚动的 Column，孩子在竖直方向拿到的是「无限高」，
        // weight / fillMaxSize 在这种父级里撑不出「底边」，也就没法把按钮压到屏幕底部。
        // 这几个数全是脚手架自己用的同一套（含 MochiListDefaults.SectionSpacing），它的默认值变了我这边跟着变。
        val viewportHeight = with(density) { scroll.viewportSize.toDp() }
        val titleHeight = with(density) {
            textMeasurer.measure(TITLE, MochiTheme.textStyles.largeTitle, maxLines = 1)
                .size.height.toDp()
        }
        val bodyHeight = (
            viewportHeight
                - WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                - MochiTitleBarDefaults.Height
                - MochiTabScaffoldDefaults.contentBottomPadding()
                - titleHeight
                - MochiListDefaults.SectionSpacing
            ).coerceAtLeast(0.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(bodyHeight),
        ) {
            // 插图贴着大标题往下排（不竖直居中），按钮那一块固定在底边，中间剩下的空白就让它空着。
            // 竖向放不下（横屏这类矮窗口）时这一块会只剩一百来 dp，插图压成一条反而难看 —— 干脆不画。
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (maxHeight >= ILLUSTRATION_MIN_HEIGHT) {
                    // 正方形：正常情况下宽度说了算（水平撑满），矮屏上按高度收，绝不越过这块地
                    TransferIllustration(Modifier.size(minOf(maxWidth, maxHeight)))
                }
            }

            // 操作按钮贴底：两颗主次分明的全宽按钮，之间只留一点点缝，像一组
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MochiButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        // 走哪一条由 hasActivity 决定：没有活要干就是「扫码连接」，前置判断在调用方
                        if (hasActivity) onOpenSheet() else onScan()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MochiIonicon(if (hasActivity) "swap-horizontal" else "qr-code", size = 20.dp)
                    Text(if (hasActivity) "查看传输进度" else "扫码连接")
                }

                // 「帮助」排在「设置」左边，各占一半宽：两颗都是次要按钮，一样大才不会显得谁更重要
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MochiButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onOpenHelp()
                        },
                        style = MochiButtonStyle.Outlined,
                        modifier = Modifier.weight(1f),
                    ) {
                        MochiIonicon("help-circle", size = 20.dp)
                        Text("帮助")
                    }

                    MochiButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onOpenSettings()
                        },
                        style = MochiButtonStyle.Outlined,
                        modifier = Modifier.weight(1f),
                    ) {
                        MochiIonicon("settings", size = 20.dp)
                        Text("设置")
                    }
                }
            }
        }
    }
}

/**
 * 传输页插图。
 *
 * 贴着可用区域的顶边排（不竖直居中），正常情况下水平撑满宽度。
 *
 * 矢量图是两层的：底色单独一张（源图里的白），强调色单独一张（源图里的 #FF0000）。
 * 这样运行时能分别染成主题的文本色和主色，深色模式下也不会出现一块白。
 * 两层共用一个画布，叠起来就是原图。
 */
@Composable
private fun TransferIllustration(modifier: Modifier = Modifier) {
    val scheme = MochiTheme.colorScheme

    Box(modifier) {
        Image(
            painter = painterResource(R.drawable.illus_transfer),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(scheme.onSurface),
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(R.drawable.illus_transfer_accent),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(scheme.primary),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
