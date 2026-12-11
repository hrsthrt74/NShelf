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

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.hrsthrt74.nshelf.data.IconManager.apply

/**
 * 桌面图标切换。
 *
 * ## 为什么是这个方案
 *
 * 桌面图标本质上是一个 launcher intent 的入口，系统在**装包时**就把图标资源定死了，
 * 运行时没有 API 能直接改（`ShortcutManager` 只能改快捷方式，不是应用图标）。
 *
 * 唯一正规做法是在 manifest 里给同一个 Activity 挂多个 `<activity-alias>`，
 * 每个 alias 绑一套图标，然后运行时用 [PackageManager.setComponentEnabledSetting]
 * 控制哪一个是 enabled——launcher 只看 enabled 的那个，效果就是「图标换了」。
 *
 * ## 三个必须知道的坑
 *
 * 1. **同一时刻必须有且只有一个 alias 是 enabled**。全关掉，应用会从桌面彻底消失
 *    （不是崩溃，是找不到入口，用户只能去系统设置里找）。所以 [apply] 里先开目标、
 *    再关其余，绝对不能反过来。
 *
 * 2. **状态不存本地**。当前用哪套，[PackageManager] 自己就是唯一真相。
 *    再往 DataStore 存一份，一旦系统把 component 状态重置（比如某些 ROM 清缓存、
 *    或者用户清应用数据但没重装），两边就会打架，UI 显示的和桌面上的不一样。
 *
 * 3. **切换瞬间桌面图标会消失一下再出现**，这是系统重新绑定 component 的必然过程，
 *    改不掉。部分第三方桌面（Nova 等）有图标缓存，可能延迟几秒才刷新，
 *    所以调用方最好提示用户「若未刷新请稍等或重启桌面」。
 */
object IconManager {

    /**
     * 读当前正在用的那套图标。
     *
     * 判断逻辑：先找显式被设成 ENABLED 的 alias；如果一个都没有（刚安装、从没切换过），
     * 说明大家用的都是 manifest 里的默认值，也就是 [AppIcon.Default]。
     *
     * 注意 [PackageManager.COMPONENT_ENABLED_STATE_DEFAULT]（值 0）不等于「禁用」，
     * 它表示「按 manifest 里写的来」。所以不能简单地判断 `!= DISABLED`，
     * 否则刚装完时除 Default 之外的十几个 alias 都会被误判成「启用中」。
     */
    fun current(context: Context): AppIcon {
        val pm = context.packageManager
        return AppIcon.entries.firstOrNull { icon ->
            pm.getComponentEnabledSetting(icon.componentName(context)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: AppIcon.Default
    }

    /**
     * 换图标。
     *
     * 顺序很重要：**先启用目标，再禁用其余**。
     * 反过来的话中间会有几毫秒「全部禁用」，桌面可能把图标当成已卸载而清掉，
     * 之后再启用也未必能恢复原位（有些 launcher 会把它挪到最后一页）。
     *
     * [PackageManager.DONT_KILL_APP] 必须带：不带的话切换会把本进程杀掉重启，
     * 用户看到的就是「点一下图标，应用闪退了」。
     *
     * 这个方法可以在主线程直接调，耗时在毫秒级。切换后不会自动刷新桌面，
     * 由调用方决定要不要提示用户。
     */
    fun apply(context: Context, icon: AppIcon) {
        val pm = context.packageManager

        // 第一步：先把目标打开，保证任何时刻都至少有一个可用的桌面入口
        pm.setComponentEnabledSetting(
            icon.componentName(context),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        // 第二步：把其余的全部关掉，否则桌面上会同时出现好几个图标
        AppIcon.entries.forEach { other ->
            if (other != icon) {
                pm.setComponentEnabledSetting(
                    other.componentName(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    /**
     * 枚举项 → 系统里的组件名。
     *
     * manifest 里写的是相对名 `.icon.Default`，展开后是
     * `<applicationId>.icon.Default`。这里用 packageName 拼，
     * 因为 applicationId 和 packageName 在没配 applicationIdSuffix 时是同一个；
     * 万一以后加了 debug 后缀，manifest 里的相对名也会跟着变，两边仍然一致。
     */
    private fun AppIcon.componentName(context: Context): ComponentName =
        ComponentName(context.packageName, "${context.packageName}.icon.$alias")
}
