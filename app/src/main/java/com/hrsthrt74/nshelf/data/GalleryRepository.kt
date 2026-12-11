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

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class GalleryItem(
    val uri: Uri,
    val displayName: String,
    val dateAdded: Long,
    val isVideo: Boolean,
    /**
     * 从文件名里解出来的 game title id（16 位十六进制）。
     *
     * 只有 Switch 命名（`yyyyMMddHHmmss00-<32 hex>`）的文件才有；解不出来、
     * 或者用户手动改过名，就是 null，图库里归到「其他」。
     */
    val titleId: String? = null,
    /** 截图/录像时间，取文件名前 14 位；同样只有 Switch 命名才有。 */
    val capturedAt: LocalDateTime? = null,
    /**
     * 展示用的游戏名，由 [com.hrsthrt74.nshelf.ui.gallery.GalleryViewModel] 按用户的
     * 语言偏好填进来。Repository 不碰游戏名表，只负责把 [titleId] 解出来。
     */
    val gameName: String? = null,
)

/**
 * 打开「显示以前的图片」时要申请的媒体读取权限。
 *
 * minSdk 是 34，只存在 API 33 之后这一套名字，不用再按版本分流。
 * 图片和录像都要：图库里两者是混在一起显示的，只给图片权限会漏掉 `Movies/NShelf` 里的录屏。
 */
val MEDIA_READ_PERMISSIONS: Array<String> = arrayOf(
    Manifest.permission.READ_MEDIA_IMAGES,
    Manifest.permission.READ_MEDIA_VIDEO,
)

/**
 * 现在能不能读到「整个 NShelf 文件夹」，而不只是本 App 自己写进去的那部分。
 *
 * 两个权限必须**全部**授予才算数：只给了图片权限时，旧录像依然看不见，
 * 与其显示一半，不如当成没开这个功能（调用方会把设置里的开关回落成关）。
 */
fun hasMediaReadPermission(context: Context): Boolean = MEDIA_READ_PERMISSIONS.all { permission ->
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/**
 * 读本 App 存进相册的媒体。
 *
 * Android 10 起，没有存储权限的 App 查询 MediaStore 只会拿到自己写入的条目，
 * 所以这里既不需要权限，也不会混进别的 App 的图片。
 *
 * 反过来，`Pictures/NShelf` 里「以前存下、现在不归本应用所有」的旧文件（典型场景：卸载重装），
 * 只有拿到 [MEDIA_READ_PERMISSIONS] 之后才会出现在查询结果里。查询语句本身不用改：
 * 系统的所有权过滤是自动加在结果集上的，授权后就自动放开了。所以这个类不需要知道
 * 开关开没开，只管把「当前看得见的」列出来。
 */
class GalleryRepository(private val context: Context) {

    /**
     * 让系统重新扫一遍 NShelf 的两个目录，把「服务器上已经没有记录、但文件还在」的旧图补回 MediaStore。
     *
     * 为什么需要这一步：卸载应用时，MediaStore 里那些条目的归属会被一起清掉，
     * 有些机型连条目本身都删了，而物理文件还留在文件夹里。这种状态下，
     * 光有权限也查不到东西 —— 库里根本没有那一行记录，扫描才会按磁盘现状补回来。
     * 补回来的条目 owner 是空的，正好只有拿到权限才看得见。
     *
     * best-effort：扫描是异步的，这里最多等 [RESCAN_TIMEOUT_SECONDS] 秒，
     * 超时也照常返回（调用方那边再重新查询一次就够了，没扫到的下次刷新还会补上）。
     * 传目录路径即可，MediaScanner 会自己递归。
     */
    suspend fun rescanFolders() = withContext(Dispatchers.IO) {
        // 这两个方法在 API 29 起被标了废弃，但替代方案（StorageManager 的 volume 根目录）
        // 拿到的路径和 MediaStore 里登记的完全一致，代价远大于收益，这里就用废弃版
        @Suppress("DEPRECATION")
        val roots = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
        )
        val paths = roots
            .map { File(it, MediaStoreSink.FOLDER).absolutePath }
            .filter { File(it).isDirectory }
        // 文件夹还不存在（一次都没传过东西）就什么都不用扫
        if (paths.isEmpty()) return@withContext

        val latch = CountDownLatch(paths.size)
        MediaScannerConnection.scanFile(context, paths.toTypedArray(), null) { _, _ ->
            // 每条路径扫完回调一次，不管成功失败都算数：失败时也没什么可做的
            latch.countDown()
        }
        latch.await(RESCAN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        Unit
    }

    suspend fun load(): List<GalleryItem> = withContext(Dispatchers.IO) {
        val images = query(
            collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            relativePath = "${Environment.DIRECTORY_PICTURES}/${MediaStoreSink.FOLDER}",
            isVideo = false,
        )
        val videos = query(
            collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            relativePath = "${Environment.DIRECTORY_MOVIES}/${MediaStoreSink.FOLDER}",
            isVideo = true,
        )
        // 这里只按加入时间倒序给出一个「基准顺序」，用户选的排序（拍摄时间 / 加入时间）
        // 由 GalleryViewModel 再排一遍：排序是展示口径，仓库不用知道用户选了哪一种
        (images + videos).sortedByDescending { it.dateAdded }
    }

    private fun query(collection: Uri, relativePath: String, isVideo: Boolean): List<GalleryItem> {
        val resolver: ContentResolver = context.contentResolver
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        // 回收站里的不列出来：删除做的是「移到回收站」（IS_TRASHED = 1），
        // 系统默认查询本来就排除它们，这里显式写一遍，免得不同 ROM 的默认值不一样
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND " +
            "${MediaStore.MediaColumns.IS_TRASHED} = 0"
        val args = arrayOf("$relativePath/%")
        val items = mutableListOf<GalleryItem>()
        runCatching {
            resolver.query(collection, projection, selection, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")
                ?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        val name = cursor.getString(nameColumn).orEmpty()
                        // 顺手把文件名里的 title id 解出来：这是图库按游戏分组的唯一依据，
                        // 解析本身是纯计算（正则 + 一次 AES），几十张图也就几毫秒，不用挪到别处
                        val capture = CaptureId.parse(name)
                        items += GalleryItem(
                            uri = Uri.withAppendedPath(collection, id.toString()),
                            displayName = name,
                            dateAdded = cursor.getLong(dateColumn),
                            isVideo = isVideo,
                            titleId = capture?.titleId,
                            capturedAt = capture?.capturedAt,
                        )
                    }
                }
        }
        return items
    }

    private companion object {
        /** 补扫目录最多等这么久。超时不算失败，只是这次没等到的条目要等下次刷新。 */
        const val RESCAN_TIMEOUT_SECONDS = 3L
    }
}
