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

import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.data.GalleryImageCache
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.GalleryGrouping
import com.hrsthrt74.nshelf.data.GallerySortOrder
import com.hrsthrt74.nshelf.data.GameIconLoader
import com.hrsthrt74.nshelf.data.decodeUri
import com.hrsthrt74.nshelf.data.galleryColumnRange
import com.hrsthrt74.nshelf.ui.rememberIsTablet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupDropdownItem
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiCheckboxDefaults
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.mask.MochiSmoothGradient
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.navigation.MochiTabReselectHandler
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.ln

@Composable
internal fun GalleryPage(
    /** 已经按 [activeFilter] 过滤过的列表，网格和预览都用这一份 */
    items: List<GalleryItem>,
    /** 展示架和标准模式的筛选菜单共用软件分组。 */
    shelfMode: Boolean,
    filters: List<GameFilter>,
    /** 当前筛选；null = 全部。取值和 [GameFilter.key] 一一对应 */
    activeFilter: String?,
    onSelectFilter: (String?) -> Unit,
    /** 媒体类型过滤（全部 / 仅图片 / 仅视频）。 */
    mediaFilter: MediaFilter,
    onSelectMediaFilter: (MediaFilter) -> Unit,
    /** 「分组」子菜单选中的方式。展示架只提供按时间分组和不分组。 */
    grouping: GalleryGrouping,
    onSelectGrouping: (GalleryGrouping) -> Unit,
    /** 当前排序方式（按拍摄时间 / 按加入时间），三点菜单里通过「排序」选择 */
    sortOrder: GallerySortOrder,
    onSelectSort: (GallerySortOrder) -> Unit,
    /**
     * 网格里的分组；空列表表示不分段。
     * 每一项的 [GalleryGroup.start] 都是 [items] 里的下标，标题按它插在对应的格子前面。
     */
    groups: List<GalleryGroup>,
    loading: Boolean,
    preferredColumns: Int,
    onColumnsChange: (Int) -> Unit,
    /** 网格和预览共享当前页及可见图片的位置，翻页后返回也能找到对应的格子。 */
    preview: GalleryPreviewState,
    /** 设置里「显示以前的图片」是不是开着：只用来决定空状态里要不要提一句怎么找回旧文件 */
    showHistoricalMedia: Boolean,
    // ---------- 编辑态（长按图片进入的多选）----------
    /** 是不是编辑态：顶栏换成「已选择 n 项」+「完成」，网格显示复选框，筛选和双指缩放都停用 */
    editing: Boolean,
    /** 编辑态里选中的 uri（字符串）；和 [items] 里的 [GalleryItem.uri] 对应 */
    selectedUris: List<String>,
    /** 长按某一张：进入编辑态并选中它 */
    onEnterEdit: (String) -> Unit,
    /** 编辑态里点一张：选中 / 取消选中 */
    onToggleSelect: (String) -> Unit,
    /** 退出编辑态（「完成」按钮 / 返回键） */
    onExitEdit: () -> Unit,
) {
    // 横屏大图会临时隐藏状态栏。底下的图库始终给它留位，避免开合时整张网格上下移动，
    // 也让缩回动画在最后一帧仍能对准同一个格子。
    @OptIn(ExperimentalLayoutApi::class)
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val scrollState = rememberScrollState()
    val edgeProgress = MochiScrollEdgeDefaults.progress(scrollState)
    val context = LocalContext.current

    MochiTabReselectHandler { scrollState.animateScrollTo(0) }

    // 只改变图片层的透明度。展示架消失或进入多选时复位，防止滚动被打断后网格一直半透明。
    val gridOpacity = remember(shelfMode) { Animatable(1f) }
    var shelfScrolling by remember(shelfMode, editing, items.isEmpty()) { mutableStateOf(false) }
    var nextGame by remember(shelfMode, activeFilter, filters, editing) {
        // 保存分类对象，区分「没有待切换目标」和「切到 key 为 null 的全部」。
        mutableStateOf<GameFilter?>(null)
    }
    LaunchedEffect(shelfScrolling, nextGame, shelfMode) {
        val target = nextGame
        if (shelfScrolling) {
            // 拖动和惯性阶段保留一半可见度，停稳换游戏时直接从当前透明度继续淡出。
            gridOpacity.animateTo(0.5f, tween(120))
        } else if (target != null && target.key != activeFilter) {
            gridOpacity.animateTo(0f, tween(95))
            onSelectFilter(target.key)
            // 下一次重组触发淡入。期间若列表变化或进入多选，待切换游戏会被清空，同样恢复可见。
            nextGame = null
        } else if (gridOpacity.value < 1f) {
            gridOpacity.animateTo(1f, tween(185))
        }
    }

    // ---------- 游戏图标预热 ----------
    // 筛选菜单的每一行都要图标。等用户展开菜单才开始下载就晚了：展开的那一瞬间
    // 只能看到一排灰色占位块，看起来就像「没有图标」。所以图库一刷新完（filters 变了）
    // 就把这些游戏的图标并发拉进缓存，菜单打开时直接命中内存 / 磁盘。
    // 只预热真实游戏：系统 applet 没有图标，其他分组也没有对应的 title id。
    LaunchedEffect(filters) {
        GameIconLoader.prefetch(
            context = context,
            titleIds = filters.mapNotNull { filter ->
                filter.key?.takeIf { it != SYSTEM_KEY && it != OTHER_KEY }
            },
        )
    }

    // ---------- 列数形变状态 ----------
    // 当前小窗宽度只影响格子的尺寸。旧偏好越界时，从实际显示的档位开始缩放。
    val columnRange = galleryColumnRange(rememberIsTablet())
    val columns = preferredColumns.coerceIn(columnRange)
    // 折叠屏切换档位范围时，取消旧布局的收尾动画，避免它在新屏幕上提交旧档位。
    val scope = key(columnRange) { rememberCoroutineScope() }
    // progress：0 = 完全是 liveColumns 列的布局，1 = 完全是目标列数的布局。
    // 手指在动的时候直接 snapTo 跟着走，松手再补完或弹回。
    val morph = remember(columnRange) { Animatable(0f) }
    // -1 = 正在往「少一列」变（手指张开），+1 = 往「多一列」变（手指捏合），0 = 没方向
    var direction by remember(columnRange) { mutableIntStateOf(0) }
    // 形变是围绕「屏幕中心那一项」做的，提交那一刻滚动位置要挪同样的像素数，
    // 内容才不会弹回按旧行高算出来的位置。网格每帧把它报上来（见 MorphingGrid 的 onCenterShift）
    var centerShift by remember { mutableIntStateOf(0) }

    // ---------- 一次手势连续跨多档 ----------
    // 手势进行中，当前列数先在本地推进（gestureColumns），不立刻写回设置：
    // 中间经过的档位用形变 + 滚动补偿直接落到画面上，松手时再提交最终列数。
    var gestureActive by remember(columnRange) { mutableStateOf(false) }
    // 手势开始时的列数，用来计算连续缩放的位置
    var gestureBaseColumns by remember { mutableIntStateOf(columns) }
    // 手势中的本地基准列数（跨过中间档位时提前前进）
    var gestureColumns by remember { mutableIntStateOf(columns) }
    // 渲染用的当前列数：手势中跟着本地基准走，平时就是父层传进来的列数
    val liveColumns = if (gestureActive) gestureColumns else columns
    // 双指缩放可以连续跨档，目标列数最多到范围端点
    val toColumns = (liveColumns + direction).coerceIn(columnRange)

    // 触感：每跨一档的确认感都提前到「手指还在屏幕上」的时候给（见 handlePinch），
    // 跨到下一档或松手时复位
    val haptics = rememberMochiHaptics()
    var hapticFired by remember { mutableStateOf(false) }

    // 手势进度：正数 = 张开（想看更大 → 少一列），负数 = 捏合（多一列）。
    // 把带符号进度换算成「连续列坐标」= 起始列数 - signed，每 ±1 走完一档；
    // 跨过中间档位（手机 2 列、平板 3 列）时提前把基准挪过去，手指不松就能继续往下一档走，
    // 只有走到端点时才允许超过 1 的一点点橡皮筋过冲。
    val handlePinch: (Float) -> Unit = { signed ->
        val minColumns = columnRange.first
        val maxColumns = columnRange.last
        if (!gestureActive) {
            // 第一次收到缩放增量：锁定手势起点
            gestureActive = true
            gestureBaseColumns = columns
            gestureColumns = columns
            direction = 0
            hapticFired = false
        }
        // 连续列坐标：越大列数越多
        val continuous = gestureBaseColumns - signed
        var base = gestureColumns
        var dir = direction
        // 跨过中间档位时记下旧那一对的滚动补偿量，等状态更新后一起应用
        var liveShift: Int? = null

        // 1) 方向：0 表示还在起点；手指越过当前基准整数点时翻转方向
        if (dir == 0) {
            dir = when {
                continuous > base && base < maxColumns -> 1
                continuous < base && base > minColumns -> -1
                else -> 0
            }
        } else if (dir > 0 && continuous < base) {
            dir = if (base > minColumns) -1 else 0
        } else if (dir < 0 && continuous > base) {
            dir = if (base < maxColumns) 1 else 0
        }

        // 2) 进度：目标是端点时允许轻微过冲（橡皮筋）；
        //    目标是中间档位且已经走满一档，就提前把它当成新基准继续往下一档走
        var p = 0f
        if (dir != 0) {
            val target = base + dir
            // 沿当前方向的有符号进度：正向走时是 continuous - base，负向走时是 base - continuous
            val raw = (continuous - base) * dir
            if (raw >= 1f && target in (minColumns + 1) until maxColumns) {
                // 中间档位（列数范围里只有正中间那一档）提前跨过去：
                // 把基准挪到 target，再按连续坐标重新定方向和剩余进度
                liveShift = centerShift
                base = target
                dir = when {
                    continuous > base && base < maxColumns -> 1
                    continuous < base && base > minColumns -> -1
                    else -> 0
                }
                if (dir != 0) {
                    val nextRaw = (continuous - base) * dir
                    p = if (base + dir == minColumns || base + dir == maxColumns) {
                        // 新目标如果是端点，保留过冲橡皮筋
                        nextRaw.coerceIn(0f, MAX_PINCH)
                    } else {
                        nextRaw.coerceIn(0f, 1f)
                    }
                }
            } else if (raw >= 0f) {
                p = if (target == minColumns || target == maxColumns) {
                    // 端点：允许超出 1 一点点画成橡皮筋，但别无限拉
                    raw.coerceIn(0f, MAX_PINCH)
                } else {
                    // 中间档位走满会进入上面的分支，这里只会是 0..1
                    raw.coerceIn(0f, 1f)
                }
            }
        }

        // 3) 落状态：先更新本地基准/方向，再统一驱动形变与滚动补偿
        direction = dir
        gestureColumns = base

        // 触感：每跨一档最多震一次；同一次事件里跨了多档也只震一下
        var tickedThisEvent = false
        if (liveShift != null) {
            // 跨过中间档位时给一次确认感；如果这一档已经越过阈值震过了就不重复给
            if (!hapticFired) {
                haptics.tick()
                tickedThisEvent = true
            }
            // 新的一档重新计触感
            hapticFired = false
        }
        if (dir != 0) {
            if (p >= HAPTIC_THRESHOLD) {
                if (!hapticFired) {
                    hapticFired = true
                    if (!tickedThisEvent) haptics.tick()
                }
            } else {
                hapticFired = false
            }
        } else {
            hapticFired = false
        }

        val shift = liveShift
        scope.launch {
            if (shift != null && shift != 0) {
                // 基准列数变了，内容坐标系跟着变：同步挪滚动位置，锚点才不跳
                scrollState.scrollTo(scrollState.value + shift)
            }
            if (dir != 0) {
                morph.snapTo(p)
            } else if (morph.value != 0f) {
                morph.snapTo(0f)
            }
        }
    }

    // 松手：过了一半就补完当前这一档，没过就弹回去。
    // 中途已经跨过的中间档位（gestureColumns 提前前进过的）无论如何都算数，
    // 最后把实际落到的列数一次提交给 ViewModel。
    // 用弹簧而不是 tween：tween 走匀速加一点缓动，看着很"机械"；
    // 弹簧自带先快后慢 + 轻微过冲，收尾有回弹，跟系统里的手势动画一个味道
    val handlePinchEnd: () -> Unit = {
        if (gestureActive) {
            // 下一次捏合重新算：这一次已经震过了，松手不影响下一轮
            hapticFired = false
            val baseColumns = gestureBaseColumns
            val currentBase = gestureColumns
            val dir = direction
            val target = (currentBase + dir).coerceIn(columnRange)
            val canCommit = dir != 0 && target != currentBase && morph.value >= COMMIT_THRESHOLD
            val finalColumns = if (canCommit) target else currentBase
            // 提交这一档时要用「当前这一对布局」的锚点补偿量
            val shift = if (canCommit) centerShift else 0
            scope.launch {
                if (canCommit) {
                    morph.animateTo(1f, SETTLE_SPRING)
                } else if (morph.value != 0f) {
                    morph.animateTo(0f, SETTLE_SPRING)
                }
                // 先把方向/手势态复位再提交：否则 columns 变了、direction 还在，
                // toColumns 会算出「再跨一档」的布局，闪一帧别人的排布
                direction = 0
                gestureActive = false
                gestureColumns = finalColumns
                if (finalColumns != baseColumns) onColumnsChange(finalColumns)
                // 形变以屏幕中心为锚，滚动位置得跟着挪同样的量。
                // 放在进度归零之前：两者同一帧生效，画面不会先跳一下再被人拽回去
                if (shift != 0) scrollState.scrollTo(scrollState.value + shift)
                morph.snapTo(0f)
            }
        }
    }

    val pinchModifier = pinchMorphModifier(columnRange, onPinch = handlePinch, onEnd = handlePinchEnd)

    // 编辑态下双指缩放整条停用：手指在多选时本来就是在「点选 / 拖动」，再让网格跟着捏合形变，
    // 格子会一边跑一边被勾，误触得厉害。所以编辑态干脆不挂这个手势修饰符（单指点击、滚动照旧）
    val gestureModifier = if (editing) Modifier else pinchModifier

    // 编辑态里按返回键 = 退出编辑态，而不是切到别的标签页 / 退出应用
    BackHandler(enabled = editing) { onExitEdit() }

    // 网格只需要「每一段从第几张开始」；顺手转成普通 List，免得每次重组都新建一份。
    // 分组 → 段首下标 的查表给格子用：只有段首那一格才画标题
    val groupStarts = remember(groups) { groups.map { it.start } }
    val headerByStart = remember(groups) { groups.associateBy { it.start } }

    // ---------- 顶栏按钮组里当前展开的菜单 ----------
    // 两颗按钮共用一个胶囊（MochiBarGroup），同一时刻只能有一个菜单接管这个胶囊，
    // 所以不用两个独立的 Boolean：开一个就关掉另一个。
    var openBarMenu by remember(shelfMode) { mutableStateOf(GalleryBarMenu.None) }

    // 进编辑态时先把顶栏那两个菜单收掉：右上角那组会模糊淡出，
    // 菜单还开着的话它会跟着飘在淡出的胶囊上，看着像卡住了
    LaunchedEffect(editing) { if (editing) openBarMenu = GalleryBarMenu.None }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(gestureModifier),
    ) {
        // 顶栏大标题的日期取「当前滚到顶部的那一项」，得跟着滚动走。
        // 行高按和 MorphingGrid 相同的公式算（真实宽度来自 BoxWithConstraints），
        // 于是这里的第一行正好对上网格的第一行。形变中按当前列数估，差半行不影响标题。
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val padSidePx = with(density) { GRID_SIDE_PADDING.toPx() }
        // 展示架也在滚动内容里。日期推算和网格用同一个起点，滑过展示架才开始换行。
        val contentTop = topInset + MochiTitleBarDefaults.Height + 8.dp
        val shelfUnit = galleryShelfUnit(maxWidth)
        val gridTop = contentTop + if (shelfMode) galleryShelfHeight(shelfUnit) else 0.dp
        val padTopPx = with(density) { gridTop.toPx() }
        val spacePx = with(density) { gallerySpacing(liveColumns).toPx() }
        val usablePx = (widthPx - padSidePx * 2 - spacePx * (liveColumns - 1)).coerceAtLeast(1f)
        val rowHeightPx = (usablePx / liveColumns / SCREENSHOT_ASPECT + spacePx).coerceAtLeast(1f)
        val headerPx = with(density) { GALLERY_HEADER_HEIGHT.toPx() }
        // 只在滚过一行（或列数/列表/分段变化）时才重算，滚动的每一像素不会都重组整页。
        // 分段时第一行上面还压着若干标题行，y 不再是等差数列，所以换算走另一个分支
        val topIndex by remember(liveColumns, rowHeightPx, padTopPx, headerPx, items.size, groups) {
            derivedStateOf {
                val offset = scrollState.value - padTopPx
                if (groups.isEmpty()) {
                    val row = (offset / rowHeightPx).toInt().coerceAtLeast(0)
                    (row * liveColumns).coerceIn(0, (items.size - 1).coerceAtLeast(0))
                } else {
                    topIndexInGroups(groups, liveColumns, rowHeightPx, headerPx, offset, items.size)
                }
            }
        }

        // 顶栏只绘制原有渐隐，避免滚动时逐帧模糊网格。按钮仍采样叠好渐隐的背景。
        Box(Modifier.fillMaxSize().mochiBackdropSource(LocalMochiBackdrop.current)) {
            if (items.isEmpty()) {
                // 空状态不走网格：没内容就没有框可以形变。
                // items 是「游戏筛选 + 媒体类型」两层过滤后的结果，空了不一定是真没内容——
                // 比如某个游戏有图片但没视频。这里按当前媒体档位说「没有视频 / 没有图片」才准确。
                val kind = when (mediaFilter) {
                    MediaFilter.Videos -> "视频"
                    MediaFilter.Images -> "图片"
                    MediaFilter.All -> "截图"
                }
                MochiEmptyState(
                    title = when {
                        loading -> "正在读取相册"
                        activeFilter == SYSTEM_KEY -> "还没有系统$kind"
                        activeFilter == OTHER_KEY -> "这里还没有$kind"
                        activeFilter != null -> "这个游戏还没有$kind"
                        // 「全部 + 全部内容」才是真的什么都没有
                        mediaFilter == MediaFilter.All -> "还没有保存的内容"
                        else -> "还没有$kind"
                    },
                    // 提示顺序：媒体过滤可能是空的原因（有图没视频 / 有视频没图），先指这条路；
                    // 再是切分组；都没有才说「去传输页拉」这种情况。
                    message = when {
                        loading -> null
                        mediaFilter != MediaFilter.All -> "切回「全部内容」看看"
                        activeFilter != null -> "切回「全部」看看别的分组"
                        showHistoricalMedia -> "去「传输」页从 Switch 拉一组回来"
                        else -> "去「传输」页从 Switch 拉一组回来。重装过应用的话，" +
                            "可以在设置里打开「显示以前的图片」找回旧文件。"
                    },
                    icon = {
                        MochiLucideIcon(
                            when (mediaFilter) {
                                MediaFilter.Videos -> "video"
                                MediaFilter.Images -> "image"
                                MediaFilter.All -> "images"
                            },
                            size = 32.dp,
                        )
                    },
                    modifier = Modifier.padding(
                        top = topInset + MochiTitleBarDefaults.Height + 72.dp,
                        start = 24.dp,
                        end = 24.dp,
                    ),
                )
            } else {
                MorphingGrid(
                    itemCount = items.size,
                    fromColumns = liveColumns,
                    toColumns = toColumns,
                    // 用 lambda 传进度：进度是在测量阶段读的，手指动的时候只重排不重组
                    progress = { morph.value },
                    scrollState = scrollState,
                    contentPadding = PaddingValues(
                        start = GRID_SIDE_PADDING,
                        end = GRID_SIDE_PADDING,
                        top = gridTop,
                        // 编辑态那条操作栏就盖在标签栏那一条上（标签栏没被摘掉），
                        // 让开标签栏的这份留白正好也给它让开了
                        bottom = MochiTabScaffoldDefaults.contentBottomPadding(),
                    ),
                    // 间距按列数给：两套布局各算各的，形变中间按进度插值
                    spacing = ::gallerySpacing,
                    aspectRatio = SCREENSHOT_ASPECT,
                    modifier = Modifier.fillMaxSize(),
                    // 分段：每段的标题由「段首那一格」自己画（见 GalleryCell 的 header 参数），
                    // 网格只负责给那一格多留一行的高度。标题跟着内容一起滚走，不 sticky
                    sectionStarts = groupStarts,
                    headerHeight = GALLERY_HEADER_HEIGHT,
                    // 形变以屏幕中心为锚，网格把「提交时该补多少滚动」报上来
                    onCenterShift = { centerShift = it },
                    gridOpacity = { gridOpacity.value },
                    topContent = if (shelfMode) {
                        {
                            GalleryShelf(
                                games = filters,
                                activeKey = activeFilter,
                                onScrollingChange = { moving ->
                                    // 上一次淡出还没结束又拨动展示架时，取消旧目标，避免中途切图。
                                    if (moving) nextGame = null
                                    shelfScrolling = moving
                                },
                                onSelect = { key ->
                                    nextGame = if (key == activeFilter) null else filters.firstOrNull { it.key == key }
                                },
                                enabled = !editing,
                                unit = shelfUnit,
                                modifier = Modifier.fillMaxSize().padding(top = contentTop),
                            )
                        }
                    } else null,
                ) { index, layer, imageWidth ->
                    // 这一格属于哪一层：新层（正在收窄、右边挤进来那一套）用目标列数那一档的圆角，
                    // 其余用当前档位。两层圆角不一样看不出来 —— 交叉时两层本来就错着
                    val layerColumns = if (layer == MorphLayer.To) toColumns else liveColumns
                    GalleryCell(
                        item = items[index],
                        // 这一段的第一张：头顶带一行分组标题
                        header = headerByStart[index],
                        // 段首那一格是整行宽，图片要靠这个宽度（跟着形变走）收回格子大小
                        imageWidth = imageWidth,
                        // 捏合时同一张图可能同时出现在两层，只让保留下来的那一层提供位置。
                        preview = if (layer == MorphLayer.From) null else preview,
                        hidden = preview.index == index,
                        // 相册里一律按 720p 解：所有档位共用同一份缓存。
                        // 以前 1 列按 1080 解，1↔2 切过去就得重解一次，那一帧的锐度变化看着就像闪；
                        // 现在尺寸恒定，isDecodedAt 永远命中，切换过程一次解码都不会有
                        targetPx = GALLERY_THUMBNAIL_PX,
                        // 圆角按层给：两层各自用自己那一档。跟着进度插值的话，
                        // 收缩中的格子会比圆角变得快或慢，边缘看着会「错开」
                        radius = galleryCorner(layerColumns),
                        // 编辑态：格子右上角显示复选框，点整格都是「选中 / 取消」；
                        // 非编辑态才是打开预览
                        editing = editing,
                        selected = editing && selectedUris.contains(items[index].uri.toString()),
                        onClick = click@{
                            // 旧图淡出时索引马上要换，不能让预览拿这个下标打开新游戏的图片。
                            if (nextGame != null) return@click
                            if (editing) {
                                onToggleSelect(items[index].uri.toString())
                            } else {
                                preview.index = index
                            }
                        },
                        onLongPress = { if (nextGame == null) onEnterEdit(items[index].uri.toString()) },
                    )
                }
            }
            GalleryTitleBackground(topInset, edgeProgress)
        }

        // 标题分两行：没筛选时大标题是「列表顶部那张的日期」，筛选后是游戏名；
        // 开了按软件分组时，大标题跟着「滚到顶部的那一组」走（分组把时间轴打散了，
        // 显示日期没有意义）；两行的小标题都是数量。
        // mochi 的 MochiTitleBar 标题写死居中、背景是实心，
        // 这里要居左 + 上不透下透的渐变，所以用自己的顶栏（见 GalleryTitleBar）。
        // topIndex 已经是按分段算出来的下标，这里再折成「它属于哪一组」
        val activeGroup = remember(topIndex, groups) { groups.lastOrNull { it.start <= topIndex } }
        val titles = galleryTitles(
            items = items,
            topIndex = topIndex,
            filters = filters,
            // 展示架下方单独写游戏名，顶栏无需重复。
            activeFilter = activeFilter.takeUnless { shelfMode },
            grouping = grouping,
            activeGroup = activeGroup,
            // 从后台回来会重读相册。已有内容时保持展示架日期，避免短暂跳成「正在读取相册」。
            loading = loading && (!shelfMode || items.isEmpty()),
        )
        // 编辑态的顶栏：标题换成「已选择 n 项」，右上角只留「完成」。
        // 筛选 / 更多那两颗按钮在编辑态整个不出现 —— 多选的时候换筛选会让「已选中的那几张」
        // 一夜之间从网格里消失（它们属于被筛掉的那一组），底栏却还摆着「删除 n 项」，很容易删错。
        GalleryTitleBar(
            topInset = topInset,
            title = if (editing) "已选择 ${selectedUris.size} 项" else titles.first,
            subtitle = if (editing) null else titles.second,
            actions = {
                // 编辑态和平时，右上角是两套完全不同的东西（一颗「完成」vs 筛选 + 更多那组胶囊）。
                // 直接 if/else 是硬切；这里做模糊替换 —— 旧的糊掉淡出、新的从糊里清晰起来，
                // 和标题换字、筛选图标换图用的是同一套动画
                MochiBlurCrossfade(editing) { isEditing ->
                    if (isEditing) {
                        // 编辑态只留「完成」
                        MochiBarButton(text = "完成", onClick = onExitEdit)
                    } else {
                            val barColors = MochiButtonDefaults.barColors()

                            // 两颗按钮改成共用一个胶囊（mochi demo 的「导航 → 共享顶栏按钮 → 收件箱 →
                            // 顶栏 → 分享/菜单按钮」里 ShareMoreGroup 那一档）：组内每项占一格，
                            // 按任意一格整块胶囊一起发光、跟手形变，菜单也从整块胶囊长出来。
                            MochiBarGroup {
                                // ---------- 按游戏筛选 ----------
                                // 只有一项（只有「全部」）时没什么可筛的，这一格干脆不出现，
                                // 组里就只剩「更多」一格
                                if (!shelfMode && filters.size > 1) {
                                    val filterItems = remember(filters, activeFilter, onSelectFilter) {
                                        // 沿用图库的游戏顺序，固定分类不占前五个名额。
                                        val moreGames = filters.filter {
                                            it.key != null && it.key != SYSTEM_KEY && it.key != OTHER_KEY
                                        }.drop(5).toSet()
                                        fun option(filter: GameFilter) = MochiItem(
                                            label = filter.label,
                                            icon = { tint -> FilterIcon(filter.key, tint) },
                                            checked = filter.key == activeFilter,
                                            onClick = { onSelectFilter(filter.key) },
                                        )
                                        // 在第六款游戏原来的位置插入入口，保留系统和其他的相对位置。
                                        buildList {
                                            for (filter in filters) {
                                                when {
                                                    filter !in moreGames -> add(option(filter))
                                                    filter == moreGames.first() -> add(
                                                        MochiItem(
                                                            label = "更多软件",
                                                        icon = { MochiLucideIcon("blocks", size = ICON_SIZE, tint = it) },
                                                            submenu = moreGames.map(::option).toImmutableList(),
                                                        )
                                                    )
                                                }
                                            }
                                        }.toImmutableList()
                                    }
                                    MochiBarGroupDropdownItem(
                                        // 两个菜单共用一份状态：展开一个时另一个必须收起，
                                        // 否则它们会同时抢着把同一个胶囊变成面板
                                        expanded = openBarMenu == GalleryBarMenu.Filter,
                                        onExpandedChange = { expanded ->
                                            openBarMenu = if (expanded) GalleryBarMenu.Filter else GalleryBarMenu.None
                                        },
                                        items = filterItems,
                                        // 两层都由条目按软件 key 处理，一级行号已不再对应 filters。
                                        onItemClick = {},
                                    ) {
                                        // 按钮图标 = 当前选中项的图标，一眼看出筛的是哪一组；
                                        // 「全部」没有专属图标，退回最初的漏斗（表示这里能展开筛选）；
                                        // 换选项时和标题一样做模糊替换，不硬切。
                                        // 注意组内菜单的宽度由 mochi 固定成 IconMenuWidth（220dp），
                                        // 不再单独给筛选菜单设 240dp，过长的游戏名会由菜单自己省略
                                        MochiBlurCrossfade(activeFilter) { key ->
                                            if (key == null) {
                                                MochiLucideIcon(
                                                    "funnel",
                                                    size = 22.dp,
                                                    tint = barColors.content,
                                                    contentDescription = "按游戏筛选",
                                                )
                                            } else {
                                                FilterIcon(key, barColors.content)
                                            }
                                        }
                                    }
                                }

                                // 三个一级入口在两种模式下保持一致，展示架只隐藏二级的「按软件分组」。
                                val menuItems = remember(
                                    shelfMode, mediaFilter, grouping, sortOrder,
                                    onSelectMediaFilter, onSelectGrouping, onSelectSort,
                                ) {
                                    buildList {
                                        add(MochiItem(
                                            label = "筛选",
                                            // 与顶栏同步，只有限制了媒体类型时才显示实心漏斗。
                                            icon = {
                                                MochiLucideIcon(
                                                    "funnel", size = ICON_SIZE, tint = it,
                                                    style = mediaFilter.iconStyle(),
                                                )
                                            },
                                            submenu = MEDIA_MENU_ENTRIES.map { (type, label, icon) ->
                                                galleryMenuItem(label, icon, mediaFilter == type) { onSelectMediaFilter(type) }
                                            }.toImmutableList(),
                                        ))
                                        add(MochiItem(
                                            label = "排序",
                                            icon = { MochiLucideIcon("arrow-down-up", size = ICON_SIZE, tint = it) },
                                            submenu = SORT_MENU_ENTRIES.map { (order, label, icon) ->
                                                galleryMenuItem(label, icon, sortOrder == order) { onSelectSort(order) }
                                            }.toImmutableList(),
                                        ))
                                        add(MochiItem(
                                            label = "分组",
                                            icon = { MochiLucideIcon("layers", size = ICON_SIZE, tint = it) },
                                            submenu = GROUP_MENU_ENTRIES
                                                .filterNot { shelfMode && it.first == GalleryGrouping.App }
                                                .map { (mode, label, icon) ->
                                                    galleryMenuItem(label, icon, grouping == mode) { onSelectGrouping(mode) }
                                                }.toImmutableList(),
                                        ))
                                    }.toImmutableList()
                                }
                                MochiBarGroupDropdownItem(
                                    expanded = openBarMenu == GalleryBarMenu.More,
                                    onExpandedChange = { expanded ->
                                        openBarMenu = if (expanded) GalleryBarMenu.More else GalleryBarMenu.None
                                    },
                                    items = menuItems,
                                    // Mochi 会在选中条目后自动关闭菜单，父项只负责展开。
                                    onItemClick = {},
                                ) {
                                    // 按钮图标跟着媒体过滤走：全是「⋯」，仅图片 / 仅视频换成对应图标，
                                    // 和菜单里实心高亮的那一项呼应；切换时模糊替换，不硬切
                                    MochiBlurCrossfade(mediaFilter) { media ->
                                        MochiLucideIcon(
                                            when (media) {
                                                MediaFilter.Images -> "image"
                                                MediaFilter.Videos -> "video"
                                                MediaFilter.All -> "ellipsis-vertical"
                                            },
                                            size = 22.dp,
                                            tint = barColors.content,
                                            style = media.iconStyle(),
                                            contentDescription = "更多设置",
                                        )
                                    }
                                }
                            }
                        }
                    }
            },
        )
    }
}

