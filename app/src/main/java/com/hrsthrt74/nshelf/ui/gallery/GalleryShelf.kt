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

import android.icu.lang.UCharacter
import android.icu.lang.UProperty
import android.icu.text.BreakIterator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrsthrt74.nshelf.R
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurTransition
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics

/** 盒脊始终用任天堂红，不随系统取色或深色模式变化。 */
internal val NintendoRed = Color(0xFFE60012)

// 尺寸沿用设计稿坐标，unit 是一个设计像素对应的 dp。展开后总宽 512，盒高始终不变。
private const val SPINE = 128
private const val TRAY = 384
private const val CASE_HEIGHT = 596
// 分类封面、卡带盒和红色盒脊共用同一个小圆角，展开和收起时边缘保持一致。
private const val CASE_RADIUS = 8
private const val TAP_DURATION_MS = 230
// 内托宽度达到卡宽（256 / 384）并留出少量边距后，卡片就能开始翻转。
private const val CARD_START = 0.70f
private const val CARD_TILT_DEGREES = 30f
internal const val CARD_FLIP_MS = 200

// 快甩时几十毫秒就会换一次标题，旧字尽早退场，新字一开始就快速显现。
private val ShelfTitleTransition = MochiBlurTransition(
    blur = 3.dp,
    scale = 0.97f,
    enter = tween(110, easing = LinearOutSlowInEasing),
    exit = tween(65, easing = LinearOutSlowInEasing),
)

/** 图库和设置里的缩略展示架按同一宽度规则换算盒脊、内托及盒间距。 */
internal fun galleryShelfUnit(width: Dp): Dp = (width / 2066f).coerceIn(0.215.dp, 0.28.dp)

/** 给标题预留随系统字号变化的一行，避免大字体时压到第一排图片。 */
@Composable
internal fun galleryShelfHeight(unit: Dp): Dp =
    unit * CASE_HEIGHT + 32.dp + with(LocalDensity.current) { 28.sp.toDp() }

