package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.DOWNLOAD_THROTTLE_STEPS
import com.hrsthrt74.nshelf.data.DuplicateCleaner
import com.hrsthrt74.nshelf.data.GameNameLanguage
import com.hrsthrt74.nshelf.data.PreviewSwipeUpPanel
import com.hrsthrt74.nshelf.data.ShareMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSliderRow

/**
 * 设置 → 通用页。
 *
 * 一页一个文件：这里只放「通用」用得上的分组，别的页找东西不用跨过一堆无关代码。
 * 页内顺序的理由写在 [GeneralPage] 的注释里。
 */

/**
 * 通用：日常真的会去拨的开关 + 出问题时才用的清理工具。
 *
 * 顺序按「多久用一次」排：限速排最前（调试时天天动），视频的播放习惯紧跟其后
 * （装完第一次就会去拨），接着是平时几乎不碰的一次性设置，
 * 清理重复文件跟着它们 —— 它是个动作，会删东西，不适合摆在最上面等人顺手点。
 * VPN 提醒放最后：它更像一句补充说明，收在「其他」里，不挡在前面那些常用项的道。
 */
@Composable
internal fun GeneralPage(
    settings: AppSettings,
    onShowHistoricalMedia: (Boolean) -> Unit,
    /** 图库「其他」分类的说明弹窗要不要弹；关掉后只能从这里拨回来 */
    onGalleryOtherTipVisible: (Boolean) -> Unit,
    onVpnHintDismissed: (Boolean) -> Unit,
    onHotspotHintDismissed: (Boolean) -> Unit,
    onDownloadThrottle: (Long) -> Unit,
    onLoopVideo: (Boolean) -> Unit,
    onAutoPlayVideo: (Boolean) -> Unit,
    onMuteVideo: (Boolean) -> Unit,
    onGameNameLanguage: (GameNameLanguage) -> Unit,
    onPreviewSwipeUpPanel: (PreviewSwipeUpPanel) -> Unit,
    /** 分享走应用内面板还是系统分享 */
    onShareMode: (ShareMode) -> Unit,
    onCleanDuplicates: suspend () -> DuplicateCleaner.Result,
) {
    SettingsPageColumn {
        ThrottleSection(settings.downloadThrottleBytesPerSecond, onDownloadThrottle)
        VideoSection(settings, onLoopVideo, onAutoPlayVideo, onMuteVideo)
        GallerySection(
            settings,
            onShowHistoricalMedia,
            onGalleryOtherTipVisible,
            onGameNameLanguage,
            onPreviewSwipeUpPanel,
            onShareMode,
        )
        CleanupSection(onCleanDuplicates)
        OtherSection(settings, onVpnHintDismissed, onHotspotHintDismissed)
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
 * 图库：把「以前保存的旧文件」也读进来，游戏名显示哪门语言，分享走哪条路，
 * 以及图片详情里的上滑手势开什么。
 *
 * 「显示以前的图片」是整个设置页里唯一会**申请权限**的一项，所以单独占一个分组、
 * 说明写细一点：用户基本只在「重装完发现图库空了」的时候才会找过来，得让他一眼看懂
 * 发生了什么、以及为什么需要相册权限。
 *
 * 文案上没有用「导入」：这里不复制、不移动任何文件，只是把本来就在文件夹里的东西
 * 读出来显示。说「显示」才不会让人以为会多出一份副本。
 *
 * 「游戏名语言」「分享方式」「上滑手势」「其他分类说明」放在同一张卡片里：四项都是
 * 「图库（含预览）怎么用」的问题，分成几组反而要多读几行小标题。说明弹窗那一行排在最前，
 * 因为它是唯一一个会主动弹出来打断浏览的开关。
 *
 * 「分享方式」和「图片上滑打开」挨着排，两者的联动才读得出来：选系统分享时，
 * 上滑这块如果还是「分享」，那一下就不再升面板了，直接拉起系统选择器。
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
    // 上滑直接拉系统分享时，得在卡片下面把话说明白：不然用户看到「上滑打开：分享」
    // 却怎么滑都不出面板，只会以为设置坏了
    val swipeUpGoesStraightToSystem =
        settings.shareMode == ShareMode.System && settings.previewSwipeUpPanel == PreviewSwipeUpPanel.Share

    SettingsSection(
        title = "图库",
        footer = buildString {
            append("打开「显示以前的图片」后需要授权相册权限，可恢复以前保存在 NShelf 文件夹、")
            append("但未在应用图库显示的图片。游戏名取不到首选语言时会自动回退。")
            append("分享方式：「应用内」先弹出应用内的分享面板，「系统」直接拉起系统的分享选择器。")
            if (swipeUpGoesStraightToSystem) {
                append("现在图片上滑会直接拉起系统分享，不再弹出面板。")
            }
            append("上滑手势只在竖屏生效，横屏的操作都在顶栏。")
        },
    ) {
        MochiListRow(
            title = "其他分类说明",
            subtitle = "筛选到「其他」时弹出说明",
            trailing = {
                MochiSwitch(
                    checked = settings.galleryOtherTipVisible,
                    onCheckedChange = onGalleryOtherTipVisible,
                )
            },
        )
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
        SettingToggles(
            label = "分享方式",
            options = listOf(
                "应用内" to ShareMode.InApp,
                "系统" to ShareMode.System,
            ),
            value = settings.shareMode,
            onChange = onShareMode,
        )
        SettingToggles(
            label = "图片上滑打开",
            options = listOf(
                "分享" to PreviewSwipeUpPanel.Share,
                "信息" to PreviewSwipeUpPanel.Info,
            ),
            value = settings.previewSwipeUpPanel,
            onChange = onPreviewSwipeUpPanel,
        )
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
}

/**
 * 其他：扫码前的两条提醒（VPN / 热点）。
 *
 * 它和扫码有关，但不算「设置」本身（更像一句行为说明），排到通用页最末尾、收进「其他」里。
 * 标题用「其他」而不是「扫码」：这页以后要是再添杂项，直接往这张卡片里放，不用改标题。
 *
 * 两条各占一个开关而不是合成一个：它们对应两个完全不同的系统开关，
 * 用户可能常年挂 VPN、从来不开热点，分开才能只关掉自己嫌烦的那条。
 */
@Composable
private fun OtherSection(
    settings: AppSettings,
    onVpnHintDismissed: (Boolean) -> Unit,
    onHotspotHintDismissed: (Boolean) -> Unit,
) {
    SettingsSection(
        "其他",
        footer = "扫码前提醒热点或 VPN 可能影响传输。",
    ) {
        MochiListRow(
            title = "VPN 提醒",
            trailing = {
                // 开关表示「还会提醒」，所以存的是它的反
                MochiSwitch(
                    checked = !settings.vpnHintDismissed,
                    onCheckedChange = { onVpnHintDismissed(!it) },
                )
            },
        )
        MochiListRow(
            title = "热点提醒",
            trailing = {
                MochiSwitch(
                    checked = !settings.hotspotHintDismissed,
                    onCheckedChange = { onHotspotHintDismissed(!it) },
                )
            },
        )
    }
}

/**
 * 下载限速：拨到哪一档就把 [com.hrsthrt74.nshelf.data.SwitchApi] 的下载速率压到那里，
 * 用来重现慢网下的进度条、取消、中断这些平时一闪而过的路径。最左是「不限速」，也就是默认行为。
 *
 * 拖动中只改本地状态、**松手才落盘**：滑块一秒要回调几十次，每次都写 DataStore 既费 IO，
 * 又会让 settings 流不停推新值、整页跟着重组（配色/图标那些分组也会跟着白算一遍）。
 *
 * 不带小标题：它排在通用页第一个，行标题「下载限速」已经说明白，再顶一行分组名就是重复。
 */
@Composable
private fun ThrottleSection(throttle: Long, onThrottleChange: (Long) -> Unit) {
    // 存的字节数换算成档位下标。读设置时已经过滤过非法值，这里还是兜一下，免得以后改档位炸在 UI 上
    val savedIndex = DOWNLOAD_THROTTLE_STEPS.indexOf(throttle).takeIf { it >= 0 } ?: 0
    // 以「已保存的档位」为 key：外面把值改了（比如以后从别处改），滑块位置也跟着对齐
    var index by remember(savedIndex) { mutableFloatStateOf(savedIndex.toFloat()) }
    val rounded = index.roundToInt().coerceIn(DOWNLOAD_THROTTLE_STEPS.indices)

    SettingsSection(title = "传输") {
        MochiListSliderRow(
            title = "下载限速",
            // 显示的是吸附后的档位，拖动时跟着走，不会出现「3.7 KB/s」这种拨不到的数
            valueText = formatThrottle(DOWNLOAD_THROTTLE_STEPS[rounded]),
            value = index,
            onValueChange = { index = it },
            valueRange = 0f..DOWNLOAD_THROTTLE_STEPS.lastIndex.toFloat(),
            // 刻度数 = 档位数 − 2：两端本身不算「两端之间」的刻度
            steps = DOWNLOAD_THROTTLE_STEPS.size - 2,
            onValueChangeFinished = {
                val settled = index.roundToInt().coerceIn(DOWNLOAD_THROTTLE_STEPS.indices)
                onThrottleChange(DOWNLOAD_THROTTLE_STEPS[settled])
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

/** 限速档位转成人看的文字。 */
private fun formatThrottle(bytesPerSecond: Long): String = when {
    bytesPerSecond <= 0L -> "不限速"
    bytesPerSecond >= 1024 * 1024 -> "${bytesPerSecond / (1024 * 1024)} MB/s"
    else -> "${bytesPerSecond / 1024} KB/s"
}
