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

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import ui.feice.mochi.list.MochiListRow

/**
 * 设置 → 关于 →「无法发送截图？」单独推出来的一页。
 *
 * 和「如何发送截图」是并列的帮助条目：那一页讲标准流程，这一页讲流程走不通时的排查。
 * 内容是两条排查方向，末尾「点我反馈」和关于页里「QQ 交流群」是同一个动作
 * （复制群号 + 打开加群短链），共用 `SettingsAboutPage.kt` 里的 [joinQQGroup]。
 */
@Composable
internal fun UploadTroublePage() {
    val context = LocalContext.current

    SettingsPageColumn {
        // 排查条目：一张卡片里竖着排两条，每条的「◆」独占前面一列，正文折行仍对齐
        // （卡片样式见 HelpCommon.kt，和另外两页的帮助文案共用一套）
        HelpNoteCard {
            HelpNote("部分软件设有限制。如《Tomodachi Life 朋友收集 梦想生活》的截图。")
            HelpNote("是否有影响 WLAN 的功能正在运行（如热点、加速器等）？")
        }

        // 反馈入口：单独一行，文案自带「还是不行？」的引导，不用再挂小标题
        SettingsSection(title = null) {
            MochiListRow(
                title = "还是不行？点我反馈",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
        }
    }
}