/** 展示架只在滚动停稳后提交选中的软件，快速滑过多盒不会反复刷新下方网格。 */
@Composable
internal fun GalleryShelf(
    games: List<GameFilter>,
    activeKey: String?,
    onSelect: (String?) -> Unit,
    onScrollingChange: (Boolean) -> Unit,
    enabled: Boolean,
    unit: Dp,
    modifier: Modifier = Modifier,
) {
    if (games.isEmpty()) return
    val keys = remember(games) { games.map { it.key } }
    val activeIndex = keys.indexOf(activeKey).coerceAtLeast(0)
    // 删除、切媒体类型或改语言都可能重排。以软件 ID 恢复位置，不复用上一份列表的页码。
    val pager = remember(keys) { PagerState(currentPage = activeIndex) { keys.size } }
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelect)
    val scrollingChange by rememberUpdatedState(onScrollingChange)
    // 点击有明确的终点，立即把展开空间转给目标盒。手动滑动则合上所有盒子，停稳再打开。
    var tapTarget by remember(pager) { mutableStateOf<Int?>(null) }
    val openIndex = tapTarget ?: pager.settledPage.takeUnless { pager.isScrollInProgress }
    val haptics = rememberMochiHaptics()
    LaunchedEffect(pager, enabled, haptics) {
        // 页码越过中心才轻震，拖动和松手后的惯性阶段共用同一个节拍。
        // 忽略首次定位、列表重排和编辑时的归位。高速连滑的最短震动间隔由 mochi 控制。
        if (enabled) snapshotFlow { pager.currentPage }.drop(1).collect { haptics.tick() }
    }
    LaunchedEffect(pager, enabled) {
        // 长按进入多选时若惯性滚动尚未结束，立即回到正在编辑的这款游戏。
        if (!enabled) pager.scrollToPage(activeIndex)
        // 标题实时跟随中心盒，下面的图片仍只在停稳后切换，快速经过的游戏不加载网格。
        snapshotFlow { if (pager.isScrollInProgress) null else pager.settledPage }
            .collect { page ->
                // 拖动、松手后的惯性和点击跳转均保持淡化，到达中心后再交给换图动画。
                scrollingChange(enabled && page == null)
                if (enabled && page != null) select(keys[page])
            }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(unit * CASE_HEIGHT)) {
            val spineWidth = unit * SPINE
            // 手动拖动和惯性滑行时，中心盒两侧各多留 36 个设计单位。
            // 与盒子收放同步过渡，停稳或点击切换时恢复原来的间距。
            val extraGap by animateFloatAsState(
                if (openIndex == null) 36f else 0f,
                tween(if (openIndex == null) 120 else 280),
                label = "滑动时中心盒留白",
            )
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = enabled,
                pageSize = PageSize.Fixed(spineWidth),
                pageSpacing = unit * 48,
                // 首尾也要能独立居中，靠两端留白实现，不插入空白页。
                contentPadding = PaddingValues(horizontal = ((maxWidth - spineWidth) / 2).coerceAtLeast(0.dp)),
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pager,
                    // 窄盒脊一屏就有十来个，按松手速度自然减速，最后一盒再交给分页吸附。
                    // 近似滑行距离为初速度 × 0.21 秒，轻拨能微调，快甩可以连续滑过多盒。
                    pagerSnapDistance = PagerSnapDistance.atMost(games.size),
                    decayAnimationSpec = remember { exponentialDecay(frictionMultiplier = 1.15f) },
                ),
            ) { page ->
                val game = games[page]
                // 内托宽度和两侧让出的距离用同一条曲线。点另一盒时，旧盒收起的同时新盒
                // 展开，中间经过的盒子从一侧平移到另一侧，分页步长保持不变。
                val motion = tween<Float>(when {
                    tapTarget != null -> TAP_DURATION_MS
                    openIndex == null -> 120
                    else -> 280
                })
                val opening by animateFloatAsState(
                    if (page == openIndex) 1f else 0f, motion, label = "盒子展开",
                )
                val shift by animateFloatAsState(
                    openIndex?.let { page.compareTo(it).toFloat() } ?: 0f, motion, label = "相邻盒子让位",
                )
                // 游戏和分类共享分页、让位和点击动画，宽度一致才能准确对齐中心。
                val itemModifier = Modifier
                    .offset {
                        // 用连续页距分配让位量，跨过半页时两侧平滑交接。
                        // 一页以外的盒子整体平移，保持外围盒间距和分页吸附距离不变。
                        val distance = page - pager.currentPage - pager.currentPageOffsetFraction
                        val gap = extraGap * distance.coerceIn(-1f, 1f)
                        IntOffset((unit * (TRAY * shift / 2 + gap)).roundToPx(), 0)
                    }
                    // 先放开分页的窄宽度，让无障碍焦点和点击范围随实际封面一起展开。
                    .wrapContentWidth(unbounded = true)
                    .semantics { selected = page == pager.currentPage }
                    .clickable(enabled = enabled && page != openIndex) {
                        scope.launch {
                            tapTarget = page
                            try {
                                pager.animateScrollToPage(page, animationSpec = tween(TAP_DURATION_MS))
                            } finally {
                                // 手指接管或连续点其他盒子时，旧动画不能清掉更新的目标。
                                if (tapTarget == page) tapTarget = null
                            }
                        }
                    }
                when (game.key) {
                    null, SYSTEM_KEY, OTHER_KEY -> ShelfCategory(game, unit, opening, itemModifier)
                    else -> GameCase(game, unit, opening, itemModifier)
                }
            }
        }
        Box(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            MochiBlurText(
                text = games[pager.currentPage].label,
                transition = ShelfTitleTransition,
                contentAlignment = Alignment.Center,
                style = MochiTheme.textStyles.navTitle.copy(
                    fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                ),
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 分类收起时是索引标签，展开时只在封面中央显示图案。项目数由顶栏统一显示。
 */
@Composable
internal fun ShelfCategory(group: GameFilter, unit: Dp, progress: Float, modifier: Modifier = Modifier) {
    val scheme = MochiTheme.colorScheme
    // 三个分类共用次色容器及其配套前景色，通过图案和标题区分。
    val ink = scheme.onSecondaryContainer
    val icon = when (group.key) {
        null -> "images"
        SYSTEM_KEY -> "layout-grid"
        else -> "layers"
    }
    val shape = RoundedCornerShape(unit * CASE_RADIUS)
    Box(
        modifier
            .size(unit * SPINE + unit * TRAY * progress, unit * CASE_HEIGHT)
            .clip(shape)
            .background(scheme.secondaryContainer)
            .clearAndSetSemantics { contentDescription = group.label },
        contentAlignment = Alignment.Center,
    ) {
        if (progress < 0.5f) {
            // 图标和文字与旁边的盒脊对齐，用配色和图案区分分类与游戏。
            Column(
                Modifier.graphicsLayer { alpha = 1f - progress * 2f },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = unit * 26).size(unit * 86), contentAlignment = Alignment.Center) {
                    MochiLucideIcon(icon, size = unit * 66, tint = ink)
                }
                SpineTitle(group.label, unit, ink)
            }
        }
        if (progress > 0.35f) {
            // 保持图案的实际尺寸，展开时从中心逐渐显示，不随底板宽度拉伸。
            Box(
                Modifier.requiredSize(unit * 300, unit * 256)
                    .graphicsLayer { alpha = (progress - 0.35f) / 0.65f },
                contentAlignment = Alignment.Center,
            ) {
                when (group.key) {
                    null -> MochiLucideIcon(icon, style = MochiIconStyle.Filled, size = unit * 256, tint = ink)
                    SYSTEM_KEY -> SystemAlbumIcon(unit)
                    else -> OtherAlbumIcon(unit)
                }
            }
        }
    }
}

