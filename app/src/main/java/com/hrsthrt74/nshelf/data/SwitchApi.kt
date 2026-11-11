package com.hrsthrt74.nshelf.data

import android.net.Network
import android.net.Uri
import android.os.SystemClock
import com.hrsthrt74.nshelf.data.SwitchApi.PROGRESS_INTERVAL_MS
import kotlinx.coroutines.Dispatchers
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

    /** 一次连接最多等多久。Switch 就在隔壁，5 秒连不上基本就是这条链路有问题。 */
    private const val CONNECT_TIMEOUT_MS = 5_000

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
                        val buffer = ByteArray(BUFFER_SIZE)
                        var written = 0L
                        var lastEmit = 0L
                        onProgress(0L, total)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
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
            connection.readTimeout = 30_000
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
}
