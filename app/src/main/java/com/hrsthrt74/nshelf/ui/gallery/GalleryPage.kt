package com.hrsthrt74.nshelf.ui.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.decodeUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults
import ui.feice.mochi.navigation.MochiTabReselectHandler
import ui.feice.mochi.navigation.MochiTabScaffoldDefaults
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
fun GalleryPage(
    items: List<GalleryItem>,
    loading: Boolean,
    onOpen: (Int) -> Unit,
) {
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val gridState = rememberLazyGridState()
    val edgeProgress = MochiScrollEdgeDefaults.progress(gridState)

    MochiTabReselectHandler { gridState.animateScrollToItem(0) }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topInset + MochiTitleBarDefaults.Height + 8.dp,
                bottom = MochiTabScaffoldDefaults.contentBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MochiEmptyState(
                        title = if (loading) "正在读取相册" else "还没有保存的内容",
                        message = if (loading) null else "去「传输」页从 Switch 拉一组回来",
                        icon = { MochiIonicon("images", size = 32.dp) },
                        modifier = Modifier.padding(top = 72.dp),
                    )
                }
            } else {
                itemsIndexed(items, key = { _, item -> item.uri.toString() }) { index, item ->
                    GalleryCell(item = item, onClick = { onOpen(index) })
                }
            }
        }

        MochiTitleBar(
            title = "图库",
            subtitle = if (items.isEmpty()) null else "共 ${items.size} 项",
            backgroundProgress = edgeProgress,
        )
    }
}

@Composable
private fun GalleryCell(item: GalleryItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val scheme = MochiTheme.colorScheme
    var thumbnail by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.uri) {
        if (thumbnail != null) return@LaunchedEffect
        thumbnail = withContext(Dispatchers.IO) {
            runCatching {
                decodeUri(context.contentResolver, item.uri, THUMBNAIL_TARGET_PX)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(SCREENSHOT_ASPECT)
            .clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val image = thumbnail
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            MochiIonicon(
                if (item.isVideo) "videocam" else "image",
                size = 24.dp,
                tint = scheme.onSurfaceVariant,
            )
        }
        if (item.isVideo) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(3.dp),
            ) {
                MochiIonicon("videocam", size = 12.dp, tint = Color.White, optical = false)
            }
        }
    }
}

/** Switch 的截图和录像都是 16:9。 */
private const val SCREENSHOT_ASPECT = 16f / 9f
private const val THUMBNAIL_TARGET_PX = 480
