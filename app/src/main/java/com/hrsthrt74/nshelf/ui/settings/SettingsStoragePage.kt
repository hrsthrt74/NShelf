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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.MediaUsage
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.prominent

/** 同一份明细驱动构成条和图例，确保两处的顺序、颜色和体积始终一致。只有媒体模式显示项数。 */
private data class StorageItem(
    val label: String,
    val bytes: Long,
    val color: Color,
    val count: Int? = null,
)

/**
 * 进场滚动持续多久（毫秒）。
 *
 * 比 UsagePage 稍短：这一页滚的是文件体积，位数多、变化快（B → KB → MB → GB），
 * 拖太长会像在反复重算，700ms 刚好滚到位。
 */
private const val RollMillis = 700

/** 构成条的高度。比常见的进度条厚一点：它要在一整张卡片里撑住份量。 */
private val BarHeight = 12.dp

/** 构成条两段之间的缝：留一道缝才看得出是「两种东西」，不是一条渐变。 */
private val BarGap = 2.dp

/** 构成条到第一行图例的距离。 */
private val BarToLegend = 14.dp

/** 两行图例之间的距离。比 [BarToLegend] 紧一点，两行才像同一组。 */
private val LegendRowGap = 8.dp

/** 合计与明细之间留出呼吸空间。 */
private val TotalGap = 12.dp

/** 数字和单位之间：跟得紧一点，读起来才是「1.24 GB」一整个。 */
private val UnitGap = 4.dp

/**
 * 单位往上提多少（底对齐的补偿）。
 *
 * 行盒底边 = 基线 + descent，28sp 的 descent 比 13sp 厚约 4dp，
 * 不提一点的话单位会看着比数字矮半格。
 */
private val UnitLift = 4.dp

/**
 * 「合计」往上提多少。
 *
 * 理由同 [UnitLift]：它和 28sp 的数字底对齐，不提的话会被压到数字下沿，
 * 看着像句挂在数字下面的注脚，而不是这一行的标题。
 */
private val LabelLift = 4.dp

/**
 * 合计上方那条细线的浓度。
 *
 * 用 onSurface 压到 12%：和图例文字（onSurfaceVariant）比，它只是一道影子，
 * 起「到此为止，下面是汇总」的作用，不抢视线。
 */
private const val HairlineAlpha = 0.12f

/**
 * 默认展示图片和视频。切换到全部数据时，即使相册为空，仍展示应用私有数据和清理入口。
 * 两个模式共享一份快照，清理完成后重新查询实际占用，部分失败时也能看到剩余的缓存。
 */
@Composable
internal fun StoragePage(
    onLoadUsage: suspend () -> MediaUsage,
    onClearIconCache: suspend () -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var showAll by rememberSaveable { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var clearFailed by remember { mutableStateOf(false) }
    var usage by remember { mutableStateOf<MediaUsage?>(null) }

    LaunchedEffect(Unit) { usage = onLoadUsage() }

    val current = usage ?: MediaUsage()
    val total = if (showAll) current.totalBytes else current.mediaBytes

    // 首次从零滚入。切换范围或清理后从当前读数继续，快速切换也不会每次都跳回零。
    var shownBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(total) {
        if (shownBytes == total) return@LaunchedEffect
        withFrameNanos { }
        val start = shownBytes
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(RollMillis, easing = FastOutSlowInEasing),
        ) { fraction, _ ->
            shownBytes = start + ((total - start) * fraction.toDouble()).roundToLong()
        }
        shownBytes = total
    }

    SettingsPageColumn {
        MochiSegmentedControl(
            selectedIndex = if (showAll) 1 else 0,
            onSelect = { showAll = it == 1 },
            items = persistentListOf("媒体", "全部数据"),
            modifier = Modifier.fillMaxWidth(),
        )
        StorageSummary(current, loaded = usage != null, showAll = showAll, shownBytes = shownBytes)

        // 本机存储整张卡和清理入口只属于「全部数据」，一起展开、收起，卡片之间的间距也随之消失。
        MochiBlurVisibility(
            visible = showAll,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing)) {
                // 无法读取本机容量时仍保留清理入口，避免展示无意义的容量和占比。
                if (current.deviceTotalBytes > 0L) {
                    SettingsSection(title = null) {
                        MochiListRow(
                            title = "本机存储",
                            subtitle = "可用 ${formatBytes(current.deviceFreeBytes)}，" +
                                "共 ${formatBytes(current.deviceTotalBytes)}",
                            trailing = {
                                MochiProgressRing(
                                    progress = (current.deviceUsedBytes.toFloat() / current.deviceTotalBytes)
                                        .coerceIn(0f, 1f),
                                    size = 22.dp,
                                    strokeWidth = 3.dp,
                                )
                            },
                        )
                        MochiListRow(
                            title = "NShelf 占本机",
                            value = deviceShareText(current.shareOfDevice),
                        )
                    }
                }
                SettingsSection(
                    title = null,
                    footer = if (clearFailed) "部分图标未能清除，请重试。" else null,
                ) {
                    MochiListRow(
                        title = if (clearing) "正在清除…" else "清除游戏图标缓存",
                        destructive = true,
                        enabled = showAll && !clearing && current.iconCacheBytes > 0L,
                        onClick = { confirming = true },
                    )
                }
            }
        }
    }

    // 与使用统计页共用同一种确认交互。清理过程中即使切换分段，也会刷新同一份快照。
    MochiConfirmationDialog(
        visible = confirming,
        onDismissRequest = { confirming = false },
        title = "清除游戏图标缓存？",
        message = "不会删除已保存的媒体。下次查看游戏时会按需重新下载图标。",
        actions = persistentListOf(
            MochiDialogAction(label = "清除", role = MochiDialogActionRole.Destructive) {
                clearing = true
                clearFailed = false
                scope.launch {
                    try {
                        clearFailed = !onClearIconCache()
                        usage = onLoadUsage()
                    } finally {
                        clearing = false
                    }
                }
            },
            MochiDialogAction(label = "取消", role = MochiDialogActionRole.Cancel) { },
        ),
    )
}