/**
 * 双指缩放 → 连续的形变进度。
 *
 * - 在 [PointerEventPass.Initial] 阶段处理，比滚动容器更早拿到事件；一旦 consume，
 *   滚动容器在 Main 阶段就不会再当作拖动处理。
 * - 单指完全不碰，点击和上下滚动保持原样。
 * - 吐出去的是「带符号的连续进度」：正数 = 张开（少一列），负数 = 捏合（多一列）。
 *   按对数计算进度，指距变为初始值的 [PINCH_STEP] 倍走完一档，变为其平方根倍走完半档。
 * - 一次手势可以连续跨多档：跨过中间档位时由调用方（handlePinch）提前推进基准，
 *   手指不松就能接着往下一档走；只有走到列数范围端点时，进度才允许超过 1
 *   （最多 [MAX_PINCH]）画成轻微的橡皮筋过冲。
 * - 一次手势里只要出现过两指，就一直吃到手指全部松开，避免松掉一根手指后
 *   剩下那根被网格当成拖动，画面乱跳。
 */
@Composable
private fun pinchMorphModifier(columnRange: IntRange, onPinch: (Float) -> Unit, onEnd: () -> Unit): Modifier {
    // 仅在档位范围变化时重启手势监听。切列过程中的普通重组只更新回调，
    // 所以包一层 rememberUpdatedState，保证拿到的永远是最新回调（也就读得到最新列数）
    val latestPinch by rememberUpdatedState(onPinch)
    val latestEnd by rememberUpdatedState(onEnd)

    return remember(columnRange) {
        // 一次手势可以跨完当前设备的所有档位，端点再留一点橡皮筋余量。
        val maxPinch = (columnRange.last - columnRange.first) + (MAX_PINCH - 1f)
        Modifier.pointerInput(columnRange) {
            awaitEachGesture {
                // 第一根手指按下；不抢消费权，只是等手势开始
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

                var zooming = false
                var accumulated = 1f

                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (!zooming && event.changes.count { it.pressed } >= 2) {
                        zooming = true
                        accumulated = 1f
                    }
                    if (zooming) {
                        val zoom = event.calculateZoom()
                        if (zoom != 1f) {
                            accumulated *= zoom
                            // 不封顶在 1：端点处的多出来的部分交给网格画成过冲；
                            // 中间档位跨满 1 后由 handlePinch 推进基准继续往下一档走
                            val signed = (ln(accumulated) / LN_PINCH_STEP).coerceIn(-maxPinch, maxPinch)
                            latestPinch(signed)
                        }
                        // 吃掉事件：既不让列表跟着滚，也不让松手时误触发缩略图点击
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })

                if (zooming) latestEnd()
            }
        }
    }
}

