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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme

/**
 * 帮助中心各篇说明共用的文本卡片。
 *
 * 抽出来的理由：这三页原先各写一份 `SettingsSection { Column(padding) { Text } }`，
 * padding、间距、字号都是复制粘贴的，改样式得改三遍，还容易改漏一处。
 *
 * ## 正文样式：字号降一档，颜色不降
 *
 * 列表行的标题用的是 `body`（17sp、onSurface）。帮助正文原先也用它，
 * 结果说明文字和上方的条目名一样重，读起来像另一条列表 —— 卡片里所有字都在喊。
 * 所以字号换成 `subhead`（15sp）。
 *
 * 颜色试过 `onSurfaceVariant`（就是列表副标题、分组 footer 那种灰），但成段的说明
 * 不是一两行的副标题：整段压低明度之后对比度不够，读三五行的正文明显费眼、发灰。
 * 次要色只适合点到为止的短句，大段文本还是 `onSurface` 最舒服 ——
 * 层次交给字号和行距去做，颜色不必再让一步。
 */

/** 帮助卡片里的条目间距。比原先的 10dp 再松一点，多条并排时不至于挤成一团。 */
private val NoteSpacing = 14.dp

/** 「◆」独占的那一列宽度。比字符本身宽一点，方块和正文之间自然留出缝。 */
private val BulletColumn = 20.dp

/**
 * 帮助正文的行高。
 *
 * subhead 默认 20sp，那是给列表副标题（一两行）定的；帮助文案常有两三行，
 * 按 20sp 排下来上下两行贴得太近。放到 24sp 只是松一口气，字号不动。
 */
private val HelpLineHeight = 24.sp

/**
 * 帮助正文的统一样式：subhead（15sp）+ 正文色（onSurface）+ 放宽的行高。
 *
 * 所有帮助正文都从这里取，改样式只改这一个函数。
 */
@Composable
private fun helpBodyStyle() = MochiTheme.textStyles.subhead.copy(lineHeight = HelpLineHeight)

/**
 * 一张帮助卡片：分组容器 + 内边距 + 条目间距。
 *
 * @param footer 卡片下方的灰色说明，null = 不占位
 * @param content 卡片里的内容，一般几条 [HelpNote]，也可以整块自定义（如插图 + 正文）
 */
@Composable
internal fun HelpNoteCard(
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    SettingsSection(title = null, footer = footer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(NoteSpacing),
            content = content,
        )
    }
}

/**
 * 一条带「◆」的说明。
 *
 * 方块不跟在正文第一个字后面，而是**独占前面一列**：正文折行时第二行起仍对齐到
 * 文字列，不会缩到方块底下。所以用 [Row] + 固定宽度的符号列，而不是拼进字符串。
 */
@Composable
internal fun HelpNote(text: String) {
    val style = helpBodyStyle()
    val color = MochiTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth()) {
        // 方块和正文同字号同色：它只是分段记号，不是强调
        Text(
            text = "◆",
            style = style,
            color = color,
            modifier = Modifier.width(BulletColumn),
        )
        Text(
            text = text,
            style = style,
            color = color,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 不带记号的一段正文。
 *
 * 给「单独一句话」的卡片用（如截图识别页置顶那句隐私说明），
 * 也给别人自绘的卡片（如「其他」分类页的插图卡）统一正文样式。
 */
@Composable
internal fun HelpBody(text: String, color: Color = MochiTheme.colorScheme.onSurface) {
    Text(
        text = text,
        style = helpBodyStyle(),
        color = color,
    )
}
