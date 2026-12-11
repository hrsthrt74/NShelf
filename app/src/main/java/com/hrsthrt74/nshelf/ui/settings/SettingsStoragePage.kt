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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.prominent

/**
 * 设置 → 数据管理。
 *
 * 上半张卡读起来像一张账单，从上到下：
 * 1. 构成条 —— 图片和视频各占多宽，一眼看出是谁在吃空间
 * 2. 两行图例 —— 各自多少项、多大
 * 3. 一条细线 + 「合计」—— 一共占了多少，右端和上面两行的体积对齐
 *
 * 合计放在末尾而不是顶在卡片头上：用户真正会动念头的是「删点视频吧」这一行，
 * 总量是那两行加起来的结果，摆在账单最下面才顺。
 *
 * 下面那张「本机存储」卡给上面的数字一个参照：不给这块盘还剩多少，
 * 1.2 GB 是多是少没概念。
 *
 * 数据在进入页面时读一次（[MediaUsageReader][com.hrsthrt74.nshelf.data.MediaUsageReader]），
 * 不常驻监听：设置面板是全屏的，停在页面上时文件不可能变。离开再进来 remember 已经丢了，
 * 重新读一次 —— 刚在图库里删完图回来，数字就是新的。
 *
 * 只有「合计」那一个数字走 [MochiCounterText] 滚轮：一进来就停在终值的话，
 * 看不出这个数是「刚量出来的」；图例行是注解，静态就好，别跟着一起转。
 */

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

/** 合计那一行上下的留白：细线夹在中间，太挤会显得和上面两行是一伙的。 */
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
 * 数据管理页。
 *
 * @param onLoadUsage 读一次 NShelf 目录的占用。挂起是因为要查 MediaStore 游标 + StatFs，
 *   由页面自己的协程等它，调用方（宿主）只负责把 reader 递进来。
 */
