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

package com.hrsthrt74.nshelf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import ui.feice.mochi.utils.mochiEnableEdgeToEdge

class MainActivity : ComponentActivity() {

    /**
     * 界面是不是已经「可以给用户看了」：启动画面靠它决定撤不撤。
     *
     * 用 Activity 级字段而不是 Compose 状态：`setKeepOnScreenCondition` 是个普通回调，
     * 每帧都会被问一次，只有读 Activity 自己的状态才拿得到最新值。
     *
     * 什么时候变 true 由 NShelfApp 决定 —— 设置（尤其是明暗模式）从 DataStore
     * 读出来、主题按用户的选择装好之后才放行，避免「系统深色 + 用户手动浅色」时
     * 先按深色铺一帧窗口底色、再跳成浅色那一下闪。
     */
    private val appReady = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 必须早于 super.onCreate：系统在 Activity 起来之前就把启动画面窗口挂上了，
        // 晚一步调用就接不到它（拿到的对象会是个什么都不做的空壳）
        val splash = installSplashScreen()
        mochiEnableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 界面没准备好就一直停在启动画面上。条件是「读」不是「推」：
        // 每帧重新求值，所以 appReady 一变，下一帧就会撤
        splash.setKeepOnScreenCondition { !appReady.value }
        setContent { NShelfApp(appReady) }
    }
}
