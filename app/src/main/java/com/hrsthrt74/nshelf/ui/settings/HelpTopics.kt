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

package com.hrsthrt74.nshelf.ui.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.MediaStoreSink
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme

/** 两个帮助入口共用此页。只有选中 QQ 群才复制群号，打开 Issues 不会影响剪贴板。 */
@Composable
internal fun FeedbackPage() {
    val context = LocalContext.current
    SettingsPageColumn {
        SettingsSection(title = "选择反馈方式") {
            MochiListRow(
                title = "QQ 交流群",
                subtitle = "复制群号并打开加群链接",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
            MochiListRow(
                title = "GitHub Issues",
                subtitle = "查看已有问题或提交新问题",
                onClick = { context.openExternalLink("https://github.com/hrsthrt74/NShelf/issues") },
                chevron = true,
            )
        }
        HelpNoteCard {
            HelpBody("反馈时，请告诉我们你做了哪些操作、遇到了什么问题。如果方便，也请附上手机型号、Android 版本和 NShelf 版本。")
        }
    }
}

/** 这里说明扫码传输的适用范围。游戏能否识别与机型是否支持传输是两件事。 */
@Composable
internal fun SupportedModelsPage() {
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("NShelf 支持以下机型通过「发送到智能手机」传输截图和视频。")
            HelpNote("Nintendo Switch（含续航增强版）")
            HelpNote("Nintendo Switch Lite")
            HelpNote("Nintendo Switch（OLED 版）")
            HelpNote("腾讯 Nintendo Switch（国行）")
        }
        HelpNoteCard {
            HelpBody("Nintendo Switch 2 不支持「发送到智能手机」功能。请使用官方 Nintendo Switch App 的截图上传功能。")
        }
    }
}

/** 游戏名来自内置名单，封面则要联网获取，先解释为什么两者的显示会不同步。 */
@Composable
internal fun GameCoversPage() {
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("游戏名可以离线显示，封面需要联网下载。即使已经识别出游戏，也可能暂时看不到封面。")
            HelpBody("游戏封面主要来自社区项目 nlib。网络不稳定或服务繁忙时，下载可能很慢，也可能失败。")
            HelpBody("受数据源限制，部分游戏只能获取到英文版封面。")
        }
        HelpNoteCard {
            HelpNote("如果只有个别游戏一直没有封面，可能是封面来源暂时没有收录这些游戏。")
            HelpNote("没有封面也可以正常查看和分享截图、视频。")
        }
    }
}

/** 路径展示和文件管理器使用同一个目录名，去掉 MediaStore 查询所需的末尾斜杠。 */
private val saveFolder = MediaStoreSink.relativePath.trimEnd('/')

@Composable
internal fun SaveLocationPage() {
    val context = LocalContext.current
    // 从当前 Android 用户的共享存储根目录拼出完整路径，不能把用户编号写死为 0。
    // 这里只生成路径字符串，首次传输前即使目录尚未创建也能查看和复制。
    @Suppress("DEPRECATION")
    val path = remember { Environment.getExternalStorageDirectory().resolve(saveFolder).absolutePath }
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("截图和视频都保存在手机的公共相册里。打开系统相册，找到「NShelf」相册就能查看。")
            HelpBody("点击下方路径即可复制。")
            Text(
                text = path,
                color = MochiTheme.colorScheme.primary,
                style = MochiTheme.textStyles.subhead,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "复制保存路径") {
                        // 系统会展示复制成功的预览，失败时再额外提示，避免弹两次。
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        val copied = clipboard != null && runCatching {
                            clipboard.setPrimaryClip(ClipData.newPlainText("保存路径", path))
                        }.isSuccess
                        if (!copied) Toast.makeText(context, "复制路径失败", Toast.LENGTH_SHORT).show()
                    }
                    .padding(vertical = 6.dp),
            )
            MochiButton(
                onClick = { openSaveFolder(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                MochiLucideIcon("folder-open", size = 20.dp)
                Text("打开保存位置")
            }
        }
        HelpNoteCard {
            HelpBody("还没传过文件？首次保存截图或视频后，系统才会创建这个文件夹。")
        }
    }
}

