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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 形变时的两层快照。
 *
 * 列数切换不再「每格各自插值」——那样十来个框会同时平移 + 缩放，中途互相穿模，
 * 眼睛没有落点。改成两层叠着画：
 *
 * - 旧布局一层（[From]）：位置和尺寸跟着手势一起收，到交班点之后淡出
 * - 新布局一层（[To]）：按新列数分行分列，宽高从「旧列宽」连续收到「新列宽」，
 *   所以最右边那一列是**从屏幕外顺势挤进来**的，而不是凭空出现
 *
 * 两层的横向几何完全共享（同一个列宽、同一个间距），所以看起来是「整块网格在收窄」，
 * 只有一个统一的运动，不是一堆元素各飞各的。换行造成的纵向错位不插值，交给交叉淡入淡出。
 */
enum class MorphLayer {
    /**
     * 旧布局那一份。只在形变过程中与 [MorphLayer.To] 同时存在；
     * 这时它不参与预览转场（否则同一个来源 key 会注册两次，见 GalleryPage）
     */
    From,

    /** 新布局那一份，只在形变过程中存在 */
    To,

    /**
     * 静止态：画面上只有这一层，几何就是当前列数的真实布局。
     * 单独列出来是因为这时它要正常参与预览转场，不能按「旧层」处理
     */
    Solo,
}

/**
 * 会「变形」的网格。
 *
 * 同时算两套布局（[fromColumns] 的、[toColumns] 的），但**不再对每个格子插值坐标**：
 * 两层的格子只按「列宽 / 间距 / 行高」这一组共享参数摆放，于是每个格子只做「跟着列宽收缩」
 * 这一个运动；换行导致的纵向跳位由「透明交叉」吃掉，眼睛不会被单个框带走。
 *
 * ## 为什么不用 LazyVerticalGrid
 *
 * 它的列数是离散参数，一变就整块重新布局，没法表达两档之间的中间状态。这里用普通 [Layout]
 * + [verticalScroll]，自己按滚动位置只组合视口附近的行，保留懒加载。
 *
 * ## 分段（按软件分组）
 *
 * 给 [sectionStarts] 就表示这些下标各自起一段，每段前面多留一行标题的位置。
 * 注意标题**不是**这里组合的：网格会把「段首那一格」量成**整行宽 + 一行标题的高度**，
 * 标题由调用方画在那一格的顶部（见 GalleryPage 里 GalleryCell 的 header 参数）。
 *
 * 这样安排是为了组合结构：网格里的每一格必须是「同一个 key + 同一种调用」，
 * Compose 才能在滚动导致下标整体前移时按 key 把已有的块搬过去。一旦在格子和标题之间
 * 插一层 `when` / 分支，搬家就失效 —— 整窗格子会被丢掉重建，滑起来就是一片闪。
 *
 * @param progress 原始手势进度：0 = 完全是 [fromColumns] 的布局，1 = 完全是 [toColumns] 的布局。
 *   用 lambda 传：它在测量阶段才读，所以手指拖动时只触发重排、不触发重组。
 * @param sectionStarts 每一段的第一个 item 下标（升序，第一个必须是 0）。空 = 不分段
 * @param headerHeight 段首那一格上方要多留的高度（也就是标题占的高度），不分段时忽略
 * @param topContent 放在顶部留白里的整行内容。它跟网格共用纵向滚动，但不参与双指形变。
 * @param gridOpacity 仅作用于图片层。切换游戏时展示架保持清晰，沿用形变图层控制透明度。
 * @param spacing 按列数取格子间距：列越多格子越小、间距也该跟着收紧，两套布局各算各的
 * @param onCenterShift 形变以「视口中心那一项」为锚，内容从中心往两侧收放。切换完成后
 *   滚动位置要挪同样的像素数，不然内容会弹回按旧行高算出来的位置 —— 这里把那个量报给调用方，
 *   由它在提交列数的那一瞬间加进滚动位置（见 GalleryPage）
 * @param itemContent 一格的内容。[layer] 是这一格属于哪一层；[imageWidth] 是这一格图片此刻的宽度，
 *   段首那一格被量成了整行宽，图片要靠它把自己的宽度收回去
 */