@Composable
private fun GalleryCell(
    item: GalleryItem,
    /**
     * 这一格是不是某一组的段首；不是 null 就在格子上面多画一行分组标题。
     *
     * 标题挂在格子里（而不是当成网格里单独的一项）是为了保住组合结构：网格里只有
     * 「格子」这一种项，滚动时 Compose 才能按 key 把已有的块搬走、格子里的缩略图不会丢，
     * 见 MorphingGrid 上面的说明。网格量这一格时会多给 [GALLERY_HEADER_HEIGHT] 的高度。
     */
    header: GalleryGroup?,
    /**
     * 图片这一格的实际宽度。
     *
     * 段首那一格会被网格量成**整行宽**（标题要横跨整行），图片得自己收回到格子大小；
     * 用 lambda 是因为它要跟着列数形变一帧一帧变，在测量阶段读进度才不会和别的格子脱节。
     */
    imageWidth: () -> Dp,
    preview: GalleryPreviewState?,
    /** 图片由预览接管时保留占位，避免放大过程中在原处看到第二张。 */
    hidden: Boolean,
    targetPx: Int,
    /** 当前列数对应的圆角，格子和预览共用。 */
    radius: Dp,
    /** 编辑态：格子右上角显示复选框，点整格是「选中 / 取消」 */
    editing: Boolean,
    /** 编辑态里这一格是不是选中的 */
    selected: Boolean,
    onClick: () -> Unit,
    /** 长按：进入编辑态并选中这一格 */
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MochiTheme.colorScheme
    // 初值直接从内存缓存取：网格按滚动虚拟化，格子滑出去就被销毁、滑回来是新的组合体，
    // 每次都从 null 开始的话会先闪一帧灰底再解码。缓存里有图就一上来就是图
    var thumbnail by remember(item.uri) { mutableStateOf(GalleryImageCache.get(item.uri)) }

    // targetPx 变了（切到 1 列或切回来）就按新尺寸重解一遍；旧图先留着，不闪白
    LaunchedEffect(item.uri, targetPx) {
        // 内存里已经是这个尺寸了（典型情况：滚动导致格子被重建），不用再走一次 IO + 解码
        if (GalleryImageCache.isDecodedAt(item.uri, targetPx)) return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                if (item.isVideo) {
                    // 录像不是位图，BitmapFactory 解不出来（以前这里直接失败，格子里只剩一个摄像机图标）。
                    // 交给系统的缩略图服务抽首帧：它返回的是「补成方图」的版本，
                    // 但格子是 Crop 着画的，16:9 的画面补边后正好被裁回 16:9，看不到黑边
                    context.contentResolver
                        .loadThumbnail(item.uri, Size(targetPx, targetPx), null)
                        .asImageBitmap()
                } else {
                    decodeUri(context.contentResolver, item.uri, targetPx)?.asImageBitmap()
                }
            }.getOrNull()
        }
        if (decoded != null) {
            thumbnail = decoded
            // 顺手留一份给预览页当占位、也给「本格被重建」留一份，见 GalleryImageCache
            GalleryImageCache.put(item.uri, decoded, targetPx)
        }
    }

    // 选中时图片往里收一点（iOS 相册那种「被勾住」的缩进）：用动画过渡，勾上 / 取消都不硬跳。
    // 只在编辑态且选中的时候才缩；平时恒为 1，graphicsLayer 里读它不带来任何变化
    val selectProgressState = animateFloatAsState(
        targetValue = if (editing && selected) SELECTED_CELL_SCALE else 1f,
        label = "gallery-cell-select",
    )
    // lambda 形式：缩放读在绘制层，勾选状态变化只重绘这一层，不重组整格
    val selectProgress: () -> Float = { selectProgressState.value }

    // 这一段的第一张：标题压在格子上面，标题横跨整行、图片还是格子大小
    Column(Modifier.fillMaxSize()) {
        if (header != null) GalleryGroupHeader(header)

        // 尺寸由网格在测量阶段给定（形变中是连续变化的），这里只负责铺满和裁圆角。
        // 段首那一格拿到的是「整行宽」，图片用下面这个 layout 把自己收回到格子宽度
        val imageBoxModifier = if (header == null) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.layout { measurable, constraints ->
                val width = imageWidth().roundToPx().coerceIn(1, constraints.maxWidth)
                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                // 只占图片那么宽：剩下的横向空间留给标题用，图片仍然贴着左边
                layout(width, placeable.height) { placeable.place(0, 0) }
            }
        }

        // 只记录图片本身的坐标，排除分组标题。按 URI 关联，列表刷新后下标可能已变。
        // 转场直接取格子正在画的位图，即使内存缓存已淘汰它，也能从同一帧开始。
        val source = remember(item.uri, radius) {
            GalleryPreviewSource(radius) { thumbnail }
        }
        DisposableEffect(preview, source) {
            preview?.sources?.put(item.uri, source)
            onDispose { preview?.sources?.remove(item.uri, source) }
        }

        Box(
            imageBoxModifier
                // 有标题时这一格比图片高一行，用 weight 让图片吃掉剩下的高度，
                // 于是图片永远和网格的格子严丝合缝地重合
                .weight(1f)
                .onGloballyPositioned { source.coordinates = it }
                // 用同一个圆角值画格子和计算转场起点。隐藏时只改透明度，位置和图片仍可供预览读取。
                .graphicsLayer {
                    alpha = if (hidden) 0f else 1f
                    shape = MochiRoundedRectangle(radius)
                    clip = true
                }
                .background(scheme.surfaceContainerHigh)
                // 长按进编辑态、轻点开预览（编辑态里轻点是选中）。用 combinedClickable 而不是
                // 自己监听长按：它和滚动容器已经协调好了（手指一动就取消长按），
                // 不会在列表滚动时误触发
                .combinedClickable(
                    onLongClick = onLongPress,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val image = thumbnail
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    // 选中时图片往里收一点（iOS 相册那种「被勾住」的缩进），视觉上一眼分得出选没选
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = selectProgress()
                            scaleX = s
                            scaleY = s
                        },
                )
            } else {
                MochiLucideIcon(
                    if (item.isVideo) "video" else "image",
                    size = 24.dp,
                    tint = scheme.onSurfaceVariant,
                )
            }
            if (item.isVideo) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(3.dp),
                ) {
                    MochiLucideIcon("video", size = 12.dp, tint = Color.White, optical = false)
                }
            }
            // 长按进入编辑时，先让勾选圈以空心状态参与一次组合，再交给 Mochi 描绘首个对勾。
            // 滚动回来时按当前编辑状态初始化，已经选中的图片不会重复播放。
            var wasEditing by remember(item.uri) { mutableStateOf(editing) }
            if (wasEditing != editing) SideEffect { wasEditing = editing }

            // 编辑态：右上角一个勾选圈。它只负责显示（onCheckedChange = null），
            // 点击整格都归 combinedClickable 管，点圈上和点图片上是一回事。
            // 空心圈画成白色：压在任意一张截图上都看得见（默认的灰圈遇到深色图就没了）
            if (editing) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    MochiCheckbox(
                        checked = selected && wasEditing,
                        onCheckedChange = null,
                        colors = MochiCheckboxDefaults.colors(ring = Color.White),
                    )
                }
            }
        }
    }
}

