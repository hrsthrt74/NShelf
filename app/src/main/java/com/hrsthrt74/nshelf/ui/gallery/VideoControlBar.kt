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

import ui.feice.mochi.effect.glass.MochiGlassSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.utils.rememberMochiHaptics
import ui.feice.mochi.theme.MochiTheme

/** 收起时的轨道粗细。两条都比「一条发丝」粗一档：视频的进度是用来「看还剩多少」的，不是装饰线。 */
private val TRACK_THIN = 6.dp

/** 拖进度时轨道再粗一档，手指按在哪儿一清二楚。 */
private val TRACK_THICK = 12.dp

/** 轨道外面那圈可触摸区域：轨道再细，手指也得落得下来。 */
private val TRACK_TOUCH_HEIGHT = 36.dp

/** 左右两个图标按钮的可点范围。 */
private val SIDE_BUTTON_SIZE = 40.dp

/**
 * 拖进度的死区。
 *
 * 手指按着不动时，触摸屏照样会报零点几像素的坐标抖动 —— 换算成时间就是几十上百毫秒，
 * 进度条会自己往前蹭。这点位移本来也不该被当成「拖」。
 */
private val SCRUB_DEADZONE = 2.dp

/** 两侧按钮让位 / 回来的时长。轨道跟着这个节奏变长。 */
private const val SIDE_TOGGLE_MS = 200

/**
 * 两侧按钮退场时糊掉的程度。
 *
 * 只做淡出的话，图标是「一下子变淡」；加一层模糊才是「虚掉」——
 * 左边那颗在暂停时会先经历一次 pause → play 的模糊交叉淡化，右边如果只是淡出，
 * 两边的手感就不一样了。6dp 够虚，再大整块就散开了。
 */
private val SIDE_BLUR = 6.dp

/**
 * 胶囊的固定圆角。
 *
 * 不用 [MochiCapsule]：那个的圆角是「高度的一半」，高度一变圆角就跟着变 ——
 * 展开时胶囊长高，圆角同时变大，看起来像整条在缩放，而不是「同一张卡片变高了」。
 * 钉死 28dp：收起时（56dp 高）正好是半圆，展开时（74dp 高）是一枚圆角矩形，两端仍然是圆的。
 */
private val BAR_CORNER = 28.dp

/**
 * 视频控制条：左边播放 / 暂停，中间进度，右边静音。
 *
 * 收起时是一条细轨 + 两个按钮（参考 iOS 相册播放中的那条）；
 * 手指按住进度条时两个按钮让位、轨道变长变粗，上方露出「当前精确时间 / 总时长」。
 *
 * 布局是上下两段：
 *
 * ```
 * ┌──────────────────────────────┐
 * │ 00:11.28              00:29  │  ← 高度从 0 长出来，只影响胶囊顶边
 * ├──────────────────────────────┤
 * │ [⏸]  ────────●────────  [🔇] │  ← 高度恒为 40dp，永远不挪
 * └──────────────────────────────┘
 * ```
 *
 * 时间行如果塞进下面那一行里，它一出现就会把按钮和轨道整体往下推，而胶囊还没长高，
 * 那一下看着就是「先掉下去、再被顶回来」。
 *
 * 至于「按钮让位 → 轨道左边缘跟着左移 → 手指的坐标凭空缩水」这个坑，解法在下面
 * [trackLeftInWindow] 那段：把局部坐标还原成窗口坐标再算差值，节点自己怎么动都不影响读数。
 *
 * @param onScrubChange 开始 / 结束拖进度。外面靠它暂停「自动收起控件」的计时：
 *   手还在屏上就和用户抢界面，是最容易被骂的那种自作聪明
 */
