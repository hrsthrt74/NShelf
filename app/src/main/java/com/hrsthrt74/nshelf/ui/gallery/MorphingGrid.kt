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

package com.hrsthrt74.nshelf.ui.gallery

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 会「变形」的网格。
 *
 * 不按列数重排，而是同时算两套布局：第 i 个格子在 [fromColumns] 列里的位置尺寸、
 * 在 [toColumns] 列里的位置尺寸，然后按 [progress]（0→1）线性插值。
 * 于是每个框都在连续地平移 + 缩放，中间不会出现「整块重排」的跳变。
 *
 * 为什么不用 LazyVerticalGrid：它的列数是离散参数，一变就整块重新布局，
 * 没法表达两档之间的中间状态。这里用普通 [Layout] + [verticalScroll]，
 * 自己按滚动位置只组合视口附近的行，保留懒加载。
 *
 * ## 分段（按软件分组）
 *
 * 给 [sectionStarts] 就表示这些下标各自起一段，每段前面多留一行标题的位置。
 * 注意标题**不是**这里组合的：网格会把「段首那一格」量成**整行宽 + 一行标题的高度**，
 * 标题由调用方画在那一格的顶部（见 GalleryPage 里 GalleryCell 的 header 参数），
 * 图片部分自己收回 [itemContent] 给出的格子宽度。
 *
 * 这样安排是为了组合结构：网格里的每一格必须是「同一个 key + 同一种调用」，
 * Compose 才能在滚动导致下标整体前移时按 key 把已有的块搬过去。
 * 一旦在格子和标题之间插一层 `when` / 分支，搬家就失效 —— 整窗格子会被丢掉重建，
 * 格子里的 remember（缩略图）跟着没掉，滑起来就是一片闪。
 *
 * @param progress 原始手势进度：0 = 完全是 [fromColumns] 的布局，1 = 完全是 [toColumns] 的布局。
 *   用 lambda 传：它在测量阶段才读，所以手指拖动时只触发重排、不触发重组。
 *   传进来的应该是「手感上的进度」，曲线由这里统一处理，页面那边不用管
 * @param sectionStarts 每一段的第一个 item 下标（升序，第一个必须是 0）。
 *   空 = 不分段，行为和以前完全一样
 * @param headerHeight 段首那一格上方要多留的高度（也就是标题占的高度），不分段时忽略
 * @param spacing 按列数取格子间距：列越多格子越小、间距也该跟着收紧，
 *   所以两套布局各算各的，摆放时再按进度插值，中间不会跳
 * @param itemContent 一格的内容。[imageWidth] 是这一格图片此刻的宽度：段首那一格被量成了
 *   整行宽，图片要靠它把自己的宽度收回去，并且要跟着列数形变一帧一帧变，所以用 lambda 给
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
    itemContent: @Composable (index: Int, imageWidth: () -> Dp) -> Unit,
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
        val from = remember(fromColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom, fromSpacePx, aspectRatio, sections, headerPx) {
            layoutFor(fromColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom, fromSpacePx, aspectRatio, sections, headerPx)
        }
        val to = remember(toColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom, toSpacePx, aspectRatio, sections, headerPx) {
            layoutFor(toColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom, toSpacePx, aspectRatio, sections, headerPx)
        }

        // 两套布局的行高取大的那个来估可见行数，宁可多组合一点也不要漏
        val rowEstimate = max(from.rowHeight, to.rowHeight).coerceAtLeast(1f)
        // 滚动位置按「行」取整再触发重组：滚动时不会每个像素都重组一遍。
        // 量化过的滚动位置也是下面算可见范围的基准（用真实值的话每个像素都要重算一遍）
        val firstRow by remember(rowEstimate) {
            derivedStateOf { (scrollState.value / rowEstimate).toInt() }
        }
        val scrollTop = firstRow * rowEstimate

        // 可见的下标范围：两套布局各算一份取并集，列多的那套行数更少、列少的那套更早开始
        val minCols = min(fromColumns, toColumns)
        val maxCols = max(fromColumns, toColumns)
        val overscanPx = max(from.cellHeight, to.cellHeight) * OVERSCAN_ROWS
        val visibleStart = min(
            lowerBound(from.itemY, scrollTop - overscanPx),
            lowerBound(to.itemY, scrollTop - overscanPx),
        )
        val visibleEnd = max(
            upperBound(from.itemY, scrollTop + viewportPx + overscanPx),
            upperBound(to.itemY, scrollTop + viewportPx + overscanPx),
        )
        // 下标范围再按列数放宽一点：形变中列数在变，同一个下标的位置差得比较远
        val startIndex = (visibleStart - minCols * OVERSCAN_ROWS).coerceIn(0, itemCount)
        val endIndex = (visibleEnd + maxCols * OVERSCAN_ROWS).coerceIn(startIndex, itemCount)

        // 格子此刻的宽度（跟着形变走）。段首那一格被量成整行宽，图片要靠它收回来；
        // 在测量阶段读进度，所以手指捏合时图片宽度和格子是同一份进度，不会脱节
        val imageWidth: () -> Dp = {
            with(density) {
                lerp(from.cellWidth, to.cellWidth, easedMorphProgress(progress())).toDp()
            }
        }

        Layout(
            content = {
                // 每格都是「同一个 key + 同一种调用」：滚动让下标整体前移时，
                // Compose 能按 key 把已有的那几块搬过去，而不是把后面全部丢掉重建。
                // 重建的代价不只是重排：格子里的 remember 会一起没掉，缩略图退回占位，滑起来就闪
                for (index in startIndex until endIndex) {
                    key(index) { itemContent(index, imageWidth) }
                }
            },
            // 不要加 fillMaxHeight：内容比屏幕矮时填充会把内容竖直居中，
            // 网格得从顶部开始排。内容比屏幕高时滚动容器自己会被约束到视口高度
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
        ) { measurables, constraints ->
            // 进度的唯一读取点：测量阶段读状态只会触发重排，不会重组，拖动时更省
            val p = easedMorphProgress(progress())
            val width = constraints.maxWidth
            // 真实宽度到了，重新算一遍（组合阶段那个只用来估可见范围）
            val fromReal = layoutFor(fromColumns, itemCount, width.toFloat(), padStart, padEnd, padTop, padBottom, fromSpacePx, aspectRatio, sections, headerPx)
            val toReal = layoutFor(toColumns, itemCount, width.toFloat(), padStart, padEnd, padTop, padBottom, toSpacePx, aspectRatio, sections, headerPx)

            val cellW = lerp(fromReal.cellWidth, toReal.cellWidth, p)
            val cellH = lerp(fromReal.cellHeight, toReal.cellHeight, p)
            val totalHeight = lerp(fromReal.totalHeight, toReal.totalHeight, p)
            // 哪些下标是段首：它们自己带一行标题，量成「整行宽 + 一行标题高」，
            // 标题就能横跨整行，而不是被挤在第一个格子那么宽的范围里
            val starts = fromReal.sectionStartMask
            val rowWidthPx = (width - padStart - padEnd).coerceAtLeast(1f)

            val placed = measurables.mapIndexed { offset, measurable ->
                val index = startIndex + offset
                val isStart = starts.getOrElse(index) { false }
                index to measurable.measure(
                    if (isStart) {
                        // 段首：整行宽，高度再加上标题那一行
                        Constraints.fixed(
                            rowWidthPx.roundToInt(),
                            (cellH + headerPx).roundToInt().coerceAtLeast(1),
                        )
                    } else {
                        Constraints.fixed(
                            cellW.roundToInt().coerceAtLeast(1),
                            cellH.roundToInt().coerceAtLeast(1),
                        )
                    },
                )
            }

            layout(width, totalHeight.roundToInt().coerceAtLeast(0)) {
                placed.forEach { (index, placeable) ->
                    // 同一个格子在两套布局里的坐标，按进度插值。
                    // 段首的 x 永远是左边距（它在自己的行首），y 还要往上提一行标题
                    val isStart = starts.getOrElse(index) { false }
                    val x = if (isStart) padStart else lerp(fromReal.itemX[index], toReal.itemX[index], p)
                    val y = lerp(fromReal.itemY[index], toReal.itemY[index], p) - if (isStart) headerPx else 0f
                    placeable.place(x.roundToInt(), y.roundToInt())
                }
            }
        }
    }
}

