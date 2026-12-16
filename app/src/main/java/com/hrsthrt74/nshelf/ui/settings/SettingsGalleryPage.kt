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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.DuplicateCleaner
import com.hrsthrt74.nshelf.data.GameNameLanguage
import com.hrsthrt74.nshelf.data.PreviewSwipeUpPanel
import com.hrsthrt74.nshelf.data.ShareMode
import com.hrsthrt74.nshelf.data.galleryColumnRange
import com.hrsthrt74.nshelf.ui.rememberIsTablet
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow

/** 图库设置按显示、操作、视频和其他分组，清理文件放在最后。 */
@Composable
internal fun GalleryPage(
    settings: AppSettings,
    onGalleryShelfMode: (Boolean) -> Unit,
    onGalleryColumns: (Int) -> Unit,
    onShowHistoricalMedia: (Boolean) -> Unit,
    /** 图库「其他」分类的说明弹窗要不要弹；关掉后只能从这里拨回来 */
    onGalleryOtherTipVisible: (Boolean) -> Unit,
    onGameNameLanguage: (GameNameLanguage) -> Unit,
    onPreviewSwipeUpPanel: (PreviewSwipeUpPanel) -> Unit,
    /** 分享走应用内面板还是系统分享 */
    onShareMode: (ShareMode) -> Unit,
    onLoopVideo: (Boolean) -> Unit,
    onAutoPlayVideo: (Boolean) -> Unit,
    onMuteVideo: (Boolean) -> Unit,
    onCleanDuplicates: suspend () -> DuplicateCleaner.Result,
) {
    // 旧版平板可能保存了 1 列，设置里要选中图库实际显示的 2 列。
    val columnRange = galleryColumnRange(rememberIsTablet())
    SettingsPageColumn {
        SettingsSection(
            title = "显示",
            footer = "展示架模式下，左右滑动卡带盒就能切换游戏筛选。",
        ) {
            SettingToggles(
                ToggleRow(
                    label = "图库模式",
                    options = listOf("展示架" to true, "标准" to false),
                    value = settings.galleryShelfMode,
                    onChange = onGalleryShelfMode,
                ),
                ToggleRow(
                    label = "网格列数",
                    options = columnRange.map { "$it 列" to it },
                    value = settings.galleryColumns.coerceIn(columnRange),
                    onChange = onGalleryColumns,
                ),
            )
        }
        GameLanguageSection(settings, onGameNameLanguage)
        ActionSection(settings, onShareMode, onPreviewSwipeUpPanel)
        VideoSection(settings, onLoopVideo, onAutoPlayVideo, onMuteVideo)
        OtherSection(settings, onShowHistoricalMedia, onGalleryOtherTipVisible)
        CleanupSection(onCleanDuplicates)
    }
}

/** 语言属于显示设置，单独保留回退说明。 */
@Composable
private fun GameLanguageSection(settings: AppSettings, onGameNameLanguage: (GameNameLanguage) -> Unit) {
    // 游戏名语言：行标题自己够用，footer 只补一句「取不到会怎么办」
    SettingsSection(
        title = null,
        footer = "无法获取首选语言名时会自动回退。",
    ) {
        SettingToggles(
            ToggleRow(
                label = "游戏名语言",
                options = listOf(
                    "繁中" to GameNameLanguage.Chinese,
                    "日文" to GameNameLanguage.Japanese,
                    "英文" to GameNameLanguage.English,
                ),
                value = settings.gameNameLanguage,
                onChange = onGameNameLanguage,
            ),
        )
    }
}

/** 上滑可以直接触发分享，两项操作放在同一张卡片中。 */
@Composable
private fun ActionSection(
    settings: AppSettings,
    onShareMode: (ShareMode) -> Unit,
    onPreviewSwipeUpPanel: (PreviewSwipeUpPanel) -> Unit,
) {
    // 分享方式：说明两种选法各自会发生什么
    SettingsSection(
        title = "操作",
        footer = "「应用内」先弹出应用内的分享面板，「系统」直接拉起系统的分享选择器。",
    ) {
        SettingToggles(
            ToggleRow(
                label = "分享方式",
                options = listOf(
                    "应用内" to ShareMode.InApp,
                    "系统" to ShareMode.System,
                ),
                value = settings.shareMode,
                onChange = onShareMode,
            ),
            ToggleRow(
                label = "图片上滑打开",
                options = listOf(
                    "分享" to PreviewSwipeUpPanel.Share,
                    "信息" to PreviewSwipeUpPanel.Info,
                ),
                value = settings.previewSwipeUpPanel,
                onChange = onPreviewSwipeUpPanel,
            ),
        )
    }
}

