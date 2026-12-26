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

package com.hrsthrt74.nshelf.ui.gallery

import ui.feice.mochi.effect.glass.MochiGlassSurface
import android.app.Activity
import android.content.ContentValues
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.ui.share.shareMedia
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiBottomToolbar
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiConfirmationDialogBox
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 图库编辑态和图片详情共用的底部操作栏：居中一枚胶囊，里面是「分享 / 删除」，预览页还能再挂一格「更多」。
 *
 * 之前这套是写在预览页里的（`MochiBottomToolbar` + 自己拼的胶囊 + 三格）。图库的长按多选也要一条
 * 一模一样的底栏 —— 抽出来共用一份，两边的长相、间距、删除确认列永远对得上，
 * 不会出现「详情页改了圆角、图库这边还是旧的」这种事。
 *
 * 图标下面带文字（iOS 相册那种），所以没用固定高度的 MochiBarGroup：胶囊和底色在这里自己拼，
 * 每一格由 [GalleryActionItem] 画。
 *
 * @param shareEnabled false 时「分享」那一格置灰 —— 但**仍然可点**：
 *   调用方要在点击时给一句提示（「图片和视频不能一起发」），直接 disabled 掉就没法交代原因了
 * @param more 胶囊最右边额外的一格（预览页的「更多」）；null = 不要这一格
 * @param edgeColor 工具栏背后那段往上渐隐的底色；预览页不要（看图上没有可滚内容），图库要盖住标签栏
 */
