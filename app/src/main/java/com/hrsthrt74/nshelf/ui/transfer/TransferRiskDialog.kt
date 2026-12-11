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

package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.Text
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics

/**
 * 扫码前可能撞上的雷。
 *
 * 后果是同一个 —— 连不上 Switch 的热点，或者连上了传一半断掉 —— 所以提示长得也一样，只换文案。
 * 分开说而不是合成一句「网络环境可能有问题」，是因为用户得知道该去关哪个开关。
 *
 * 两个都开着的时候合成一条 [Both] 而不是连着弹两次：同一句话看两遍，第二遍只会让人
 * 条件反射地点确定。代价是这一条要更「重」一点 —— 两个开关叠在一起更难排查，
 * 所以它的「仍然扫码」改成长按（[holdToContinue]），手一滑点不过去。
 *
 * 「不再提示」在设置里各存各的：用户可能常见 VPN、几乎不发热点，
 * 共用一个开关的话，等哪天真开了热点就再也等不到提醒了。[Both] 是两个一起关。
 */
enum class ScanRisk(
    /** 弹窗标题。说清楚「哪个开关开着」，别只说「有风险」。 */
    val title: String,
    /** 弹窗正文。 */
    val message: String,
    /**
     * 「仍然扫码」要不要按住才生效。
     *
     * 只有 [Both] 是 true：单个开关用户一眼能对应上，点一下就够；
     * 两个叠着的时候风险明显更高，按住那一下正好逼他读完第二行。
     */
    val holdToContinue: Boolean = false,
) {
    /** VPN 挂在系统里：全局路由会把发往 Switch 的局域网流量一起卷走。 */
    Vpn("VPN 正在运行", "可能会影响连接与传输。"),

    /** 手机自己在发热点：多半会把 Wi-Fi 关掉，就算能并发也和 Switch 抢同一块射频。 */
    Hotspot("热点正在开启", "可能会影响连接与传输。"),

    /** 两个都开着：叠在一起更难排查，所以文案说全、按钮改成按住才生效。 */
    Both(
        title = "热点和 VPN 都在运行",
        message = "可能会影响连接与传输。\n长按「仍然扫码」以继续。",
        holdToContinue = true,
    ),
}

/**
 * 扫码风险提示。不硬拦 —— 用户可能明知如此也想试一次，所以留「仍然扫码」；
 * 每次都问也烦，所以给一个「不再提示」。
 *
 * 弹窗本身放在这里、由上层持有可见性，是因为「扫码」这件事有两个入口：
 * 页面上的按钮、以及 WLAN 刚打开后自动拉起扫码面板。两个入口都得过这道关。
 *
 * 勾选框整行都能点，圈只负责显示，和 mochi demo 的「这是一个演示应用」是同一个做法。
 * 但那个 demo 是「按住关闭」，这里默认点一下就够，只有 [ScanRisk.Both] 才按住 ——
 * 按钮本身用的是库里的 [MochiDialogAction.holdToConfirm]，行为和 demo 完全一致：
 * 按住时一层颜色从左往右填满，中途松手退回。
 *
 * @param risk 当前要提醒的那颗雷；null = 不弹。
 */
@Composable
fun ScanRiskDialog(
    risk: ScanRisk?,
    onDismiss: () -> Unit,
    onContinueScan: () -> Unit,
    onDontShowAgain: () -> Unit,
) {
    var dontShow by remember { mutableStateOf(false) }
    val haptics = rememberMochiHaptics()

    // 关掉之后 visible 变 false，但对话框还要播一段退场动画，这期间 risk 已经是 null 了。
    // 直接拿 risk 当标题会让标题在退场时突然变空，所以留一份「最后一次真正弹出来的」。
    var shown by remember { mutableStateOf(risk ?: ScanRisk.Vpn) }

    // 每次重新弹出来都从「没勾」开始，免得上一轮的勾选跟着回来。
    // 换提醒时也要重置：用户在「不再提示」上勾了一半又点「仍然扫码」，
    // 下一句提醒要是带着这个勾出现，他一按继续就把第二条永久关掉了。
    LaunchedEffect(risk) {
        if (risk != null) {
            shown = risk
            dontShow = false
        }
    }

    val visible = risk != null

    // 两条出路都要处理这个勾：勾了就一直记住，以后不再弹
    fun close(action: () -> Unit) {
        if (dontShow) onDontShowAgain()
        action()
    }

    MochiDialog(
        visible = visible,
        onDismissRequest = { close(onDismiss) },
        title = shown.title,
        message = shown.message,
        actions = persistentListOf(
            MochiDialogAction(
                label = "仍然扫码",
                role = MochiDialogActionRole.Primary,
                // 两个开关叠在一起时才要按住：单个开关点一下就够，按住反而碍事
                holdToConfirm = shown.holdToContinue,
                onClick = { close(onContinueScan) },
            ),
            MochiDialogAction(
                label = "取消",
                role = MochiDialogActionRole.Cancel,
                onClick = { close(onDismiss) },
            ),
        ),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                // 点行即勾选：勾选圈自己不带点击，省得点两下
                .toggleable(
                    dontShow,
                    role = Role.Checkbox,
                    interactionSource = null,
                    indication = null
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