/**
 * 一套列数下的全部坐标（全像素，布局阶段用）。
 *
 * 有分段时 y 不是「行号 × 行高」连成的等差数列：每段前面多一行标题，所以干脆把
 * 每一格的 x/y 都预先算成数组，摆放时直接查表（下标就是 item 下标，跨段也不会算错），
 * 虚拟化也能对 y 做二分查找。
 */
private class GridLayout(
    val cellWidth: Float,
    val cellHeight: Float,
    val rowHeight: Float,
    /** 第 i 个格子的 x（含左侧内边距） */
    val itemX: FloatArray,
    /** 第 i 个格子的 y（含顶部内边距，并且已经把段首的标题行算进去） */
    val itemY: FloatArray,
    /** 哪些下标是段首（对应那一格要多留一行标题的高度）；不分段时全是 false */
    val sectionStartMask: BooleanArray,
    val totalHeight: Float,
)

/**
 * 算一套布局：格子尺寸、每一格的位置、总高度。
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
    val mask = BooleanArray(itemCount)

    // 不分段：一格一格按行列铺，和以前的算法完全一样
    if (sectionStarts.isEmpty()) {
        for (i in 0 until itemCount) {
            itemX[i] = padStart + (i % columns) * (cellWidth + spacing)
            itemY[i] = padTop + (i / columns) * rowHeight
        }
        val rows = if (itemCount <= 0) 0 else ceil(itemCount / columns.toFloat()).toInt()
        val contentHeight = if (rows == 0) 0f else rows * rowHeight - spacing
        return GridLayout(
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            rowHeight = rowHeight,
            itemX = itemX,
            itemY = itemY,
            sectionStartMask = mask,
            totalHeight = padTop + padBottom + contentHeight,
        )
    }

    // 分段：从顶部开始，一段 = 一行标题 + 这一段的若干行格子
    var y = padTop
    for (s in sectionStarts.indices) {
        // 先留出标题那一行，再摆这一段的格子
        y += headerHeight
        val start = sectionStarts[s]
        val end = sectionStarts.getOrNull(s + 1) ?: itemCount
        val count = (end - start).coerceAtLeast(0)
        if (start in 0 until itemCount) mask[start] = true
        for (k in 0 until count) {
            itemX[start + k] = padStart + (k % columns) * (cellWidth + spacing)
            itemY[start + k] = y + (k / columns) * rowHeight
        }
        if (count > 0) y += ceil(count / columns.toFloat()).toInt() * rowHeight
    }
    // 最后一行下面不该有间距：减掉一份行距（每行的高度里都含间距）
    val contentBottom = if (itemCount > 0) y - spacing else y
    return GridLayout(
        cellWidth = cellWidth,
        cellHeight = cellHeight,
        rowHeight = rowHeight,
        itemX = itemX,
        itemY = itemY,
        sectionStartMask = mask,
        totalHeight = contentBottom.coerceAtLeast(padTop) + padBottom,
    )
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

/**
 * 原始手势进度 → 画面上真正用的进度。
 *
 * 0→1 段做「先快后慢」的映射：手指刚动框就跟着动（跟手感和响应），越靠近终点每单位
 * 手指位移带来的变化越小，收尾像被「吸」进去。1 以上是「橡皮筋」：手指继续掰，
 * 框还能再走一点点（最多 [OVERSHOOT_MAX]）就顶住——不然越过分界点画面直接冻住，手感很怪。
 *
 * 网格自己用它算格子尺寸；页面算圆角这类跟着形变走的量时也要用同一份，
 * 否则圆角会和框的缩放不同步（三次缓动下差得很明显）
 */
internal fun easedMorphProgress(raw: Float): Float {
    val eased = when {
        raw <= 0f -> 0f
        raw <= 1f -> easeOutProgress(raw)
        else -> 1f + ((raw - 1f) * OVERSHOOT_RATE).coerceAtMost(OVERSHOOT_MAX)
    }
    return eased.coerceIn(0f, 1f + OVERSHOOT_MAX)
}

/**
 * 手势进度 → 画面进度的缓动指数。
 *
 * 越大越「先快后慢」：手指走一小段，框就走一大半，剩下的手指位移只带来很小的收尾变化。
 * 3 次方时 0.5 的手势进度已经画到 0.875，尾巴很长，适合「越想掰到底越沉」的手感。
 */
private const val MORPH_EASE_POWER = 3

/** ease-out：1 − (1 − p)^power，p=0 处斜率最大（最跟手），越往后越平。 */
private fun easeOutProgress(p: Float): Float {
    val rest = 1f - p
    // 手写连乘而不是 pow：这里每帧每个网格都会算一次，省掉一次幂运算
    var power = rest
    repeat(MORPH_EASE_POWER - 1) { power *= rest }
    return 1f - power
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
