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

import android.net.Network
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.hrsthrt74.nshelf.data.SwitchApi.PROGRESS_INTERVAL_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Switch「发送到智能设备」的 HTTP 服务。
 *
 * 只有两个接口：`/data.json` 出本次要传的文件名，`/img/<文件名>` 出实体文件。
 * `index.html` 是给人看的网页，App 不需要。
 *
 * 真正的请求都走 [openStream]：它按 [Http.transport] 决定用 OkHttp 还是
 * `Network.openConnection()` —— 不同 ROM 对「把请求绑到 App 专属网络」的支持差别很大，
 * 上层会依次试几种，挑出这台机器上真能用的那种。
 */
object SwitchApi {

    const val HOST = "192.168.0.1"
    private const val BASE_URL = "http://$HOST"

    private const val BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_INTERVAL_MS = 120L

    /**
     * 限速时读取块的下限。1KB/s 这种极慢速下仍然按 1KB 一块读，
     * 进度条才会一秒动一格，而不是憋 64 秒才跳一次。
     */
    private const val MIN_THROTTLE_CHUNK = 1024L

    /** 一次连接最多等多久。Switch 就在隔壁，5 秒连不上基本就是这条链路有问题。 */
    private const val CONNECT_TIMEOUT_MS = 5_000

    /** 一次读最多等多久。分段请求也用它 —— 要不到就走人，别把传输卡在后面。 */
    private const val READ_TIMEOUT_MS = 30_000

    /**
     * 下载限速，单位**字节/秒**，0 表示不限速（默认）。
     *
     * 由设置页的「调试 → 下载限速」滑杆驱动，`NShelfApp` 里用一条 LaunchedEffect
     * 把 [com.hrsthrt74.nshelf.data.AppSettings.downloadThrottleBytesPerSecond] 同步过来。
     * 变速是即时的：正在下载的文件从下一块数据起按新速度走，不用重连。
     *
     * 只作用于 [download]（真正写相册那条链路）。[fetchBytes]（缩略图）故意不做限速：
     * 否则图库会跟着一起慢成幻灯片，反而看不清要调的东西。
     */
    @Volatile
    var throttleBytesPerSecond: Long = 0L

    fun mediaUrl(fileName: String): String = "$BASE_URL/img/${Uri.encode(fileName)}"

    /** `GET /data.json`。连不上、超时、返回不是 JSON 都抛异常。 */
    suspend fun fetchSession(): SwitchSession = withContext(Dispatchers.IO) {
        openStream("$BASE_URL/data.json").use { body ->
            parseSession(body.stream.bufferedReader().readText())
        }
    }

    internal fun parseSession(body: String): SwitchSession {
        val json = JSONObject(body)
        val array = json.optJSONArray("FileNames") ?: JSONArray()
        val names = buildList(array.length()) {
            for (index in 0 until array.length()) {
                val name = array.optString(index).trim()
                if (name.isNotEmpty()) add(name)
            }
        }
        if (names.isEmpty()) throw IOException("Switch 没有分享任何文件")
        return SwitchSession(
            consoleName = json.optString("ConsoleName").trim().ifBlank { "Nintendo Switch" },
            fileType = SwitchFileType.of(json.optString("FileType")),
            fileNames = names,
        )
    }

    /** `GET /img/<文件名>` 的原始字节，给缩略图用（不落盘）。 */
    suspend fun fetchBytes(fileName: String): ByteArray = withContext(Dispatchers.IO) {
        openStream(mediaUrl(fileName)).use { body -> body.stream.readBytes() }
    }

    /** 分段请求拿回来的一段：[bytes] 是这一段的内容，[totalSize] 是整份文件多大。 */
    data class RangeSlice(val bytes: ByteArray, val totalSize: Long)

    /**
     * 只取文件的一小段（HTTP `Range`）。
     *
     * 唯一的用途是录像封面：mp4 的索引写在文件尾部，不把整段视频下下来就解不出首帧。
     * 分别要到「开头」和「结尾」两小段之后，把它们按**原始偏移**拼进一个稀疏文件，
     * 媒体框架就能把它当完整文件来解第一帧（见 [VideoPoster]）。
     *
     * 返回 null 表示 Switch 不支持分段 —— 它回了 200 整份而不是 206 部分内容。
     * 这是信号而不是错误：这条路走不通时封面只能等文件落盘之后再说。
     * 所以这里一看到不是 206 就立刻放手，绝不让它把整份视频吐过来。
     */
    suspend fun fetchRange(fileName: String, start: Long, endInclusive: Long): RangeSlice? =
        withContext(Dispatchers.IO) {
            val url = mediaUrl(fileName)
            val range = "bytes=$start-$endInclusive"

            if (Http.transport == Http.Transport.UrlConnection) {
                val network: Network = Http.network ?: return@withContext null
                val connection = network.openConnection(URL(url)) as HttpURLConnection
                return@withContext try {
                    connection.connectTimeout = CONNECT_TIMEOUT_MS
                    connection.readTimeout = READ_TIMEOUT_MS
                    connection.setRequestProperty("Range", range)
                    connection.useCaches = false
                    if (connection.responseCode != 206) return@withContext null
                    val total = totalOf(connection.getHeaderField("Content-Range"))
                        ?: return@withContext null
                    RangeSlice(connection.inputStream.use { it.readBytes() }, total)
                } finally {
                    runCatching { connection.disconnect() }
                }
            }

            val response = Http.client
                .newCall(Request.Builder().url(url).header("Range", range).build())
                .execute()
            try {
                // 这两行日志是给「视频封面出不来」排查用的：能一眼看出是服务端不支持分段，
                // 还是支持但索引没落在要来的那一段里
                if (response.code != 206) {
                    Log.i("NShelfTransfer", "分段请求被拒（HTTP ${response.code}），Switch 不支持 Range")
                    return@withContext null
                }
                Log.i("NShelfTransfer", "分段成功：$range（总长 ${response.header("Content-Range")}）")
                val total = totalOf(response.header("Content-Range")) ?: return@withContext null
                RangeSlice(response.body.bytes(), total)
            } finally {
                response.close()
            }
        }

