package com.hrsthrt74.nshelf.data

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.io.OutputStream

/**
 * 往系统相册写一个文件：截图进 `Pictures/NShelf`，视频进 `Movies/NShelf`。
 *
 * 写完自己的媒体文件在 Android 10+ 不需要任何存储权限；
 * 用 `IS_PENDING` 标记，别人在写一半时看不到半成品。
 */
class MediaStoreSink(
    private val resolver: ContentResolver,
    private val item: SwitchMediaItem,
) {

    private val collection: Uri = if (item.isVideo) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }

    private val relativePath: String = if (item.isVideo) {
        "${Environment.DIRECTORY_MOVIES}/$FOLDER/"
    } else {
        "${Environment.DIRECTORY_PICTURES}/$FOLDER/"
    }

    var uri: Uri? = null
        private set

    fun open(): OutputStream {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueDisplayName(item.fileName))
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val inserted = resolver.insert(collection, values)
            ?: throw IOException("无法在相册里创建文件")
        uri = inserted
        return resolver.openOutputStream(inserted, "w")
            ?: throw IOException("无法写入相册")
    }

    fun commit() {
        val target = uri ?: return
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(target, values, null, null)
    }

    /** 删掉写了一半的条目，相册里不留残骸。 */
    fun abort() {
        val target = uri ?: return
        uri = null
        runCatching { resolver.delete(target, null, null) }
    }

    private fun uniqueDisplayName(name: String): String {
        if (!exists(name)) return name
        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "")
        for (index in 1..MAX_DUPLICATES) {
            val candidate = if (extension.isEmpty()) "$base ($index)" else "$base ($index).$extension"
            if (!exists(candidate)) return candidate
        }
        return "$base ${System.currentTimeMillis()}" + if (extension.isEmpty()) "" else ".$extension"
    }

    private fun exists(displayName: String): Boolean {
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val args = arrayOf(displayName, relativePath)
        return runCatching {
            resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, args, null)?.use {
                it.count > 0
            } ?: false
        }.getOrDefault(false)
    }

    companion object {
        const val FOLDER = "NShelf"
        private const val MAX_DUPLICATES = 99
    }
}