@Composable
internal fun GalleryActionBar(
    onShare: () -> Unit,
    deleteExpanded: Boolean,
    onDeleteExpandedChange: (expanded: Boolean) -> Unit,
    deleteActions: ImmutableList<MochiDialogAction>,
    modifier: Modifier = Modifier,
    edgeColor: Color = Color.Transparent,
    shareEnabled: Boolean = true,
    deleteTitle: String = DEFAULT_DELETE_TITLE,
    deleteMessage: String = DEFAULT_DELETE_MESSAGE,
    more: (@Composable () -> Unit)? = null,
) {
    MochiBottomToolbar(modifier = modifier, edgeColor = edgeColor) {
        Spacer(Modifier.weight(1f))
        // 自定义双行按钮保留原有尺寸，未启用玻璃时由组件回退到栏按钮底色。
        MochiGlassSurface {
            Row(
                modifier = Modifier
                    // 两端多留一点：第一格和最后一格的按压区不贴着胶囊边
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                GalleryActionItem(
                    label = "分享",
                    icon = "share",
                    onClick = onShare,
                    enabled = shareEnabled,
                )
                // 「删除」自己不是按钮：点击从这一格长出一列操作确认（iOS 26 那种），
                // 危险项标红、取消在最后，点外面就是取消
                DeleteActionSlot(
                    expanded = deleteExpanded,
                    onExpandedChange = onDeleteExpandedChange,
                    actions = deleteActions,
                    // 底栏这一格的高度由内容自己撑开（图标 + 一行字），不要按钮的最小高度
                    buttonMinHeight = 0.dp,
                    title = deleteTitle,
                    message = deleteMessage,
                ) {
                    GalleryActionItem(label = "删除", icon = "trash", onClick = null)
                }
                more?.invoke()
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * 底栏的一格：图标在上、文字在下（iOS 相册那种）。
 *
 * 固定 66dp 宽是为了几格等宽 —— 文字长短不同也不会让整条胶囊抖；
 * 高度交给内容（25dp 图标 + 一行 11sp 文字），比 Mochi 那个 44dp 见方的纯图标按钮高一点。
 *
 * @param onClick null = 这一格本身不是按钮，点击交给外面包着它的下拉菜单
 * @param enabled false 只置灰、不拦截点击（分享那一格要「看着不能发、点了给句提示」）
 */
@Composable
internal fun GalleryActionItem(
    label: String,
    icon: String,
    onClick: (() -> Unit)?,
    enabled: Boolean = true,
) {
    val content = MochiButtonDefaults.barColors().content
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = Modifier
            .width(66.dp)
            // 按压反馈也裁成胶囊：胶囊里的格子再用圆角矩形会显得方
            .clip(MochiCapsule)
            // 和分享面板里的格子一样用基础 clickable：要的是整格点击区，不要额外的底色
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            // 置灰放在最后：只影响这一格自己画出来的东西
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(vertical = 6.dp),
    ) {
        MochiLucideIcon(
            name = icon,
            size = 25.dp,
            tint = content,
            // 下面就有文字，读屏读文字即可
            contentDescription = null,
        )
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color = content,
        )
    }
}

/**
 * 图库编辑态（长按多选）的底栏：只有「分享 / 删除」两格，用的是和图片详情页同一个 [GalleryActionBar]。
 *
 * 编辑态时标签栏整条往屏幕下滑出去了（见宿主里的滑出逻辑），屏幕最底下这一层就是它 ——
 * 位置、留白和图片详情页那条底栏完全一样。
 *
 * 整条栏吃掉触摸事件：这一条上拖动不会带着网格滚。
 *
 * @param selectedItems 当前选中的那几张（按网格顺序）
 * @param onToast 顶部轻提示；混选时点「分享」用它说明原因
 * @param onTrashed 真的删掉了（直接改成功，或者用户在系统框里点了确认）之后调用
 */
@Composable
internal fun GalleryEditBar(
    selectedItems: List<GalleryItem>,
    onToast: (String) -> Unit,
    onTrashed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var deleteExpanded by remember { mutableStateOf(false) }
    val moveToTrash = rememberMoveToTrash(onTrashed)

    // 系统分享一次只能发同一种类型（image/* 或 video/*），图片和录像混着选没法一起发。
    // 这时候把「分享」置灰，点下去给一句原因 —— 不解释的话用户只会觉得按钮坏了
    val shareBlocked = selectedItems.any { it.isVideo } && selectedItems.any { !it.isVideo }

    val deleteActions = persistentListOf(
        MochiDialogAction("移到回收站", MochiDialogActionRole.Destructive) {
            moveToTrash(selectedItems)
        },
        MochiDialogAction("取消", MochiDialogActionRole.Cancel) {},
    )

    GalleryActionBar(
        // 整条栏都吃掉触摸：这一条上拖动不会带着网格滚。
        // 放在 Main 阶段 —— 胶囊里的按钮（子节点）先于这一层拿到事件，
        // 这里是「没被按钮接住的部分」才落下来
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                }
            }
        },
        onShare = {
            if (selectedItems.isEmpty()) {
                onToast("先选要分享的内容")
                return@GalleryActionBar
            }
            if (shareBlocked) {
                onToast("图片和视频不能一起分享")
                return@GalleryActionBar
            }
            // 编辑态没有「更多」那一格，也不升应用内面板：直接交给系统选择器
            shareMedia(
                context = context,
                uris = selectedItems.map { it.uri },
                isVideo = selectedItems.first().isVideo,
                packageName = null,
            )
        },
        deleteExpanded = deleteExpanded,
        onDeleteExpandedChange = { expanded ->
            // 一张都没选：确认列干脆不展开（展开了也只有一句「移到回收站」的空话）
            if (expanded && selectedItems.isEmpty()) {
                onToast("先选要删除的内容")
            } else {
                deleteExpanded = expanded
            }
        },
        deleteActions = deleteActions,
        // 网格从这条栏底下滚过去：底色一路渐隐到页面底色，内容柔和地沉下去
        edgeColor = MochiDefaults.groupedBackground(),
        // 一张都没选、或者图片和视频混着选：分享置灰
        shareEnabled = selectedItems.isNotEmpty() && !shareBlocked,
        deleteMessage = if (selectedItems.size > 1) {
            "已选择 ${selectedItems.size} 项。" + DEFAULT_DELETE_MESSAGE
        } else {
            DEFAULT_DELETE_MESSAGE
        },
    )
}

/**
 * 「删除」那一格：点一下从格子上方长出一列确认（iOS 26 那种），危险项标红、取消在最后，
 * 点外面就是取消。
 *
 * 横屏时这一格在预览页顶栏、竖屏时在底栏。长出来的确认列、背后真正干的活（移到回收站）必须一模一样，
 * 所以整套包在这里，只有「这一格长什么样」交给调用方（[content]）。
 *
 * @param buttonMinHeight 这一格的最小高度：底栏的格子由内容自己撑开（0dp），
 *   顶栏的要和 44dp 的栏按钮对齐
 */
