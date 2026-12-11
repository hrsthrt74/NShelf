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
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow

/**
 * 设置 → 图库页。
 *
 * 从原来的「通用」里拆出来：这一页只回答「图库里的东西怎么显示、怎么分享、怎么播、怎么清」。
 * 传输那边的事（下载限速、VPN/热点提醒）在 `SettingsTransferPage.kt`。
 */

/**
 * 图库：游戏名显示哪门语言，分享走哪条路，图片详情里的上滑手势开什么，
 * 录像怎么播，以及最后那个会删文件的清理动作。
 *
 * 顺序按「这一页的主体是谁」排：先图库本身的显示与分享，再是录像的播放习惯，
 * 最后才是清理 —— 它是个动作、会删东西，不适合摆在最上面等人顺手点。
 *
 * 「显示以前的图片」是整个设置里唯一会**申请权限**的一项，所以单独占一个分组、
 * 说明写细一点：用户基本只在「重装完发现图库空了」的时候才会找过来，得让他一眼看懂
 * 发生了什么、以及为什么需要相册权限。
 *
 * 文案上没有用「导入」：这里不复制、不移动任何文件，只是把本来就在文件夹里的东西
 * 读出来显示。说「显示」才不会让人以为会多出一份副本。
 */
@Composable
internal fun GalleryPage(
    settings: AppSettings,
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
    SettingsPageColumn {
        GallerySection(
            settings,
            onShowHistoricalMedia,
            onGalleryOtherTipVisible,
            onGameNameLanguage,
            onPreviewSwipeUpPanel,
            onShareMode,
        )
        VideoSection(settings, onLoopVideo, onAutoPlayVideo, onMuteVideo)
        CleanupSection(onCleanDuplicates)
    }
}

/**
 * 图库：把「以前保存的旧文件」也读进来，游戏名显示哪门语言，分享走哪条路，
 * 以及图片详情里的上滑手势开什么。
 *
 * **一行一张卡**：这五项互相之间没有先后依赖，挤在同一张卡片里只是让人一行行往下读、
 * 分不清哪句说明属于哪一项。拆成单卡后，每张卡下面的说明只讲自己那一件事，
 * 指到哪读到哪，不用在一段拼起来的长文案里找对应关系。
 *
 * 顺序按「改完马上能看见效果」排：游戏名语言先（看完图库名字就变）、
 * 然后是分享和上滑（一按就见反应）、再是「显示以前的图片」（要授权，只在图库空了时用），
 * 最后是「其他分类说明」——它是个打扰性的弹窗开关，放末尾不挡前面几项常用的。
 *
 * 「显示以前的图片」是整个设置里唯一会**申请权限**的一项，说明写细一点：用户基本只在
 * 「重装完发现图库空了」的时候才会找过来，得让他一眼看懂发生了什么、为什么需要相册权限。
 * 文案上没有用「导入」：这里不复制、不移动任何文件，只是把本来就在文件夹里的东西读出来显示。
 * 说「显示」才不会让人以为会多出一份副本。
 */
@Composable
private fun GallerySection(
    settings: AppSettings,
    onShowHistoricalMedia: (Boolean) -> Unit,
    onGalleryOtherTipVisible: (Boolean) -> Unit,
    onGameNameLanguage: (GameNameLanguage) -> Unit,
    onPreviewSwipeUpPanel: (PreviewSwipeUpPanel) -> Unit,
    onShareMode: (ShareMode) -> Unit,
) {
    // 分享方式选了「系统」时，上滑必然直接拉起系统分享，这一项拨成「分享」还是「信息」都不再生效，
    // 所以整行置灰：比在卡片下面写一句解释更快让人看明白「现在这项不用管」
    val swipeUpDisabled = settings.shareMode == ShareMode.System

    // 游戏名语言：行标题自己够用，footer 只补一句「取不到会怎么办」
    SettingsSection(
        title = null,
        footer = "游戏名取不到首选语言时会自动回退。",
    ) {
        SettingToggles(
            label = "游戏名语言",
            options = listOf(
                "繁中" to GameNameLanguage.Chinese,
                "日文" to GameNameLanguage.Japanese,
                "英文" to GameNameLanguage.English,
            ),
            value = settings.gameNameLanguage,
            onChange = onGameNameLanguage,
        )
    }

    // 分享方式：说明两种选法各自会发生什么
    SettingsSection(
        title = null,
        footer = "「应用内」先弹出应用内的分享面板，「系统」直接拉起系统的分享选择器。",
    ) {
        SettingToggles(
            label = "分享方式",
            options = listOf(
                "应用内" to ShareMode.InApp,
                "系统" to ShareMode.System,
            ),
            value = settings.shareMode,
            onChange = onShareMode,
        )
    }

    // 图片上滑打开：分享方式选「系统」时整行置灰（原因见上面的 swipeUpDisabled），
    // 置灰本身就是说明，所以这张卡下面不再挂任何 footer
    SettingsSection(title = null) {
        SettingToggles(
            label = "图片上滑打开",
            options = listOf(
                "分享" to PreviewSwipeUpPanel.Share,
                "信息" to PreviewSwipeUpPanel.Info,
            ),
            value = settings.previewSwipeUpPanel,
            onChange = onPreviewSwipeUpPanel,
            enabled = !swipeUpDisabled,
        )
    }

    // 显示以前的图片：唯一会要权限的一项，说明单独挂在它自己卡下
    SettingsSection(
        title = null,
        footer = "打开后需要授权相册权限，可恢复以前保存在 NShelf 文件夹、但未在应用图库显示的图片。",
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

    // 其他分类说明：会主动弹出来打断浏览，所以压到这一组最后。
    // 那句「筛选到「其他」时弹出说明」原来挂在行内副标题上，现在挪到卡片下面：
    // 说明放到 footer 一样紧跟着这一行读得到，行本身还能保持单行高度
    SettingsSection(
        title = null,
        footer = "筛选到「其他」时弹出说明",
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
 * 三项都默认开，也都在「录像点开那一刻」读一次 —— 改设置不会打断正在看的那一段，
 * 关掉这段视频再点开新的一段才生效。这是刻意的：把一个人正在看的片子突然
 * 循环起来或者掐掉声音，比「这次没赶上」更难受。
 *
 * 副标题写成一句人话而不是功能说明：开关本身就是中文，再复述一遍等于没说，
 * 不如告诉用户「拨了之后会发生什么」。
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
        footer = "只影响图库里的录像，对图片没有影响。",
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
        footer = "清除可能的重复文件。被删除的文件会被移动到系统回收站。",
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
