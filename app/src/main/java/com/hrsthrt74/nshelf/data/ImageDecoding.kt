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

package com.hrsthrt74.nshelf.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log

/**
 * 按 [targetPx] 采样解码，避免整张原图进内存。
 *
 * [config] 决定像素格式：
 * - RGB_565（默认）：每像素 2 字节，省一半内存；但红蓝每通道只有 32 级色阶，
 *   色彩丰富的图（天空渐变、暗部过渡）会看出「色彩断层」，只适合小尺寸缩略图。
 * - ARGB_8888：每像素 4 字节、每通道 256 级色阶，渐变平滑，预览大图用这个。
 *
 * 注意：带透明通道的图（PNG 图标）无论传什么，BitmapFactory 都会自动升到 ARGB_8888，
 * 所以这个参数只对不透明的图（JPEG 截图/照片）真正生效。
 */
fun decodeBytes(
    bytes: ByteArray,
    targetPx: Int,
    config: Bitmap.Config = Bitmap.Config.RGB_565,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetPx)
        inPreferredConfig = config
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

/**
 * 从相册 Uri 解码。
 *
 * 不用 `loadThumbnail`：它返回的是**补过边的方图**（16:9 的截图会被塞进正方形里加黑边），
 * 放进宽屏格子里照样会露出黑边。这里按原始比例解码，格子长什么样就填满什么样。
 *
 * `decodeStream` 对非缓冲流不可靠（有的 provider 直接返回 null），所以流一律套 `buffered()`，
 * 再不行就退回「读成全字节再解」。
 *
 * [config] 的取舍见 [decodeBytes] 的注释：网格缩略图用默认的 RGB_565 省内存，
 * 预览大图传 ARGB_8888，否则色彩断层会很明显。
 */
fun decodeUri(
    resolver: ContentResolver,
    uri: Uri,
    targetPx: Int,
    config: Bitmap.Config = Bitmap.Config.RGB_565,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.buffered()?.use { BitmapFactory.decodeStream(it, null, bounds) }

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        Log.w(TAG, "decodeStream 读不出尺寸（${bounds.outWidth}x${bounds.outHeight}），改按字节解码：$uri")
        return runCatching {
            resolver.openInputStream(uri)?.use { decodeBytes(it.readBytes(), targetPx, config) }
        }.getOrNull()
    }

    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetPx)
        inPreferredConfig = config
    }
    val decoded = resolver.openInputStream(uri)?.buffered()?.use { BitmapFactory.decodeStream(it, null, options) }
    if (decoded != null) return decoded

    Log.w(TAG, "decodeStream 返回 null，改按字节解码：$uri")
    return runCatching {
        resolver.openInputStream(uri)?.use { decodeBytes(it.readBytes(), targetPx) }
    }.getOrNull()
}

private const val TAG = "NShelfDecode"

private fun sampleSizeFor(width: Int, height: Int, targetPx: Int): Int {
    var sample = 1
    var longest = maxOf(width, height)
    while (longest / 2 >= targetPx) {
        longest /= 2
        sample *= 2
    }
    return sample
}
