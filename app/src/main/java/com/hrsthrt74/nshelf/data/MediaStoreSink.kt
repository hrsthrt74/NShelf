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

import android.content.ContentResolver
import android.content.ContentUris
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
 *
 * 去重不在这里做：判断「这张图是不是已经存过」需要一次目录级查询，放在
 * [savedEntries] 里由调用方（下载循环）一次性读出来，逐张比对即可 ——
 * 见 [com.hrsthrt74.nshelf.ui.transfer.TransferViewModel.download]。
 */
class MediaStoreSink(
    private val resolver: ContentResolver,
    private val item: SwitchMediaItem,
) {

    private val collection: Uri = collectionOf(item.isVideo)

    private val relativePath: String = relativePathOf(item.isVideo)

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

    /**
     * 兜底用的唯一名。
     *
     * 正常路径下走到这里时同名文件已经被调用方跳过了，只有一种情况还会撞名：
     * 调用方查完目录、这张还没写完的这段时间里，同一个文件名又被塞进来一条。
     * 所以这里保留「撞名就加 (1)(2)」的老行为 —— 宁可多一份，也不能覆盖别人的条目。
     */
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

        /**
         * 重名副本的后缀：`20240101120000 (1).jpg` 里那个 ` (1)`。
         *
         * 以前保存时不做去重，同一张图重传就会多出这些带序号的副本。
         * 判断「存过没有」时要把它们当成同一个文件，否则历史遗留的重复会让
         * 之后每次重传都再存一份 —— 去重永远追不上。
         */
        private val DUPLICATE_SUFFIX = Regex(""" \(\d+\)$""")

        /** 图片、视频各在哪个集合里。去重清理那边也要用，所以是公开的。 */
        fun collectionOf(isVideo: Boolean): Uri = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }

        /** 图片、视频各写进哪个目录（带尾斜杠，MediaStore 存的就是这个形式）。 */
        fun relativePathOf(isVideo: Boolean): String = if (isVideo) {
            "${Environment.DIRECTORY_MOVIES}/$FOLDER/"
        } else {
            "${Environment.DIRECTORY_PICTURES}/$FOLDER/"
        }

        /**
         * 把显示名归一：`photo (2).jpg` → `photo.jpg`。
         *
         * 只动结尾那个 ` (数字)`，中间的括号原样保留 —— Switch 的原始文件名里
         * 就算带括号和数字，也不会正好落在扩展名前面跟着 ` (n)` 的形状上。
         */
        fun baseNameOf(displayName: String): String {
            val dot = displayName.lastIndexOf('.')
            if (dot < 0) return displayName.replace(DUPLICATE_SUFFIX, "")
            val base = displayName.substring(0, dot).replace(DUPLICATE_SUFFIX, "")
            return base + displayName.substring(dot)
        }

        /**
         * 读出 NShelf 目录里**已经存在**的文件：归一后的文件名 → 相册里的 content:// 地址。
         *
         * 一次查完整个目录，而不是每张图各查一次：一批最多 10 个文件，一次游标就够，
         * 查询条数少、也能顺手挡住「同一批里出现两次同名文件」这种重复。
         *
         * 要地址是因为「跳过的那几张」也要能分享：它们在相册里已经有了，
         * 只拿文件名拼不回 content:// —— 必须从 MediaStore 里把 _ID 读出来。
         *
         * 返回的 map 是可变的：调用方每存成功一个就把新的地址加进去，后面的同名文件就不会重复存。
         * 同名多份时后出现的会覆盖前面的 —— 反正分享哪一份都一样，能读到就行。
         *
         * 注意能看见的范围：没有媒体读取权限时，这里只看得到本 App 写进去的条目
         * （系统的所有权过滤），所以卸载重装后此前的旧文件不在返回结果里 ——
         * 那种情况下重传同一张图仍会再存一份，这是权限决定的，不是逻辑漏了。
         */
        fun savedEntries(resolver: ContentResolver, isVideo: Boolean): MutableMap<String, Uri> {
            val entries = mutableMapOf<String, Uri>()
            val collection = collectionOf(isVideo)
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("${relativePathOf(isVideo)}%")
            runCatching {
                resolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                    selection,
                    args,
                    null,
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameColumn)?.takeIf { it.isNotBlank() } ?: continue
                        entries[baseNameOf(name)] = ContentUris.withAppendedId(collection, cursor.getLong(idColumn))
                    }
                }
            }
            return entries
        }
    }
}
