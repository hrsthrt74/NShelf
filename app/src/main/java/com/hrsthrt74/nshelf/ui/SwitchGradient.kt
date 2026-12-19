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

package com.hrsthrt74.nshelf.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import ui.feice.mochi.anim.mochiReduceMotion

/** 旋转一圈的默认时长：8 秒，转得看得出来但不晃眼 */
const val DEFAULT_ROTATION_MS = 8_000

/**
 * 记住一个循环旋转进度（0..1 无限重复），给任何要缓慢转圈的地方用 ——
 * 喂给 [switchGradient] 就是渐变沿边框流，喂给 graphicLayer 的旋转就是整个组件转。
 *
 * [durationMs] 转一圈多久；[clockwise] 顺时针传 true、逆时针传 false。
 * 逆时针是靠把进度取负实现的：色标那边按「位置 + turn」搬，负进度正好反着走。
 *
 * 系统开了「减弱动态效果」时进度钉在 0 —— 转圈变成静止，既不晃眼也不空耗帧。
 *
 * 返回的是 State 而不是 Float：调用方在绘制阶段读 `.value` 只重绘那一层，
 * 不会把挂着相机、识别器的整页一起重组。0 和 1 是同一帧（转满一圈回到原处），
 * 所以 Restart 回到 0 时没有接缝。
 */
@Composable
fun rememberRotation(
    durationMs: Int = DEFAULT_ROTATION_MS,
    clockwise: Boolean = true,
): State<Float> {
    val reduceMotion = mochiReduceMotion()
    val progress = rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
    )
    // derivedStateOf：读进度的那一帧才换算，且结果只在值变了才通知；
    // 反向传负值给 switchGradient（它按「位置 + turn」搬），正好逆时针走
    return remember(clockwise, reduceMotion) {
        derivedStateOf {
            when {
                reduceMotion -> 0f
                clockwise -> progress.value
                else -> -progress.value
            }
        }
    }
}

/**
 * Switch 渐变的角度色标：位置是绕中心一圈的 0..1 比例，颜色全部不透明。
 *
 * 配色取自 Switch 2 的设计语言，端点依次是 10% #1C7EFF → 95% #A8ABFF。
 * 单独做成常量是为了以后别处也要用这支渐变时不必再抄一遍色值 —— 改一处，所有用到的地方跟着改。
 */
val SwitchGradientStops: List<Pair<Float, Color>> = listOf(
    0.10f to Color(0xFF1C7EFF),
    0.14f to Color(0xFF0976F7),
    0.29f to Color(0xFF58B7FF),
    0.40f to Color(0xFF89D9E2),
    0.50f to Color(0xFFCED9FF),
    0.62f to Color(0xFF746BF7),
    // 提前进入粉紫色，让浅粉色在 85%～89% 之间保持原色，再按原来的节奏过渡到蓝紫色。
    0.77f to Color(0xFFE3A2FF),
    0.85f to Color(0xFFFCD1DD),
    0.89f to Color(0xFFFCD1DD),
    0.95f to Color(0xFFA8ABFF),
)

/**
 * 闭合的色环：在端点两头各补一个首色（0% 和 100%）。
 *
 * 角度渐变扫满一圈后首尾相接 —— 0/100% 那一处就是 3 点钟方向。设计稿只给了 10%~95%，
 * 首色和尾色又不一样，直接交给 shader 会在那里从尾色硬跳回首色，留下一道分界线。
 * 把 100% 补回首色，95%~100% 就变成一段平滑回落，色环才算闭合。
 */
private val SwitchRing: List<Pair<Float, Color>> = buildList {
    add(0f to SwitchGradientStops.first().second)
    addAll(SwitchGradientStops)
    add(1f to SwitchGradientStops.first().second)
}

/** 在闭合色环的 [position] 处取色，相邻两个端点之间线性过渡。 */
private fun switchRingColor(position: Float): Color {
    val ring = SwitchRing
    for (i in 1 until ring.size) {
        val (end, endColor) = ring[i]
        if (position <= end) {
            val (start, startColor) = ring[i - 1]
            val fraction = ((position - start) / (end - start)).coerceIn(0f, 1f)
            return lerp(startColor, endColor, fraction)
        }
    }
    return SwitchGradientStops.first().second
}

/**
 * 造一支 Switch 角度渐变（绕中心扫一圈的 sweep gradient）。
 *
 * [rotation] 是转过的圈数。角度渐变的色标位置从 3 点钟起顺时针增长，所以顺时针转
 * 就是把每个端点搬到「原位置 + turn」上（取模绕回一圈）。
 *
 * 0 和 1 两端要取色环上同一个采样点：shader 在位置 s 显示的是色环上 s − turn 处的颜色，
 * 而 s = 0 和 s = 1 减去整圈后落在同一处，所以接缝两端永远同色，转起来也不会冒出分界线。
 * turn 走满一圈时端点回到原处，循环播放不跳。
 */
fun switchGradient(rotation: Float = 0f): Brush {
    val turn = ((rotation % 1f) + 1f) % 1f
    // 0/100% 是同一个方向，必须送同一个颜色进去：色环上 −turn 那一处（绕回一圈就是 1−turn）
    val seam = switchRingColor((1f - turn) % 1f)
    val stops = buildList {
        add(0f to seam)
        SwitchGradientStops.forEach { (position, color) ->
            // 顺时针：端点位置加 turn；正好转到 0/1 上的那个交给 seam 表示，不重复塞一遍
            val shifted = (((position + turn) % 1f) + 1f) % 1f
            if (shifted > 0f && shifted < 1f) add(shifted to color)
        }
        add(1f to seam)
    }.sortedBy { it.first }
    return Brush.sweepGradient(*stops.toTypedArray())
}