/** Switch 的截图和录像都是 16:9。设置里的缩略预览共用图库的比例、边距、间距和圆角。 */
internal const val SCREENSHOT_ASPECT = 16f / 9f

/**
 * 相册页顶栏的两行标题。
 *
 * - 大标题（first）：标准模式筛选后显示游戏名；按软件分组时显示顶部的软件名，
 *   按时间分组时省略日期，不分组时显示顶部那一项的日期（今年省略年份）；
 *   还没读到东西时给空串，让位给正文的空状态。
 * - 小标题（second）：按时间分组时隐藏，按软件分组时显示「本组 / 总数」；
 *   不分组的日常视图里两者是一样的，就只写一个总数。空列表不显示（空状态里已经说过了）。
 *
 * 返回 Pair 而不是 data class：只有两项，就地解构够用，不多造类型。
 */
private fun galleryTitles(
    items: List<GalleryItem>,
    topIndex: Int,
    filters: List<GameFilter>,
    activeFilter: String?,
    grouping: GalleryGrouping,
    activeGroup: GalleryGroup?,
    loading: Boolean,
): Pair<String, String?> {
    val active = activeFilter?.let { key -> filters.firstOrNull { it.key == key } }
    val top = items.getOrNull(topIndex)
    val title = when {
        active != null -> active.label
        loading -> "正在读取相册"
        // 时间分组的日期已写在网格里。即使分组数据尚未就绪，也不要回退到单项日期。
        grouping == GalleryGrouping.Time -> ""
        activeGroup != null -> activeGroup.label
        top != null -> formatGalleryDate(top)
        else -> ""
    }
    val subtitle = when {
        // 时间分组不展示数量，避免滚动时顶栏反复切换各日期的项数。
        grouping == GalleryGrouping.Time -> null
        top == null -> null
        // 分组时把「本组多少项 / 全库多少项」一起给出来
        activeGroup != null -> "${activeGroup.count} / ${items.size} 项"
        else -> "${items.size} 项"
    }
    return title to subtitle
}