/** 主界面、设置、手柄和相册组成四格图案，呼应系统截图的来源。 */
@Composable
private fun SystemAlbumIcon(unit: Dp) {
    val scheme = MochiTheme.colorScheme
    val icons = remember { listOf("house", "settings", "gamepad-2", "images") }
    Column(verticalArrangement = Arrangement.spacedBy(unit * 16)) {
        repeat(2) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(unit * 16)) {
                repeat(2) { column ->
                    Box(
                        Modifier.size(unit * 120)
                            .background(scheme.surfaceContainerLowest, RoundedCornerShape(unit * 34)),
                        contentAlignment = Alignment.Center,
                    ) {
                        MochiLucideIcon(
                            icons[row * 2 + column], style = MochiIconStyle.Filled,
                            size = unit * 76, tint = scheme.secondary,
                        )
                    }
                }
            }
        }
    }
}

/** 未归类的媒体用一叠相片表示，和系统方格占用相同的高度。 */
@Composable
private fun OtherAlbumIcon(unit: Dp) {
    val scheme = MochiTheme.colorScheme
    val shape = RoundedCornerShape(unit * 32)
    Box(Modifier.size(unit * 300, unit * 256), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(unit * 254, unit * 202)
                .graphicsLayer { rotationZ = -12f }
                .background(scheme.secondary.copy(alpha = 0.45f), shape),
        )
        Box(
            Modifier.size(unit * 254, unit * 202)
                .graphicsLayer { rotationZ = 7f }
                .background(scheme.surfaceContainerLowest, shape)
                .padding(unit * 12)
                .background(scheme.secondary, RoundedCornerShape(unit * 20)),
            contentAlignment = Alignment.Center,
        ) {
            MochiLucideIcon("image", size = unit * 122, tint = scheme.onSecondary)
        }
    }
}

/** 红色盒脊始终完整显示，内托随明暗主题和系统取色变化。展开时只裁剪游戏卡，不压扁封面。 */
@Composable
internal fun GameCase(game: GameFilter, unit: Dp, progress: Float, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(unit * CASE_RADIUS)
    Row(modifier.height(unit * CASE_HEIGHT).clip(shape).background(MochiTheme.colorScheme.surfaceContainerHighest)) {
        GameCaseSpine(game.label, unit)
        if (progress > 0f && game.key != null) {
            Box(
                Modifier.width(unit * TRAY * progress).height(unit * CASE_HEIGHT).clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                // 提前加载封面，内托容得下卡片时就开始翻转。
                GameCard(game.key, unit, trayProgress = progress)
            }
        }
    }
}

