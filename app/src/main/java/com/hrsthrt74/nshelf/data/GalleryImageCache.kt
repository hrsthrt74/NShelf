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

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap

/**
 * 网格缩略图的内存缓存。它管两件事：
 *
 * 1. **点开预览那一下要有画面**：预览页会按 1600px 重新解码，那是 IO + 解码，几十毫秒起步；
 *    而「从格子长成整页」的转场只走 300ms，等它解完，页面在转场前半程是空的。
 *    所以格子里解好的那张顺手放进这里，预览页组合时先同步取出来当占位。
 *
 * 2. **滚动时格子重建不闪白**：网格按滚动位置虚拟化，格子滑出范围就会被销毁，
 *    再滑回来是一个全新的组合体——它自己那些 `remember` 状态全没了。如果这里不兜住，
 *    每重建一次就要重新解码一次、中间还夹一帧灰底，滑起来就是一片闪。
 *    所以格子的缩略图状态用这里的值初始化（见 GalleryCell），重建时直接有图。
 *
 * 淘汰按访问顺序（LinkedHashMap 的 accessOrder）+ 字节预算：一张缩略图几百 KB，
 * 按条数限容易在「1 列 / 3 列」之间切换时算错内存，所以直接卡总量。
 */
object GalleryImageCache {

    /**
     * 内存预算：缩略图是 RGB_565，一张几百 KB 到 1.6MB（按 720px 解）。
     *
     * 32MB 大约够留 1 列档下小半屏 / 2~3 列档下一屏多：滑过去再滑回来、点开预览都命中，
     * 又不会把整库都留在内存里。
     */
    private const val MAX_BYTES = 32 * 1024 * 1024

    /** 一条缓存：图 + 它是按多大的边长解的（换算列数后尺寸变了要重解）。 */
    private class Entry(val image: ImageBitmap, val targetPx: Int, val bytes: Int)

    /** 按访问顺序排序，超预算时从最久没用到的开始扔。 */
    private val cache = object : LinkedHashMap<String, Entry>(0, 0.75f, true) {}

    private var totalBytes = 0

    /** 取已经解好的缩略图（不管尺寸）；没解过就返回 null。预览页拿它当占位。 */
    fun get(uri: Uri): ImageBitmap? = synchronized(cache) { cache[uri.toString()]?.image }

    /**
     * 这一张是不是已经按 [targetPx] 解好了。
     *
     * 格子重建后要判断「还需不需要再解一遍」：尺寸对得上就直接用内存里那张，
     * 否则再走一次 IO + 解码（切列数时会变尺寸）。
     */
    fun isDecodedAt(uri: Uri, targetPx: Int): Boolean =
        synchronized(cache) { cache[uri.toString()]?.targetPx == targetPx }

    /** 网格解完一张就存进来：既给预览页当占位，也让格子重建时不用重解。 */
    fun put(uri: Uri, image: ImageBitmap, targetPx: Int) {
        // 宽高按位图本身的尺寸算，不用再去问平台（ImageBitmap 没有直接给字节数的接口）
        val bytes = image.width * image.height * 2
        synchronized(cache) {
            val key = uri.toString()
            cache.remove(key)?.let { totalBytes -= it.bytes }
            cache[key] = Entry(image, targetPx, bytes)
            totalBytes += bytes
            // 超预算就从最久没用的开始淘汰；至少留一条，免得单张就超预算时把刚放的也扔了
            val iterator = cache.entries.iterator()
            while (totalBytes > MAX_BYTES && cache.size > 1 && iterator.hasNext()) {
                val eldest = iterator.next()
                totalBytes -= eldest.value.bytes
                iterator.remove()
            }
        }
    }

    /** 清空（留给以后做「清理缓存」用）。 */
    fun clear() {
        synchronized(cache) {
            cache.clear()
            totalBytes = 0
        }
    }
}
