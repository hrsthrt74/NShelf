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

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 标题不再是文字，而是应用标签图（[R.drawable.ic_app_label]）：一条左直角、右圆角的红色标签。
 *
 * 图本身按 120×36dp 出的，左边是直角 —— 设计上就是要贴着屏幕左边缘挂，所以这一页的标题不做
 * 正文那样的 16dp 缩进（见下面 [TransferPage] 里顶栏那一行的注释）。
 */
private val TITLE_LABEL_HEIGHT = 36.dp

/**
 * 插图最少要占这么高才画。
 *
 * 横屏这类竖向特别矮的窗口里，插图那一块只剩一百来 dp：图会被压成一条，
 * 挤在标题和按钮之间反而更乱。这时候宁可不画 —— 这一页的重点是下面那两颗按钮。
 */
private val ILLUSTRATION_MIN_HEIGHT = 220.dp

/**
 * 插图底部额外让出的空隙。
 *
 * 纯几何居中时插图的视觉重心略偏下，底部多留一点空，图整体会微微上移（约一半空隙），
 * 和上方标题、下方按钮之间的呼吸感更平衡。
 */
private val ILLUSTRATION_BOTTOM_GAP = 16.dp

/**
 * 传输页。
 *
 * 版式：左上角挂一张应用标签图当标题（[R.drawable.ic_app_label]，左边距 0），
 * 中间一张插图（竖直居中、水平撑满，底部再略留一点空隙），操作按钮贴底。
 *
 * 标题为什么不用 [ui.feice.mochi.navigation.MochiLargeTitleScaffold]：那个脚手架的大标题只收
 * `String`，画出来一定是文字；这一页要的是一条图片标签，只能自己搭这条顶栏。
 * 代价是没有了大标题的下拉吸附和滚动淡出 —— 这一页正文本来就不滚动（内容撑满一屏、
 * 按钮贴底），这两件事在这里都用不上；重新检查连接的入口仍然是右上角那颗刷新按钮。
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

    // 整页自己铺：顶栏（图片标签 + 刷新）自己画，正文占满余下的高度。
    // 状态栏和底部标签栏的留白也自己让出来 —— 这两段以前是 MochiLargeTitleScaffold 替我们加的。
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = MochiTabScaffoldDefaults.contentBottomPadding()),
    ) {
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
            MochiBarIconButton(onClick = onRefresh, contentKey = "transfer.refresh") {
                MochiLucideIcon("refresh-cw", contentDescription = "重新检查连接")
            }
        }

        // ---------- 正文 ----------
        // 外边和原来一致：左右 16dp（图片标题是唯一不缩进的东西），顶部隔一个段间距；
        // 底部留白上面已经让过了，这里不再重复。
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp)
                .padding(top = MochiListDefaults.SectionSpacing),
        ) {
            // 插图在标题和按钮之间的可用区域里竖直居中，按钮那一块固定在底边。
            // 竖向放不下（横屏这类矮窗口）时这一块会只剩一百来 dp，插图压成一条反而难看 —— 干脆不画。
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (maxHeight >= ILLUSTRATION_MIN_HEIGHT) {
                    // 正方形：正常情况下宽度说了算（水平撑满），矮屏上按高度收，绝不越过这块地。
                    // 底部留出一点空隙，让视觉重心略微上移（见 ILLUSTRATION_BOTTOM_GAP）。
                    val side = minOf(maxWidth, maxHeight - ILLUSTRATION_BOTTOM_GAP)
                    TransferIllustration(
                        Modifier
                            .padding(bottom = ILLUSTRATION_BOTTOM_GAP)
                            .size(side.coerceAtLeast(0.dp)),
                    )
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
                    MochiLucideIcon(if (hasActivity) "arrow-left-right" else "qr-code", size = 20.dp)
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
                        MochiLucideIcon("circle-question-mark", size = 20.dp)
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
                        MochiLucideIcon("settings", size = 20.dp)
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
 * 在可用区域里竖直居中，正常情况下水平撑满宽度；底部额外留一点空隙让视觉重心略上移。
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
