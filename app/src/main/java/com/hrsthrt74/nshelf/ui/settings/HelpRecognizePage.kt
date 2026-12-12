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
 * 帮助中心 →「关于截图识别」单独推出来的一页。
 *
 * 结构是四张卡，按用户关心的顺序排：
 *
 * 1. 「在本机完成」单独置顶一张卡 —— 用户最容易误会的是「应用把截图传上去认图了」，
 *    这句必须第一个读到，混在说明正文里就白写了。
 * 2. 游戏名这一路：识别原理 + 名字从哪来 + 覆盖范围 + 名字的语言，四条 ◆ 竖排。
 * 3. 图标与出处：图标怎么来 + 数据是谁给的 + 国行适用范围，三条 ◆ 竖排。
 *    （2 和 3 分开是因为前面讲「名字」、后面讲「能不能信」，各自成组；
 *    再往下拆就太碎了 —— 每条只有一句话，单独一张卡会像四张便签。）
 *
 * 卡片容器和正文样式都来自 `HelpCommon.kt` 的 [HelpNoteCard] / [HelpNote] / [HelpBody]，
 * 和「无法发送截图」「关于其他分类」两页共用一套 —— 帮助文案的排版只定义一次。
 * 4. 「想帮助改进？点我加群」单独一行 —— 它是个动作（复制群号 + 打开加群短链），
 *    和上面的说明不是同类，共用 [joinQQGroup]。
 *
 * 内容工程细节（capture id 是 title id 的 AES 加密、名单来自 TitleDB、图标来自社区 CDN）
 * 都留在 `data/CaptureId.kt`、`data/GameCatalog.kt`、`data/GameIconLoader.kt` 的注释里，
 * 这一页只讲用户能看见的那一层。名字那条顺带写清设置里的开关位置，
 * 免得用户看完还得自己翻「设置 → 图库」去找。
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

        // 第二张卡：游戏名这一路。四条从「怎么认出来的」一路讲到「认不出的时候会怎样」，
        // 半句话都不涉及图标，自成一组
        HelpNoteCard {
            HelpNote("本应用通过截图的文件名来实现自动识别截图。")
            HelpNote("游戏名来自应用内置的名单，不联网也能显示。")
            // 紧跟名单那条：先说有什么，再说它盖不住谁 —— 免得「内置名单」被当成全覆盖
            HelpNote("可能会有无法覆盖全部游戏的情况（如较新发布的游戏、体验版游戏、未在港、日、美区发行的游戏等）。")
            // 语言单独一条：想换名字语言的人会照着这一条去找设置，混在名单那条里容易被跳过
            HelpNote("游戏名内置了繁中、日语、英语三种语言。受数据源限制，可能部分游戏不会显示中文名。可在【设置 - 图库】更改显示语言。")
        }

        // 第三张卡：图标与出处。图标怎么来的、数据是谁给的、哪些机型还没顾上 ——
        // 这三条都在回答「这东西靠不靠谱」，和上面讲名字的四条不是一件事
        HelpNoteCard {
            HelpNote("游戏图标在运行时按需下载。受使用的 API 限制，可能只会获取到英文版封面。")
            // 数据来源夹在图标和国行之间：上面几条说的名字、图标「从哪来」，这里交代「是谁给的」，
            // 也顺带解释了为什么会有上面那些缺漏 —— 数据不是任天堂官方接口发的
            HelpNote("游戏名和图标来自社区项目 TitleDB、nlib 等公开数据源，不是任天堂官方提供。")
            // 收尾的适用范围：国行机器的截图识别目前还没顾上，放最末，不打断上面的正常说明
            HelpNote("对于腾讯 Nintendo Switch（国行）的截图识别可能尚不完善。")
        }

        // 第三张卡：反馈入口。文案自带「想帮助改进？」的引导，不用再挂小标题
        SettingsSection(title = null) {
            MochiListRow(
                title = "想帮助改进？点我加群",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
        }
    }
}
