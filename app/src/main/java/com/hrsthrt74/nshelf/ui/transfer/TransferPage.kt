/*
 * NShelf
 * Copyright (C) 2026 hrsthrt74 <193000961@qq.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiDrawIcon
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.icons.rememberMochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.LocalMochiBottomBarInset
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 标题不再是文字，而是应用标签图（[R.drawable.ic_app_label]）：一条左直角、右圆角的红色标签。
 *
 * 图本身按 120×36dp 出的，左边是直角 —— 设计上就是要贴着屏幕左边缘挂，所以这一页的标题不做
 * 正文那样的 16dp 缩进（见 [TransferHeader]）。
 */
private val TITLE_LABEL_HEIGHT = 36.dp

/** 每栏的宽度上限，避免平板竖屏时操作按钮横跨整屏，横屏时左右两栏离得过远。 */
private val COLUMN_MAX_WIDTH = 480.dp

/** 只有上下排版时才检查剩余高度，避免在标题和按钮之间塞进一张过小的插图。 */
private val ILLUSTRATION_MIN_HEIGHT = 220.dp

/**
 * 上下排版时，插图底部额外让出的空隙。
 *
 * 纯几何居中时插图的视觉重心略偏下，底部多留一点空，图整体会微微上移（约一半空隙），
 * 和上方标题、下方按钮之间的呼吸感更平衡。
 */
private val ILLUSTRATION_BOTTOM_GAP = 16.dp

/**
 * 传输页。
 *
 * 版式：左上角挂一张应用标签图当标题（[R.drawable.ic_app_label]，左边距 0），
 * 宽窗口左侧插图、右侧操作，竖屏和窄分屏保持插图居中、操作按钮贴底。
 *
 * 标题为什么不用 [ui.feice.mochi.navigation.MochiLargeTitleScaffold]：那个脚手架的大标题只收
 * `String`，画出来一定是文字；这一页要的是一条图片标签，只能自己搭这条顶栏。
 * 整页无需跟随滚动吸附或淡出标题，重新检查连接的入口仍然是右上角那颗刷新按钮。
 *
 * 这里有三个入口：开面板（扫码 / 看进度）、帮助和设置。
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
    /** 打开帮助中心。按钮贴在「设置」左边 */
    onOpenHelp: () -> Unit,
    onRefresh: () -> Unit,
    showSettingsBadge: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current

    // 这一批还在跑（连着的、正在读列表、正在下载）：按钮改叫「查看传输进度」。
    // 两种情况点开的都是同一块面板，区别只是面板里此刻该显示相机还是状态。
    val hasActivity = state.busy || state.downloading || state.session != null

    // 横竖屏共用同一组按钮，拖动分屏分隔线也不会改变已有的传输状态。
    TransferLayout(onRefresh) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TransferActionButton(
                icon = if (hasActivity) "arrow-left-right" else "qr-code",
                label = if (hasActivity) "查看传输进度" else "扫码连接",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    // 走哪一条由 hasActivity 决定：没有活要干就是「扫码连接」，前置判断在调用方
                    if (hasActivity) onOpenSheet() else onScan()
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // 「帮助」排在「设置」左边，各占一半宽：两颗都是次要按钮，一样大才不会显得谁更重要
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TransferActionButton(
                    icon = "circle-question-mark",
                    label = "帮助",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onOpenHelp()
                    },
                    style = MochiButtonStyle.Outlined,
                    modifier = Modifier.weight(1f),
                )

                TransferActionButton(
                    icon = "settings",
                    showBadge = showSettingsBadge,
                    label = "设置",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onOpenSettings()
                    },
                    style = MochiButtonStyle.Outlined,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 在按下时抢先描绘图标，让快速点击也能在面板盖住按钮前看到反馈。 */
@Composable
internal fun TransferActionButton(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    style: MochiButtonStyle = MochiButtonStyle.Filled,
    enabled: Boolean = true,
    showBadge: Boolean = false,
) {
    var pressCount by remember { mutableIntStateOf(0) }
    MochiButton(
        onClick = onClick,
        style = style,
        enabled = enabled,
        modifier = modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            // 在事件分发的第一轮只观察首指落下，不消费事件，点击和滑动仍由按钮和滚动容器判断。
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressCount++
            }
        },
    ) {
        val vector = rememberMochiLucideIcon(icon)
        if (vector == null) {
            Spacer(Modifier.size(20.dp))
        } else if (icon == "refresh-cw") {
            // 重新连接后按钮可能立即消失，因此从按下就开始转，不等网络请求返回。
            MochiLucideIcon(icon, size = 20.dp, modifier = refreshRotation(pressCount))
        } else {
            // 首次显示完整图标。每次按下只重建描绘动画，松手和面板关闭时都不回放。
            key(pressCount) {
                MochiDrawIcon(
                    icon = vector,
                    drawn = true,
                    initiallyDrawn = pressCount == 0,
                    size = 20.dp,
                    spec = tween(durationMillis = 180),
                )
            }
        }
        Text(label)
        // 小圆点跟随按钮文字，保留原按钮的整块点击区域。
        if (showBadge) {
            Spacer(Modifier.size(8.dp).background(MochiTheme.colorScheme.primary, CircleShape))
        }
    }
}