@Composable
internal fun VideoControlBar(
    state: VideoPlaybackState,
    onScrubChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MochiButtonDefaults.barColors()
    val scheme = MochiTheme.colorScheme

    // 触感：播放 / 静音两个按钮点一下给一声轻 click。
    // 拖进度条不震 —— 那是连续动作，一路都在震会变成噪音
    val haptics = rememberMochiHaptics()

    // 时间一律用等宽数字（tnum）。
    // 默认的比例数字里「1」比「8」窄，拖进度时读数每变一次整行宽度就抖一下，
    // 左右两端的数字会互相推着走 —— 等宽之后每一位占的格子一样，读数像仪表盘一样稳
    val timeStyle = MochiTheme.textStyles.footnote.copy(fontFeatureSettings = "tnum")

    // -1 = 没在拖，跟着播放器走；>= 0 = 手指按下的位置，以它为准
    var scrubMs by remember { mutableLongStateOf(-1L) }
    var scrubbing by remember { mutableStateOf(false) }
    // 按下之前在不在播：松手后只有「本来在播」才自动接着播，暂停状态不该被这一下弄响
    var resumeAfterScrub by remember { mutableStateOf(false) }

    // 轨道这一格在窗口里的左边缘。
    //
    // 为什么需要它：PointerInputChange.position 是「相对当前节点」的坐标。展开时两个按钮让位，
    // 轨道整块往左长，同一根手指的 x 就会凭空少掉 40dp —— 直接拿它算位移，进度会往回跳。
    // 每次布局后把节点的窗口位置记下来，用「节点位置 + 局部坐标」还原成手指在屏幕上的绝对位置，
    // 节点自己怎么动都抵消掉了。这里不需要额外补偿帧延迟：pointer 事件和这份坐标用的是同一帧的布局
    var trackLeftInWindow by remember { mutableFloatStateOf(0f) }

    // pointerInput 的协程体只启动一次，捕获的 lambda 不跟着重组更新，包一层拿到最新的
    val latestScrubChange by rememberUpdatedState(onScrubChange)

    val trackThickness by animateDpAsState(
        targetValue = if (scrubbing) TRACK_THICK else TRACK_THIN,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "videoTrackThickness",
    )
    // 两侧按钮的「在场程度」：1 = 正常，0 = 完全让位。
    // 宽度、透明度、模糊全挂在这一个值上，左右两边的消失才是同一个手感 ——
    // 只淡出不模糊的话，右边那颗静音图标会「硬邦邦地消失」，跟左边暂停时那层模糊对不上
    val sidePresence by animateFloatAsState(
        targetValue = if (scrubbing) 0f else 1f,
        animationSpec = tween(durationMillis = SIDE_TOGGLE_MS),
        label = "videoSidePresence",
    )

    val duration = state.durationMs
    val shown = if (scrubMs >= 0L) scrubMs else state.positionMs
    val ratio = if (duration > 0L) (shown.toFloat() / duration).coerceIn(0f, 1f) else 0f

    // 视频控制栏与下方操作栏取样同一帧，沿用原来的圆角和展开高度。
    MochiGlassSurface(modifier = modifier.fillMaxWidth(), cornerRadius = BAR_CORNER) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(MochiRoundedRectangle(BAR_CORNER))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            // ---------- 上：时间行 ----------
            // 高度用 expandVertically 从 0 长出来，而不是直接占位：整条胶囊就是靠它变高的，
            // 高度和内容在同一帧里一起变，下面那一行完全感觉不到
            AnimatedVisibility(
                visible = scrubbing,
                enter = fadeIn(tween(140)) + expandVertically(
                    animationSpec = tween(170),
                    expandFrom = Alignment.Top,
                ),
                exit = fadeOut(tween(90)) + shrinkVertically(
                    animationSpec = tween(140),
                    shrinkTowards = Alignment.Top,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 左右和下面轨道对齐（外层已经留了 12dp，这一格再留 8dp）；
                        // 上面多给 4dp：时间行紧贴着胶囊顶边会显得挤，而且它是往上「长」出来的，
                        // 留出这段空白，展开的过程才像推开一条边，而不是文字从缝里挤出来
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 0.dp),
                ) {
                    Text(
                        text = formatScrubClock(shown),
                        style = timeStyle,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatClock(duration),
                        style = timeStyle,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            // ---------- 下：按钮 + 轨道 ----------
            // 高度写死成按钮那么高（40dp）：两侧按钮淡出后 Row 不会塌，胶囊也不会跟着矮一截。
            // 拖动时变高的只有上面那段时间行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SIDE_BUTTON_SIZE),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // ---------- 左：播放 / 暂停 / 重播 ----------
                // 展开时横向让位，把宽度让给轨道（这就是「进度条变长」的来源）
                Column(
                    modifier = Modifier
                        // 宽度跟着在场程度走：从 40dp 收到 0，轨道顺势变长
                        .width(SIDE_BUTTON_SIZE * sidePresence)
                        .height(SIDE_BUTTON_SIZE)
                        .clipToBounds(),
                ) {
                    Box(
                        modifier = Modifier
                            // requiredSize：外面那层正在缩到 0，这里不能被约束压扁，
                            // 否则图标会先被拉成一条线再消失。让它保持原尺寸，由 clipToBounds 裁掉
                            .requiredSize(SIDE_BUTTON_SIZE)
                            .graphicsLayer { alpha = sidePresence }
                            .blur(
                                radius = SIDE_BLUR * (1f - sidePresence),
                                edgeTreatment = BlurredEdgeTreatment.Unbounded,
                            )
                            .clip(CircleShape)
                            .clickable(
                                enabled = !scrubbing,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                // 播放 / 暂停 / 重播都算「拨了一下开关」：一下轻 click，
                                // 和设置页里的开关同一个手感
                                haptics.confirm()
                                state.togglePlay()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // 播放 / 暂停 / 重播之间用 mochi 的模糊交叉淡化：这三个符号的形状差得太远
                        // （三角 vs 两条竖线），硬切会「啪」地闪一下，是整条控制条里最刺眼的一处
                        MochiBlurCrossfade(
                            targetState = playIconOf(state.ended, state.isPlaying),
                            transition = MochiBlurTransitions.Replace,
                        ) { icon ->
                            MochiLucideIcon(
                                name = icon,
                                size = 22.dp,
                                tint = colors.content,
                                contentDescription = when (icon) {
                                    "pause" -> "暂停"
                                    "rotate-ccw" -> "重播"
                                    else -> "播放"
                                },
                            )
                        }
                    }
                }

                // ---------- 中：轨道 ----------
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .height(TRACK_TOUCH_HEIGHT)
                        // 每次布局后记下自己在窗口里的位置，供拖动换算用
                        .onGloballyPositioned { coordinates ->
                            trackLeftInWindow = coordinates.positionInWindow().x
                        }
                        .pointerInput(duration) {
                            if (duration <= 0L) return@pointerInput

                            // 按下就展开、按住一直跟手：不走 detectHorizontalDragGestures，
                            // 那个要过了 touch slop 才回调，「按住不动看时间」这个动作就没了
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                // 这一下归我们：不消费的话 pager 会顺手把页面翻走
                                down.consume()
                                scrubbing = true
                                latestScrubChange(true)
                                // 松手之后要不要接着播，看按下那一刻用户「想不想看」：
                                //   正在播   → 接着播
                                //   已经播完 → 也算想看：往回拖本来就是为了重看那一段，松手就该从新位置播下去
                                //   手动暂停 → 保持停着，不能被一次没要求的拖动弄响
                                //
                                // 但按下这一刻必须无条件 pause()：播完时 playWhenReady 仍然是 true，
                                // 不把它按下去的话，预览 seek 一次它就自己开播了 —— 手指还按在进度条上、
                                // 画面先动起来，看着像「我还没动手它自己就播了」
                                resumeAfterScrub = state.isPlaying || state.ended
                                state.pause()

                                // 相对拖动：把手指按住那一刻的位置当成「抓取点」，之后移动了多少像素，
                                // 进度就走多少 —— 而不是「手指落在轨道的百分之几，视频就跳到百分之几」。
                                // 后者一点就跳，想点一下把控件叫出来、或者手滑按到轨道上，视频都会跑掉
                                val originMs = state.positionMs.coerceAtLeast(0L)
                                // 抓取点记成**窗口坐标**：之后按钮让位、轨道变长，这个值永远是手指
                                // 按在屏幕上的那个绝对位置，不会跟着布局漂
                                val originWindowX = trackLeftInWindow + down.position.x
                                var targetMs = originMs
                                scrubMs = originMs

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    // 同样还原成窗口坐标再相减，两边用的是同一套基准
                                    val windowX = trackLeftInWindow + change.position.x
                                    val dx = windowX - originWindowX
                                    // 先过死区：手指站稳时的那点坐标抖动不该推动进度
                                    if (abs(dx) < SCRUB_DEADZONE.toPx()) continue
                                    // 宽度必须**每次现读**，不能在协程开头存一份：
                                    // 这个 block 在 modifier 挂上时就启动了，那一刻这一列很可能还没测量完，
                                    // size.width 是 0，兜底成 1 之后「手指挪一点点」就等于是拖满整条 ——
                                    // 7.5 秒的视频会让 0.2px 的抖动算出 1.4 秒
                                    val width = size.width.toFloat().coerceAtLeast(1f)
                                    // 手指可以拖出轨道外面继续微调，范围靠 coerce 兜住
                                    val deltaMs = (dx / width * duration).toLong()
                                    targetMs = (originMs + deltaMs).coerceIn(0L, duration)
                                    scrubMs = targetMs
                                    // 实时预览：让画面跟着手指走（节流和「跳关键帧」的策略在 state 那边）。
                                    // 播放器本来就是暂停的，所以这里只是「挪到某一帧」，不会有声音
                                    state.previewSeek(targetMs)
                                }

                                // 松手才 seek：每动一像素就 seek 一次，解码器会反复重排，画面卡成幻灯片。
                                // 没拖动过（或者拖出去又拖回来）就干脆别动播放器 —— 对同一个位置 seek
                                // 也会让它丢帧重建，明明是「看一眼时间」，画面不该抖那一下
                                if (targetMs != originMs) state.seekTo(targetMs)
                                if (resumeAfterScrub) state.play()
                                resumeAfterScrub = false
                                scrubMs = -1L
                                scrubbing = false
                                latestScrubChange(false)
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // 轨道底色
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(trackThickness)
                            .clip(CircleShape)
                            .background(colors.content.copy(alpha = 0.22f)),
                    )
                    // 已播部分
                    Box(
                        Modifier
                            .fillMaxWidth(ratio)
                            .height(trackThickness)
                            .clip(CircleShape)
                            .background(colors.content.copy(alpha = 0.9f)),
                    )
                }

                // ---------- 右：静音 ----------
                Column(
                    modifier = Modifier
                        .width(SIDE_BUTTON_SIZE * sidePresence)
                        .height(SIDE_BUTTON_SIZE)
                        .clipToBounds(),
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(SIDE_BUTTON_SIZE)
                            .graphicsLayer { alpha = sidePresence }
                            // 和左边同一个模糊刻度：拖动时它也该「虚掉再消失」，
                            // 而不是单纯缩成一个点
                            .blur(
                                radius = SIDE_BLUR * (1f - sidePresence),
                                edgeTreatment = BlurredEdgeTreatment.Unbounded,
                            )
                            .clip(CircleShape)
                            .clickable(
                                enabled = !scrubbing,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                // 静音也是开关：和左边同一套触感
                                haptics.confirm()
                                state.toggleMute()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // 静音 / 有声也走同一套淡化：让喇叭右边的叉号和声波平滑切换
                        MochiBlurCrossfade(
                            targetState = if (state.muted) "volume-x" else "volume-2",
                            transition = MochiBlurTransitions.Replace,
                        ) { icon ->
                            MochiLucideIcon(
                                name = icon,
                                size = 22.dp,
                                tint = colors.content,
                                contentDescription = if (icon == "volume-x") "取消静音" else "静音",
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 按钮此刻该画哪个图标：播完是重播，在播是暂停，其余是播放。 */
private fun playIconOf(ended: Boolean, isPlaying: Boolean): String = when {
    ended -> "rotate-ccw"
    isPlaying -> "pause"
    else -> "play"
}

/**
 * 拖进度时的时间：`00:11.28`。
 *
 * 精确到百分秒是故意的 —— 拖到想要的画面前后，十几帧的差别肉眼分不出来，
 * 但读数得跟着动，用户才有「我抓住了这一帧」的感觉（iOS 相册也是这个格式）。
 */
private fun formatScrubClock(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0L)
    val centis = (millis % 1000).coerceAtLeast(0L) / 10
    val totalMinutes = totalSeconds / 60
    return if (totalMinutes >= 60) {
        "%d:%02d:%02d.%02d".format(
            totalMinutes / 60,
            totalMinutes % 60,
            totalSeconds % 60,
            centis,
        )
    } else {
        "%02d:%02d.%02d".format(totalMinutes, totalSeconds % 60, centis)
    }
}

/**
 * 总时长：`00:29`。
 *
 * 这里不带百分秒：右边那个数是「这段有多长」，不是「现在在第几帧」，
 * 多两位数字只会让一行字变得难扫。
 */
private fun formatClock(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0L)
    val totalMinutes = totalSeconds / 60
    return if (totalMinutes >= 60) {
        "%d:%02d:%02d".format(totalMinutes / 60, totalMinutes % 60, totalSeconds % 60)
    } else {
        "%02d:%02d".format(totalMinutes, totalSeconds % 60)
    }
}
