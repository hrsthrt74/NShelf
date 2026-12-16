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

package com.hrsthrt74.nshelf.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 游戏图标：按 title id 从网上取，磁盘 + 内存两级缓存。
 *
 * ## 数据源
 *
 * 两万多个图标不可能内置（那是几百 MB），所以按需下载。顺序是：
 *
 * 1. `api.nlib.cc` —— 社区维护的 Switch 游戏库，支持按尺寸缩放，256px 只要 ~26KB
 * 2. `tinfoil.media` —— 同一家 CDN 的另一套入口，作为兜底
 *
 * 任天堂官方 eShop CDN 的图是 800KB 起步的原图，而且路径里带的是内容哈希
 * （`/i/{hash}.jpg`），不内置一张「title id → hash」的表就拼不出地址，所以没放进来。
 *
 * ## 为什么不用 [Http.client]
 *
 * 那个客户端是专为 Switch 本地服务调的：`maxRequests = 1` 串行、并且强制
 * `Proxy.NO_PROXY`（Switch 在局域网里，代理会挡路）。图标走的是公网，
 * 用户手机上开代理很常见，所以这里另起一个默认配置的客户端。
 *
 * ## 线程
 *
 * [load] 一律在 [Dispatchers.IO] 上跑。OkHttp 的 `execute()` 和 BitmapFactory
 * 都是阻塞调用，放在主线程会直接抛 `NetworkOnMainThreadException` —— 而它一旦
 * 被 runCatching 吞掉，图标就会静默地永远不出现。
 *
 * ## 失败策略
 *
 * 拉不到就返回 null，界面画一个灰底占位方块，不弹错误、不阻塞列表。
 * 失败结果在内存里记一笔，同一次运行里不再反复重试；下次冷启动会再试一次。
 */
object GameIconLoader {

    /** 内存里最多留这么多张。图标很小，64 张约 2MB。 */
    private const val MAX_MEMORY_ENTRIES = 64

    /** 请求的边长：格子里图标最大也就 24dp，256 已经足够清晰，再大只是费流量。 */
    private const val REQUEST_SIZE = 256

    /**
     * 同时最多几个下载在跑。
     *
     * 不是串行：图库一打开就会预取十几个游戏的图标（见 [prefetch]），
     * 串行的话最后一张要等十几秒，菜单展开时前面那几张也未必好。
     * 也不用不限并发：手机上同时开几十条 TLS 连接，反而会互相拖慢。
     */
    private const val MAX_CONCURRENT = 4

    // 数据管理页只需要访问本地目录，等真正下载图标时再创建网络客户端。
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /** 按最近使用排序的内存缓存。 */
    private val memory = object : LinkedHashMap<String, ImageBitmap>(MAX_MEMORY_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_MEMORY_ENTRIES
    }

    /** 这次运行里确认拉不到的，别再反复试。 */
    private val failed = HashSet<String>()

    /** 并发闸门，见 [MAX_CONCURRENT]。 */
    private val gate = Semaphore(MAX_CONCURRENT)

    // 只在 IO 线程串行提交缓存和清理文件。网络请求不持锁，清理时不用等下载结束。
    // 每次清理都会换代，已经排队或正在下载的旧请求不能再把图标写回来。
    private val cacheLock = Any()
    @Volatile private var generation = 0L

    /**
     * 取一张图标。
     *
     * 顺序：内存 → 磁盘 → 网络。任何一步失败都返回 null。
     * 系统 applet（HOME 菜单那些）直接返回 null —— 它们不在游戏库里，没有图标，
     * 以后要显示得自己画，见 [CaptureId.APPLET_NAMES] 上面的注释。
     */
    suspend fun load(context: Context, titleId: String): ImageBitmap? {
        if (CaptureId.isApplet(titleId)) return null
        val startedAt = generation

        // 内存命中和「确认失败」都不用进 IO，直接返回，省一次线程切换
        synchronized(memory) { memory[titleId] }?.let { return it }
        if (synchronized(failed) { titleId in failed }) return null

        return withContext(Dispatchers.IO) {
            gate.withPermit {
                if (startedAt != generation) return@withPermit null
                // 排队等闸门期间，别的调用可能已经把它搞定了
                synchronized(memory) { memory[titleId] }?.let { return@withPermit it }
                if (synchronized(failed) { titleId in failed }) return@withPermit null

                val appContext = context.applicationContext
                decodeFromDisk(appContext, titleId)?.let { bitmap ->
                    synchronized(cacheLock) {
                        if (startedAt == generation) remember(titleId, bitmap)
                    }
                    return@withPermit bitmap
                }

                val bytes = fetchFromNetwork(titleId)
                val image = bytes?.let {
                    runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()?.asImageBitmap()
                }

                synchronized(cacheLock) {
                    if (startedAt != generation) return@withPermit image
                    if (bytes == null || image == null) {
                        synchronized(failed) { failed.add(titleId) }
                    } else {
                        // 只持久化能解码的图标，避免把错误响应也计入图标缓存。
                        writeToDisk(appContext, titleId, bytes)
                        remember(titleId, image)
                    }
                }
                image
            }
        }
    }