@Composable
fun MorphingGrid(
    itemCount: Int,
    fromColumns: Int,
    toColumns: Int,
    progress: () -> Float,
    scrollState: ScrollState,
    contentPadding: PaddingValues,
    spacing: (columns: Int) -> Dp,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
    sectionStarts: List<Int> = emptyList(),
    headerHeight: Dp = 0.dp,
    onCenterShift: (Int) -> Unit = {},
    gridOpacity: () -> Float = { 1f },
    topContent: (@Composable () -> Unit)? = null,
    itemContent: @Composable (index: Int, layer: MorphLayer, imageWidth: () -> Dp) -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val padStart = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
    val padEnd = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
    val padTop = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottom = with(density) { contentPadding.calculateBottomPadding().toPx() }
    // 两套布局各自的间距（dp → px）
    val fromSpacePx = with(density) { spacing(fromColumns).toPx() }
    val toSpacePx = with(density) { spacing(toColumns).toPx() }
    // 标题行高：两套布局一样，所以形变时标题只平移、不会被拉伸
    val headerPx = with(density) { headerHeight.toPx() }
    // 没给高度就当没分段：免得给段首多留一块空白、标题却没画
    val sections = if (headerPx > 0f) sectionStarts else emptyList()

    // 用 BoxWithConstraints 拿到真实可用宽度/高度：组合阶段也要算格子高度，
    // 才知道该虚拟化哪几行（拿屏幕宽度估会在分屏/平板上算错）
    BoxWithConstraints(modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val viewportPx = with(density) { maxHeight.toPx() }

        // 两套布局在组合阶段就算出来：虚拟化要靠每一格的 y 反查下标，
        // 而分段之后 y 不再是「行号 × 行高」，必须按段累加
        val from = remember(
            fromColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom,
            fromSpacePx, aspectRatio, sections, headerPx,
        ) {
            layoutFor(
                fromColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom,
                fromSpacePx, aspectRatio, sections, headerPx,
            )
        }
        val to = remember(
            toColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom,
            toSpacePx, aspectRatio, sections, headerPx,
        ) {
            layoutFor(
                toColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom,
                toSpacePx, aspectRatio, sections, headerPx,
            )
        }

        // 两层共用的几何：只跟「列宽 / 间距 / 行高」有关，和行列划分无关
        val geometry = remember(
            from, to, padStart, padEnd, padTop, padBottom,
            fromSpacePx, toSpacePx, aspectRatio, headerPx,
        ) {
            GridGeometry(
                padStart, padEnd, padTop, padBottom,
                fromSpacePx, toSpacePx, aspectRatio, headerPx, from, to,
            )
        }

        // 新层要等进度离开 0 才建。旧层则**一直留在组合树里**，哪怕已经完全透明 ——
        // 如果它跟着淡出被撤掉，提交那一刻（p 从 1 掉回 0）就得把一整窗格子重新组合：
        // 缩略图虽然能从缓存同步拿回来，但格子的状态、转场来源的登记全要重做一遍，
        // 表现就是「动画播完，网格又重载了一次，几张图闪一下」。
        // 透明时 Compose 本来就跳过绘制，留着几乎不花钱
        val showTo by remember { derivedStateOf { easedMorphProgress(progress()) > LAYER_VISIBLE_EPS } }

        // 两套布局的行高取大的那个来估可见行数，宁可多组合一点也不要漏
        val rowEstimate = max(from.rowHeight, to.rowHeight).coerceAtLeast(1f)
        // 滚动位置按「行」取整再触发重组：滚动时不会每个像素都重组一遍
        val firstRow by remember(rowEstimate) {
            derivedStateOf { (scrollState.value / rowEstimate).toInt() }
        }
        val scrollTop = firstRow * rowEstimate

        // 两层同时在场时 overscan 收一半：总组合量（= 两层之和）和只有一层时持平
        val overscanRows = if (showTo) 1 else OVERSCAN_ROWS
        val overscanPx = max(from.cellHeight, to.cellHeight) * overscanRows

        // ---------- 以视口中心为锚 ----------
        // 行高一变，第 n 行的 y 就跟着挪 n × 行高差：滚到第 50 行再切列数，内容会整体窜出
        // 好几屏，"滚得越多、竖直方向飞得越凶"就是这么来的。所以摆放时给整层加一个统一偏移，
        // 让「屏幕中心那一项」原地不动，内容从中心往两侧收放 —— 看起来才像在原地缩放。
        // 锚点从「视口顶部那一项」平滑过渡到「视口中心那一项」：
        // 停在顶部（scroll = 0）时必须以顶部为锚，否则补偿量会把 scroll 顶离 0 ——
        // 用户明明一下都没滚，切完却多出一截滚动，看着像自己动了。
        // 滚过半个视口之后才完全按中心算，中间这段线性混过去，不会在某个位置突然换锚
        val halfViewport = (viewportPx / 2f).coerceAtLeast(1f)
        val anchorY = scrollTop + halfViewport * (scrollTop / halfViewport).coerceIn(0f, 1f)
        val centerIndex = remember(from, anchorY, itemCount) {
            if (itemCount <= 0) {
                0
            } else {
                lowerBound(from.itemY, anchorY).coerceIn(0, itemCount - 1)
            }
        }
        val centerRowFrom = from.itemRowOrdinal.getOrElse(centerIndex) { 0 }
        val centerRowTo = to.itemRowOrdinal.getOrElse(centerIndex) { 0 }
        // 提交时滚动位置要挪的量：同一个锚点在两套布局里的 y 之差
        val centerShift = (centerRowTo * to.rowHeight - centerRowFrom * from.rowHeight).roundToInt()
        // 报给页面：提交列数那一瞬间把它加进滚动位置，内容才不会弹回去
        SideEffect { onCenterShift(centerShift) }

        // 可见范围要以「锚点在屏幕上的位置」为准来分配上下，不能以锚点为中心取对称的一段：
        // 停在顶部时锚点就在屏幕最上面，对称着取半屏等于只覆盖了上半屏，下半屏的格子
        // 根本没组合 —— 表现就是「屏幕最底下那几张图消失了」。
        // 锚点在屏幕上的 y = anchorY - scrollTop；它上面只需要 overscan，下面要覆盖到屏幕底
        val anchorScreenY = anchorY - scrollTop
        val spanAbove = anchorScreenY + overscanPx
        val spanBelow = viewportPx - anchorScreenY + overscanPx
        val fromRange = aroundAnchor(
            from.itemY,
            from.itemY.getOrElse(centerIndex) { 0f },
            spanAbove,
            spanBelow,
            itemCount,
        )
        val toRange = aroundAnchor(
            to.itemY,
            to.itemY.getOrElse(centerIndex) { 0f },
            spanAbove,
            spanBelow,
            itemCount,
        )

        // 段首那一格被量成整行宽，图片要靠它把自己的宽度收回去。
        // 两层共用同一份列宽（旧的那层也在跟着手指收，不然手一动画面半点反应都没有），
        // 所以一个 lambda 就够
        val imageWidth: () -> Dp = {
            with(density) {
                lerp(from.cellWidth, to.cellWidth, easedMorphProgress(progress())).toDp()
            }
        }

        // 横屏时列宽增大，整个图库可能高达几十万像素，无法编码进 Constraints。
        // 两层只测量视口和预加载区。scrollTop 按行取整，底部多留一行覆盖行内滚动。
        val layerTop = (scrollTop - overscanPx).roundToInt().coerceAtLeast(0)
        val layerHeight = (viewportPx + 2 * overscanPx + rowEstimate).roundToInt()
        Layout(
            content = {
                // 外层只负责把两个「层容器」撑到同一块画布上；摆放格子是每层自己的事。
                // 这样层的透明度才能整层作用一次，而不是每格一个离屏图层。
                // 旧层无条件留在树里（见上面 showTo 的说明），所以这里没有 if
                key(MORPH_FROM_KEY) {
                    MorphLayerContent(
                        layer = if (showTo) MorphLayer.From else MorphLayer.Solo,
                        range = fromRange,
                        layout = from,
                        geometry = geometry,
                        progress = progress,
                        alpha = { fromAlpha(progress()) * gridOpacity() },
                        imageWidth = imageWidth,
                        centerRowFrom = centerRowFrom,
                        centerRowTo = centerRowTo,
                        layerTop = layerTop,
                        itemContent = itemContent,
                    )
                }
                if (showTo) {
                    key(MORPH_TO_KEY) {
                        MorphLayerContent(
                            // 一直是「新布局那一份」：p 到 1 之后旧层虽然还在树里，
                            // 但已经完全透明，画面上只有它 —— 转场来源照常登记
                            layer = MorphLayer.To,
                            range = toRange,
                            layout = to,
                            geometry = geometry,
                            progress = progress,
                            alpha = { toAlpha(progress()) * gridOpacity() },
                            imageWidth = imageWidth,
                            centerRowFrom = centerRowFrom,
                            centerRowTo = centerRowTo,
                            layerTop = layerTop,
                            itemContent = itemContent,
                        )
                    }
                }
                // 独立于两层快照，缩放时只保留一份展示架及其横向滚动位置。
                if (topContent != null) Box { topContent() }
            },
            // 不要加 fillMaxHeight：内容比屏幕矮时填充会把内容竖直居中，
            // 网格得从顶部开始排。内容比屏幕高时滚动容器自己会被约束到视口高度
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            // 滚动范围取两套里大的那个，**不跟着形变收缩**：一缩，verticalScroll 立刻把
            // 当前滚动值 clamp 上去，深处的那一屏会被整块推出可视范围 ——
            // 表现就是「滚得越深，新布局越看不见」。收缩留到提交之后再发生
            val totalHeight = max(from.totalHeight, to.totalHeight).roundToInt().coerceAtLeast(0)
            val placed = measurables.mapIndexed { index, child ->
                // 最后一个子项只占调用方已经预留的顶部高度，网格的坐标和滚动范围不变。
                val height = if (topContent != null && index == measurables.lastIndex) {
                    padTop.roundToInt()
                } else layerHeight
                child.measure(Constraints.fixed(width, height))
            }
            layout(width, totalHeight) {
                // 外层保留完整滚动高度，展示架始终位于内容顶部。
                placed.forEachIndexed { index, child ->
                    val isShelf = topContent != null && index == placed.lastIndex
                    child.place(0, if (isShelf) 0 else layerTop)
                }
            }
        }
    }
}

