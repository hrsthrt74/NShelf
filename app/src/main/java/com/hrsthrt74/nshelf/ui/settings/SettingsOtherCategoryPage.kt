/*
 * NShelf - A personal shelf app for Android.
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 设置 → 关于 →「关于「其他」分类」单独推出来的一页。
 *
 * 它和「如何发送截图」是两条并列的帮助条目，不是那四步里的最后一步：
 * 前者讲怎么把截图传进App，这一页讲图库顶栏那个看不出归属的分组是什么。
 * 所以内容自己占一页，顶栏标题由设置外壳按路由给（见 SettingsHeader）。
 *
 * 卡片沿用设置页的分组容器和圆角，和图库里那张弹窗用同一张插图；
 * 单色矢量染主题主色，深浅色模式都不会留下一块白。
 */
@Composable
internal fun OtherCategoryPage() {
    SettingsPageColumn {
        // 不带小标题：顶栏已经写了「关于『其他』分类」，卡片里再写一遍是重复
        SettingsSection(title = null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(remember { MochiRoundedRectangle(MochiListDefaults.SectionCorner) })
                    .background(MochiDefaults.groupedContainer())
                    .padding(16.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.illus_other_titles),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(MochiTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        // 源图 256×128，按 2:1 铺满卡片宽度，不会被裁切
                        .aspectRatio(2f),
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "无法识别的软件、部分系统软件，以及体验版游戏等会在此显示。",
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