/**
 * 用主存储卷的文档 URI 浏览目录，不请求用户授予文件夹读写权限。
 * 优先交给系统文件管理器，避免能接收任意文件的应用抢走目录请求。
 * 厂商替换了文件管理器时再由系统匹配，无法打开时仍给出可手动查找的路径。
 */
private fun openSaveFolder(context: Context) {
    val folder = DocumentsContract.buildDocumentUri(
        "com.android.externalstorage.documents",
        "primary:$saveFolder",
    )
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR)
    for (target in listOf("com.google.android.documentsui", "com.android.documentsui", null)) {
        try {
            context.startActivity(intent.setPackage(target))
            return
        } catch (_: ActivityNotFoundException) {
            // 本机没有这个版本的文件管理器，继续尝试下一个。
        } catch (_: SecurityException) {
            // 部分系统禁止外部应用直接打开目录，不能因此中断帮助页。
        }
    }
    Toast.makeText(context, "请在文件管理器中打开 $saveFolder", Toast.LENGTH_LONG).show()
}

/** 公共目录中的文件保留，但重装后应用需要重新获得读取旧文件的权限。 */
@Composable
internal fun UninstallPage(onOpenGallerySettings: () -> Unit) {
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("还在。卸载 NShelf 不会删除已保存到手机相册的截图和视频。")
        }
        HelpNoteCard {
            HelpBody("重新安装后，如果 NShelf 图库里看不到以前的文件，请打开「设置」→「图库」→「显示以前的图片」，并允许访问照片和视频。")
        }
        // 只带用户到开关所在的页面，由用户决定是否开启和授权。
        SettingsSection(title = null) {
            MochiListRow(
                title = "前往图库设置",
                onClick = onOpenGallerySettings,
                chevron = true,
            )
        }
    }
}

/** 恢复由系统相册处理。旧文件的额外确认来自系统的移入回收站请求。 */
@Composable
internal fun RestoreMediaPage() {
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("打开手机的系统相册，进入「回收站」或「最近删除」，选中要找回的图片或视频，点「恢复」。")
            // 仅强调恢复时限，操作步骤仍使用普通正文色。
            HelpBody("回收站的自动删除由系统管理。请注意恢复时限。", color = MochiTheme.colorScheme.error)
        }
        HelpNoteCard {
            HelpBody("如果图片是通过「设置」→「图库」→「显示以前的图片」导入的，删除时还需要在系统弹窗中再确认一次。取消确认，这些图片就不会移入回收站。")
        }
    }
}

/** 区分本机识别、按游戏编号下载封面和用户主动分享，避免把联网解释成上传媒体。 */
@Composable
internal fun MediaPrivacyPage() {
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("不会。NShelf 通过 Switch 的热点把截图和视频直接保存到手机，识别游戏也在手机上完成。")
        }
        HelpNoteCard {
            HelpNote("下载封面时，NShelf 会向第三方封面服务发送游戏编号，无需上传截图或视频。")
            HelpNote("当你主动分享时，所选文件会交给你选择的应用，由该应用处理。")
            HelpNote(AnalyticsDescription + "可在「设置 → 关于」随时关闭。")
        }
    }
}

/** 按实际触发场景解释系统弹窗，把可选的旧文件读取权限与日常传输分开。 */
@Composable
internal fun PermissionsHelpPage() {
    SettingsPageColumn {
        HelpNoteCard {
            HelpBody("扫码连接时")
            HelpNote("相机用于扫描 Switch 屏幕上的第一张二维码。")
            HelpNote("「附近的设备」权限用于连接 Switch 的 WLAN 热点。")
            HelpNote("在 Android 17 及以上版本，还需要本地网络权限，才能从 Switch 下载截图和视频。")
        }
        HelpNoteCard {
            HelpBody("显示以前的图片时")
            HelpNote("照片和视频权限用于读取 NShelf 文件夹里的旧文件，例如卸载前保存的截图和视频。")
            HelpNote("只接收新文件、查看本次安装后保存的内容，无需授予相册读取权限。")
        }
    }
}