/**
 * 一层快照：把范围内每一格量成此刻该有的尺寸，摆到此刻该在的位置。
 *
 * 坐标只由「共享几何 + 这一层的行列划分」决定：
 *
 * ```
 * x = padStart + 列号 × (列宽 + 间距)
 * y = padTop + 段首数 × 标题高 + 全局行号 × (行高 + 间距)
 * ```
 *
 * 列宽 / 行高 / 间距都按进度插值，所以这一层在形变中会连续收放；
 * 行号来自自己那套划分，所以两层对「第 n 张在第几行」的答案不同 —— 这个错位不插值，
 * 由交叉淡入淡出盖住（真去插值就是每个框各飞各的，正是要避免的那件事）。
 */
@Composable
private fun MorphLayerContent(
    layerTop: Int,
    layer: MorphLayer,
    range: IntRange,
    layout: GridLayout,
    geometry: GridGeometry,
    progress: () -> Float,
    alpha: () -> Float,
    imageWidth: () -> Dp,
    /** 锚点（屏幕中心那一项）在旧布局里的全局行号 */
    centerRowFrom: Int,
    /** 锚点在新布局里的全局行号。两层用它把竖直累积位移抵掉，锚点才原地不动 */
    centerRowTo: Int,
    itemContent: @Composable (index: Int, layer: MorphLayer, imageWidth: () -> Dp) -> Unit,
) {
    Layout(
        content = {
            // 每格都是「同一个 key + 同一种调用」：滚动让下标整体前移时，
            // Compose 能按 key 把已有的那几块搬过去，而不是把后面全部丢掉重建。
            // 重建的代价不只是重排：格子里的 remember 会一起没掉，缩略图退回占位，滑起来就闪
            for (index in range) {
                key(index) { itemContent(index, layer, imageWidth) }
            }
        },
        // 只调这一层的透明度，不做整层模糊：整层糊会把格子的圆角、底色、间距一起糊开，
        // 看着像整页失焦。两套快照就是纯淡入淡出
        modifier = Modifier.graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) },
    ) { measurables, constraints ->
        val p = easedMorphProgress(progress())
        // 旧的那层要跟着手指一起收：手一捏画面立刻有反应，不然要等到交班点才动，像卡住了。
        // 新的那层在交班点之前整层透明，收缩也看不见，就干脆冻在原尺寸 —— 省掉每帧
        // 白测二十几个格子，交班那一刻再从「旧列宽」一路收到目标列宽
        val frozen = layer == MorphLayer.To && handoverAlpha(p) <= 0f
        val cellWidth = geometry.cellWidth(p, frozen)
        val cellHeight = geometry.cellHeight(p, frozen)
        val width = constraints.maxWidth

        // 整层的竖直偏移：把「锚点行号 × 行高」那一段累积位移抵消掉，屏幕中心那一项原地不动。
        // 只有新层用新行号算；旧层和静止态都用旧行号，否则 p=0（手刚搭上去、还没动）时
        // 偏移量就已经不为 0，画面会先跳一下
        val rowHeightNow = cellHeight + geometry.space(p, frozen)
        val anchorRow = if (layer == MorphLayer.To) centerRowTo else centerRowFrom
        val layerOffset = centerRowFrom * geometry.from.rowHeight - anchorRow * rowHeightNow

        // 段首那一格量成整行宽，标题才能横跨整行
        val rowWidth = (width - geometry.padStart - geometry.padEnd).coerceAtLeast(1f)

        val placeables = measurables.mapIndexed { offset, measurable ->
            val index = range.first + offset
            val isStart = layout.sectionStartMask.getOrElse(index) { false }
            index to measurable.measure(
                if (isStart) {
                    Constraints.fixed(
                        rowWidth.roundToInt().coerceAtLeast(1),
                        (cellHeight + geometry.headerPx).roundToInt().coerceAtLeast(1),
                    )
                } else {
                    Constraints.fixed(
                        cellWidth.roundToInt().coerceAtLeast(1),
                        cellHeight.roundToInt().coerceAtLeast(1),
                    )
                },
            )
        }

        // 高度取外层给的那一块（整层同高），自己不再缩：不然两层的高度会对不上
        layout(width, constraints.maxHeight) {
            placeables.forEach { (index, placeable) ->
                val isStart = layout.sectionStartMask.getOrElse(index) { false }
                val x = if (isStart) geometry.padStart else geometry.itemX(layout, index, p, frozen)
                val y = geometry.itemTop(layout, index, p, frozen) + layerOffset
                // 从图库全局坐标换算到当前图层，抵消外层放置时的偏移。
                placeable.place(x.roundToInt(), y.roundToInt() - layerTop)
            }
        }
    }
}

