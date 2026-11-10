package com.hrsthrt74.nshelf.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log

/** 按 [targetPx] 采样解码，避免整张原图进内存。 */
fun decodeBytes(bytes: ByteArray, targetPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetPx)
        inPreferredConfig = Bitmap.Config.RGB_565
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
 */
fun decodeUri(resolver: ContentResolver, uri: Uri, targetPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.buffered()?.use { BitmapFactory.decodeStream(it, null, bounds) }

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        Log.w(TAG, "decodeStream 读不出尺寸（${bounds.outWidth}x${bounds.outHeight}），改按字节解码：$uri")
        return runCatching {
            resolver.openInputStream(uri)?.use { decodeBytes(it.readBytes(), targetPx) }
        }.getOrNull()
    }

    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetPx)
        inPreferredConfig = Bitmap.Config.RGB_565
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
