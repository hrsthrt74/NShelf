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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.MochiNavDefaults
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 帮助中心面板：首页（传输页）那颗「帮助」按钮打开的就是它。
 *
 * 目录和快捷入口共用同一个导航栈，从任一入口打开文章都能直接返回目录。
 * 传输面板（扫码取景框）里那颗「帮助」不归它管：那条路继续打开 [HelpSheet]，
 * 只讲「如何发送截图」那四步，因为在扫码界面里要的是马上能照做的步骤，不是一份目录。
 *
 * @param onStartScan 「如何发送截图」第四步「扫码连接」要做的事；面板会先自己收起来
 */
@Composable
fun HelpCenterSheet(
    sheet: MochiSheetState,
    onStartScan: () -> Unit,
    onOpenGallerySettings: () -> Unit,
) {
    // 面板每次关掉都换一份新的导航器：下次打开从目录页开始，而不是停在上次看的那一页。
    // 和设置面板用同一个办法（key(session) 把导航器连同整块内容重建），比在原栈上 pop 省事。
    var session by rememberSaveable { mutableIntStateOf(0) }
    key(session) {
        val nav = rememberMochiNavigator(HelpTopic.Root.name)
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
                // 系统可能恢复旧版保存的路由。无法匹配时仍能回到帮助目录。
                val topic = HelpTopic.entries.firstOrNull { it.name == route } ?: HelpTopic.Root
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(surface),
                ) {
                    HelpCenterHeader(
                        topic = topic,
                        onLeading = { if (nav.canPop) nav.pop() else sheet.hide() },
                    )
                    when (topic) {
                        HelpTopic.Root -> HelpCenterMenu(nav)
                        HelpTopic.Models -> SupportedModelsPage()

                        // 四步发送流程。这里的「扫码连接」要先收起本面板，
                        // 再走和首页那颗主按钮相同的 requestScan（WLAN / VPN 前置判断都在那边）
                        HelpTopic.HowToSend -> HelpContent(
                            modifier = Modifier.fillMaxSize(),
                            bottomPadding = 24.dp,
                            onStartScan = {
                                sheet.hide()
                                onStartScan()
                            },
                        )

                        HelpTopic.UploadTrouble -> UploadTroublePage()
                        HelpTopic.OtherCategory -> OtherCategoryPage()
                        HelpTopic.Recognize -> RecognizePage()
                        HelpTopic.Covers -> GameCoversPage()
                        HelpTopic.Location -> SaveLocationPage()
                        HelpTopic.Uninstall -> UninstallPage {
                            sheet.hide()
                            onOpenGallerySettings()
                        }
                        HelpTopic.Restore -> RestoreMediaPage()
                        HelpTopic.Uploads -> MediaPrivacyPage()
                        HelpTopic.Permissions -> PermissionsHelpPage()
                        HelpTopic.Feedback -> FeedbackPage()
                    }
                }
            }
        }
    }
}

/**
 * 枚举名用作导航键，文案可以独立修改。目录显示完整问题，长问题在顶栏用短标题，
 * 给返回按钮和大字号留出空间。Root 只用于面板首页，不放进任何分组。
 */
private enum class HelpTopic(val title: String, val header: String = title.removeSuffix("？")) {
    Root("帮助"),
    Models("支持的 Switch 机型"),
    HowToSend("如何发送截图？"),
    UploadTrouble("无法发送截图？"),
    OtherCategory("关于「其他」分类"),
    Recognize("关于截图识别"),
    Covers("为什么部分游戏没有封面？", "游戏封面"),
    Location("截图和视频保存在哪里？", "保存位置"),
    Uninstall("卸载应用后截图还在吗？", "卸载后保留的文件"),
    Restore("删除图片后如何恢复？", "恢复已删除的图片"),
    Uploads("我的截图会被上传吗？", "截图隐私"),
    Permissions("为什么需要这些权限？", "权限说明"),
    Feedback("反馈问题"),
}

/**
 * 面板顶栏：目录页左边是「关闭」，子页是「返回」，标题跟着路由换。
 *
 * 和设置面板一样把按钮挂在同一个 navId 上、用 contentKey 区分图标 ——
 * 推入 / 返回时按钮就地变形，位置和玻璃底都不会跳。
 */
@Composable
private fun HelpCenterHeader(topic: HelpTopic, onLeading: () -> Unit) {
    val root = topic == HelpTopic.Root
    val icon = if (root) "x" else "chevron-left"
    MochiSheetHeader(
        modifier = Modifier.sheetContentWidth(),
        title = topic.header,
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

/** 快捷入口只做直达。完整目录仍保留相同条目，方便按分类查找。 */
@Composable
private fun HelpCenterMenu(nav: MochiNavigator) {
    SettingsPageColumn {
        SettingsSection(title = "常见问题") {
            Row(Modifier.fillMaxWidth()) {
                HelpShortcut("qr-code", "如何连接") { nav.push(HelpTopic.HowToSend.name) }
                HelpShortcut("folder-open", "保存位置") { nav.push(HelpTopic.Location.name) }
                HelpShortcut("message-circle", "反馈问题") { nav.push(HelpTopic.Feedback.name) }
            }
        }
        HelpSection(nav, "传输", HelpTopic.Models, HelpTopic.HowToSend, HelpTopic.UploadTrouble)
        HelpSection(nav, "图库", HelpTopic.OtherCategory, HelpTopic.Recognize, HelpTopic.Covers)
        HelpSection(nav, "存储", HelpTopic.Location, HelpTopic.Uninstall, HelpTopic.Restore)
        HelpSection(nav, "隐私", HelpTopic.Uploads, HelpTopic.Permissions)
        HelpSection(nav, "支持", HelpTopic.Feedback)
    }
}

/** 三列等宽，整块都可点。图标不单独朗读，读屏只报下方的操作名。 */
@Composable
private fun RowScope.HelpShortcut(icon: String, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MochiLucideIcon(icon, size = 26.dp, tint = MochiTheme.colorScheme.primary)
        Text(
            text = label,
            style = MochiTheme.textStyles.subhead.copy(textAlign = TextAlign.Center),
            color = MochiTheme.colorScheme.onSurface,
        )
    }
}

/** 每个问题独占一行，让分组卡片统一处理分隔线与点击反馈。 */
@Composable
private fun HelpSection(nav: MochiNavigator, title: String, vararg topics: HelpTopic) {
    SettingsSection(title = title) {
        topics.forEach { topic ->
            MochiListRow(
                title = topic.title,
                onClick = { nav.push(topic.name) },
                chevron = true,
            )
        }
    }
}