/**
 * 两层共享的几何。
 *
 * 只有「列宽 / 间距 / 行高 / 内边距」这些和列数有关、但和「哪一格排在哪」无关的量；
 * 行列划分留在各自的 [GridLayout] 里。分开之后，两层的 x / y 公式完全一样，
 * 只是喂进去的行列号不同 —— 视觉上才是「同一块网格在收窄」，而不是两组独立运动。
 */
private class GridGeometry(
    val padStart: Float,
    val padEnd: Float,
    val padTop: Float,
    val padBottom: Float,
    val fromSpace: Float,
    val toSpace: Float,
    val aspect: Float,
    val headerPx: Float,
    val from: GridLayout,
    val to: GridLayout,
) {
    /**
     * 此刻的格子宽度：从旧列宽连续收到新列宽。
     *
     * [frozen] = true 时恒等于旧列宽 —— 给「已经建好但还没显现」的那一层用：
     * 它整层透明，收缩也看不见，每帧重测二十几个格子是白花的
     */
    fun cellWidth(p: Float, frozen: Boolean): Float =
        if (frozen) from.cellWidth else lerp(from.cellWidth, to.cellWidth, p)

    /** 此刻的格子高度。跟着宽度走、保持宽高比，否则图片会被拉长压扁 */
    fun cellHeight(p: Float, frozen: Boolean): Float = cellWidth(p, frozen) / aspect

    /** 此刻的格子间距：列越多收得越紧 */
    fun space(p: Float, frozen: Boolean): Float =
        if (frozen) fromSpace else lerp(fromSpace, toSpace, p)

    /** 某一格的左边缘 */
    fun itemX(layout: GridLayout, index: Int, p: Float, frozen: Boolean): Float =
        padStart + layout.itemCol[index] * (cellWidth(p, frozen) + space(p, frozen))

    /**
     * 某一格的上边缘。
     *
     * 段首那一格要多留一行标题的高度，但图片本身得从标题下面开始 ——
     * 所以这里先按「含标题行」算出格子的位置，再把标题那一段减掉，得到图片块的顶边
     */
    fun itemTop(layout: GridLayout, index: Int, p: Float, frozen: Boolean): Float {
        val base = padTop +
            layout.itemHeaderCount[index] * headerPx +
            layout.itemRowOrdinal[index] * (cellHeight(p, frozen) + space(p, frozen))
        return if (layout.sectionStartMask.getOrElse(index) { false }) base - headerPx else base
    }
}

