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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiDefaults

/**
 * 帮助中心面板：首页（传输页）那颗「帮助」按钮打开的就是它。
 *
 * 原先这几条散在「设置 → 关于 → 帮助」分组里，现在整体搬到这里，关于页只留应用信息和
 * 支持作者那一类东西。目录页是「帮助」两个字的入口，条目按「传输」「图库」两组摆，
 * 点一条在面板内部推一页进去，
 * 顶栏的关闭就地变成返回，退到目录页再关面板 —— 和设置面板是同一套「目录 + 二级页」。
 *
 * 传输面板（扫码取景框）里那颗「帮助」不归它管：那条路继续打开 [HelpSheet]，
 * 只讲「如何发送截图」那四步，因为在扫码界面里要的是马上能照做的步骤，不是一份目录。
 *
 * @param onStartScan 「如何发送截图」第四步「扫码连接」要做的事；面板会先自己收起来
 */
@Composable
fun HelpCenterSheet(
    sheet: MochiSheetState,
    onStartScan: () -> Unit,
) {
    // 面板每次关掉都换一份新的导航器：下次打开从目录页开始，而不是停在上次看的那一页。
    // 和设置面板用同一个办法（key(session) 把导航器连同整块内容重建），比在原栈上 pop 省事。
    var session by rememberSaveable { mutableIntStateOf(0) }
    key(session) {
        val nav = rememberMochiNavigator(HelpCenterRoute.Root)
        MochiSheet(
            sheet,
            // 返回键 / 右滑在子页时先退页，退回目录页才由 MochiSheet 关面板
            navigator = nav,
            onDismiss = { session++ },
        ) {
            // 每一页都自己铺一层面板底色：侧推途中下一页从右边进来，
            // 不铺就会透出下面那一页的卡片
            val surface = MochiDefaults.sheetBackground()
            MochiNavHost(
                nav,
                spec = MochiNavDefaults.spec(pushBackdrop = surface),
            ) { route ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(surface),
                ) {
                    HelpCenterHeader(
                        route = route,
                        onLeading = { if (nav.canPop) nav.pop() else sheet.hide() },
                    )
                    when (route) {
                        // 四步发送流程。这里的「扫码连接」要先收起本面板，
                        // 再走和首页那颗主按钮相同的 requestScan（WLAN / VPN 前置判断都在那边）
                        HelpCenterRoute.HowToSend -> HelpContent(
                            modifier = Modifier.fillMaxSize(),
                            bottomPadding = 24.dp,
                            onStartScan = {
                                sheet.hide()
                                onStartScan()
                            },
                        )

                        HelpCenterRoute.UploadTrouble -> UploadTroublePage()
                        HelpCenterRoute.OtherCategory -> OtherCategoryPage()
                        HelpCenterRoute.Recognize -> RecognizePage()

                        // 剩下的就是目录页
                        else -> HelpCenterMenu(nav)
                    }
                }
            }
        }
    }
}

/** 面板内的路由。根页是分两组排的帮助目录，其余是点进去的二级页。 */
private object HelpCenterRoute {
    const val Root = "help"

    // —— 传输 ——
    /** 扫码发送截图的标准流程 */
    const val HowToSend = "help/how-to-send"
    /** 发送走不通时的排查页 */
    const val UploadTrouble = "help/upload-trouble"

    // —— 图库 ——
    /** 图库里「其他」分组是什么 */
    const val OtherCategory = "help/other-category"
    /** 截图是怎么被认成哪款游戏的 */
    const val Recognize = "help/recognize"
}

/**
 * 面板顶栏：目录页左边是「关闭」，子页是「返回」，标题跟着路由换。
 *
 * 和设置面板一样把按钮挂在同一个 navId 上、用 contentKey 区分图标 ——
 * 推入 / 返回时按钮就地变形，位置和玻璃底都不会跳。
 */
@Composable
private fun HelpCenterHeader(route: String, onLeading: () -> Unit) {
    val root = route == HelpCenterRoute.Root
    val icon = if (root) "x" else "chevron-left"
    MochiSheetHeader(
        modifier = Modifier.sheetContentWidth(),
        title = when (route) {
            HelpCenterRoute.HowToSend -> "如何发送截图"
            HelpCenterRoute.UploadTrouble -> "无法发送截图"
            HelpCenterRoute.OtherCategory -> "关于「其他」分类"
            HelpCenterRoute.Recognize -> "关于截图识别"
            else -> "帮助"
        },
        navigationIcon = {
            MochiBarIconButton(
                onClick = onLeading,
                navId = "helpCenter.leading",
                contentKey = icon,
            ) {
                MochiLucideIcon(icon, contentDescription = if (root) "关闭" else "返回")
            }
        },
    )
}

/**
 * 目录页：四条帮助，按「传输」「图库」两组摆。
 *
 * 这张卡片原先是从「关于」整块搬过来的，那时三行不带小标题 —— 条目少，一眼扫完，
 * 加标题只是多一层噪音。加到四条之后正好能一分为二：前两条讲「怎么把截图传进来」，
 * 后两条讲「传进来之后图库里看到的那些名字、图标和分组是怎么来的」。两组各两行，
 * 每行都还在一屏之内，不用滚。
 *
 * 组内顺序沿用原来的逻辑：先讲正常流程，再讲走不通 / 看不懂的情况。
 */
@Composable
private fun HelpCenterMenu(nav: MochiNavigator) {
    SettingsPageColumn {
        // 传输：从 Switch 到手机这条路上会遇到的事
        SettingsSection(title = "传输") {
            MochiListRow(
                title = "如何发送截图？",
                onClick = { nav.push(HelpCenterRoute.HowToSend) },
                chevron = true,
            )
            MochiListRow(
                title = "无法发送截图？",
                onClick = { nav.push(HelpCenterRoute.UploadTrouble) },
                chevron = true,
            )
        }

        // 图库：传进来之后，应用是怎么看懂这些文件的
        SettingsSection(title = "图库") {
            MochiListRow(
                title = "关于「其他」分类",
                onClick = { nav.push(HelpCenterRoute.OtherCategory) },
                chevron = true,
            )
            MochiListRow(
                title = "关于截图识别",
                onClick = { nav.push(HelpCenterRoute.Recognize) },
                chevron = true,
            )
        }
    }
}
