package com.hrsthrt74.nshelf.data

import android.net.Uri
import android.os.SystemClock
import com.hrsthrt74.nshelf.data.SwitchApi.PROGRESS_INTERVAL_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Switch「发送到智能设备」的 HTTP 服务。
 *
 * 只有两个接口：`/data.json` 出本次要传的文件名，`/img/<文件名>` 出实体文件。
 * `index.html` 是给人看的网页，App 不需要。
 */
object SwitchApi {

    const val HOST = "192.168.0.1"
    private const val BASE_URL = "http://$HOST"

    private const val BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_INTERVAL_MS = 120L

    fun mediaUrl(fileName: String): String = "$BASE_URL/img/${Uri.encode(fileName)}"

    /** `GET /data.json`。连不上、超时、返回不是 JSON 都抛异常。 */
    suspend fun fetchSession(): SwitchSession = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$BASE_URL/data.json").build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Switch 返回 HTTP ${response.code}")
            parseSession(response.body.string())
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
        val request = Request.Builder().url(mediaUrl(fileName)).build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.bytes()
        }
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
        val request = Request.Builder().url(mediaUrl(item.fileName)).build()
        try {
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("下载 ${item.fileName} 失败：HTTP ${response.code}")
                val body = response.body
                val total = body.contentLength()
                body.byteStream().use { input ->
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
}
