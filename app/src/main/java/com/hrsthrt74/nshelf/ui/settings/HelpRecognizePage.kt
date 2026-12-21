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
 * 说明截图如何在本机识别、游戏名单的来源及覆盖范围。
 * 国行机型可以传输文件，但识别结果仍可能不完整，需单独说明。
 */
@Composable
internal fun RecognizePage() {
    val context = LocalContext.current

    SettingsPageColumn {
        // 第一张卡：只讲隐私，一句话。
        // 这条比任何一条说明都重要 —— 看不出「截图上不上传」的用户不会往下读。
        // 同样挂 ◆：分成两张卡之后如果只有它没记号，会像漏了一笔；下面三条的记号也就没了参照
        HelpNoteCard {
            HelpNote("识别全程在本机完成，截图不会上传到任何服务器。")
        }

        // 第二张卡：说明游戏名的识别方式、覆盖范围和语言设置。
        HelpNoteCard {
            HelpNote("本应用通过截图的文件名来实现自动识别截图。")
            HelpNote("游戏名来自应用内置的名单，不联网也能显示。")
            // 紧跟名单那条：先说有什么，再说它盖不住谁 —— 免得「内置名单」被当成全覆盖
            HelpNote("可能会有无法覆盖全部游戏的情况（如较新发布的游戏、体验版游戏、未在港、日、美区发行的游戏等）。")
            // 语言单独一条：想换名字语言的人会照着这一条去找设置，混在名单那条里容易被跳过
            HelpNote("游戏名内置了繁中、日语、英语三种语言。受数据源限制，可能部分游戏不会显示中文名。可在【设置 - 图库】更改显示语言。")
        }

        // 名单的来源和机型限制放在一起，便于用户排查游戏名缺失的原因。
        HelpNoteCard {
            HelpNote("游戏名来自 TitleDB 等社区公开数据源，并非由任天堂官方提供。")
            HelpNote("对于腾讯 Nintendo Switch（国行）的截图识别可能尚不完善。")
        }

        // 反馈入口。文案自带「想帮助改进？」的引导，不用再挂小标题
        SettingsSection(title = null) {
            MochiListRow(
                title = "想帮助改进？点我加群",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
        }
    }
}