/**
 * 顶栏大标题上的日期：取当前滚到顶部的那张图的截图时间。
 *
 * 优先用 [GalleryItem.capturedAt]（从 Switch 命名里解出的真实截图时间），没有的话退回
 * [GalleryItem.dateAdded]（媒体库的加入时间，单位为秒）。未分组时保留具体日期。
 */
private fun formatGalleryDate(item: GalleryItem): String {
    val date = item.capturedAt?.toLocalDate()
        ?: Instant.ofEpochSecond(item.dateAdded).atZone(ZoneId.systemDefault()).toLocalDate()
    return date.galleryDateLabel(LocalDate.now().year)
}

/**
 * 相册顶栏那一组按钮里当前展开的是哪个菜单。
 *
 * 两颗按钮共用一个 MochiBarGroup 胶囊，展开菜单时整个胶囊会被菜单接管，
 * 所以同一时刻只允许一个菜单展开；用 enum 而不是两个 Boolean，省得两边同时为 true。
 */
private enum class GalleryBarMenu { None, Filter, More }

/** 顶栏渐变里「保持全不透」的顶部占比：再往下才淡出。调大 = 实色往下多延伸一点。 */
private const val SOLID_TOP_FRACTION = 0.55f

/** 渐变背景在顶栏底下再向下延伸的距离：让淡出尾巴更长，和内容区的交接更柔。 */
private val GRADIENT_EXTENSION = 24.dp

