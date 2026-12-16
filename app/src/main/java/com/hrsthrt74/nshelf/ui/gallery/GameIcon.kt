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

package com.hrsthrt74.nshelf.ui.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GameIconLoader
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.MochiTheme

/**
 * 一款游戏的方形小图标（筛选菜单里用的那种）。
 *
 * 图标是联网拿的（见 [GameIconLoader]），所以这里一定是「先占位、加载完再出现」。
 *
 * 例外是系统 applet：它们没有可下的图标，走 [AppletIcons] 那张表，画 mochi 的图标顶上。
 *
 * 占位画成一块**看得见的灰底方块**而不是透明空白 —— 透明的空位在菜单里看起来
 * 就跟「这一项本来就没有图标」一样，用户会以为是功能坏了。
 *
 * 圆角用 22%：Switch 的图标本身就是圆角方形，再套一层小圆角刚好贴合，
 * 不会露出截图那种硬直角。
 */
@Composable
fun GameIcon(
    titleId: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    /**
     * 圆角占边长的比例。筛选菜单里的小图标沿用 22% 贴合 Switch 图标本身；
     * 信息面板那张大封面想方一点，传更小的值即可，互不影响。
     */
    cornerRatio: Float = 0.22f,
    /** 可选的加载占位内容，居中显示在封面内。菜单和分组标题沿用静态灰底。 */
    loadingContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(size * cornerRatio)

    // 系统 applet（HOME 菜单、相册、系统设置……）：没有游戏图标可下，
    // 先用 mochi 的图标顶上。不联网、不用等，直接画一个浅色圆角块 + 居中一个图标
    AppletIcons.iconName(titleId)?.let { iconName ->
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            MochiLucideIcon(
                name = iconName,
                // 比底板小一圈，四周留白，看着才像个图标而不是贴满的色块
                size = size * 0.6f,
                tint = MochiTheme.colorScheme.onSurfaceVariant,
                // 下面一般就有名字，读屏读文字即可
                contentDescription = null,
            )
        }
        return
    }

    // 同一个 title id 的图标只加载一次；titleId 变了 remember(key) 会自动重来。
    // 初值同步取内存缓存：分组标题、筛选菜单会随滚动反复组合，缓存命中时不该先闪一帧灰底
    var bitmap by remember(titleId) { mutableStateOf(GameIconLoader.cached(titleId)) }
    // 加载中和加载失败时都没有位图，单独记录请求是否还在进行，避免离线时一直转圈。
    var loading by remember(titleId) { mutableStateOf(bitmap == null) }

    LaunchedEffect(titleId) {
        // 内存里已经有就不用再走一遍（重建时最常见的情况）
        if (bitmap != null) return@LaunchedEffect
        bitmap = GameIconLoader.load(context, titleId)
        loading = false
    }

    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
        return
    }

    // 加载中 / 拉不到：同尺寸的浅色底块，菜单行的文字位置不会因此错开
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) loadingContent?.invoke()
    }
}
