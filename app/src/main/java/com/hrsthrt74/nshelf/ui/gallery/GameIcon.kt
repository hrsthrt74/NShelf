package com.hrsthrt74.nshelf.ui.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.GameIconLoader
import ui.feice.mochi.theme.MochiTheme

/**
 * 一款游戏的方形小图标（筛选菜单里用的那种）。
 *
 * 图标是联网拿的（见 [GameIconLoader]），所以这里一定是「先占位、加载完再出现」。
 *
 * 占位画成一块**看得见的灰底方块**而不是透明空白 —— 透明的空位在菜单里看起来
 * 就跟「这一项本来就没有图标」一样，用户会以为是功能坏了。
 *
 * 圆角用 22%：Switch 的图标本身就是圆角方形，再套一层小圆角刚好贴合，
 * 不会露出截图那种硬直角。
 */
@Composable
fun GameIcon(
    titleId: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    /**
     * 圆角占边长的比例。筛选菜单里的小图标沿用 22% 贴合 Switch 图标本身；
     * 信息面板那张大封面想方一点，传更小的值即可，互不影响。
     */
    cornerRatio: Float = 0.22f,
) {
    val context = LocalContext.current
    // 同一个 title id 的图标只加载一次；titleId 变了 remember(key) 会自动重来
    var bitmap by remember(titleId) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(titleId) {
        bitmap = GameIconLoader.load(context, titleId)
    }

    val shape = RoundedCornerShape(size * cornerRatio)
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
        return
    }

    // 加载中 / 拉不到：同尺寸的浅色底块，菜单行的文字位置不会因此错开
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)),
    )
}