/**
 * 图例和说明分别按新旧内容的高度过渡。卡片跟随它们的实际高度，
 * 关闭卡片自身的二次高度动画，避免合计滚动时被卡片底边遮挡。
 */
@Composable
private fun StorageSummary(current: MediaUsage, loaded: Boolean, showAll: Boolean, shownBytes: Long) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles
    // 首两段沿用相同的主题色，切换时只需移动色块边界，另外两段从条尾平滑展开。
    val mediaItems = remember(current, cs) {
        listOf(
            StorageItem("图片", current.imageBytes, cs.primary, current.imageCount),
            StorageItem("视频", current.videoBytes, cs.tertiary, current.videoCount),
        )
    }
    val allItems = remember(current, cs) {
        listOf(
            StorageItem("已保存的媒体", current.mediaBytes, cs.primary),
            StorageItem("游戏图标缓存", current.iconCacheBytes, cs.tertiary),
            StorageItem("NShelf 应用数据", current.apkBytes, cs.secondary),
            StorageItem("其他数据", current.otherBytes, cs.outline),
        )
    }

    Column(Modifier.fillMaxWidth()) {
        MochiListSection(header = "统计", animateHeight = false) {
            Column(
                // 自绘内容，边距自己排：左右比列表行的 16 再松一点；
                // 上面 20 是给构成条的留白 —— 条本身是实心色块，贴着卡片上沿会显得被切掉一截
                modifier = Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 16.dp),
            ) {
                CompositionBar(
                    items = if (showAll) allItems else mediaItems,
                    colors = remember(allItems) { allItems.map { it.color } },
                    trackColor = cs.onSurfaceVariant.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(BarToLegend))
                // 图例从顶部对齐并随内容高度伸缩，带动下方的合计和本机存储卡一起移动。
                // 过渡期间新旧两组会同时存在，必须用各自的分段状态决定显示哪些明细。
                MochiBlurCrossfade(
                    targetState = showAll,
                    modifier = Modifier.fillMaxWidth().clipToBounds(),
                    contentAlignment = Alignment.TopStart,
                ) { all ->
                    Column(Modifier.fillMaxWidth()) {
                        if (!all && loaded && current.totalCount == 0) {
                            Text(
                                text = "还没有保存过图片或视频",
                                style = ts.footnote,
                                color = cs.onSurfaceVariant,
                            )
                        } else {
                            val items = if (all) allItems else mediaItems
                            items.forEachIndexed { index, item ->
                                if (index > 0) Spacer(Modifier.height(LegendRowGap))
                                LegendRow(item)
                            }
                        }
                    }
                }
                MochiBlurVisibility(visible = showAll || !loaded || current.totalCount > 0) {
                    Column {
                        Spacer(Modifier.height(TotalGap))
                        Hairline()
                        Spacer(Modifier.height(TotalGap))
                        TotalRow(bytes = shownBytes)
                    }
                }
            }
        }
        MochiBlurCrossfade(
            targetState = showAll,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
        ) { all ->
            MochiListSectionFooter(
                if (all) "应用数据为安装包体积，其他数据包括设置和缓存。"
                else "统计相册里的 NShelf 文件夹，不含回收站。",
            )
        }
    }
}

