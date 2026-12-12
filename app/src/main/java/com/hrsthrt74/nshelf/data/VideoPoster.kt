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

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/**
 * 录像的封面（首帧）。
 *
 * 为什么需要这么一个东西：Switch 的 `/img/` 对录像只会吐 mp4 本体，没有现成的小图可拿
 * （网页上那个封面也是浏览器自己解出来的，不是单独一份缩略图）。
 *
 * 而 mp4 想解出任何一帧，都得先拿到索引（moov）—— 实测 Switch 录的这段把索引写在**文件尾部**，
 * 所以「把前面下的几 MB 直接拿去解码」是解不出东西的（这条路试过了，一直到 100% 才有画面）。
 * 现在的做法是**切片**：分别向 Switch 要「开头 2MB」和「结尾 2MB」两段（[SwitchApi.fetchRange]），
 * 按原始偏移拼成一个稀疏文件；中间那片空洞解第一帧根本用不到，索引里的偏移量却依然对得上，
 * 媒体框架就能把它当完整文件来解首帧了。二三十 MB 的录像，多出的流量只有 4MB。
 *
 * 前提是 Switch 的 HTTP 服务支持 `Range`：
 * - 支持 → 封面在下载**开始之前**就出来（必须排在下载前面，因为那台服务一次只伺候一个请求，
 *   排在后面就等于排在整段视频后面）；
 * - 不支持 → 老老实实等文件落盘，由 [captureSaved] 收尾。
 *
 * 结果放在一份 Compose 状态里（[mutableStateMapOf]），谁在读它谁就会在封面出现的那一刻自动重组，
 * 不需要再往 ViewModel 的 state 里塞一个位图字段。
 */
object VideoPoster {

    /**
     * 解码目标边长（px）。
     *
     * 扇形卡片是「面板宽的一半」左右，2~3 倍屏上一张也就五六百像素；
     * 按 540 解，放大到卡片上依然清楚，内存又不至于为了一个封面掏几 MB。
     */
    private const val TARGET_PX = 540

    /** 最多留几张。一批视频只有一段（Switch 一次只让传一个录像），8 张足够兜住来回翻几次 */
    private const val MAX_ENTRIES = 8

    /**
     * 切片要两轮：先小口、不够再大口。
     *
     * 第一轮头 512KB / 尾 320KB —— 首帧的关键帧一般就落在最前面几百 KB 里，
     * moov 索引三十秒的片子也就几十到两百 KB。**要得越少越快**：
     * 切片的耗时几乎全花在这几个字节上，4MB 和 0.8MB 是四倍的差距。
     * （网页之所以「秒出」，就是它只要浏览器需要的那么一点点，不会先下一大块垫着。）
     *
     * 第二轮 4MB / 4MB 是给少数不吃这一套的文件的兜底：关键帧特别大、
     * 或者前面还垫了别的数据（有的封装会先写音频轨或自由块）。
     */
    private const val HEAD_SMALL = 512L * 1024
    private const val TAIL_SMALL = 320L * 1024
    private const val HEAD_BIG = 4L * 1024 * 1024
    private const val TAIL_BIG = 4L * 1024 * 1024

    /** 文件名 → 首帧。用状态容器而不是普通缓存：面板要跟着「抽到了」这一下自动刷新 */
    private val posters = mutableStateMapOf<String, ImageBitmap>()

    /** 已经抽到的封面；没有就是 null（卡片退回摄像机图标）。 */
    fun get(fileName: String): ImageBitmap? = posters[fileName]

    /** 换个分享会话了：上一批的封面留着只会让文件名撞上时显示错图。 */
    fun clear() {
        posters.clear()
    }

    /**
     * 从远端 mp4 上切片解首帧（不下载整段视频）。
     *
     * 失败一律返回 null：不支持分段、网络抽风、索引不在要来的那两段里 —— 都只是「这次没抢到封面」，
     * 传输照常进行，落地之后 [captureSaved] 还有一次机会。
     *
     * @param cacheDir 拼接用的稀疏文件放这儿，用完立刻删
     */
    suspend fun captureRemote(fileName: String, cacheDir: File): ImageBitmap? =
        withContext(Dispatchers.IO) {
            posters[fileName] ?: run {
                // 第一段：文件开头。顺便从 Content-Range 里问出整份文件多大（算结尾偏移要用）。
                // 这里返回 null 就等于「Switch 不支持分段」，后面两轮都不用试了。
                val head = SwitchApi.fetchRange(fileName, 0, HEAD_SMALL - 1) ?: return@run null
                val total = head.totalSize

                // 第一轮：小口。绝大多数录像这一下就够，也是最快的一条路
                frameFrom(fileName, cacheDir, total, head.bytes, TAIL_SMALL)?.let {
                    publish(fileName, it)
                    return@run it
                }

                // 第二轮：大口兜底。只在第一轮解不出来时才会多花这几 MB
                val wideHead = SwitchApi.fetchRange(fileName, 0, HEAD_BIG - 1) ?: return@run null
                frameFrom(fileName, cacheDir, total, wideHead.bytes, TAIL_BIG)?.also { publish(fileName, it) }
            }
        }

