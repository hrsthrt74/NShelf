package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import ui.feice.mochi.list.MochiListRow

/**
 * 设置 → 关于页。
 *
 * 单独一个文件，虽然现在只有两行：这一页是以后「加东西」的地方——开源许可、反馈渠道、
 * 检查更新之类都会往这里塞。放在外壳文件里的话，SettingsSheet.kt 会随着它一起长回去，
 * 拆分就白做了。
 */

/**
 * 关于：版本 + 帮助入口。
 *
 * 版本号每次进面板现读一次（`getPackageInfo` 走 binder，放在 remember 里只读一次）。
 * 帮助那一行不再另开一张帮助面板，而是让调用方在设置面板里推进一页
 * （内容仍是 `HelpSheet.kt` 里的 `HelpContent`，和传输页那颗「帮助」是同一份）。
 */
@Composable
internal fun AboutPage(onOpenHelp: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }

    SettingsPageColumn {
        SettingsSection(
            title = "关于",
        ) {
            MochiListRow(title = "版本", value = version.ifEmpty { "—" })
        }
        SettingsSection(title = "帮助") {
            MochiListRow(
                title = "如何发送截图？",
                onClick = onOpenHelp,
                chevron = true,
            )
        }
    }
}