@Composable
private fun refreshRotation(trigger: Int): Modifier {
    val angle = remember { Animatable(0f) }
    val reduceMotion = mochiReduceMotion()
    // 首次显示时保持静止。连续触发时从当前角度继续顺时针转到正向，避免中途跳回。
    LaunchedEffect(trigger, reduceMotion) {
        if (trigger > 0 && !reduceMotion) {
            angle.animateTo(360f, tween(durationMillis = 360))
        }
        angle.snapTo(0f)
    }
    return Modifier.graphicsLayer { rotationZ = angle.value }
}

@Composable
private fun TransferHeader(onRefresh: () -> Unit) {
    // ---------- 顶栏：左上角挂应用标签图，右上角刷新 ----------
    //
    // 图片左边距 0：标签图左边是直角、右边是圆角，本来就是设计成贴着屏幕左边缘挂的，
    // 所以这一行不加 start 内边距（右端仍留 16dp，和正文、其它页卡片的外边对齐）。
    //
    // 行高沿用库里的顶栏高度：换掉标题样式之后，标题那一行的上下位置和其它页保持一致，
    // 不会因为这里是图片就整体错位。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(MochiTitleBarDefaults.Height)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_label),
            // 标签上印的就是应用名，读屏读「NShelf」就够了，不必再描述一遍图形
            contentDescription = "NShelf",
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(TITLE_LABEL_HEIGHT),
        )
        // 刷新按钮推到最右：标签宽度由图片自己的比例决定，用固定外边距会随图变形
        Spacer(Modifier.weight(1f))
        var refreshCount by remember { mutableIntStateOf(0) }
        MochiBarIconButton(
            onClick = {
                refreshCount++
                onRefresh()
            },
            contentKey = "transfer.refresh",
        ) {
            MochiLucideIcon("refresh-cw", contentDescription = "重新检查连接", modifier = refreshRotation(refreshCount))
        }
    }
}

/** 按当前窗口分配空间。分屏时只看分给本页的宽高，平板的一小块也能使用单栏。 */
@Composable
private fun TransferLayout(onRefresh: () -> Unit, actions: @Composable () -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // 横屏时挖孔和三键导航栏可能落在左右两端，顶栏和正文都避开它们。
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        // 先判断窗口比例，再扣顶底栏。过窄的横向小窗留给按钮整行宽度，避免「帮助」「设置」挤在一起。
        val sideBySide = maxWidth > maxHeight && maxWidth >= 480.dp
        val bottomPadding = if (sideBySide) {
            // 双栏下插图直接用到标签栏上沿，不再额外预留 16dp。
            LocalMochiBottomBarInset.current
        } else {
            MochiTabScaffoldDefaults.contentBottomPadding()
        }
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 顶栏始终贴着窗口两端，限宽只作用于插图和操作区。
            TransferHeader(onRefresh)
            TransferBody(sideBySide, actions)
        }
    }
}

@Composable
private fun TransferBody(sideBySide: Boolean, actions: @Composable () -> Unit) {
    // 单栏和双栏共用一档最大栏宽。平板横屏时把两栏作为一组居中，竖屏时按钮与插图同宽。
    val gap = 24.dp
    val maxBodyWidth = if (sideBySide) COLUMN_MAX_WIDTH * 2 + gap else COLUMN_MAX_WIDTH
    val body = Modifier.padding(horizontal = 16.dp).widthIn(max = maxBodyWidth).fillMaxSize()

    if (sideBySide) {
        Row(
            modifier = body,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左右等分，插图独享正文高度。两层矢量图都用 Fit 在左栏内等比居中。
            TransferIllustration(Modifier.weight(1f).fillMaxHeight())
            // 滚动容器会裁掉上下边界外的像素。让它占满右栏，按钮组在里面居中，
            // 这样描边和按压形变都有绘制空间。极矮窗口滚到两端时也给描边留出余量。
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                actions()
            }
        }
    } else {
        Column(body.padding(top = MochiListDefaults.SectionSpacing)) {
            // 先留出贴底按钮的自然高度，插图在剩余空间中居中并略微上移。
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (maxHeight >= ILLUSTRATION_MIN_HEIGHT) {
                    val side = minOf(maxWidth, maxHeight - ILLUSTRATION_BOTTOM_GAP)
                    TransferIllustration(
                        Modifier.padding(bottom = ILLUSTRATION_BOTTOM_GAP).size(side),
                    )
                }
            }
            actions()
        }
    }
}

/**
 * 传输页插图。
 *
 * 矢量图是两层的：底色单独一张（源图里的白），强调色单独一张（源图里的 #FF0000）。
 * 这样运行时能分别染成主题的文本色和主色，深色模式下也不会出现一块白。
 * 两层共用一个画布，叠起来就是原图。
 */
@Composable
private fun TransferIllustration(modifier: Modifier = Modifier) {
    val scheme = MochiTheme.colorScheme

    // 装饰图无需读屏文案，布局测试通过标签定位两层共用的画布。
    Box(modifier.testTag("transfer.illustration")) {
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
