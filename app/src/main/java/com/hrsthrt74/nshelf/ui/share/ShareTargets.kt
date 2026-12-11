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

package com.hrsthrt74.nshelf.ui.share

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.MochiTrigger
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme

/**
 * 分享去处：图标墙、以及把内容交给别的 App 的那套 Intent。
 *
 * 从图片预览页抽出来的 —— 现在预览页和传输面板都要「挑一个 App 发出去」，
 * 两个地方的口径必须一模一样：装了哪些、顺序怎么排、长按出不出细分渠道、点下去怎么降级。
 * 各自维护一份迟早会走样（比如微信改了组件名，只修了其中一处）。
 *
 * 这里只管「往哪儿发」，不管面板长什么样：预览页把它摆在自己的上滑面板里，
 * 传输面板摆在选图列表下面，两边的容器各管各的。
 */

/** 分享面板里一个图标（含「更多」那格底色块）的边长 */
internal val APP_ICON_SIZE = 48.dp

/** 图标圆角：跟着边长走，和系统分享面板一个比例 */
private val APP_ICON_CORNER = 12.dp

/** 横向滚动两侧渐隐的长度：比 24dp 的内边距短一点，滚到边上时图标不会被糊掉大半 */
private val FADE_EDGE = 20.dp

private const val WECHAT_PACKAGE = "com.tencent.mm"
private const val QQ_PACKAGE = "com.tencent.mobileqq"
private const val WEIBO_PACKAGE = "com.sina.weibo"
private const val WEIBO_LITE_PACKAGE = "com.sina.weibolite"
private const val XHS_PACKAGE = "com.xingin.xhs"

/** 分享面板里的一个 App。图标是从它自己的安装包里读的，没装就不会出现在列表里。 */
internal class ShareApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    /** 细分分享场景；空表示点一下就直接分享，不再弹二级菜单 */
    val entries: List<ShareEntry>,
)

/** 二级菜单里的一行。 */
internal class ShareEntry(
    val label: String,
    val icon: String,
    /**
     * 目标 App 里的具体界面（显式组件名）；null = 只给包名，让对方 App 自己弹分享面板。
     *
     * 微信这两个组件名是它客户端里长期存在的公开可调界面，很多 App 都在用：
     * `ShareImgUI`（发送给朋友）、`ShareToTimeLineUI`（分享到朋友圈）。
     * 属于未公开 API，微信改版后可能失效——调用失败会自动退回「只给包名」那一档。
     */
    val component: String? = null,
)

/** 微信能拿一张图干的事：两个是真能直达的，收藏只能落到微信自己的面板。 */
private val WECHAT_ENTRIES = listOf(
    ShareEntry("发送给朋友", "person", "com.tencent.mm.ui.tools.ShareImgUI"),
    ShareEntry("分享到朋友圈", "aperture", "com.tencent.mm.ui.tools.ShareToTimeLineUI"),
)

/** QQ：JumpActivity 是它通用的「发送给」入口，会先让用户选会话。 */
private val QQ_ENTRIES = listOf(
    ShareEntry("发送给好友", "person", "com.tencent.mobileqq.activity.JumpActivity"),
    ShareEntry("发送到我的电脑", "desktop"),
)

/**
 * 组装一级菜单的目标列表：装了才出现，顺序固定为 微信 → QQ → 微博 → 小红书。
 *
 * 微博有极速版优先规则：`com.sina.weibolite` 装了就用它（图标、包名一起换），
 * 没装才退回完整版 `com.sina.weibo`。
 */
@Composable
internal fun rememberShareApps(): List<ShareApp> {
    val wechat = rememberAppIcon(WECHAT_PACKAGE)
    val qq = rememberAppIcon(QQ_PACKAGE)
    val weiboLite = rememberAppIcon(WEIBO_LITE_PACKAGE)
    val weibo = rememberAppIcon(WEIBO_PACKAGE)
    val xhs = rememberAppIcon(XHS_PACKAGE)

    return buildList {
        (wechat as? ShareAppIconState.Installed)?.let {
            add(ShareApp(WECHAT_PACKAGE, "微信", it.icon, WECHAT_ENTRIES))
        }
        (qq as? ShareAppIconState.Installed)?.let {
            add(ShareApp(QQ_PACKAGE, "QQ", it.icon, QQ_ENTRIES))
        }
        when {
            weiboLite is ShareAppIconState.Installed ->
                add(ShareApp(WEIBO_LITE_PACKAGE, "微博", weiboLite.icon, emptyList()))
            weibo is ShareAppIconState.Installed ->
                add(ShareApp(WEIBO_PACKAGE, "微博", weibo.icon, emptyList()))
        }
        (xhs as? ShareAppIconState.Installed)?.let {
            add(ShareApp(XHS_PACKAGE, "小红书", it.icon, emptyList()))
        }
    }
}