@Composable
internal fun DeleteActionSlot(
    expanded: Boolean,
    onExpandedChange: (expanded: Boolean) -> Unit,
    actions: ImmutableList<MochiDialogAction>,
    buttonMinHeight: Dp,
    title: String = DEFAULT_DELETE_TITLE,
    message: String = DEFAULT_DELETE_MESSAGE,
    content: @Composable () -> Unit,
) {
    MochiConfirmationDialogBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        actions = actions,
        title = title,
        message = message,
        // 这一格自己不画底色：底栏那枚胶囊 / 顶栏那枚按钮组已经是底了
        colors = MochiDropdownDefaults.dropdownColors(
            buttonColor = Color.Transparent,
            buttonContentColor = MochiButtonDefaults.barColors().content,
        ),
        // Detach：确认列在格子外面长出来，格子本身留在原位不被盖住
        behavior = MochiDropdownDefaults.iconBehavior(
            openMode = MochiOpenMode.Detach,
            align = MochiAlign.Center,
        ),
        buttonPadding = PaddingValues(0.dp),
        buttonMinHeight = buttonMinHeight,
    ) {
        content()
    }
}

/** 删除确认列的标题：单张和多选是同一句话，数量由调用方在 [GalleryActionBar] 里换算进来说明。 */
internal const val DEFAULT_DELETE_TITLE = "要移到回收站吗？"

/** 删除确认列的说明：回收站是系统管的，30 天后自动清理。 */
internal const val DEFAULT_DELETE_MESSAGE = "30 天后自动清理，期间可以在系统相册里恢复。"

/** 「分享」置灰时的不透明度：和 mochi 的禁用态同一档。 */
private const val DISABLED_ALPHA = 0.4f

/**
 * 记住一个「把一批媒体移到系统回收站」的动作。
 *
 * 删除做的是「移到回收站」：把 MediaStore 的 IS_TRASHED 置 1。
 * 本应用自己写进相册的文件可以直接改这一列（不需要任何存储权限，也不用弹系统框），
 * 文件会进系统回收站，30 天后系统自动清理，期间用户能在相册里恢复。
 * 只有极少数「不归本应用所有」的旧文件改不动，那时候才退回系统的回收站请求（会弹系统框）。
 *
 * 预览页删一张、图库编辑态删多张走的是同一份实现：先逐条直接改，改不动的那些攒起来
 * 一次性交给系统请求 —— 分开写两份的话，「一部分成功一部分要弹框」这种情况迟早只修一边。
 *
 * @param onTrashed 真的删掉了（直接改成功，或者用户在系统框里点了确认）之后调用
 * @return 传要删的那几张；空列表什么都不做
 */
@Composable
internal fun rememberMoveToTrash(onTrashed: () -> Unit): (List<GalleryItem>) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 回调包一层：launcher 和协程只在 key 变化时重建，直接捕获会一直调旧的 onTrashed
    val latestOnTrashed by rememberUpdatedState(onTrashed)
    // 改不动的那几张走系统请求；用户在系统框里点了取消（或者系统那边失败）就当没发生过
    val fallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) latestOnTrashed()
    }

    return remember(context, scope) {
        trash@{ targets: List<GalleryItem> ->
            if (targets.isEmpty()) return@trash
            scope.launch {
                // 逐条改；改不动的（安全异常 / 某些 ROM 不支持这一列）记下来
                val failed = withContext(Dispatchers.IO) {
                    targets.filter { item ->
                        runCatching {
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.IS_TRASHED, 1)
                            }
                            context.contentResolver.update(item.uri, values, null, null) > 0
                        }.getOrDefault(false).not()
                    }
                }
                if (failed.isEmpty()) {
                    latestOnTrashed()
                    return@launch
                }
                // 第三个参数 true = 写入 IS_TRASHED 1（移到回收站），false 反而是从回收站恢复
                val request = runCatching {
                    MediaStore.createTrashRequest(context.contentResolver, failed.map { it.uri }, true)
                }.getOrNull()
                if (request != null) {
                    runCatching {
                        fallbackLauncher.launch(IntentSenderRequest.Builder(request).build())
                    }
                }
            }
        }
    }
}
