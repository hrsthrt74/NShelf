package com.hrsthrt74.nshelf.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.hrsthrt74.nshelf.data.ThumbnailLoader.MAX_ENTRIES
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 传输页的远端缩略图。
 *
 * 这里刻意不用 Coil：
 * - Switch 的 HTTP 服务**一次只处理一个请求**，用一把 [Mutex] 明确串行，不和下载抢；
 * - 复用和下载完全相同的 [Http.client]，走的是同一条已经验证过的链路；
 * - Coil 的失败是静默的，出问题时无从下手。
 *
 * 缩略图按 480px 采样解码，最多缓存 [MAX_ENTRIES] 张。
 */
object ThumbnailLoader {

    private const val MAX_ENTRIES = 24
    private const val TARGET_PX = 480

    private val cache = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    private val lock = Mutex()

    suspend fun load(fileName: String): ImageBitmap? {
        synchronized(cache) { cache[fileName] }?.let { return it }
        return lock.withLock {
            synchronized(cache) { cache[fileName] }?.let { return@withLock it }
            val bitmap = runCatching {
                decodeBytes(SwitchApi.fetchBytes(fileName), TARGET_PX)
            }.getOrNull() ?: return@withLock null
            val image = bitmap.asImageBitmap()
            synchronized(cache) { cache[fileName] = image }
            image
        }
    }

    fun clear() {
        synchronized(cache) { cache.clear() }
    }
}