/** 渐隐与标题分层，玻璃只采样背景，不把文字和按钮自身录进去。 */
@Composable
private fun GalleryTitleBackground(topInset: Dp, backgroundProgress: () -> Float) {
    val background = MochiDefaults.groupedBackground()
    val extensionPx = with(LocalDensity.current) { GRADIENT_EXTENSION.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(topInset + MochiTitleBarDefaults.Height + GRADIENT_EXTENSION)
            // 背景画在绘制层：alpha 跟着滚动进度走，不触发重组。
            .drawBehind {
                val alpha = backgroundProgress().coerceIn(0f, 1f)
                if (alpha > 0f) {
                    val solid = background.copy(alpha = background.alpha * alpha)
                    // 内容区的底边（= 背景层底边减去延伸量）就是原本顶栏的落脚点。
                    // 实色段按「原顶栏高 × 占比」算成 px，保持物理高度不变；总高多了 24dp，
                    // 于是只有淡出尾巴被拉长，实色段不受影响。
                    val barBottomPx = size.height - extensionPx
                    val solidEnd = (barBottomPx * SOLID_TOP_FRACTION) / size.height
                    // 终点必须是「同一颜色 + alpha=0」，不能直接用 Color.Transparent：
                    // 后者是透明的黑（0x00000000），而 lerp 是在颜色空间里插值 RGB 的，
                    // 于是浅色模式下会把浅底一路拉向黑，渐隐尾巴看起来是一层灰黑色的雾。
                    // 自己按 alpha 归零，RGB 不变，只有不透明度衰减，深浅两套主题都干净。
                    val transparentSameHue = solid.copy(alpha = 0f)
                    val stops = buildList {
                        add(0f to solid)
                        MochiSmoothGradient.stops(solid, transparentSameHue).forEach { (t, color) ->
                            add(solidEnd + (1f - solidEnd) * t to color)
                        }
                    }
                    drawRect(Brush.verticalGradient(*stops.toTypedArray()))
                }
            },
    )
}

