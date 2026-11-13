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
 * VPN 提示。不硬拦 —— 用户可能明知如此也想试一次，所以留「仍然扫码」；
 * 每次都问也烦，所以给一个「不再提示」。
 *
 * 弹窗本身放在这里、由上层持有可见性，是因为「扫码」这件事有两个入口：
 * 页面上的按钮、以及 WLAN 刚打开后自动拉起扫码面板。两个入口都得过这道关。
 *
 * 勾选框整行都能点，圈只负责显示，和 mochi demo 的「这是一个演示应用」是同一个做法
 * （那边还要求按住才能关，这里不要）。
 */
@Composable
fun VpnDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onContinueScan: () -> Unit,
    onDontShowAgain: () -> Unit,
) {
    var dontShow by remember { mutableStateOf(false) }
    val haptics = rememberMochiHaptics()

    // 每次重新弹出来都从「没勾」开始，免得上一轮的勾选跟着回来
    LaunchedEffect(visible) {
        if (visible) dontShow = false
    }

    // 两条出路都要处理这个勾：勾了就一直记住，以后不再弹
    fun close(action: () -> Unit) {
        if (dontShow) onDontShowAgain()
        action()
    }

    MochiDialog(
        visible = visible,
        onDismissRequest = { close(onDismiss) },
        title = "VPN 正在运行",
        message = "可能会影响连接与传输。",
        actions = persistentListOf(
            MochiDialogAction(
                label = "仍然扫码",
                role = MochiDialogActionRole.Primary,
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