/**
 * 一套列数下的全部坐标（全像素，布局阶段用）。
 *
 * 有分段时 y 不是「行号 × 行高」连成的等差数列：每段前面多一行标题，所以干脆把
 * 每一格的行列号都预先算好（下标就是 item 下标，跨段也不会算错），
 * 摆放时按此刻的列宽实时套公式，虚拟化则对 [itemY] 做二分查找。
 */
private class GridLayout(
    val cellWidth: Float,
    val cellHeight: Float,
    val rowHeight: Float,
    /** 第 i 个格子的 x（含左侧内边距），只用于虚拟化时的粗略估算 */
    val itemX: FloatArray,
    /** 第 i 个格子的 y（含顶部内边距，并且已经把段首的标题行算进去），二分用 */
    val itemY: FloatArray,
    /** 第 i 个格子在本套布局里的列号（0 起） */
    val itemCol: IntArray,
    /** 第 i 个格子在本套布局里的「全局行号」：跨段连续累计，段首的标题行不算一行 */
    val itemRowOrdinal: IntArray,
    /** 第 i 个格子上面压着几行段首标题（含自己这一段） */
    val itemHeaderCount: IntArray,
    /** 哪些下标是段首（对应那一格要多留一行标题的高度）；不分段时全是 false */
    val sectionStartMask: BooleanArray,
    val totalHeight: Float,
)