/**
 * 相册页专用顶栏：标题左对齐 + 上不透下透的渐变背景。
 *
 * 不用 [MochiTitleBar] 的两个原因：它的标题行写死 `Alignment.Center`（标题和副标题都居中），
 * 背景走 `mochiScrollEdgeFade`（整条实心 + 底部一小段渐隐尾巴）。这里两样都要改，所以照着
 * mochi 的尺寸规范自己拼一个，尺寸/间距仍复用它的默认值，视觉上和别页保持一致：
 * - 高度 = 状态栏 + [MochiTitleBarDefaults.Height]，左右留 [MochiButtonDefaults.BarHorizontalPadding]
 * - 标题字号沿用 `navTitle`（17sp 半粗），副标题沿用原来那档 12sp footnote
 * - 渐变用 [MochiSmoothGradient] 的色标：顶部 [SOLID_TOP_FRACTION] 一段保持全不透，
 *   剩下的往下 smoothstep 淡到全透明（两端没有折线），并在顶栏底下再多铺 [GRADIENT_EXTENSION]；
 *   想让实色再多占一点就调大那个比例，想让淡出更长就调大延伸量。
 *   alpha 仍跟滚动进度联动，内容停在顶部时不盖住第一行
 *
 * @param title 大标题（日期 / 游戏名）
 * @param subtitle 小标题（数量），null 时不占位置
 * @param actions 右上角按钮，和 mochi 顶栏的 actions 用法一致
 */