/**
 * 分享去处的横向图标行：装了的那几个 App + 末尾一格「更多」（系统分享）。
 *
 * 内边距由调用方给：预览页要让它一直滑到屏幕边、底部还要让开导航栏，
 * 传输面板只是把它摆在选图列表下面，两边的留白不一样。
 *
 * @param enabled false 时整行置灰、点了没反应 —— 用来表达「还没选要分享的内容」
 * @param onShare 选中某个 App；`entry` 非空表示走了它长按菜单里的细分渠道
 * @param onMore 「更多」：这次交给系统分享面板
 */
@Composable
internal fun ShareTargetsRow(
    onShare: (app: ShareApp, entry: ShareEntry?) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** 左右内边距写在滚动区里面：滑到头时图标能一直滑到屏幕边，不会在留白处被硬切一刀 */
    horizontalPadding: Dp = 24.dp,
    /** 底部内边距：预览页要给系统导航栏让位 */
    bottomPadding: Dp = 0.dp,
    enabled: Boolean = true,
) {
    // 只画装了的：图标还在读的时候也不占位，免得面板忽然"长"出一项
    val apps = rememberShareApps()
    val scroll = rememberScrollState()

    // 置灰只能整块淡下去：图标是位图，染不了色
    val rowAlpha = if (enabled) 1f else 0.4f

    Row(
        modifier
            .fillMaxWidth()
            .alpha(rowAlpha)
            // 左右两边的渐变遮罩：内容滑到边上就渐隐成透明，不会有半截图标被生硬切断。
            // 跟着滚动位置走 —— 滚到头的那一边就是实的，只有确实还有内容的那边才遮
            // （放在 horizontalScroll 外面，遮的是这一行自己画出来的像素）
            .mochiScrollFadeMask(state = scroll, extent = FADE_EDGE, vertical = false)
            .horizontalScroll(scroll)
            .padding(start = horizontalPadding, end = horizontalPadding, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        apps.forEach { target ->
            ShareAppTarget(
                app = target,
                enabled = enabled,
                onShare = onShare,
            )
        }
        ShareMoreTarget(enabled = enabled, onClick = onMore)
    }
}

/**
 * 一级菜单里的一个 App 图标（图标用它自己安装包里的，形状也按它自己的来）。
 *
 * 有细分渠道的（微信、QQ）用 Mochi 的 [MochiDropdown] 包住图标：长按从图标上方长出菜单，
 * 手指都不用抬，按住滑到某一项松手就选中；轻点则直接分享给这个 App（让它自己弹分享面板）。
 * 没有细分的直接分享。
 *
 * 用长按而不是按下即开：图标排在一行里（还能左右滑），一摸到就弹菜单会让人没法好好滑，
 * 也容易误触。mochi 的 demo 里这两种触发方式都有，这里选「按下即开」的反面。
 */
@Composable
private fun ShareAppTarget(
    app: ShareApp,
    enabled: Boolean,
    onShare: (app: ShareApp, entry: ShareEntry?) -> Unit,
) {
    if (app.entries.isEmpty()) {
        ShareTargetShell(
            label = app.label,
            onClick = if (enabled) ({ onShare(app, null) }) else null,
        ) {
            ShareAppIcon(app)
        }
        return
    }

    var expanded by remember { mutableStateOf(false) }
    val scheme = MochiTheme.colorScheme
    val items = remember(app) {
        app.entries
            .map { entry ->
                MochiItem(
                    label = entry.label,
                    icon = { tint -> MochiIonicon(entry.icon, size = 20.dp, tint = tint) },
                )
            }
            .toPersistentList()
    }

    MochiDropdown(
        // 没选内容时连菜单也不开：展开了一列「发送给朋友」却发不出去更让人困惑
        expanded = enabled && expanded,
        onExpandedChange = { if (enabled) expanded = it },
        items = items,
        onItemClick = { index -> onShare(app, app.entries[index]) },
        // 按钮就是图标本身：底色透明，图标和文字颜色跟面板走
        colors = MochiDropdownDefaults.dropdownColors(
            buttonColor = Color.Transparent,
            buttonContentColor = scheme.onSurfaceVariant,
        ),
        // Detach：面板在图标外面长出来（中间有一段融球颈），图标本身留在原位不被盖住。
        // trigger = LongPress：长按才弹菜单，摸着图标不会立刻跳出来（图标行本身还能左右滑）
        behavior = MochiDropdownDefaults.iconBehavior(
            openMode = MochiOpenMode.Detach,
            align = MochiAlign.Start,
        ).copy(trigger = MochiTrigger.LongPress),
        // 长按模式下轻点不会开菜单，正好拿来做「直接分享」：不选渠道，交给 App 自己弹面板
        onClick = { onShare(app, null) },
        menuWidth = 196.dp,
        buttonPadding = PaddingValues(0.dp),
        buttonMinWidth = 0.dp,
        buttonMinHeight = 0.dp,
    ) {
        ShareTargetShell(label = app.label) {
            ShareAppIcon(app)
        }
    }
}

/** App 图标：直接用安装包里那张，圆角按它自己的来。 */
@Composable
private fun ShareAppIcon(app: ShareApp) {
    Image(
        bitmap = app.icon,
        contentDescription = null,
        modifier = Modifier
            .size(APP_ICON_SIZE)
            .clip(RoundedCornerShape(APP_ICON_CORNER)),
    )
}

/** 「更多」：调系统分享菜单。 */
@Composable
private fun ShareMoreTarget(enabled: Boolean, onClick: () -> Unit) {
    val scheme = MochiTheme.colorScheme
    ShareTargetShell(
        label = "更多",
        onClick = if (enabled) onClick else null,
    ) {
        Box(
            modifier = Modifier
                .size(APP_ICON_SIZE)
                .clip(RoundedCornerShape(APP_ICON_CORNER))
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            MochiIonicon(
                name = "ellipsis-horizontal",
                size = 22.dp,
                tint = scheme.onSurfaceVariant,
                // 图标旁边就有文字，读屏只读文字即可
                contentDescription = null,
            )
        }
    }
}

/** 图标 + 文字，整块都是点击区。onClick 为 null 时只画内容（点击交给外面的 MochiDropdown，或表示不可点）。 */
@Composable
private fun ShareTargetShell(
    label: String,
    onClick: (() -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(APP_ICON_CORNER))
            // 用基础 clickable 而不是 Mochi 的按钮：这里要的是「图标 + 文字」整块的点击区，
            // 不要按钮的底色和内边距
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        icon()
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 应用图标的读取结果：还在读、没装、拿到了。 */
private sealed interface ShareAppIconState {
    data object Loading : ShareAppIconState
    data object NotInstalled : ShareAppIconState
    data class Installed(val icon: ImageBitmap) : ShareAppIconState
}

/**
 * 读一个已安装应用自己的图标。
 *
 * `loadIcon` 是磁盘 + 解码的活，放 IO 线程；返回的 Drawable 可能是自适应图标（AdaptiveIconDrawable），
 * 所以统一 `toBitmap` 成位图再交给 Compose。没装 / 读失败都归到 [ShareAppIconState.NotInstalled]，
 * 面板那边看到这个就不画那一项。
 */
@Composable
private fun rememberAppIcon(packageName: String): ShareAppIconState {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { APP_ICON_SIZE.roundToPx() }

    return produceState<ShareAppIconState>(ShareAppIconState.Loading, packageName, sizePx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val info = pm.getApplicationInfo(packageName, 0)
                ShareAppIconState.Installed(
                    info.loadIcon(pm).toBitmap(sizePx, sizePx).asImageBitmap(),
                )
            }.getOrDefault(ShareAppIconState.NotInstalled)
        }
    }.value
}

