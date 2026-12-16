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
import android.os.StatFs
import android.provider.MediaStore
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * NShelf 的存储快照。相册媒体、游戏图标、安装包、其他私有文件分别计量。
 *
 * 媒体口径和 [GalleryRepository] 完全一致：只数 `Pictures/NShelf`、`Movies/NShelf` 两个目录，
 * 回收站里的（`IS_TRASHED = 1`）不算 —— 用户在图库里已经把它们删了，
 * 统计页要是还把回收站算进来，「删了一堆照片但占用没变」会显得像 bug。
 *
 * 每个字段都给了默认值，UI 层可以先拿一个空对象当首帧占位，等真实数据到了再换上。
 */
data class MediaUsage(
    /** 图片一共多少字节。SIZE 未知的条目不贡献字节，但会计入 [imageCount]。 */
    val imageBytes: Long = 0L,
    val imageCount: Int = 0,
    val videoBytes: Long = 0L,
    val videoCount: Int = 0,
    /** 相册所在存储卷的总容量；取不到是 0（UI 那边据此不显示「本机存储」这张卡）。 */
    val deviceTotalBytes: Long = 0L,
    /** 同一块存储卷当前还剩多少。 */
    val deviceFreeBytes: Long = 0L,
    /** 下载到 files/game-icons 的封面，已从 [otherBytes] 排除。 */
    val iconCacheBytes: Long = 0L,
    /** 当前安装的基础 APK 和拆分 APK 的文件长度之和。 */
    val apkBytes: Long = 0L,
    /** 除图标外的私有文件，包括设置、使用统计、临时文件和其他缓存。 */
    val otherBytes: Long = 0L,
) {
    /** 媒体模式按图片和视频拆开，全部数据模式把两者合成一项。 */
    val mediaBytes: Long get() = imageBytes + videoBytes
    val totalBytes: Long get() = mediaBytes + iconCacheBytes + apkBytes + otherBytes

    /** 一共几个文件。 */
    val totalCount: Int get() = imageCount + videoCount

    /** 本机已经用掉的空间。 */
    val deviceUsedBytes: Long get() = (deviceTotalBytes - deviceFreeBytes).coerceAtLeast(0L)

    /**
     * NShelf 占本机总容量多少（0–1）。
     *
     * 用总容量当分母而不是「已用」：已用会随着别人装应用、拍视频一直变，
     * 同一个 NShelf 文件夹的比例会莫名其妙地上下跳；总容量是固定的，读起来才像一个基准。
     */
    val shareOfDevice: Float
        get() = if (deviceTotalBytes > 0L) totalBytes.toFloat() / deviceTotalBytes else 0f
}

/**
 * 读一次 NShelf 目录的占用。
 *
 * 在进入页面和清理缓存后各读一次。两个模式共享同一份快照，切换时无需重复扫描。
 */
class MediaUsageReader(private val context: Context) {

    /**
     * 扫一遍两个目录，顺便量一下本机这块存储还剩多少。
     *
     * 放到 IO 上跑：虽然 MediaStore 查询是本地操作，但条目多的时候（比如几千段录像）
     * 游标遍历仍会占住线程，不值得赌它一直很快。
     */
    suspend fun read(): MediaUsage = withContext(Dispatchers.IO) {
        val images = measure(isVideo = false)
        val videos = measure(isVideo = true)
        val (total, free) = deviceSpace()
        val icons = GameIconLoader.iconDirectory(context)
        val app = context.applicationInfo

        MediaUsage(
            imageBytes = images.bytes,
            imageCount = images.count,
            videoBytes = videos.bytes,
            videoCount = videos.count,
            deviceTotalBytes = total,
            deviceFreeBytes = free,
            // 分包安装时，语言、屏幕密度等资源可能单独打包。只统计本机实际安装的 APK，
            // 不把解压出的原生库和系统编译产物算进安装包体积。
            apkBytes = File(app.sourceDir).length() + app.splitSourceDirs.orEmpty().sumOf { File(it).length() },
            iconCacheBytes = icons.fileBytes(),
            // 内部缓存和代码缓存在 dataDir 下，随私有文件一起统计，只需跳过已单列的图标目录。
            otherBytes = context.dataDir.fileBytes(excluded = icons) +
                context.getExternalFilesDir(null).fileBytes() + context.externalCacheDir.fileBytes(),
        )
    }

    /**
     * 只累加普通文件的长度，和相册的 SIZE 口径一致。外部存储不可用时目录可能为空。
     * 跳过符号链接，避免把指向安装目录的 lib 或其他目录里的文件再算进来。
     */
    private fun File?.fileBytes(excluded: File? = null): Long {
        if (this == null) return 0L
        return walkTopDown()
            .onEnter { it != excluded && !Files.isSymbolicLink(it.toPath()) }
            .filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
            .sumOf { it.length() }
    }

    /** 一个目录扫出来的结果：总字节 + 条目数。 */
    private class Measure(val bytes: Long, val count: Int)

    /**
     * 数一个目录。
     *
     * 只投影 SIZE，不读文件名 —— 统计页不关心每一张叫什么，少读一列就少一次跨进程拷贝。
     *
     * 没有媒体读取权限时，系统只会返回本 App 写入的条目（所有权过滤），
     * 所以这里查到的天然就是「当前看得见的那些」，和图库对得上。旧文件的处理见页面上的说明。
     *
     * 查询失败（某些 ROM 对未知目录抛异常）就当成空的：页面显示 0，不至于崩掉整个设置面板。
     */
    private fun measure(isVideo: Boolean): Measure {
        val projection = arrayOf(MediaStore.MediaColumns.SIZE)
        // 回收站不算，理由同 [MediaUsage] 的类注释
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND " +
            "${MediaStore.MediaColumns.IS_TRASHED} = 0"
        val args = arrayOf("${MediaStoreSink.relativePathOf(isVideo)}%")
        var bytes = 0L
        var count = 0

        runCatching {
            context.contentResolver.query(
                MediaStoreSink.collectionOf(isVideo),
                projection,
                selection,
                args,
                null,
            )?.use { cursor ->
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    count++
                    // SIZE 允许为 null（部分 ROM 对刚写入的条目还没算出来），这种就只计数不加字节
                    if (!cursor.isNull(sizeColumn)) {
                        bytes += cursor.getLong(sizeColumn).coerceAtLeast(0L)
                    }
                }
            }
        }

        return Measure(bytes = bytes, count = count)
    }

    /**
     * 本机这块存储的总容量和可用空间。
     *
     * 量的是「应用外部目录」所在的卷（`/storage/emulated/0`），也就是相册文件真正躺着的地方，
     * 而不是 `/data` —— 两者在多数机型上其实是同一个分区，但按文件的位置量总是更准确。
     * 拿不到外部目录（极少数没有共享存储的设备）就退回应用自己的数据目录。
     */
    private fun deviceSpace(): Pair<Long, Long> {
        val anchor = context.getExternalFilesDir(null) ?: context.filesDir
        return runCatching {
            val stat = StatFs(anchor.path)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(0L to 0L)
    }
}