/** 「其他」中的开关各自保留说明，清理动作紧随其后，单独成卡以免误触。 */
@Composable
private fun OtherSection(
    settings: AppSettings,
    onShowHistoricalMedia: (Boolean) -> Unit,
    onGalleryOtherTipVisible: (Boolean) -> Unit,
) {
    // 显示以前的图片：唯一会要权限的一项，说明单独挂在它自己卡下
    SettingsSection(
        title = "其他",
        footer = "需授权相册权限。\n可恢复以前保存在 NShelf 文件夹、但未在应用图库显示的图片。",
    ) {
        MochiListRow(
            title = "显示以前的图片",
            trailing = {
                MochiSwitch(
                    checked = settings.showHistoricalMedia,
                    onCheckedChange = onShowHistoricalMedia,
                )
            },
        )
    }

    SettingsSection(
        title = null,
        footer = "筛选到「其他」分类时弹出说明。",
    ) {
        MochiListRow(
            title = "其他分类说明",
            trailing = {
                MochiSwitch(
                    checked = settings.galleryOtherTipVisible,
                    onCheckedChange = onGalleryOtherTipVisible,
                )
            },
        )
    }
}

/**
 * 视频：图库里录像的播放习惯。
 *
 */
@Composable
private fun VideoSection(
    settings: AppSettings,
    onLoopVideo: (Boolean) -> Unit,
    onAutoPlayVideo: (Boolean) -> Unit,
    onMuteVideo: (Boolean) -> Unit,
) {
    SettingsSection(
        title = "视频",
    ) {
        MochiListRow(
            title = "自动播放",
            trailing = {
                MochiSwitch(
                    checked = settings.autoPlayVideo,
                    onCheckedChange = onAutoPlayVideo,
                )
            },
        )
        MochiListRow(
            title = "循环播放",
            trailing = {
                MochiSwitch(
                    checked = settings.loopVideo,
                    onCheckedChange = onLoopVideo,
                )
            },
        )
        MochiListRow(
            title = "静音播放",
            trailing = {
                MochiSwitch(
                    checked = settings.muteVideo,
                    onCheckedChange = onMuteVideo,
                )
            },
        )
    }
}

/**
 * 清理重复文件。
 *
 * 保存时已经默认去重了，但**以前留下的账**还在 —— 早先版本重传同一张截图会存成
 * `xxx (1).jpg`、`xxx (2).jpg`。点这一行扫一遍目录，每组只留最新的一份，其余删掉。
 * 这是个动作而不是开关：不会常驻影响正常保存流程，也不需要记进设置里。
 *
 * 不带小标题（和限速一样）：行标题已经说清楚了，那段「删到回收站、可以再找回」的说明
 * 挂在卡片下面的 footer 里。
 */
@Composable
private fun CleanupSection(onCleanDuplicates: suspend () -> DuplicateCleaner.Result) {
    // 清理是 IO 活儿（查目录 + 逐条删），在页面自己的协程里跑，跑完把结果留在副标题上
    val scope = rememberCoroutineScope()
    // 进行中：行尾转圈、整行置灰 —— 删一条是一条，连点会重复扫、重复删
    var cleaning by remember { mutableStateOf(false) }
    // 上一次的结果常驻，省得用户点完只看到转圈消失、不知道到底删了几张
    var lastResult by remember { mutableStateOf<DuplicateCleaner.Result?>(null) }

    SettingsSection(
        title = null,
        footer = "清理可能的重复文件。被清理的媒体会被移动到系统回收站，并由系统在一定期限后自动删除。",
    ) {
        MochiListRow(
            title = "清理重复文件",
            // 行内不再放常驻说明（那段已经挪到卡片下面），副标题只在清完之后报告上一次的数字。
            // 没清过就是 null，这一行缩成单行高度，看着像一颗按钮。
            subtitle = lastResult?.let(::cleanResultText),
            onClick = {
                if (!cleaning) {
                    cleaning = true
                    scope.launch {
                        lastResult = onCleanDuplicates()
                        cleaning = false
                    }
                }
            },
            loading = cleaning,
            enabled = !cleaning,
            // 会删东西的行用警示色标题，和「退出登录」那种一样，避免手滑
            destructive = true,
        )
    }
}

/**
 * 清理结果转成一行副标题。
 *
 * 三种情况分开说：
 * - 什么都没删 → 「没发现重复」比「已清理 0 项」更像话
 * - 有删不掉的 → 必须说清楚是权限/归属问题，不然用户会以为功能坏了
 * - 正常 → 就报个数
 */
private fun cleanResultText(result: DuplicateCleaner.Result): String = when {
    result.nothingToDo -> "没有发现重复文件"
    result.blocked > 0 ->
        "已清理 ${result.removed} 项，另有 ${result.blocked} 项不归本应用所有，需到相册里手动删除"
    else -> "已清理 ${result.removed} 项重复副本"
}