    /**
     * 拼一份「头 + 尾」的稀疏文件，试着解第一帧。
     *
     * 两段分开要：先要头（调用方已经拿好了，顺便借它算出总长），再要尾。
     * 解不出来就返回 null，由调用方决定要不要换更大的切片再来一次。
     */
    private suspend fun frameFrom(
        fileName: String,
        cacheDir: File,
        total: Long,
        head: ByteArray,
        tailLength: Long,
    ): ImageBitmap? {
        val tailStart = (total - tailLength).coerceAtLeast(0)
        val tail = SwitchApi.fetchRange(fileName, tailStart, total - 1) ?: return null
        val file = File(cacheDir, "poster-${fileName.hashCode()}.mp4")
        return try {
            writeSparse(file, total, head, tailStart, tail.bytes)
            firstFrame(file)
        } finally {
            runCatching { file.delete() }
        }
    }

    /**
     * 视频已经落进相册：正常取一次封面。
     *
     * 先问系统要（`loadThumbnail`，和相册网格、选图列表同一条路，结果会被系统缓存住），
     * 失败再自己解一次。走到这里文件是完整的，基本不会失手。
     */
    suspend fun captureSaved(
        resolver: ContentResolver,
        uri: Uri,
        fileName: String,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        posters[fileName] ?: run {
            val fromSystem = runCatching {
                resolver.loadThumbnail(uri, Size(TARGET_PX, TARGET_PX), null).asImageBitmap()
            }.getOrNull()
            (fromSystem ?: firstFrame(resolver, uri))?.also { publish(fileName, it) }
        }
    }

    /**
     * 按**原始偏移**把两段写进一个稀疏文件。
     *
     * 关键在于保留偏移：mp4 索引里记的是「每一帧在文件里的绝对位置」，
     * 只要头尾两段落在它们原来的位置上，中间那片空洞永远不会被读到（解第一帧用不上），
     * `setLength` 只占文件系统的元数据，不会真的写 20MB 的零。
     * 反过来，要是把两段首尾相接拼起来，索引里的偏移就全错位了，一帧都解不出来。
     */
    private fun writeSparse(file: File, total: Long, head: ByteArray, tailStart: Long, tail: ByteArray) {
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(total)
            raf.seek(0)
            raf.write(head, 0, minOf(head.size.toLong(), total).toInt())
            raf.seek(tailStart)
            raf.write(tail)
        }
    }

    /** 用媒体框架从本地文件里解第一帧。 */
    private fun firstFrame(file: File): ImageBitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            // 要第一帧；OPTION_CLOSEST_SYNC 取最近的关键帧，时间 0 就是开头的关键帧
            retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?.asImageBitmap()
        } catch (error: Throwable) {
            // 索引没盖全、文件不完整时这里会抛，都算「这次没抢到」
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** 用媒体框架从相册里的内容地址解第一帧（[captureSaved] 的兜底）。 */
    private fun firstFrame(resolver: ContentResolver, uri: Uri): ImageBitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            // 用文件描述符而不是路径：相册里的 content:// 没有路径可给
            resolver.openFileDescriptor(uri, "r")?.use { retriever.setDataSource(it.fileDescriptor) }
                ?: return null
            // 要第一帧；OPTION_CLOSEST_SYNC 取最近的关键帧，时间 0 就是开头的关键帧
            retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?.asImageBitmap()
        } catch (error: Throwable) {
            // 索引还没到手时这里必抛（missing moov），也可能会是 IO 异常，都不影响下载
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun publish(fileName: String, image: ImageBitmap) {
        // 超出上限就把最早进来的那张丢掉（一批只有一个视频，正常根本走不到）
        if (posters.size >= MAX_ENTRIES) posters.keys.firstOrNull()?.let { posters.remove(it) }
        posters[fileName] = image
    }
}