/**
 * 算一套布局：格子尺寸、每一格的行列号与位置、总高度。
 *
 * 不分段时退化成原来的「行 × 列」公式（结果和以前逐像素一致），
 * 分段时按「标题行 + 若干行格子」一段一段往下累加。
 */
private fun layoutFor(
    columns: Int,
    itemCount: Int,
    width: Float,
    padStart: Float,
    padEnd: Float,
    padTop: Float,
    padBottom: Float,
    spacing: Float,
    aspectRatio: Float,
    sectionStarts: List<Int>,
    headerHeight: Float,
): GridLayout {
    val usable = (width - padStart - padEnd - spacing * (columns - 1)).coerceAtLeast(1f)
    val cellWidth = usable / columns
    val cellHeight = cellWidth / aspectRatio
    val rowHeight = cellHeight + spacing
    val itemX = FloatArray(itemCount)
    val itemY = FloatArray(itemCount)
    val itemCol = IntArray(itemCount)
    val itemRowOrdinal = IntArray(itemCount)
    val itemHeaderCount = IntArray(itemCount)
    val mask = BooleanArray(itemCount)

    // 不分段：一格一格按行列铺，和以前的算法完全一样
    if (sectionStarts.isEmpty()) {
        for (i in 0 until itemCount) {
            val col = i % columns
            val row = i / columns
            itemCol[i] = col
            itemRowOrdinal[i] = row
            itemX[i] = padStart + col * (cellWidth + spacing)
            itemY[i] = padTop + row * rowHeight
        }
        val rows = if (itemCount <= 0) 0 else ceil(itemCount / columns.toFloat()).toInt()
        val contentHeight = if (rows == 0) 0f else rows * rowHeight - spacing
        return GridLayout(
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            rowHeight = rowHeight,
            itemX = itemX,
            itemY = itemY,
            itemCol = itemCol,
            itemRowOrdinal = itemRowOrdinal,
            itemHeaderCount = itemHeaderCount,
            sectionStartMask = mask,
            totalHeight = padTop + padBottom + contentHeight,
        )
    }

    // 分段：从顶部开始，一段 = 一行标题 + 这一段的若干行格子。
    // 行号跨段连续累计（rowBase），因为 y 的累加也是连续的 —— 少算一个标题行就会整段错位
    var y = padTop
    var rowBase = 0
    for (s in sectionStarts.indices) {
        // 先留出标题那一行，再摆这一段的格子
        y += headerHeight
        val start = sectionStarts[s]
        val end = sectionStarts.getOrNull(s + 1) ?: itemCount
        val count = (end - start).coerceAtLeast(0)
        if (start in 0 until itemCount) mask[start] = true
        for (k in 0 until count) {
            val index = start + k
            if (index !in 0 until itemCount) break
            itemCol[index] = k % columns
            itemRowOrdinal[index] = rowBase + k / columns
            // 这一格上面压着 s + 1 行标题（第 0 段就是自己这一行）
            itemHeaderCount[index] = s + 1
            itemX[index] = padStart + itemCol[index] * (cellWidth + spacing)
            itemY[index] = y + (k / columns) * rowHeight
        }
        val rows = ceil(count / columns.toFloat()).toInt()
        if (count > 0) y += rows * rowHeight
        rowBase += rows
    }
    // 最后一行下面不该有间距：减掉一份行距（每行的高度里都含间距）
    val contentBottom = if (itemCount > 0) y - spacing else y
    return GridLayout(
        cellWidth = cellWidth,
        cellHeight = cellHeight,
        rowHeight = rowHeight,
        itemX = itemX,
        itemY = itemY,
        itemCol = itemCol,
        itemRowOrdinal = itemRowOrdinal,
        itemHeaderCount = itemHeaderCount,
        sectionStartMask = mask,
        totalHeight = contentBottom.coerceAtLeast(padTop) + padBottom,
    )
}