    /** 从 `Content-Range: bytes 0-1048575/20481920` 里读出文件总长。 */
    private fun totalOf(contentRange: String?): Long? =
        contentRange?.substringAfterLast('/', "")?.toLongOrNull()?.takeIf { it > 0 }

    /**
     * 下载单个文件写进相册。失败或取消会清掉半成品。
     * 进度回调做了节流，最多每 [PROGRESS_INTERVAL_MS] 一次。
     */
    suspend fun download(
        item: SwitchMediaItem,
        sink: MediaStoreSink,
        onProgress: suspend (written: Long, total: Long) -> Unit,
    ): Uri = withContext(Dispatchers.IO) {
        try {
            openStream(mediaUrl(item.fileName)).use { body ->
                val total = body.length
                body.stream.use { input ->
                    sink.open().use { output ->
                        // 限速开着的时候连读取块也一起收窄：1KB/s 下如果还按 64KB 一块读，
                        // 进度要 64 秒才动一格，进度条和取消按钮看着都像卡死了。
                        // 块大小每轮都问一次限速器，所以下载途中改档位也能立刻跟上。
                        val buffer = ByteArray(BUFFER_SIZE)
                        val limiter = RateLimiter()
                        var written = 0L
                        var lastEmit = 0L
                        onProgress(0L, total)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer, 0, limiter.chunkSize(BUFFER_SIZE))
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            // 写完这块再等：限的是「下载速度」而不是「读之前先等」，
                            // 这样第一块数据立刻落盘，开头的延迟感知更小。
                            limiter.acquire(read)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                                lastEmit = now
                                onProgress(written, total)
                            }
                        }
                        onProgress(written, total)
                    }
                }
            }
            sink.commit()
            sink.uri ?: throw IOException("保存 ${item.fileName} 失败")
        } catch (throwable: Throwable) {
            sink.abort()
            throw throwable
        }
    }

    /**
     * 按当前 [Http.transport] 发一个 GET，拿到响应体。
     *
     * 两条路都留着是有原因的：OkHttp 走 socket 级绑定，`Network.openConnection`
     * 走系统另一套实现，在部分 ROM 上只有其中一条能通。
     */
    private fun openStream(url: String): Body {
        if (Http.transport == Http.Transport.UrlConnection) {
            val network: Network = Http.network ?: throw IOException("网络还没准备好")
            val connection = network.openConnection(URL(url)) as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                throw IOException("Switch 返回 HTTP $code")
            }
            return Body(connection.inputStream, connection.contentLengthLong) { connection.disconnect() }
        }

        val response = Http.client.newCall(Request.Builder().url(url).build()).execute()
        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw IOException("Switch 返回 HTTP $code")
        }
        return Body(response.body.byteStream(), response.body.contentLength()) { response.close() }
    }

    /** 响应体 + 长度，关闭时把底层连接也收掉。 */
    private class Body(
        val stream: InputStream,
        val length: Long,
        private val release: () -> Unit,
    ) : Closeable {
        override fun close() {
            runCatching { stream.close() }
            runCatching { release() }
        }
    }

    /**
     * 下载限速器。
     *
     * 按「累计已写入字节数」算出此刻本该花掉多久，实际跑快了就 [delay] 补足差额 ——
     * 用累计时间校正，而不是每块固定 sleep 一个时长，IO 抖动就不会被一块块累加成越来越大的误差。
     *
     * 速率**每块现读** [throttleBytesPerSecond]，所以下载途中拨了滑杆也能立刻变速；
     * 档位一变就把计时基准清零，否则按旧速率攒下的「欠账」会在新速率下一次性结算，
     * 表现就是刚拨完卡住不动好几秒。
     *
     * 速率 <= 0 时 [acquire] 直接返回，等于完全没加限速，行为和没有这段逻辑时一模一样。
     * delay 可取消，所以限速状态下「取消下载」依然立刻生效。
     */
    private class RateLimiter {

        /** 限速的计时起点，换档时重置。 */
        private var startedAt = SystemClock.elapsedRealtime()

        /** 从起点到现在一共放过去多少字节。 */
        private var totalBytes = 0L

        /** 上一块用的速率，用来识别「档位被拨动了」。 */
        private var rate = 0L

        /** 这一轮最多读多少字节：限速时收窄块，进度才会一秒动一格。 */
        fun chunkSize(max: Int): Int {
            val current = throttleBytesPerSecond
            return if (current <= 0L) max else current.coerceIn(MIN_THROTTLE_CHUNK, max.toLong()).toInt()
        }

        /** 放行 [bytes] 字节：速度超标就等一会儿。 */
        suspend fun acquire(bytes: Int) {
            val current = throttleBytesPerSecond
            if (current <= 0L) return
            if (current != rate) {
                // 换了档位：从此刻重新起算，别拿旧速率的账去结算
                rate = current
                startedAt = SystemClock.elapsedRealtime()
                totalBytes = 0L
            }
            totalBytes += bytes
            // 这些字节按限速本该花掉的时间（毫秒）
            val expectedMs = totalBytes * 1000L / current
            val waitMs = expectedMs - (SystemClock.elapsedRealtime() - startedAt)
            if (waitMs > 0L) delay(waitMs)
        }
    }
}
