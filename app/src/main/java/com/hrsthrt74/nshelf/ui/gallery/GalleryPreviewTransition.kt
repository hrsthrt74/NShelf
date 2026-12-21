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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import me.saket.telephoto.ExperimentalTelephotoApi
import me.saket.telephoto.zoomable.Viewport
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.spatial.CoordinateSpace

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
internal class GalleryPreviewSource(val radius: Dp, val thumbnail: () -> ImageBitmap?) {
    var coordinates: LayoutCoordinates? = null
}

/**
 * 只变换当前页的媒体，背景和工具栏留在原地。Telephoto 仍负责手势，转场只读取它的结果，
 * 不把缩放写回手势状态。这样从任意位置开始侧滑再取消，都能回到原来的放大细节。
 */
@OptIn(ExperimentalTelephotoApi::class)
internal fun Modifier.previewImageTransition(
    source: () -> GalleryPreviewSource?,
    zoom: ZoomableState?,
    expansion: () -> Float,
    back: () -> Float,
    fade: () -> Float,
    drag: () -> Float,
    dragProgress: () -> Float,
): Modifier = graphicsLayer {
    // 静止时也要限制在本页，防止放大后横滑时图像越过分页边缘。
    clip = true
    val open = expansion()
    val swipe = back()
    val pull = dragProgress()
    val p = open * (1f - 0.16f * swipe)
    val previewScale = 1f - 0.04f * pull
    translationY = drag() * p
    if (size.isEmpty() || (p == 1f && pull == 0f)) return@graphicsLayer

    val cell = source()
    // 用未裁切的格子尺寸，屏幕边缘只露半张时也不会压扁。
    val viewport = Rect(Offset.Zero, size)
    val target = cell?.coordinates?.takeIf { it.isAttached }
        ?.let { Rect(it.positionInRoot(), it.size.toSize()) }
        ?.takeIf { !it.isEmpty && it.overlaps(viewport) }

    // 必须拿到屏幕外那部分像素的位置。只用视口内的矩形会把放大后的局部当成整张图缩回去。
    val image = zoom?.coordinateSystem?.run {
        contentBounds(clipToViewport = false).rectIn(CoordinateSpace.Viewport)
    }?.takeUnless { it.isEmpty } ?: run {
        // 视频封面可能被系统补成方图，按播放器比例计算。图片首帧还没测量时沿用缩略图比例。
        val bitmap = cell?.thumbnail()
        val aspect = when {
            zoom == null -> DEFAULT_VIDEO_ASPECT
            bitmap != null -> bitmap.width.toFloat() / bitmap.height
            target != null -> target.width / target.height
            else -> size.width / size.height
        }
        val width = minOf(size.width, size.height * aspect)
        val fit = Size(width, width / aspect)
        Rect(viewport.center - fit.center, fit)
    }

    // 翻到屏幕外的格子时没有可用落点。仍在原处淡出，同时把放大的细节缩回居中的整图。
    val bounds = target ?: run {
        alpha = fade()
        // 单张图片可直接调透明度，避免离屏缓冲区按屏幕尺寸截掉放大后超出的内容。
        if (zoom != null) compositingStrategy = CompositingStrategy.ModulateAlpha
        val fit = image.size * minOf(size.width / image.width, size.height / image.height)
        Rect(viewport.center - fit.center, fit)
    }

    // 格子端以整图居中 Crop，预览端保留用户的缩放和平移。按同一进度插值整图和可见窗口，
    // 即便拖到了最边上，图像的四条边也始终能覆盖窗口，收尾时恰好与缩略图重合。
    val cellScale = maxOf(bounds.width / image.width, bounds.height / image.height)
    val scale = lerp(cellScale, previewScale, p)
    scaleX = scale
    scaleY = scale
    // 图层默认绕视口中心缩放，落在格子时需要额外抵消图像相对视口的偏移。
    val pan = image.center - viewport.center
    val shift = (bounds.center - viewport.center - pan * cellScale) * (1f - p)
    translationX = shift.x
    translationY += shift.y

    if (p < 1f || pull > 0f) {
        // 裁切先于图层变换。起点是整图中心对应格子的区域，终点是放大后实际可见的区域。
        // 两端的倍率不同，按预览端在当前倍率中的占比插值，让屏幕上的窗口与整图同步缩放。
        val cropSize = bounds.size / cellScale
        val crop = Rect(image.center - cropSize.center, cropSize)
        val visible = image.intersect(viewport)
        val window = lerp(crop, visible, p * previewScale / scale)
        // 侧滑只改变一小段位置，但圆角走完整的手势进度。提交后从松手时的半径继续，取消则原路还原。
        val rounding = 1f - open.coerceIn(0f, 1f) * (1f - maxOf(swipe, pull))
        val radius = CornerRadius((cell?.radius ?: galleryCorner(1)).toPx() * rounding / scale)
        shape = GenericShape { _, _ -> addRoundRect(RoundRect(window, radius)) }
    }
}