@Composable
internal fun StoragePage(onLoadUsage: suspend () -> MediaUsage) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    // null = 还没读出来。首帧先按 0 画，滚轮就从 0 起步
    var usage by remember { mutableStateOf<MediaUsage?>(null) }

    // 滚轮「现在显示的数字」。和真实值的差就是还要滚多远
    var shownBytes by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        usage = onLoadUsage()
    }

    LaunchedEffect(usage) {
        val target = usage ?: return@LaunchedEffect
        // 等首帧把「0 B」画出去：同一帧里就改值的话，滚轮没有可滚的起点
        withFrameNanos { }

        // 逐帧把 0 → 真实值推给滚轮。一帧直接跳过去的话，只有个位滚一格、
        // 新的高位从下面升一下，看不出这是滚轮；逐帧推就像老虎机一路转上来
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(RollMillis, easing = FastOutSlowInEasing),
        ) { fraction, _ ->
            shownBytes = (target.totalBytes * fraction).roundToLong()
        }
        // 兜底：最后一帧的浮点值不一定正好落在 1f 上，差一个字节就停不住
        shownBytes = target.totalBytes
    }

    // 构成条从 0 长出来。数据到位的同一帧开始铺开，看到的是「量完了」而不是「突然出现」
    val barProgress by animateFloatAsState(
        targetValue = if (usage == null) 0f else 1f,
        animationSpec = tween(640, easing = FastOutSlowInEasing),
        label = "storageBar",
    )

    val current = usage
    val imageBytes = current?.imageBytes ?: 0L
    val videoBytes = current?.videoBytes ?: 0L

    SettingsPageColumn {
        SettingsSection(
            // 标题从卡片里挪到卡片外的分组小标题上：卡片内第一眼就是构成条和数字，
            // 不再有一行字压在它上面抢注意力
            title = "已保存的媒体",
            footer = UsageFooter,
        ) {
            Column(
                // 自绘内容，边距自己排：左右比列表行的 16 再松一点；
                // 上面 20 是给构成条的留白 —— 条本身是实心色块，贴着卡片上沿会显得被切掉一截
                modifier = Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 16.dp),
            ) {
                CompositionBar(
                    imageBytes = imageBytes,
                    videoBytes = videoBytes,
                    imageColor = cs.primary,
                    videoColor = cs.tertiary,
                    // 轨道用「正文次级色 + 低透明度」，而不是某个容器色：
                    // 卡片底色本身就是容器色，容器色之间差得太少，明暗两套主题下都可能看不出轨道。
                    // 半透明的中性色铺在什么底色上都只是一层淡淡的影子，对比关系稳定
                    trackColor = cs.onSurfaceVariant.copy(alpha = 0.14f),
                    progress = barProgress,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(BarToLegend))
                if (current != null && current.totalCount == 0) {
                    // 空状态：两行「图片 (0) 0 B」加一行「合计 0 B」只会让人以为没加载出来，
                    // 直接说清楚；合计也不画，没东西可合
                    Text(
                        text = "还没有保存过图片或视频",
                        style = ts.footnote,
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    LegendRow(
                        dotColor = cs.primary,
                        label = "图片",
                        count = current?.imageCount ?: 0,
                        bytes = imageBytes,
                    )
                    Spacer(Modifier.height(LegendRowGap))
                    LegendRow(
                        dotColor = cs.tertiary,
                        label = "视频",
                        count = current?.videoCount ?: 0,
                        bytes = videoBytes,
                    )
                    Spacer(Modifier.height(TotalGap))
                    Hairline()
                    Spacer(Modifier.height(TotalGap))
                    TotalRow(bytes = shownBytes)
                }
            }
        }

        // 本机存储：取不到容量（极少见的设备）就整张卡都不出现，不摆一行「共 0 B」
        if (current != null && current.deviceTotalBytes > 0L) {
            val usedFraction =
                (current.deviceUsedBytes.toFloat() / current.deviceTotalBytes).coerceIn(0f, 1f)
            SettingsSection(title = null) {
                MochiListRow(
                    title = "本机存储",
                    subtitle = "可用 ${formatBytes(current.deviceFreeBytes)}，" +
                        "共 ${formatBytes(current.deviceTotalBytes)}",
                    trailing = {
                        // 小环表示整块存储用了多少，给的是「手机还剩多少」的直觉
                        MochiProgressRing(
                            progress = usedFraction,
                            size = 22.dp,
                            strokeWidth = 3.dp,
                        )
                    },
                )
                // NShelf 自己占本机多少：和上面的容量放在同一张卡里，
                // 才有「一共 256 GB，NShelf 拿了 0.02%」这种一眼能掂量的关系
                MochiListRow(
                    title = "NShelf 占本机",
                    // 占比很小的时候整数位会显示成 0%，交给 [deviceShareText] 按量级给精度
                    value = deviceShareText(current.shareOfDevice),
                )
            }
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
 * 和上面两行图例同一条右边界，所以总体积的右端和两个分类的体积是齐的，读起来才是「加起来」。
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
 * 构成条：一条胶囊，按体积切成图片段和视频段。
 *
 * 每一段都画成完整的圆角胶囊（不是首尾才圆）：段数最多两段，中间留 2dp 缝，
 * 看起来是两颗胶囊并排，和这套 UI 里其他圆角的东西是同一个语气；
 * 用矩形拼的话，缝会变成一道生硬的竖线。
 *
 * 某一段为 0 时不画它，剩下那一段自然占满整条 —— 只有图片的人看到的是一条完整的强调色，
 * 而不是一条旁边永远空着一截的条。
 *
 * [progress] 是进场动画（0–1）：宽度整体乘它，条就从左边长到右边。
 */
@Composable
private fun CompositionBar(
    imageBytes: Long,
    videoBytes: Long,
    imageColor: Color,
    videoColor: Color,
    trackColor: Color,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.height(BarHeight)) {
        val radius = CornerRadius(size.height / 2f)
        // 轨道：先铺满，空的时候（进度 0、或者一个文件都没有）就是一条安静的底
        drawRoundRect(trackColor, cornerRadius = radius)

        val total = imageBytes + videoBytes
        if (total <= 0L || progress <= 0f) return@Canvas

        // 只有真的有体积的才占一段
        val segments = buildList {
            if (imageBytes > 0L) add(imageBytes to imageColor)
            if (videoBytes > 0L) add(videoBytes to videoColor)
        }
        if (segments.isEmpty()) return@Canvas

        val gap = BarGap.toPx()
        // 缝也算在总宽里，先把缝扣掉再按比例分，条尾才不会超出画布
        val available = (size.width - gap * (segments.size - 1)) * progress
        var x = 0f
        segments.forEach { (bytes, color) ->
            val segmentWidth = available * (bytes.toFloat() / total)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, 0f),
                size = Size(segmentWidth, size.height),
                cornerRadius = radius,
            )
            x += segmentWidth + gap
        }
    }
}

/**
 * 图例的一行：色点 + 类别 +（括号里的项数），右端是体积。
 *
 * 项数用半角括号跟在小字后面（而不是另起一行）：这一页的核心是「多大」，数量只是注解，
 * 挤在同一行才不会把两行图例撑成四行；加括号也是为了别把「40」读成体积的一部分。
 *
 * 不再报占比：两段长度本身就画在构成条上了，宽度就是比例，再写一遍数字是同一句话说两遍。
 */
@Composable
private fun LegendRow(
    dotColor: Color,
    label: String,
    count: Int,
    bytes: Long,
) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 色点：和构成条上那一段是同一个颜色，靠它把「条」和「名字」连起来
        Box(
            Modifier
                .size(8.dp)
                .background(dotColor, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(text = label, style = ts.body, color = cs.onSurface)
        // 括号贴紧类别名，4dp 刚好是一个空格不到的呼吸位
        Spacer(Modifier.width(4.dp))
        Text(text = "($count)", style = ts.footnote.tabular(), color = cs.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(text = formatBytes(bytes), style = ts.body.tabular(), color = cs.onSurface)
    }
}

/**
 * 卡片下面那行说明：只讲统计范围，一句话说完。
 *
 * 「卸载重装前的旧文件要授权才看得见」这类细节不往这里塞 —— footer 是扫一眼就过去的位置，
 * 写长了反而没人读；真遇到数字对不上，用户会去「图库 → 显示以前的图片」找答案。
 */
private const val UsageFooter = "统计相册里的 NShelf 文件夹，不含回收站。"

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
 * 这页的数字是成列对位的 —— 两行图例的体积贴着同一条右边界，合计又压在同一条竖线上；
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
