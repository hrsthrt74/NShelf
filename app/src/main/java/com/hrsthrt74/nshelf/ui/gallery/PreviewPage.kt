package com.hrsthrt74.nshelf.ui.gallery

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GalleryImageCache
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.decodeUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** 预览按这个上限解码；Switch 截图本来就只有 1280 宽。 */
private const val PREVIEW_TARGET_PX = 1600

@Composable
fun PreviewPage(
    items: List<GalleryItem>,
    startIndex: Int,
    /** 翻到另一张时告诉外面：当前是哪张（返回时缩回它那一格） */
    onCurrentUriChange: (String) -> Unit = {},
) {
    if (items.isEmpty()) return

    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex)) { items.size }

    // 翻页就把「返回要缩回哪一格」换成当前这张。currentPage 是跨过中点就变，
    // 正好和用户「已经在看这一张」的感觉对得上
    val currentPage = pagerState.currentPage
    LaunchedEffect(currentPage) {
        items.getOrNull(currentPage)?.let { onCurrentUriChange(it.uri.toString()) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MochiDefaults.groupedBackground()),
    ) {
        HorizontalPager(
            state = pagerState,
            // 内容在**整屏**里竖直居中，不给标题栏留边。
            // 之前是 padding(top = 标题栏高度) 再居中，等于把图片往下推了小半屏：
            // 静止时图看着偏下，转场时更像从容器偏下的位置冒出来（格子在图库第一行时尤其明显）。
            // 标题栏本来就浮在最上层，横图只有半屏高，压不到它
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (item.isVideo) {
                    VideoFallback(item)
                } else {
                    LocalImage(item, Modifier.fillMaxSize())
                }
            }
        }

        MochiTitleBar(
            title = "${pagerState.currentPage + 1} / ${items.size}",
            subtitle = items[pagerState.currentPage].displayName,
            navigationIcon = { MochiBackButton(history = { "图库" }) },
            backgroundProgress = { 1f },
        )
    }
}

@Composable
private fun LocalImage(item: GalleryItem, modifier: Modifier) {
    val context = LocalContext.current
    // 先拿网格里已经解好的那张当占位：转场一走就是 300ms，等这页按 1600px 解完的话，
    // 前半程页面是空的（格子里的图已经跟着来源卡片淡掉了）。有大图再无缝换掉。
    var bitmap by remember(item.uri) {
        mutableStateOf<ImageBitmap?>(GalleryImageCache.get(item.uri))
    }

    LaunchedEffect(item.uri) {
        val full = withContext(Dispatchers.IO) {
            runCatching {
                decodeUri(context.contentResolver, item.uri, PREVIEW_TARGET_PX)?.asImageBitmap()
            }.getOrNull()
        }
        if (full != null) bitmap = full
    }

    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

@Composable
private fun VideoFallback(item: GalleryItem) {
    val context = LocalContext.current
    val scheme = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(32.dp),
    ) {
        MochiIonicon("videocam", size = 44.dp, tint = scheme.onSurfaceVariant)
        Text(
            "视频没有内置播放器",
            style = MochiTheme.textStyles.titleSmall,
        )
        Text(
            item.displayName,
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
        )
        MochiButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(item.uri, "video/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { context.startActivity(intent) }
            },
        ) {
            Text("用其他应用打开")
        }
    }
}