/** 合计上方那条细线：把明细和汇总分开，浓度见 [HairlineAlpha]。 */
@Composable
private fun Hairline() {
    val ink = MochiTheme.colorScheme.onSurface
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ink.copy(alpha = HairlineAlpha)),
    )
}

/**
 * 合计那一行：左边「合计」，右端是总体积。
 *
 * 合计和各行图例的体积沿右边界对齐，切换统计范围时仍在同一列。
 *
 * 体积沿用改版前的「大数字 + 小单位」：28sp 的数字配 13sp 的单位。字号大、单位小，
 * 既撑得起「这一页最重要的一条数」的位置，又不会把一行顶满。
 * 「合计」贴着这条大字号行盒的下沿（见 [LabelLift]），否则会被底对齐压到数字下沿去，
 * 看起来像挂在线下面。
 */
@Composable
private fun TotalRow(bytes: Long) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = "合计",
            style = ts.body,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(bottom = LabelLift),
        )
        // 中间这截弹簧：体积长的时候自己缩短，数字始终贴着右端
        Spacer(Modifier.weight(1f))
        SizeNumber(
            bytes = bytes,
            color = cs.onSurface,
            // 从 displaySmall（36sp）往下退了两档，现在是 headlineMedium（28sp）：
            // 数字仍然是这一页最大的字，但不至于把「合计」衬成一个小注脚
            style = ts.headlineMedium.prominent(),
            unitColor = cs.onSurfaceVariant,
            unitStyle = ts.footnote,
        )
    }
}

/**
 * 总量那串「数字 + 单位」。
 *
 * 数字走滚轮、单位用 [MochiBlurText] 单独排小字号：滚轮只能整串共用一个字阶，
 * 单位想小就得拆出来；换单位（KB → MB → GB）时它自己做模糊替换，和滚轮是一路的质感。
 *
 * 数字和单位都从**同一个** bytes 值算出来（而不是分别拿终值），滚动途中
 * 才不会出现「900 GB」这种数字和单位对不上的瞬间。
 */
@Composable
private fun SizeNumber(
    bytes: Long,
    color: Color,
    style: TextStyle,
    unitColor: Color,
    unitStyle: TextStyle,
) {
    val parts = sizeParts(bytes)
    Row(verticalAlignment = Alignment.Bottom) {
        MochiCounterText(
            value = bytes,
            color = color,
            style = style,
            // 只把数值部分交给滚轮；format 每帧都会被调用，所以单位单独在下面算
            format = { sizeParts(it).value },
        )
        Spacer(Modifier.width(UnitGap))
        MochiBlurText(
            text = parts.unit,
            color = unitColor,
            style = unitStyle,
            modifier = Modifier.padding(bottom = UnitLift),
        )
    }
}

/**
 * 按从小到大的顺序分配净宽度（调用方已扣除间隔）。先保住小分类的最小宽度，
 * 每确定一段就用剩余空间和剩余字节重新计算比例。原本所有段都够宽时比例完全不变。
 * 零字节不占位置；极窄的容器连最小宽度都放不下时，最多让非空分类平分可用宽度。
 */
internal fun storageBarWidths(bytes: List<Long>, available: Float, minimum: Float): FloatArray {
    val widths = FloatArray(bytes.size)
    val active = bytes.indices.filter { bytes[it] > 0L }.sortedBy { bytes[it] }
    if (active.isEmpty() || available <= 0f) return widths

    val floor = minimum.coerceAtMost(available / active.size)
    var remainingWidth = available
    var remainingBytes = active.sumOf { bytes[it] }
    for (index in active) {
        val proportional = remainingWidth * (bytes[index].toDouble() / remainingBytes)
        val width = proportional.toFloat().coerceAtLeast(floor).coerceAtMost(remainingWidth)
        widths[index] = width
        remainingWidth -= width
        remainingBytes -= bytes[index]
    }
    return widths
}

/**
 * 以条高作为最小宽度，最小的一段仍能画成完整的圆点。每种颜色保留独立的动画状态，
 * 即便退回两项的媒体模式，末尾两段也能平滑收回，快速反向切换时从当前宽度接着走。
 */
