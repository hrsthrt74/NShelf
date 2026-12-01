package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme

/**
 * 设置 → 关于 →「无法发送截图？」单独推出来的一页。
 *
 * 和「如何发送截图」是并列的帮助条目：那一页讲标准流程，这一页讲流程走不通时的排查。
 * 内容是三条排查方向，最后一条「点我反馈」和关于页里「QQ 交流群」是同一个动作
 * （复制群号 + 打开加群短链），共用 `SettingsAboutPage.kt` 里的 [joinQQGroup]。
 */
@Composable
internal fun UploadTroublePage() {
    val context = LocalContext.current
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    SettingsPageColumn {
        // 排查条目：一张卡片里竖着排三条，每条前面用 ◆ 做记号，
        // 和「如何发送截图」步骤卡片里的 note 同一个记号风格
        SettingsSection(title = null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "◆ 部分软件设有限制。如《Tomodachi Life 朋友收集 梦想生活》的截图。",
                    style = ts.body,
                    color = cs.onSurface,
                )
                Text(
                    text = "◆ 是否有影响 WLAN 的功能正在运行（如热点、加速器等）？",
                    style = ts.body,
                    color = cs.onSurface,
                )
            }
        }

        // 反馈入口：单独一行，文案自带「还是不行？」的引导，不用再挂小标题
        SettingsSection(title = null) {
            MochiListRow(
                title = "还是不行？点我反馈",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
        }
    }
}