/**
 * 某一层此刻要组合的下标范围：以 [anchorContent] 那一项为基准，向上覆盖 [above]、向下覆盖 [below]。
 *
 * 为什么不直接拿 scrollTop 去查两套 y：加了锚点偏移之后，同一块屏幕区域在两层各自的
 * 「内容坐标」里不是同一个位置；而两层的锚点项是对齐到同一屏幕位置的，所以以锚点为基准、
 * 按它在屏幕上的位置分配上下，两层的可见格子才真的对得上屏幕。
 */
private fun aroundAnchor(
    y: FloatArray,
    anchorContent: Float,
    above: Float,
    below: Float,
    itemCount: Int,
): IntRange {
    if (itemCount <= 0) return IntRange.EMPTY
    val start = lowerBound(y, anchorContent - above).coerceIn(0, itemCount)
    val end = upperBound(y, anchorContent + below).coerceIn(0, itemCount)
    return start until end
}

/** 第一个 y >= target 的下标；[y] 必须单调不减（每段的 y 都比上一段大）。 */
private fun lowerBound(y: FloatArray, target: Float): Int {
    var lo = 0
    var hi = y.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (y[mid] < target) lo = mid + 1 else hi = mid
    }
    return lo
}

/** 第一个 y > target 的下标（也就是可见范围内最后一个格子之后那一个）。 */
private fun upperBound(y: FloatArray, target: Float): Int {
    var lo = 0
    var hi = y.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (y[mid] <= target) lo = mid + 1 else hi = mid
    }
    return lo
}