@Composable
private fun CompositionBar(
    items: List<StorageItem>,
    colors: List<Color>,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = mochiReduceMotion()
    BoxWithConstraints(modifier.height(BarHeight)) {
        val widths = remember(items, maxWidth) {
            val bytes = items.map { it.bytes }
            val gaps = (bytes.count { it > 0L } - 1).coerceAtLeast(0)
            storageBarWidths(bytes, maxWidth.value - gaps * BarGap.value, BarHeight.value)
        }
        // 把尾随的间隔和色块一起做动画。新增分类从零展开，移除时连间隔也收回，
        // 两个非空模式的总宽度始终相同，最后一段的尾随间隔位于画布外，不会被绘制。
        val spans = colors.indices.map { index ->
            val width = widths.getOrNull(index) ?: 0f
            animateDpAsState(
                targetValue = if (width > 0f) width.dp + BarGap else 0.dp,
                animationSpec = tween(if (reduceMotion) 0 else 360, easing = FastOutSlowInEasing),
                label = "storageSegment$index",
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(trackColor, cornerRadius = radius)
            var x = 0f
            spans.forEachIndexed { index, span ->
                val advance = span.value.toPx()
                val width = advance - BarGap.toPx()
                if (width > 0f) {
                    drawRoundRect(
                        color = colors[index],
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                        cornerRadius = radius,
                    )
                }
                x += advance
            }
        }
    }
}

/** 左侧显示色点和名称，媒体模式附带文件数。长标题优先换行，留出右侧体积的空间。 */
@Composable
private fun LegendRow(item: StorageItem) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(item.color, CircleShape))
        Spacer(Modifier.width(10.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(text = item.label, style = ts.body, color = cs.onSurface)
            item.count?.let { count ->
                Spacer(Modifier.width(4.dp))
                Text(text = "($count)", style = ts.footnote.tabular(), color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(text = formatBytes(item.bytes), style = ts.body.tabular(), color = cs.onSurface)
    }
}

/** 体积的一段：数值 + 单位，分开排。 */
private data class SizeParts(val value: String, val unit: String)

/**
 * 把字节数拆成「数值 + 单位」，按数量级换档。
 *
 * 分档的理由是精度：
 * - 不到 1 MB 报 KB 整数：一张截图就是几千 KB，小数点没意义
 * - 1–10 MB 报一位小数的 MB：这个区间差 0.1 MB 都算差，用户看得出来
 * - 10 MB 以上报整数 MB：再多一位小数纯属噪音，还会把一行撑宽
 * - 1 GB 以上报两位小数 GB：整 GB 太粗，1.02 GB 和 1.98 GB 差着一倍
 * - 10 GB 以上只报整数 GB：到这一步没人关心小数点后两位了
 *
 * 用 [Locale.US] 取小数点：某些地区（德语、法语）的默认格式会把点写成逗号，
 * 那样滚轮会把逗号当成一个要模糊替换的字符，滚动时一直闪。
 */
private fun sizeParts(bytes: Long): SizeParts {
    val b = bytes.coerceAtLeast(0L)
    val kb = 1024L
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        b < kb -> SizeParts(b.toString(), "B")
        b < mb -> SizeParts((b / kb).toString(), "KB")
        b < 10 * mb -> SizeParts(String.format(Locale.US, "%.1f", b.toDouble() / mb), "MB")
        b < gb -> SizeParts((b / mb).toString(), "MB")
        b < 10 * gb -> SizeParts(String.format(Locale.US, "%.2f", b.toDouble() / gb), "GB")
        else -> SizeParts((b / gb).toString(), "GB")
    }
}

/** 体积转成一行文字（图例、合计、副标题用），口径和 [sizeParts] 完全一致。 */
private fun formatBytes(bytes: Long): String {
    val parts = sizeParts(bytes)
    return "${parts.value} ${parts.unit}"
}

/**
 * 等宽数字（tnum）：每个数字占一样宽，1 和 8 不会差半格。
 *
 * 这页的数字是成列对位的 —— 每行图例的体积贴着同一条右边界，合计又压在同一条竖线上；
 * 用比例数字的话，位数或数值一变整列就左右晃。图库里 [VideoControlBar] 的时长也是这么写的。
 *
 * 只影响数字字形，中文和字母的排版不变，所以加在整段文字上也没副作用。
 */
private fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * 「NShelf 占本机」用的百分比文字，精度按量级给。
 *
 * 和卡片内部那些比不同：这个是「几十 MB 对几百 GB」的比，量级通常在 0.0x% ——
 * 按整数百分比会直接读成「0%」，等于什么都没说。
 *
 * 分档：
 * - 1% 以上报整数：这个量级多一位小数没意义
 * - 0.1%–1% 报两位小数：0.42%，读得出「快半成」
 * - 更小报两位小数：0.02%，仍然能看出有东西
 * - 一个文件都没有才是 0%
 */
private fun deviceShareText(fraction: Float): String {
    val value = fraction.coerceIn(0f, 1f)
    return when {
        value <= 0f -> "0%"
        value >= 0.01f -> "${(value * 100).roundToInt()}%"
        else -> String.format(Locale.US, "%.2f%%", value * 100)
    }
}