    /**
     * 预热一批图标（图库一打开就调）。
     *
     * 筛选菜单里的每一行都要图标，等用户展开菜单才开始下载就晚了 —— 展开的瞬间
     * 只能看到一排空位。这里在图库刷新完就并发把它们拉到内存/磁盘，菜单再打开时
     * 是直接从缓存里读的。
     *
     * 不等待、不抛异常：单个失败就当没有。[gate] 会限住并发数，不会因为这里
     * 一次丢进去十几个 id 就把网络打满。
     */
    suspend fun prefetch(context: Context, titleIds: Collection<String>) {
        coroutineScope {
            titleIds.forEach { titleId ->
                launch { runCatching { load(context, titleId) } }
            }
        }
    }

    /** 读写、统计、清理都从同一个专用目录定位图标，查询时不创建空目录。 */
    internal fun iconDirectory(context: Context): File = File(context.filesDir, ICON_DIR)

    /**
     * 只清理图标目录里的文件，保留相册、设置和其他缓存。
     * 某个文件删除失败时继续清理其余文件，返回值供页面提示并允许重试。
     */
    suspend fun clearCache(context: Context): Boolean = withContext(Dispatchers.IO) {
        synchronized(cacheLock) {
            generation++
            synchronized(memory) { memory.clear() }
            synchronized(failed) { failed.clear() }
            val dir = iconDirectory(context)
            val files = dir.listFiles() ?: return@synchronized !dir.exists()
            var success = true
            for (file in files) {
                if (file.isFile && !file.delete() && file.exists()) success = false
            }
            success
        }
    }

    /**
     * 内存里已经有的图标，同步取。
     *
     * 给 [com.hrsthrt74.nshelf.ui.gallery.GameIcon] 当初始值用：网格里的分组标题、
     * 筛选菜单都会在滚动时被反复组合，走 [load] 的话第一帧还没图，只能画灰底占位——
     * 一屏十几个标题一起闪灰就是「闪动」。这里同步命中就不闪了。
     */
    fun cached(titleId: String): ImageBitmap? = synchronized(memory) { memory[titleId] }

    private fun remember(titleId: String, bitmap: ImageBitmap) {
        synchronized(memory) { memory[titleId] = bitmap }
    }

    private fun decodeFromDisk(context: Context, titleId: String): ImageBitmap? = runCatching {
        val file = iconFile(context, titleId)
        if (!file.isFile) return null
        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
    }.getOrNull()

    private fun writeToDisk(context: Context, titleId: String, bytes: ByteArray) {
        runCatching {
            val file = iconFile(context, titleId)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun iconFile(context: Context, titleId: String): File =
        File(iconDirectory(context), "$titleId.jpg")

    /** 依次试候选源，第一个成功的就用它。 */
    private fun fetchFromNetwork(titleId: String): ByteArray? {
        for (url in candidates(titleId)) {
            val bytes = runCatching {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    // 有的源返回 text/html 的错误页，长度对不上肯定是坏的
                    val body = response.body.bytes()
                    if (body.size < MIN_ICON_BYTES) null else body
                }
            }.getOrNull()
            if (bytes != null) return bytes
        }
        return null
    }

    private fun candidates(titleId: String): List<String> = listOf(
        "https://api.nlib.cc/nx/$titleId/icon/$REQUEST_SIZE/$REQUEST_SIZE",
        "https://tinfoil.media/ti/$titleId/$REQUEST_SIZE/$REQUEST_SIZE/",
    )

    private const val ICON_DIR = "game-icons"

    /** 比这小的一定不是图标（几百字节的错误页）。 */
    private const val MIN_ICON_BYTES = 1024
}
