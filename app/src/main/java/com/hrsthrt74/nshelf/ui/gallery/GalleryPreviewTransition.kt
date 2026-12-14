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

import android.net.Uri
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp

/** 网格和预览共用的页码。只保存页码，旋转或进程恢复后不沿用旧窗口的坐标。 */
internal class GalleryPreviewState(initialIndex: Int = -1) {
    var index by mutableIntStateOf(initialIndex)

    // 只保留网格中仍在组合的格子。坐标由布局更新，转场时按当前 URI 查询，无需随滚动重组。
    val sources = mutableMapOf<Uri, GalleryPreviewSource>()

    companion object {
        val Saver = Saver<GalleryPreviewState, Int>(save = { it.index }, restore = { GalleryPreviewState(it) })
    }
}

/** 保留布局坐标的引用，等绘制时再读位置，滚动和横竖屏切换后都能对准图片。 */
internal class GalleryPreviewSource(val radius: Dp, val isVideo: Boolean, val thumbnail: () -> ImageBitmap?) {
    var coordinates: LayoutCoordinates? = null
}

/**
 * 只变换居中显示媒体的图层，背景和工具栏留在原地。进度允许略微超过 1，让弹簧自然回落。
 * 网格按 Crop 裁切，预览按 Fit 居中，两端都等比缩放，靠逐渐打开的裁剪框露出完整画面。
 */
internal fun Modifier.previewImageTransition(
    source: () -> GalleryPreviewSource?,
    progress: () -> Float,
    fade: () -> Float,
    drag: () -> Float,
    dragScale: () -> Float,
): Modifier = graphicsLayer {
    val p = progress()
    // 拖动关闭时，从手指松开处直接飞回格子，位移和缩放共用一条弹簧。
    translationY = drag() * p
    // 跟手缩放始终以画面中心为轴，不改变转场进度，避免下滑时图片横向偏向来源格子。
    val previewScale = dragScale()
    scaleX = previewScale
    scaleY = previewScale
    if (p == 1f || size.isEmpty()) return@graphicsLayer

    val cell = source()
    val coordinates = cell?.coordinates
    // 图库和预览都铺满导航根节点。用未裁切的格子尺寸，屏幕边缘只露半张时也不会压扁。
    val bounds = coordinates?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }
    if (bounds == null || bounds.isEmpty || !bounds.overlaps(Rect(0f, 0f, size.width, size.height))) {
        // 横滑到网格可见范围外，或布局还未恢复时，原地淡出入，避免缩回上一张的位置。
        alpha = fade()
        return@graphicsLayer
    }

    val bitmap = cell.thumbnail()
    // 系统可能把录像首帧补成方图，播放器和格子都会裁掉补边，不能用封面的宽高比推算视频尺寸。
    val aspect = when {
        cell.isVideo -> DEFAULT_VIDEO_ASPECT
        bitmap != null -> bitmap.width.toFloat() / bitmap.height
        else -> bounds.width / bounds.height
    }
    val fitWidth = minOf(size.width, size.height * aspect)
    val fitHeight = fitWidth / aspect
    val startScale = maxOf(bounds.width / fitWidth, bounds.height / fitHeight)
    // 松手后以拖动时的大小为起点，落回格子时精确恢复缩略图的尺寸。
    val scale = lerp(startScale, previewScale, p)
    scaleX = scale
    scaleY = scale
    translationX = (bounds.center.x - size.width / 2f) * (1f - p)
    translationY += (bounds.center.y - size.height / 2f) * (1f - p)

    if (p < 1f) {
        // 裁剪在图层缩放前执行，起点需要除以缩放倍率，保证首帧的尺寸、圆角和格子一致。
        // 先贴着图片边缘展开圆角，最后一段放开到整个视口，兼顾放大看细节时直接返回的情况。
        val reveal = ((p - 0.85f) / 0.15f).coerceIn(0f, 1f)
        val window = Size(
            lerp(lerp(bounds.width / startScale, fitWidth, p), size.width, reveal),
            lerp(lerp(bounds.height / startScale, fitHeight, p), size.height, reveal),
        )
        val radius = CornerRadius(cell.radius.toPx() * (1f - p) / scale)
        shape = GenericShape { viewport, _ ->
            val left = (viewport.width - window.width) / 2f
            val top = (viewport.height - window.height) / 2f
            addRoundRect(RoundRect(Rect(left, top, left + window.width, top + window.height), radius))
        }
        clip = true
    }
}