/** 视口上下各多组合几行，快速滑动时不会露白。 */
private const val OVERSCAN_ROWS = 2

/** 一层淡到这么淡（约 1%）就整层撤掉，不再组合、不再绘制。 */
private const val LAYER_VISIBLE_EPS = 0.01f

/** 两个层容器在组合里的稳定标识，形变中反复出现 / 消失也不会把另一层的东西搬错。 */
private const val MORPH_FROM_KEY = "gallery-morph-from"
private const val MORPH_TO_KEY = "gallery-morph-to"

/**
 * 原始手势进度 → 画面上真正用的几何进度。
 *
 * 0→1 段保持线性：捏合手势本身已经是「对数倍率」（见 GalleryPage 的 PINCH_STEP），
 * 再把曲线压成先快后慢，会让「手指刚动一点、格子就缩掉一大截」，反而不好跟手。
 * 1 以上是「橡皮筋」：手指继续掰，格子还能再走一点点就顶住 —— 不然越过分界点画面直接冻住。
 */
internal fun easedMorphProgress(raw: Float): Float {
    val eased = when {
        raw <= 0f -> 0f
        raw <= 1f -> raw
        else -> 1f + ((raw - 1f) * OVERSHOOT_RATE).coerceAtMost(OVERSHOOT_MAX)
    }
    return eased.coerceIn(0f, 1f + OVERSHOOT_MAX)
}

/**
 * 两套快照交班的起点。
 *
 * 进度到这里之前，画面**完全是**旧快照：手指一动先看到的是「整块在收窄」，而不是立刻
 * 开始溶解 —— 太快交叉会让人分不清是「变了列数」还是「画面闪了一下」。
 * 之后到 1 的这段才做淡入淡出，收尾正好落在到位那一刻。
 */
private const val HANDOVER_START = 0.45f

/**
 * 交班进度：把 [HANDOVER_START]→1 这段重新铺成 0→1，再过一次 smoothstep。
 *
 * smoothstep 让两端更平、中间更陡：刚开始交叉时新快照长得很慢（几乎看不出叠影），
 * 过半之后才迅速接管，看起来是「旧的退开、新的到位」而不是两套各半透明地叠在一起。
 */
private fun handoverAlpha(p: Float): Float =
    smoothStep((p - HANDOVER_START) / (1f - HANDOVER_START))

/** 旧那一层的可见度：交班之前恒为 1，之后淡到 0。 */
private fun fromAlpha(raw: Float): Float = 1f - handoverAlpha(easedMorphProgress(raw))

/** 新那一层的可见度：交班之前恒为 0（整层不显示），之后升到 1。 */
private fun toAlpha(raw: Float): Float = handoverAlpha(easedMorphProgress(raw))

/** smoothstep：0 处导数为 0，0.5 处最陡，1 处导数又回到 0。 */
private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/**
 * 越过一档之后还能多掰出来的比例（橡皮筋）。
 *
 * 用手指多出来的进度乘 [OVERSHOOT_RATE] 再封顶 [OVERSHOOT_MAX]：
 * 表现就是「再掰一点它还动，掰太多就顶住」，不会越过分界点直接冻住。
 */
private const val OVERSHOOT_RATE = 0.15f

/** 最多再多走这么一点（相对一次切换的幅度）。0.025 只是让收尾不发死，几乎看不出来。 */
private const val OVERSHOOT_MAX = 0.025f
