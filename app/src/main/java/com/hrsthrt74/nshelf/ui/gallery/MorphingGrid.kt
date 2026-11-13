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
 * @param progress 原始手势进度：0 = 完全是 [fromColumns] 的布局，1 = 完全是 [toColumns] 的布局。
 *   用 lambda 传：它在测量阶段才读，所以手指拖动时只触发重排、不触发重组。
 *   传进来的应该是「手感上的进度」，曲线由这里统一处理，页面那边不用管
 * @param spacing 按列数取格子间距：列越多格子越小、间距也该跟着收紧，
 *   所以两套布局各算各的，摆放时再按进度插值，中间不会跳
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
    itemContent: @Composable (index: Int) -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val padStart = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
    val padEnd = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
    val padTop = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottom = with(density) { contentPadding.calculateBottomPadding().toPx() }
    // 两套布局各自的间距（dp → px），metrics 里各用各的
    val fromSpacePx = with(density) { spacing(fromColumns).toPx() }
    val toSpacePx = with(density) { spacing(toColumns).toPx() }

    // 用 BoxWithConstraints 拿到真实可用宽度/高度：组合阶段也要算格子高度，
    // 才知道该虚拟化哪几行（拿屏幕宽度估会在分屏/平板上算错）
    BoxWithConstraints(modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val viewportPx = with(density) { maxHeight.toPx() }

        val from = metrics(fromColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom, fromSpacePx, aspectRatio)
        val to = metrics(toColumns, itemCount, widthPx, padStart, padEnd, padTop, padBottom, toSpacePx, aspectRatio)

        // 两套布局的行高取大的那个来估可见行数，宁可多组合一点也不要漏
        val rowEstimate = max(from.rowHeight, to.rowHeight).coerceAtLeast(1f)
        // 滚动位置按「行」取整再触发重组：滚动时不会每个像素都重组一遍
        val firstRow by remember(rowEstimate) {
            derivedStateOf { (scrollState.value / rowEstimate).toInt() }
        }

        // 索引范围取两套布局的安全并集：列多的那套行数更少，列少的那套更早开始
        val minCols = min(fromColumns, toColumns)
        val maxCols = max(fromColumns, toColumns)
        val rowsOnScreen = ceil(viewportPx / rowEstimate).toInt() + 1
        val startIndex = ((firstRow - OVERSCAN_ROWS).coerceAtLeast(0) * minCols).coerceAtMost(itemCount)
        val endIndex = min(itemCount, (firstRow + rowsOnScreen + OVERSCAN_ROWS) * maxCols)

        Layout(
            content = {
                for (index in startIndex until endIndex) {
                    key(index) { itemContent(index) }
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
            // 真实宽度到了，重新算一遍（组合阶段那个只用来估行数）
            val fromReal = metrics(fromColumns, itemCount, width.toFloat(), padStart, padEnd, padTop, padBottom, fromSpacePx, aspectRatio)
            val toReal = metrics(toColumns, itemCount, width.toFloat(), padStart, padEnd, padTop, padBottom, toSpacePx, aspectRatio)

            val cellW = lerp(fromReal.cellWidth, toReal.cellWidth, p)
            val cellH = lerp(fromReal.cellHeight, toReal.cellHeight, p)
            val totalHeight = lerp(fromReal.totalHeight, toReal.totalHeight, p)

            val cellConstraints = Constraints.fixed(
                cellW.roundToInt().coerceAtLeast(1),
                cellH.roundToInt().coerceAtLeast(1),
            )

            // 子项顺序就是 startIndex until endIndex 的顺序：这个 measure lambda 是哪次组合
            // 创建的，就对应那次组合的子项列表，不会错位
            val placed = measurables.mapIndexed { offset, measurable ->
                (startIndex + offset) to measurable.measure(cellConstraints)
            }

            layout(width, totalHeight.roundToInt().coerceAtLeast(0)) {
                placed.forEach { (index, placeable) ->
                    if (index < 0) return@forEach
                    // 同一个格子在两套布局里的坐标，按进度插值
                    val fromRow = index / fromColumns
                    val fromCol = index % fromColumns
                    val toRow = index / toColumns
                    val toCol = index % toColumns

                    val x = lerp(
                        padStart + fromCol * (fromReal.cellWidth + fromReal.spacing),
                        padStart + toCol * (toReal.cellWidth + toReal.spacing),
                        p,
                    )
                    val y = lerp(
                        padTop + fromRow * fromReal.rowHeight,
                        padTop + toRow * toReal.rowHeight,
                        p,
                    )
                    placeable.place(x.roundToInt(), y.roundToInt())
                }
            }
        }
    }
}

/** 一套列数下的网格尺寸（全像素，布局阶段用）。 */
private class GridMetrics(
    val cellWidth: Float,
    val cellHeight: Float,
    /** 这套布局用的格子间距：列越多越小，摆 x 坐标时要带着它 */
    val spacing: Float,
    val rowHeight: Float,
    val totalHeight: Float,
)

private fun metrics(
    columns: Int,
    itemCount: Int,
    width: Float,
    padStart: Float,
    padEnd: Float,
    padTop: Float,
    padBottom: Float,
    spacing: Float,
    aspectRatio: Float,
): GridMetrics {
    val usable = (width - padStart - padEnd - spacing * (columns - 1)).coerceAtLeast(1f)
    val cellWidth = usable / columns
    val cellHeight = cellWidth / aspectRatio
    val rowHeight = cellHeight + spacing
    val rows = if (itemCount <= 0) 0 else ceil(itemCount / columns.toFloat()).toInt()
    val contentHeight = if (rows == 0) 0f else rows * rowHeight - spacing
    return GridMetrics(
        cellWidth = cellWidth,
        cellHeight = cellHeight,
        spacing = spacing,
        rowHeight = rowHeight,
        totalHeight = padTop + padBottom + contentHeight,
    )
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
