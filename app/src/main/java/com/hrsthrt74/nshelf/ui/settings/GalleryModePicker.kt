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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GalleryImageCache
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.decodeUri
import com.hrsthrt74.nshelf.ui.gallery.GRID_SIDE_PADDING
import com.hrsthrt74.nshelf.ui.gallery.GalleryShelf
import com.hrsthrt74.nshelf.ui.gallery.GameFilter
import com.hrsthrt74.nshelf.ui.gallery.OTHER_KEY
import com.hrsthrt74.nshelf.ui.gallery.SCREENSHOT_ASPECT
import com.hrsthrt74.nshelf.ui.gallery.SYSTEM_KEY
import com.hrsthrt74.nshelf.ui.gallery.galleryCorner
import com.hrsthrt74.nshelf.ui.gallery.galleryShelfHeight
import com.hrsthrt74.nshelf.ui.gallery.galleryShelfUnit
import com.hrsthrt74.nshelf.ui.gallery.gallerySpacing
import com.hrsthrt74.nshelf.ui.gallery.groupEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiMiniature
import ui.feice.mochi.basic.MochiSelectFrame
import ui.feice.mochi.basic.MochiSelectionCheck
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

/** 与 Mochi 引导页的主题选择器保持一致，框、标题和勾选点共同表示一个单选项。 */
@Composable
internal fun GalleryModePicker(
    shelfMode: Boolean,
    columns: Int,
    items: List<GalleryItem>,
    onChange: (Boolean) -> Unit,
) {
    val games = remember(items) { previewGames(items) }
    val photos = rememberPreviewPhotos(items, columns)
    Column(Modifier.fillMaxWidth()) {
        MochiListSectionHeader("图库模式")
        Row(
            // 平板上限制整组宽度，避免两张预览占满设置面板的高度。
            Modifier.align(Alignment.CenterHorizontally)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (shelf in listOf(true, false)) {
                val selected = shelfMode == shelf
                val select = { if (!selected) onChange(shelf) }
                Column(
                    modifier = Modifier.weight(1f).selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = select,
                        indication = null,
                        interactionSource = null,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MochiSelectFrame(
                        selected = selected,
                        onClick = select,
                        // 框本身保留按压反馈。读屏只聚焦外层单选项，跳过盒脊和内部控件。
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.15f).clearAndSetSemantics {},
                    ) {
                        GalleryModePreview(shelf, columns, games, photos)
                    }
                    Text(
                        text = if (shelf) "展示架" else "标准",
                        style = MochiTheme.textStyles.bodyLarge.emphasized(),
                        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
                    )
                    MochiSelectionCheck(selected)
                }
            }
        }
        MochiListSectionFooter(
            if (shelfMode) "左右滑动卡带盒，按游戏筛选照片和视频。"
            else "照片和视频平铺显示，可在菜单中按游戏筛选。",
        )
    }
}

/** 「全部」始终是列表第一项，右侧按图库顺序放游戏。没有可识别的游戏时才使用编号盒脊。 */
private fun previewGames(items: List<GalleryItem>): List<GameFilter> = buildList {
    add(GameFilter(null, "全部", items.size))
    val games = groupEntries(items).asSequence()
        .map { it.first }
        .filter { it.key != SYSTEM_KEY && it.key != OTHER_KEY && it.label.isNotBlank() }
        .take(4)
        .toList()
    addAll(games.ifEmpty { (1..3).map { GameFilter("preview-$it", "游戏$it", 0) } })
}

/** 近方形预览里，每增加一列，最多多露出两行 16:9 照片。 */
private fun previewCellCount(columns: Int) = 2 * columns * columns

/**
 * 两张卡片共用同一组缩略图，只读取预览范围内的照片。已有的图库缓存直接用，
 * 其余按卡片尺寸在后台采样，避免用小图覆盖图库里的大图。离开设置页即释放预览状态。
 */
@Composable
internal fun rememberPreviewPhotos(items: List<GalleryItem>, columns: Int): List<State<ImageBitmap?>> {
    val resolver = LocalContext.current.contentResolver
    val targetPx = with(LocalDensity.current) { (180.dp / columns).roundToPx() }
    val uris = remember(items, columns) {
        items.asSequence().filterNot { it.isVideo }.take(previewCellCount(columns)).map { it.uri }.toList()
    }
    return uris.map { uri ->
        // 按 URI 保存状态，新增或删除照片后，其他格子不会短暂显示上一个位置的图。
        key(uri) {
            produceState(remember { GalleryImageCache.get(uri) }, targetPx) {
                if ((value?.width ?: 0) < targetPx) {
                    // 刚删除或不再可读的媒体保留底色，不影响其余照片。
                    value = withContext(Dispatchers.IO) {
                        runCatching { decodeUri(resolver, uri, targetPx)?.asImageBitmap() }.getOrNull()
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryModePreview(
    shelf: Boolean,
    columns: Int,
    games: List<GameFilter>,
    photos: List<State<ImageBitmap?>>,
) {
    // 使用独立的不透明卡片底色。浅色用亮面，深色用抬高一档的灰面，玻璃面板下也不会透出页面底色。
    val colors = MochiTheme.colorScheme
    val background = if (colors.isDark) colors.surfaceContainerHigh else colors.surfaceContainerLowest
    BoxWithConstraints(Modifier.fillMaxSize().background(background)) {
        // 按同一份 360dp 宽的布局缩放，窄屏和分屏下保留相同的盒脊数量和照片比例。
        val previewWidth = 360.dp
        MochiMiniature(scale = maxWidth / previewWidth) {
            Column(
                Modifier.fillMaxSize().padding(top = GRID_SIDE_PADDING),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (shelf) {
                    // 与图库一样把选中的「全部」停在水平中心，左边留空，右边按真实间距排盒。
                    // 禁用翻页，整块预览只响应模式选择，也不会打开游戏盒去下载封面。
                    val unit = galleryShelfUnit(previewWidth)
                    GalleryShelf(
                        games = games,
                        activeKey = null,
                        onSelect = {},
                        onScrollingChange = {},
                        enabled = false,
                        unit = unit,
                        modifier = Modifier.fillMaxWidth().height(galleryShelfHeight(unit)),
                    )
                }
                val spacing = Arrangement.spacedBy(gallerySpacing(columns))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(horizontal = GRID_SIDE_PADDING),
                    horizontalArrangement = spacing,
                    verticalArrangement = spacing,
                    userScrollEnabled = false,
                ) {
                    // 空库、照片不足或正在解码时只留底色。iOS 浅色主题的普通格子底色
                    // 和分组背景相同，用低透明度前景色保证明暗主题下都看得清网格。
                    items(previewCellCount(columns)) { index ->
                        Box(
                            Modifier.aspectRatio(SCREENSHOT_ASPECT)
                                .clip(MochiRoundedRectangle(galleryCorner(columns)))
                                .background(MochiTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                        ) {
                            photos.getOrNull(index)?.value?.let { image ->
                                Image(
                                    bitmap = image,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