/** 小标志用项目里的白色矢量图，长标题在展示架下方另有横排显示。 */
@Composable
internal fun GameCaseSpine(label: String, unit: Dp, modifier: Modifier = Modifier) {
    Column(
        modifier
            .size(unit * SPINE, unit * CASE_HEIGHT)
            .background(NintendoRed, RoundedCornerShape(unit * CASE_RADIUS))
            .clearAndSetSemantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 矢量的有效图形占画布的 16/24，画布 86 对应设计稿里约 58 的白色标志。
        Image(
            painterResource(R.drawable.ic_switch_logo),
            contentDescription = null,
            modifier = Modifier.padding(top = unit * 26).size(unit * 86),
        )
        SpineTitle(label, unit)
    }
}

/** 连续的西文按一整行旋转，保留单词间距。中文、假名等按竖排方向逐字直立。 */
@Composable
private fun SpineTitle(label: String, unit: Dp, ink: Color = Color.White) {
    val density = LocalDensity.current
    // 盒脊印字随盒子等比缩放；下方的横排标题仍跟随系统字号。
    val style = MochiTheme.textStyles.body.copy(
        fontSize = with(density) { (unit * 40).toSp() },
        lineHeight = with(density) { (unit * 48).toSp() },
        textAlign = TextAlign.Center,
        // 小字号印字用最粗字重，测量和绘制共用同一份样式，英文加粗后也按实际宽度截断。
        fontWeight = FontWeight.Black,
    )
    // 标志及其上下间距共 142，底边留 32。把新增的盒高也用来容纳标题。
    val titleHeight = unit * (CASE_HEIGHT - 142 - 32)
    val measurer = rememberTextMeasurer()
    val runs = remember(label, titleHeight, style, measurer) {
        fitSpineTitle(label, with(density) { titleHeight.roundToPx() }, style, measurer)
    }
    Column(
        Modifier.padding(top = unit * 30).height(titleHeight).clipToBounds(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        runs.forEach { (text, sideways) ->
            Text(
                text = text,
                modifier = if (sideways) Modifier.sidewaysTitle() else Modifier,
                style = style,
                color = ink,
                maxLines = if (sideways) 1 else Int.MAX_VALUE,
                overflow = if (sideways) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
        }
    }
}

/**
 * 整条盒脊共用一次截断。横排段旋转后占用的是原来的宽，直立段占用实际行高。
 * 先检查完整标题，只有放不下才预留一格省略号，避免刚好能排满的标题被误截。
 */
internal fun fitSpineTitle(
    label: String,
    height: Int,
    style: TextStyle,
    measurer: TextMeasurer,
): List<Pair<String, Boolean>> {
    val runs = spineRuns(label)
    val layouts = runs.map { (text, _) -> measurer.measure(text, style, softWrap = false) }
    val lengths = layouts.mapIndexed { index, result ->
        if (runs[index].second) result.size.width else result.size.height
    }
    if (lengths.sum() <= height) return runs

    val marker = measurer.measure("⋮", style).size.height
    var remaining = height
    return buildList {
        for ((index, run) in runs.withIndex()) {
            val (text, sideways) = run
            if (lengths[index] <= remaining - marker) {
                add(run)
                remaining -= lengths[index]
                continue
            }
            if (sideways) {
                // 英文自身超长时由单行 Text 在实际宽度内省略；若仅后文放不下，补上截断标记。
                add((if (lengths[index] > remaining) text else "$text…") to true)
            } else {
                // 只取能完整显示的行，保留组合字素。末尾的竖排省略号与正文一起居中。
                val layout = layouts[index]
                val count = (0 until layout.lineCount).count { layout.getLineBottom(it) <= remaining - marker }
                add(text.lineSequence().take(count).plus("⋮").joinToString("\n") to false)
            }
            // 余下的方向段不再参与排版，不能在末尾再绘制第二次省略号。
            break
        }
    }
}

/** 使用系统的 Unicode 竖排属性，按字素切分以保留组合音标、浊音和 emoji。 */
internal fun spineRuns(label: String): List<Pair<String, Boolean>> = buildList {
    val iterator = BreakIterator.getCharacterInstance().apply { setText(label) }
    val run = StringBuilder()
    var sideways = false
    fun flush() {
        val text = run.toString().trim()
        if (text.isNotEmpty()) add(text to sideways)
        run.clear()
    }
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        val orientation = UCharacter.getIntPropertyValue(label.codePointAt(start), UProperty.VERTICAL_ORIENTATION)
        val rotate = orientation == UCharacter.VerticalOrientation.ROTATED ||
            orientation == UCharacter.VerticalOrientation.TRANSFORMED_ROTATED
        if (sideways != rotate) {
            flush()
            sideways = rotate
        }
        if (!sideways && run.isNotEmpty()) run.append('\n')
        run.append(label, start, end)
        start = end
        end = iterator.next()
    }
    flush()
}

/** 先按盒脊剩余高度测量横排文字，再绕左上角顺时针旋转，长英文可用足整段高度。 */
private fun Modifier.sidewaysTitle() = layout { measurable, constraints ->
    val line = measurable.measure(
        Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth),
    )
    layout(line.height, line.width) {
        line.placeWithLayer(line.height, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            rotationZ = 90f
        }
    }
}

