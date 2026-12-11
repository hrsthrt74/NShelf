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

package com.hrsthrt74.nshelf.data

/**
 * 可选的桌面图标。
 *
 * 每一项都对应 AndroidManifest 里一个 `<activity-alias>`，[alias] 必须和那边的
 * `android:name=".icon.XXX"` 一字不差——两边对不上的话，切换时会抛
 * `IllegalArgumentException: Unknown component`，而不是静默失败。
 *
 * 加一套新图标要做三件事，缺一不可：
 * 1. `res/drawable/ic_fg_xxx.xml` 放前景（单色 vector 或位图）
 * 2. `res/mipmap-anydpi/ic_launcher_xxx.xml` 组装 adaptive-icon（background + foreground + monochrome）
 * 3. manifest 里加一个 alias，然后在这里加一项枚举
 *
 * 顺序就是设置页里显示的顺序，调整顺序 = 调整用户看到的排布。
 *
 * @property alias 对应 manifest 中 `.icon.` 后面的那段名字
 * @property label 设置页里显示的名字，要短，因为是在小色块下面
 * @property bgArgb 预览用的背景色（ARGB）
 * @property fgArgb 预览用的前景色；null 表示这套图标是位图，界面上要直接画图而不是画色块
 */
enum class AppIcon(
    val alias: String,
    val label: String,
    val bgArgb: Long,
    val fgArgb: Long?,
) {
    /** 默认：红底白图，也是 manifest 里唯一 `enabled="true"` 的那套 */
    Default("Default", "默认", 0xFFE60012, 0xFFFFFFFF),

    /** 白底 + 五色前景 */
    WhiteBlue("WhiteBlue", "蓝", 0xFFFFFFFF, 0xFF215FE5),
    WhiteOrange("WhiteOrange", "橙", 0xFFFFFFFF, 0xFFF3822C),
    WhiteGreen("WhiteGreen", "绿", 0xFFFFFFFF, 0xFF2BAB23),
    WhiteRed("WhiteRed", "红", 0xFFFFFFFF, 0xFFE60012),
    WhiteCyan("WhiteCyan", "青", 0xFFFFFFFF, 0xFF2CADBF),

    /** 黑底 + 五色前景。这一组用的是「深色版」色板：比白底组那几个色亮一档，
     *  否则深色底上会显得发闷、对比度不够。 */
    BlackBlue("BlackBlue", "蓝", 0xFF000000, 0xFF4999EE),
    BlackOrange("BlackOrange", "橙", 0xFF000000, 0xFFDB701E),
    BlackGreen("BlackGreen", "绿", 0xFF000000, 0xFF1CB160),
    BlackRed("BlackRed", "红", 0xFF000000, 0xFFE34C3B),
    BlackCyan("BlackCyan", "青", 0xFF000000, 0xFF20AEB0),

    /** 彩虹渐变：渐变没法用 vector 表达，只能是位图 */
    Colorful("Colorful", "多彩", 0xFFFFFFFF, null),

    /** 彩虹渐变的深色版，黑底。名字和浅色版一样：它们不会同时出现在列表里（靠深浅切换分开） */
    ColorfulDark("ColorfulDark", "多彩", 0xFF000000, null);

    /**
     * 是不是深色底（黑底）。
     *
     * 设置页用它决定「深浅」分段控件一开始停在哪一边，也用来把图标筛成两组。
     * 判断依据直接是背景色而不是写死枚举名：以后加黑底图标不用再回来改这里。
     * 注意 [Default] 是红底，不算深色，它永远单独摆在列表最前面。
     */
    val isDark: Boolean get() = bgArgb == 0xFF000000L
}
