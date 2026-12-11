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

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * 预览页此刻的屏幕方向策略。
 *
 * 看图时人常常想把屏幕横过来（横图能占满一屏），而系统那一层的「自动旋转」大多时候是关着的，
 * 所以相册类页面都会自己放一个转向按钮。这个枚举就是那颗按钮背后的几种意图。
 *
 * 真正让屏幕转过去只有一条路：Activity 的 `requestedOrientation`。Compose 这一层没有别的手段，
 * 所以所有状态最后都要落到 [applyPreviewRotation] 上。
 */
internal enum class PreviewRotation {
    /** 跟随系统：自动旋转开着就随便转，关着就被系统钉在一个方向。默认就是这个 */
    FollowSystem,

    /** 临时按住当前这一屏：转手机也不动，再点一次放开 */
    Locked,

    /**
     * 强制竖屏。
     *
     * 用 SENSOR_PORTRAIT 而不是 PORTRAIT：允许在这个方向里上下翻转。
     * 躺床上把手机倒过来看是很常见的动作，真钉死成单向反而别扭。
     */
    ForcedPortrait,

    /** 强制横屏，同样允许上下翻转（左右手换着握） */
    ForcedLandscape,
}

/**
 * 这一格按钮此刻该画哪个图标。
 *
 * 两种含义分得很清楚，别让它们混在一起：
 * - **锁的开合** = 「现在谁在管方向」。系统允许自由转的时候，本页能做的只有「按住」和「放开」，
 *   画一把锁最贴切 —— 合上 = 已经按住了，开着 = 随时能转。
 * - **一圈箭头** = 「这一下会把画面转过来」。方向被钉住时只有这一件事可做，那就画动作本身，
 *   不用管转过去之后是横的还是竖的：横竖各配一个图标等于每次转头都得重新认一遍，
 *   而同一个箭头来回转反而更好认（点一次换一边，图标不变，人不用重新读）。
 *
 * @param systemAutoRotate 系统「自动旋转」开着没有
 */
internal fun PreviewRotation.iconFor(systemAutoRotate: Boolean): String = when {
    // 本页临时按住了：一把合上的锁。点它放开
    this == PreviewRotation.Locked -> "lock-closed"
    // 系统允许自由转、本页也没插手：一把开着的锁。点它把这一屏按住
    systemAutoRotate && this == PreviewRotation.FollowSystem -> "lock-open"
    // 方向被系统（或本页）钉住了：点一下就是转个头，画「旋转」这个动作本身
    else -> "sync"
}

/**
 * 无障碍描述。
 *
 * 图标只有一个形状，读屏软件念不出「合上的锁」是什么意思，得把「点下去会发生什么」说清楚。
 * 文案和 [iconFor] 一一对应，改一个记得改另一个。
 */
internal fun PreviewRotation.labelFor(isLandscape: Boolean, systemAutoRotate: Boolean): String = when {
    this == PreviewRotation.Locked -> "取消旋转锁定"
    systemAutoRotate && this == PreviewRotation.FollowSystem -> "锁定屏幕方向"
    isLandscape -> "转到竖屏"
    else -> "转到横屏"
}

/**
 * 点一下之后转到哪儿。
 *
 * 接着当前状态往下走一步：
 * - 按住了 → 放开，交还给系统；
 * - 系统允许自由转、本页没插手 → 按住当前位置（这是「能不能转」的开关，不是转向）；
 * - 其余（方向被系统或本页钉住了）→ 竖横对调。
 */
internal fun PreviewRotation.next(isLandscape: Boolean, systemAutoRotate: Boolean): PreviewRotation = when {
    this == PreviewRotation.Locked -> PreviewRotation.FollowSystem
    systemAutoRotate && this == PreviewRotation.FollowSystem -> PreviewRotation.Locked
    isLandscape -> PreviewRotation.ForcedPortrait
    else -> PreviewRotation.ForcedLandscape
}

/**
 * 把方向写进 Activity。
 *
 * 只有它能真的把屏幕转过去：Compose 没有「旋转容器」这种东西，
 * 布局永远是系统给定的那块画布，能变的只有「系统给多大一块」。
 */
internal fun Activity.applyPreviewRotation(rotation: PreviewRotation) {
    requestedOrientation = when (rotation) {
        // 交还给系统：它按自己那份「自动旋转」开关决定要不要跟着传感器走
        PreviewRotation.FollowSystem -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        // 按住当前方向（含正向 / 反向），转手机不动
        PreviewRotation.Locked -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
        // 转过去，但允许在这个方向里上下翻转
        PreviewRotation.ForcedPortrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        PreviewRotation.ForcedLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
}

/** 系统「自动旋转」开关此刻开着没有。关着 = 系统把屏幕钉在一个方向。 */
internal fun readSystemAutoRotate(context: Context): Boolean = runCatching {
    Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
}.getOrDefault(false)

/**
 * 盯着系统那个「自动旋转」开关。
 *
 * 用户从快捷设置里改它，不会顺手重建我们的页面，也不会经过任何回调 —— 不盯着的话，
 * 按钮会一直画着过时的图标：系统都放开了，它还举着一把合上的锁。
 *
 * 这个开关不在本应用的进程里，唯一的通知渠道就是 ContentObserver。
 */
@Composable
internal fun rememberSystemAutoRotate(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(readSystemAutoRotate(context)) }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = readSystemAutoRotate(context)
            }
        }
        resolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
            false,
            observer,
        )
        // 组合里那次读和注册这几行之间，如果有人正好改了开关，那一次通知就漏了：补读一遍
        enabled = readSystemAutoRotate(context)
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    return enabled
}
