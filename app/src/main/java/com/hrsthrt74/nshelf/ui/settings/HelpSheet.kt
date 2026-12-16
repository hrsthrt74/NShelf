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

package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 「如何发送截图」帮助面板（传输面板取景框顶栏那颗「帮助」按钮打开的就是它）。
 *
 * 内容本体在 [HelpContent] 里，首页那颗「帮助」打开的帮助中心里、「如何发送截图？」那一条
 * 用的也是同一块内容，只是那里是目录里推出来的一页。
 */
@Composable
fun HelpSheet(
    sheet: MochiSheetState,
    /** 点「扫码连接」时要做什么：面板会先自己收起来，再把后续交给调用方 */
    onStartScan: () -> Unit,
) {
    MochiSheet(sheet) {
        MochiSheetHeader(
            modifier = Modifier.sheetContentWidth(),
            title = "如何发送截图",
            navigationIcon = {
                MochiBarIconButton(onClick = { sheet.hide() }) {
                    MochiLucideIcon("x", contentDescription = "关闭")
                }
            },
        )
        HelpContent(
            // 面板里是固定在顶栏下面、占满剩余高度的一块
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            // 收起本面板、走扫码那条路（WLAN / VPN 的判断由调用方的 requestScan 统一处理）
            sheet.hide()
            onStartScan()
        }
    }
}

/**
 * 「如何发送截图」的四张步骤卡片。
 *
 * 抽出来是因为它有两个宿主：传输面板的帮助面板（[HelpSheet]），以及帮助中心
 * （`HelpCenterSheet.kt`）里「如何发送截图？」那一条推进来的页面。
 * 两个宿主的滚动容器不一样（面板里要 `weight(1f)` 占满顶栏以下，帮助中心的页面里直接铺满整页），
 * 所以滚动、渐隐都留在这一块自己管，宿主只负责给一个 [modifier] 和一个底部留白。
 *
 * @param modifier 宿主要套在外层的尺寸约束
 * @param bottomPadding 底部留白：面板里要躲开底部手势条，帮助中心的页面里跟列表页一致
 * @param onStartScan 点第四步「扫码连接」
 */
@Composable
internal fun HelpContent(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 52.dp,
    onStartScan: () -> Unit,
) {
    // 和设置页一样自己滚一个 ScrollState：MochiSheetContent 内部自己 remember 的那个拿不到，
    // 上下渐隐就没法跟着滚动位置走
    val scroll = rememberScrollState()
    Box(modifier.mochiScrollFadeMask(scroll)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .sheetContentWidth()
                // 左右和设置页的卡片外边距一致
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {

            UploadStep(
                index = 1,
                title = "启动 Nintendo Switch",
                note = "也适用于 Lite 和 OLED 型号。\n不适用于 Nintendo Switch 2。",
            ) {
                StepIllustration(R.drawable.illus_help_console)
            }

            UploadStep(index = 2, title = "打开相册") {
                StepIllustration(R.drawable.illus_help_album)
            }

            UploadStep(index = 3, title = "发送到智能手机") {
                StepIllustration(R.drawable.illus_help_send)
            }

            // 第四步是「真的去扫那张码」，所以按钮不再单独挂在列表末尾，
            // 而是塞进这张卡片的底部，紧跟着说明走：看完就知道点哪儿。
            UploadStep(
                index = 4,
                title = "扫描第一张二维码",
                illustration = { StepIllustration(R.drawable.illus_help_scan) },
                footer = {
                    MochiButton(
                        onClick = onStartScan,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MochiLucideIcon("qr-code", size = 20.dp)
                        Text("扫码连接")
                    }
                },
            )
        }
    }
}

/**
 * 一张步骤卡片。
 *
 * 结构和截图一致：数字徽标钉在左上角，标题相对**卡片**居中（不是相对徽标右边那块），
 * 所以标题用一个铺满整行的 Box 居中，再给左右留出徽标的宽度，避免长标题压到数字上。
 */
@Composable
private fun UploadStep(
    index: Int,
    title: String,
    note: String? = null,
    /** 卡片最底下额外放的东西（比如第四步那颗「扫码连接」按钮） */
    footer: (@Composable () -> Unit)? = null,
    illustration: @Composable () -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    // 圆角、底色都用列表卡片那一套，和设置页的卡片并排看着是同一个体系
    val shape = remember { MochiRoundedRectangle(MochiListDefaults.SectionCorner) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MochiDefaults.groupedContainer())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(28.dp)
                    .clip(CircleShape)
                    // 深色主题下是白底黑字、浅色主题下是黑底白字：两个色都从配色里取，不用自己判断明暗
                    .background(scheme.onSurface),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = index.toString(),
                    style = MochiTheme.textStyles.subhead.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.surface,
                )
            }
            Box(
                modifier = Modifier
                    // 必须显式 align：Box 里没写 align 的子项按 contentAlignment（这里是 TopStart）
                    // 摆放，而标题这一块自己只有一行高（22dp），会贴着顶边站，
                    // 于是文字比 28dp 的圆球高出去三四个 dp。Centered 之后两边以同一条中线对齐；
                    // 标题换行变高时，圆球也跟着重新居中
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    // 左右各留出徽标的宽度 + 一点缝，标题永远居中且不会压到数字
                    .padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = title,
                    style = MochiTheme.textStyles.body.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        illustration()

        note?.let {
            // 水平居中：给满宽度 + textAlign.Center，多行时每一行各自居中，不是整块居中
            Text(
                text = "◆$it",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.Center),
                color = scheme.onSurfaceVariant,
            )
        }

        footer?.let {
            // 和插图之间留 16dp，卡片自身的 16dp 内边距负责到底边的距离，看起来和上方间距一致
            Spacer(Modifier.height(16.dp))
            it()
        }
    }
}

/** 插图的画布比例（导出的 1536×768，内容是居中的，四周的透明边就是设计留白） */
private const val IllustrationAspect = 2f

/**
 * 步骤插图。
 *
 * 四张图同宽同比例，所以四张卡片看起来是一样高的；[ContentScale.Fit] 保证任何卡片宽度下都不变形。
 */
@Composable
private fun StepIllustration(res: Int) {
    Image(
        painter = painterResource(res),
        contentDescription = null,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(IllustrationAspect),
        contentScale = ContentScale.Fit,
    )
}