/**
 * 翻转和开盒后半段重叠，只观察是否越过阈值，避免内托每帧重启动画。
 * 中途滑走就停在当前角度，随内托收起而淡出。彻底合上后卡片离开组合，下次从头翻开。
 */
@Composable
internal fun rememberCardFlip(key: String, trayProgress: Float): State<Float> {
    val flip = remember(key) { Animatable(0f) }
    val ready = trayProgress >= CARD_START
    LaunchedEffect(flip, ready) {
        if (ready) {
            // 起步就有角速度，末尾平缓归正，保留看清卡面的时间。
            flip.animateTo(1f, tween(CARD_FLIP_MS, easing = CubicBezierEasing(0.3f, 0.24f, 0.4f, 1f)))
        }
    }
    return flip.asState()
}

/** 游戏卡按设计稿绘制：256 × 316 黑壳，四边 12，封面下方留 48 高的浅色箭头区。 */
@Composable
internal fun GameCard(key: String, unit: Dp, modifier: Modifier = Modifier, trayProgress: Float = 1f) {
    val flip by rememberCardFlip(key, trayProgress)
    val shell = RoundedCornerShape(unit * 34)
    Box(
        modifier
            .requiredSize(unit * 256, unit * 316)
            .graphicsLayer {
                // 转轴移入卡面，近边和远边的高度随透视反向变化。按实际像素宽度
                // 设置相机距离，让不同密度的屏幕上都能看出上下边缘的汇聚。
                val tilt = 1f - flip
                transformOrigin = TransformOrigin(0.4f, 0.5f)
                cameraDistance = size.width * 1.65f
                // 右边缘靠近视点，左边缘退入内托，卡面从负角度翻回正面。
                rotationY = -CARD_TILT_DEGREES * tilt
                // 卡身从内托左侧向右落位，归正时恢复设计稿位置及尺寸。
                translationX = -size.width * 0.08f * tilt
                val visibility = (flip / 0.08f).coerceAtMost(1f)
                alpha = visibility * ((trayProgress - CARD_START + 0.3f) / 0.3f).coerceIn(0f, 1f)
            }
            .shadow(unit * 9, shell)
            .drawWithContent {
                drawContent()
                // 斜看时给近边一点反光，远边压暗。阴影层的圆角裁剪限制光影范围，
                // 翻平后跳过绘制，封面和箭头区恢复原色。
                val tilt = 1f - flip
                if (tilt > 0f) {
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.38f * tilt),
                                Color.Transparent,
                                Color.White.copy(alpha = 0.2f * tilt),
                            ),
                        ),
                    )
                }
            }
            .background(Color.Black, shell)
            .padding(unit * 12),
    ) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(unit * 22)).background(Color(0xFFF1EEEE)),
        ) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                // 普通游戏封面铺满内框，圆角只由内框裁一次，和下方箭头区之间保持直边。
                GameIcon(key, Modifier.fillMaxSize(), size = unit * 232, cornerRatio = 0f) {
                    // 加载指示器随卡面一起缩放和翻转。内框始终是浅色，深色模式也用深灰保证对比度。
                    MochiActivityIndicator(size = unit * 80, color = Color(0xFF626269))
                }
            }
            Box(Modifier.fillMaxWidth().height(unit * 48), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(unit * 52, unit * 18)) {
                    val arrow = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width / 2, size.height)
                        close()
                    }
                    drawPath(arrow, Color(0xFFC0BFC7))
                }
            }
        }
    }
}
