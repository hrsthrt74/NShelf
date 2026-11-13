package com.hrsthrt74.nshelf.data

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap

/**
 * 网格缩略图的小缓存，只为一件事服务：**打开预览那一下要有画面**。
 *
 * 预览页会按 1600px 重新解码，那是 IO + 解码，几十毫秒起步；而「从格子长成整页」的转场
 * 只走 300ms，等它解完，页面在转场前半程是空的（原来的图已经跟着来源卡片淡掉了）。
 * 所以格子里解好的那张顺手放进这里，预览页组合时先同步取出来当占位——转场一开始就有图，
 * 大图解完再无缝换掉。
 *
 * 按访问顺序淘汰（LinkedHashMap 的 accessOrder）：用户点的那格几乎一定是最近才解过的，
 * 所以只要几格就够，不用按整个图库留。存的是 RGB_565（见 [decodeUri]），一格一兆上下。
 */
object GalleryImageCache {

    /** 留几格：点开的格子基本都在最近解过的那几格里，多了纯占内存 */
    private const val MAX_ENTRIES = 6

    private val cache = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    /** 取已经解好的缩略图；没解过就返回 null（预览页自己会去解大图） */
    fun get(uri: Uri): ImageBitmap? = synchronized(cache) { cache[uri.toString()] }

    /** 网格解完一张就存进来，供预览页占位 */
    fun put(uri: Uri, image: ImageBitmap) {
        synchronized(cache) { cache[uri.toString()] = image }
    }
}