@Composable
private fun GalleryTitleBar(
    topInset: Dp,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    val scheme = MochiTheme.colorScheme

    Box(modifier.fillMaxWidth()) {

        // 内容占原本的顶栏高度，底下用 Spacer 把父 Box 撑高，给背景多出的那截留地方
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = topInset)
                    .height(MochiTitleBarDefaults.Height)
                    .padding(horizontal = MochiButtonDefaults.BarHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 标题靠左：两行叠在 Column 里，weight 撑满到按钮前的空间，长标题由 Ellipsis 收尾
                Column(
                    Modifier
                        .weight(1f)
                        // 左间距 4dp：文字不要紧贴栏边，和栅格的视觉留白对齐。
                        // 加在 Column 上而不是单个 Text 上，标题和小标题才会一起右移、保持左对齐。
                        .padding(start = 4.dp, end = 8.dp),
                ) {
                    // 时间分组没有标题时跳过文字布局，右侧操作按钮仍然可用。
                    if (title.isNotEmpty()) {
                        MochiBlurText(
                            title,
                            style = MochiTheme.textStyles.navTitle,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // 小标题（数量）：换数字本来就走模糊替换；进 / 出编辑态时整行出现 / 消失，
                    // 也用同一套模糊，高度跟着平滑过渡，大标题不会「啪」地跳一格。
                    // 淡出途中要画原来那句（那时入参已经是 null 了），所以把最后一个非空值记下来
                    var lastSubtitle by remember { mutableStateOf(subtitle) }
                    if (subtitle != null) lastSubtitle = subtitle
                    MochiBlurVisibility(subtitle != null) {
                        MochiBlurText(
                            lastSubtitle.orEmpty(),
                            style = MochiTheme.textStyles.footnote.copy(fontSize = 12.sp, lineHeight = 14.sp),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
            Spacer(Modifier.height(GRADIENT_EXTENSION))
        }
    }
}

/**
 * 网格左右留白。
 *
 * 和格间距一起决定「疏密」：3 列时间距只有 4dp，左右再留 16dp 会让两侧显得空，
 * 整块看着比中间稀。12dp 和 3 列的间距比例更顺，1 列时也不至于贴到屏幕边缘。
 */
internal val GRID_SIDE_PADDING = 12.dp

/** 筛选菜单里图标的边长：菜单行高 52dp，20dp 的方块和 20sp 的行内文字视觉上齐平。 */
private val ICON_SIZE = 20.dp

/**
 * 每档列数的格子间距：列越少格子越大，留白也跟着放宽；
 * 3、4 列共用紧凑间距，平板开小窗时也给缩略图留够空间。
 */
internal fun gallerySpacing(columns: Int): Dp = when (columns) {
    1 -> 12.dp
    3, 4 -> 4.dp
    else -> 8.dp
}

/**
 * 每档列数的圆角和间距一起收，3、4 列使用小圆角，避免缩略图边缘裁切过多。
 */
internal fun galleryCorner(columns: Int): Dp = when (columns) {
    1 -> 14.dp
    3, 4 -> 6.dp
    else -> 10.dp
}

/**
 * 筛选按钮 / 菜单项的图标：按筛选 key 画。
 *
 * 菜单每一行和顶栏按钮共用这一份，所以选了哪一项，按钮上的图标就和菜单里那一行长得一样。
 * 游戏项使用彩色位图（[GameIcon]，不接受 tint），其余三档的 Lucide 矢量图标按传入的 tint 着色。
 */
@Composable
private fun FilterIcon(
    key: String?,
    tint: Color,
    size: Dp = ICON_SIZE,
) {
    when (key) {
        null -> MochiLucideIcon("images", size = size, tint = tint)
        SYSTEM_KEY -> MochiLucideIcon("layout-grid", size = size, tint = tint)
        OTHER_KEY -> MochiLucideIcon("circle-question-mark", size = size, tint = tint)
        else -> GameIcon(titleId = key, size = size)
    }
}

/** 顶栏和筛选入口共用同一规则，切回全部内容时恢复默认轮廓。 */
private fun MediaFilter.iconStyle() =
    if (this == MediaFilter.All) MochiIconStyle.Outline else MochiIconStyle.Filled

/** 每个选项都携带对应的枚举值，调整显示顺序不会改变点击结果。 */
private val MEDIA_MENU_ENTRIES = listOf(
    Triple(MediaFilter.All, "全部内容", "images"),
    Triple(MediaFilter.Images, "仅显示图片", "image"),
    Triple(MediaFilter.Videos, "仅显示视频", "video"),
)

/** 菜单可同时选中媒体类型、分组和排序，统一用实心图标和主题色标记。 */
private fun galleryMenuItem(label: String, iconName: String, selected: Boolean, onClick: () -> Unit) = MochiItem(
    onClick = onClick,
    label = label,
    icon = { tint ->
        MochiLucideIcon(
            iconName,
            size = ICON_SIZE,
            tint = if (selected) MochiTheme.colorScheme.primary else tint,
            style = if (selected) MochiIconStyle.Filled else MochiIconStyle.Outline,
        )
    },
)

/**
 * 「排序」子菜单提供按拍摄时间（默认）和按加入时间两种选择。
 *
 * 顺序和 [GallerySortOrder] 的声明顺序一致，但点击是按这个列表本身取的，
 * 所以以后调顺序只改这里也不会错位。每项：排序方式 + 标签 + 图标名。
 *
 * 图标是「输入在哪」的暗示：拍摄是相机，加入是时钟（传进来的那一刻）。
 */
private val SORT_MENU_ENTRIES = listOf(
    Triple(GallerySortOrder.Captured, "按拍摄时间", "camera"),
    Triple(GallerySortOrder.Added, "按加入时间", "clock"),
)

/** 分组与排序分别选择，切换分段方式时保留当前的时间顺序。 */
private val GROUP_MENU_ENTRIES = listOf(
    Triple(GalleryGrouping.None, "不分组", "circle-off"),
    Triple(GalleryGrouping.App, "按软件分组", "grid-2x2"),
    Triple(GalleryGrouping.Time, "按时间分组", "calendar-days"),
)

/** 弹窗里插图的显示尺寸：源图 256×128，按 2:1 缩小，放在对话框里刚好占一行。 */
private val OTHER_TIP_ILLUS_WIDTH = 224.dp
private val OTHER_TIP_ILLUS_HEIGHT = 112.dp

/**
 * 筛到「其他」时弹一次的说明框：插图 + 一句话 + 「不再提示」。
 *
 * 用库里的 [MochiDialog] 而不是往网格里插一张卡：网格为了双指形变是自己排版的
 * （见 MorphingGrid），往里面塞一种新格子会打乱它的下标和虚拟化；弹窗则完全独立，
 * 关掉就走，不需要动网格的任何尺寸。
 *
 * 「不再提示」和扫码风险提示是同一个套路：勾选框整行可点，任何一条出路（按钮、
 * 返回键）都会先看这个勾，勾了就写设置。弹窗本身不管设置，只把决定抛出去。
 *
 * @param visible 由页面控制：每次切进「其他」才为 true，停在这一组时不会反复弹
 */
@Composable
internal fun OtherCategoryTipDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onDontShowAgain: () -> Unit,
) {
    var dontShow by remember { mutableStateOf(false) }
    val haptics = rememberMochiHaptics()

    // 每次重新弹出来都从「没勾」开始，免得上一轮勾的那一半跟着回来
    LaunchedEffect(visible) {
        if (visible) dontShow = false
    }

    // 三条出路（知道了 / 返回键 / 点外面）都走这里，勾了就先写设置再关
    fun close(after: () -> Unit) {
        if (dontShow) onDontShowAgain()
        after()
    }

    MochiDialog(
        visible = visible,
        onDismissRequest = { close(onDismiss) },
        title = "关于「其他」分类",
        message = "无法识别的软件、部分系统软件，以及体验版游戏等会在此显示。",
        icon = {
            // MochiDialog 的 icon 位没有尺寸限制，可以直接放这张 2:1 的插画。
            // 源图是单色矢量（白色路径），染成主题主色，深浅色模式都跟着换
            Row(
                Modifier
                    .fillMaxWidth()
                    // 和标题拉开一点距离：对话框自带的 4dp 不够，插图又是一整块色块
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.illus_other_titles),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(MochiTheme.colorScheme.primary),
                    modifier = Modifier.size(
                        width = OTHER_TIP_ILLUS_WIDTH,
                        height = OTHER_TIP_ILLUS_HEIGHT,
                    ),
                )
            }
        },
        actions = persistentListOf(
            MochiDialogAction(
                label = "知道了",
                role = MochiDialogActionRole.Primary,
                onClick = { close(onDismiss) },
            ),
        ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                // 点整行都能勾选；圈只负责显示，省得点两下
                .toggleable(
                    dontShow,
                    role = Role.Checkbox,
                    interactionSource = null,
                    indication = null,
                ) {
                    haptics.confirm()
                    dontShow = it
                },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MochiCheckbox(dontShow, onCheckedChange = null)
            Text(
                "不再提示",
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 分组标题行的高度 = 标题行本身（[GALLERY_HEADER_LINE_HEIGHT]）+ 上边距 [GALLERY_HEADER_TOP_GAP]。
 *
 * 上边距是给「跟上一组拉开距离」用的：上一组的最后一行图片下面本来只有正常的行间距，
 * 不加这一截，标题会像是贴着上一组的尾巴。这段高度网格也会算进去（见 MorphingGrid 的 headerHeight），
 * 所以排版上不会和图片重叠。
 */
private val GALLERY_HEADER_TOP_GAP = 16.dp

/** 标题这一行本身的高度：图标和文字在这一段里竖直居中。 */
private val GALLERY_HEADER_LINE_HEIGHT = 44.dp

/** 网格要给段首那一格多留的总高度。 */
private val GALLERY_HEADER_HEIGHT = GALLERY_HEADER_LINE_HEIGHT + GALLERY_HEADER_TOP_GAP

/**
 * 日期标题只显示文字，软件标题保留筛选菜单图标。两者共用行高，网格的滚动定位保持一致。
 */
@Composable
private fun GalleryGroupHeader(group: GalleryGroup) {
    val scheme = MochiTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .height(GALLERY_HEADER_HEIGHT)
            .padding(
                top = GALLERY_HEADER_TOP_GAP,
                // 日期从缩略图左沿向内收 8dp，软件图标仍沿用原来的 2dp 边距。
                start = if (group.appKey == null) 8.dp else 2.dp,
                end = 2.dp,
            ),
        // 竖直居中：图标和文字在这一行里对齐同一条中线，上下留白自然对称。
        // 贴底对齐会让图标压在文字基线上、整行看着往下坠（文字本身还带着下沿的降部）
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (group.appKey != null) {
            FilterIcon(group.appKey, tint = scheme.onSurfaceVariant, size = 22.dp)
        }
        MochiBlurText(
            group.label,
            style = MochiTheme.textStyles.subhead.copy(fontWeight = FontWeight.SemiBold),
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 分段时顶栏大标题取的那张图的下标。
 *
 * 分段后每一段前面都多一行标题，y 不再是「行号 × 行高」，得一段一段往下累加，
 * 找到滚动位置落在哪一段、再在这一段里折算成第几行。
 * 只用第一套（当前列数）的几何：这里的 y 只是给顶栏标题取个近似值，
 * 行高跟网格同一个公式，误差最多半行。
 */
private fun topIndexInGroups(
    groups: List<GalleryGroup>,
    columns: Int,
    rowHeightPx: Float,
    headerPx: Float,
    offset: Float,
    itemCount: Int,
): Int {
    var y = 0f
    groups.forEachIndexed { index, group ->
        val rows = ceil(group.count / columns.toFloat()).toInt()
        val blockHeight = headerPx + rows * rowHeightPx
        // 落在这一段里（或者是最后一段：滚过头了也归到它）
        if (offset < y + blockHeight || index == groups.lastIndex) {
            val inGroup = offset - y - headerPx
            val row = (inGroup / rowHeightPx).toInt().coerceAtLeast(0)
            return (group.start + row * columns)
                .coerceIn(group.start, group.start + group.count - 1)
        }
        y += blockHeight
    }
    return (itemCount - 1).coerceAtLeast(0)
}

/** 指距扩大到初始值的两倍或缩小到一半时走完一档，增大该值可同时延长两个方向的行程。 */
private const val PINCH_STEP = 2f
private val LN_PINCH_STEP = ln(PINCH_STEP)

/** 手势进度（单档内）最多报到 1.6：端点处再往上也没有画面可看（网格那边会顶住），免得数值乱飞。 */
private const val MAX_PINCH = 1.6f

/** 松手时走了一半以上就把这一档补完，否则弹回。 */
private const val COMMIT_THRESHOLD = 0.5f

/**
 * 手势进度越过这条线就震一下。
 *
 * 比提交阈值（0.5）靠后一点：捏到一半就震等于提前宣布「要切了」，可这时候松手是可能弹回的；
 * 越过 0.7 之后基本就是一路走到底，这时候的触感才对应得上画面接下来会发生的事。
 */
private const val HAPTIC_THRESHOLD = 0.7f

/**
 * 松手后补完 / 弹回的动画：弹簧。
 *
 * 阻尼取满（不过冲）：列数切换是靠「两套快照交叉淡化」完成的，进度一旦越过 1 再弹回来，
 * 画面会先闪出一层目标的轮廓、再退回去，看着像抖了一下。刚度按 mochi 那套 iOS 风格来
 * （约 0.3 秒落位），单 tween 出来的直线感就没了。
 */
private val SETTLE_SPRING = spring<Float>(dampingRatio = 1f, stiffness = 420f)

/**
 * 网格缩略图一律按这个边长解码。
 *
 * 相册里出现的永远是这一档，所以没必要按列数分档：尺寸一恒定，`GalleryImageCache.isDecodedAt`
 * 永远命中，切列数时一次解码都不会发生（分档的话每次跨档都要重解，重解那一帧看着就是闪）。
 */
private const val GALLERY_THUMBNAIL_PX = 720

/** 编辑态里选中的格子，图片缩到这么大（iOS 相册那种「被勾住」的缩进）。 */
private const val SELECTED_CELL_SCALE = 0.86f