/**
 * 把一张或几张媒体交给别的 App（或系统分享面板）。
 *
 * @param uris 要发出去的媒体地址，按用户挑的顺序排
 * @param isVideo 这一批是录像还是图片。Switch 一次只发一类，所以一个布尔就够
 * @param packageName 目标应用；null = 走系统分享菜单
 * @param component 目标应用里的具体界面（细分渠道）；null = 只给包名
 *
 * 一张和多张走两套 action：`ACTION_SEND` 只认 `EXTRA_STREAM` 里的单个 Uri，
 * 多张必须换成 `ACTION_SEND_MULTIPLE` + ArrayList，否则对方只收到第一张。
 *
 * 三级降级：显式界面 → 只给包名的 action → 系统分享菜单。
 * 微信/QQ 改版、或者没装，都能落到下一档，不会「点了没反应」。
 * clipData 和 FLAG_GRANT_READ_URI_PERMISSION 都要给：少了任何一个，
 * 对方都可能拿到一个读不了的 content:// 地址（多张时每一条都得进 clipData）。
 */
internal fun shareMedia(
    context: Context,
    uris: List<Uri>,
    isVideo: Boolean,
    packageName: String?,
    component: String? = null,
) {
    if (uris.isEmpty()) return
    // 录像给 video/*，图片给 image/*：写死 image 的话，微信 / QQ 拿到一段 mp4
    // 会当成非法附件直接吞掉，点了像没反应
    val type = if (isVideo) "video/*" else "image/*"
    val clip = clipOf(uris)

    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            setType(type)
            putExtra(Intent.EXTRA_STREAM, uris.first())
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            setType(type)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    when {
        packageName == null -> {
            // 设置里选了系统分享、或者点了「更多」：交给系统选择器
            runCatching { context.startActivity(Intent.createChooser(send, "分享到")) }
            return
        }

        component != null -> {
            val explicit = Intent(send).setComponent(ComponentName(packageName, component))
            if (runCatching { context.startActivity(explicit) }.isSuccess) return
        }
    }

    // 显式界面不存在（或没走到）：只给包名，让对方自己决定落在哪
    if (runCatching { context.startActivity(Intent(send).setPackage(packageName)) }.isSuccess) return
    // 连这个 App 都没有：退到系统分享菜单
    runCatching { context.startActivity(Intent.createChooser(send, "分享到")) }
}

/** 多张时每一张都要进 clipData，否则对方只拿到第一条的读权限。 */
private fun clipOf(uris: List<Uri>): ClipData {
    val clip = ClipData.newRawUri(null, uris.first())
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    return clip
}
