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

import com.hrsthrt74.nshelf.data.CaptureId

/**
 * 系统 applet（HOME 菜单、相册、系统设置……）临时用的图标。
 *
 * 这些不是游戏，[com.hrsthrt74.nshelf.data.GameIconLoader] 拉不到它们的图标，
 * 以前在菜单和信息面板里就是一块光秃秃的灰方块，看着像功能坏了。
 * 自己画一套图标工作量太大，所以先用 mochi 的 Ionicons 顶上 ——
 * 至少一眼能看出「这是 HOME 菜单 / 这是相册」，等以后有正经图标了替换这张表即可。
 *
 * 值都是 Ionicons 的基础名（不带 `-outline` / `-sharp` 后缀），
 * 具体画法跟着主题的 [ui.feice.mochi.icons.MochiIconStyle] 走，别在这里写死。
 * 名字写错在 debug 包里会直接崩（MochiIonicon 里有 check），所以只写对得上的。
 */
internal object AppletIcons {

    /**
     * title id → 图标名。
     *
     * 覆盖 [CaptureId.APPLET_NAMES] 里的全部 22 个，虽然其中一半（错误提示、数据删除、
     * 软键盘这些弹层）系统根本不让截图、实际几乎不会出现；反正只是一张表，补全了省得以后漏。
     */
    private val BY_TITLE_ID = mapOf(
        // HOME 菜单
        "0100000000001000" to "home",
        // 账户授权
        "0100000000001001" to "key",
        // amiibo
        "0100000000001002" to "camera",
        // 手柄
        "0100000000001003" to "game-controller",
        // 数据删除
        "0100000000001004" to "trash",
        // 错误提示
        "0100000000001005" to "close-circle",
        // 网络连接
        "0100000000001006" to "wifi",
        // 用户选择
        "0100000000001007" to "person-circle",
        // 软键盘
        "0100000000001008" to "keypad",
        // Mii 编辑
        "0100000000001009" to "happy",
        // 浏览器
        "010000000000100A" to "globe",
        // eShop
        "010000000000100B" to "cart",
        // 叠加显示
        "010000000000100C" to "layers",
        // 相册
        "010000000000100D" to "images",
        // 系统设置
        "010000000000100E" to "settings",
        // 离线浏览器
        "010000000000100F" to "cloud-offline",
        // 登录分享
        "0100000000001010" to "log-in",
        // Web 认证
        "0100000000001011" to "shield-checkmark",
        // 启动器
        "0100000000001012" to "apps",
        // 用户页面
        "0100000000001013" to "id-card",
        // Nintendo Switch Online App：在线服务，用云朵
        "010000000000103C" to "cloud",
        // 游戏分享：分享
        "0100000000001048" to "share",
    )

    /** 表里没写到的 applet（以后固件新加的）给个通用的，别再退回灰方块 */
    private const val FALLBACK = "apps"

    /**
     * 这个 title id 该用哪个图标名。
     *
     * @return 不是系统 applet（是游戏）时返回 null —— 游戏要走联网下载那条路；
     *   是 applet 就一定有个名字，不会返回 null
     */
    fun iconName(titleId: String): String? =
        if (CaptureId.isApplet(titleId)) BY_TITLE_ID[titleId] ?: FALLBACK else null
}
