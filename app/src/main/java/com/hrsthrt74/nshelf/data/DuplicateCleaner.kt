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

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 清理 NShelf 目录里**已经存在**的重复文件。
 *
 * 保存时的去重（见 [MediaStoreSink.savedFileNames]）只防新增，管不到以前留下的账：
 * 开关做出来之前，同一张截图重传几次，相册里就躺着 `xxx.jpg`、`xxx (1).jpg`、`xxx (2).jpg`。
 * 这里把这些历史副本清掉，每组只留最新的一份。
 *
 * 「同一份」的判定和保存时共用一套口径：[MediaStoreSink.baseNameOf] 归一后的文件名 ——
 * 也就是忽略结尾的 ` (1)(2)` 后缀。内容和文件名一一对应（Switch 的文件名带拍摄时间戳），
 * 所以不需要真去比对字节。
 */
class DuplicateCleaner(private val context: Context) {

    /**
     * 一次清理的结果，都是给人看的数字。
     *
     * [blocked] 单独留一栏：不是本应用写进去的条目（典型是卸载重装前的旧文件），
     * 系统的所有权检查会直接拒绝 delete，只能让用户自己到相册里处理。
     */
    data class Result(
        /** 两个目录一共扫到多少个文件。 */
        val scanned: Int,
        /** 成功删掉的重复副本数。 */
        val removed: Int,
        /** 系统不让本应用删的副本数（不归本应用所有）。 */
        val blocked: Int,
    ) {
        /** 什么都没找到：界面上该说「没有重复」，而不是「已清理 0 项」。 */
        val nothingToDo: Boolean get() = removed == 0 && blocked == 0
    }

    /**
     * 扫一遍 NShelf 的两个目录，把每组重复里除保留的那一份以外的全部删掉。
     *
     * 保留谁：先看名字 —— 没有 `(1)(2)` 后缀的原始名优先，这样清完相册里留下的是
     * `xxx.jpg` 而不是 `xxx (2).jpg`；同为原始名（或同为副本）时留最新的一份。
     */
    suspend fun clean(): Result = withContext(Dispatchers.IO) {
        var scanned = 0
        var removed = 0
        var blocked = 0

        for (isVideo in listOf(false, true)) {
            val collection = MediaStoreSink.collectionOf(isVideo)
            val entries = query(collection, MediaStoreSink.relativePathOf(isVideo))
            scanned += entries.size

            entries
                // 归一之后同名的算一组；`xxx.jpg` 和 `xxx (2).jpg` 会落在同一个 key 上
                .groupBy { MediaStoreSink.baseNameOf(it.displayName) }
                .forEach { (_, group) ->
                    // 只有一份就是干净的，什么都不用做
                    if (group.size < 2) return@forEach
                    val keep = pickKeep(group) ?: return@forEach
                    // 留下的那一份之外，其余全删
                    group.filter { it.id != keep.id }.forEach { duplicate ->
                        if (delete(collection, duplicate.id)) removed++ else blocked++
                    }
                }
        }

        Result(scanned = scanned, removed = removed, blocked = blocked)
    }

    /**
     * 从一组重复里挑出要保留的那一份。
     *
     * 排序规则两层：原始名在前（归一后和原名字符串相同 = 没被动过手脚），
     * 然后按加入时间倒序。dateAdded 只到秒，同秒的两份谁先谁后都无所谓。
     */
    private fun pickKeep(group: List<Entry>): Entry? = group.minWithOrNull(
        compareBy(
            { MediaStoreSink.baseNameOf(it.displayName) != it.displayName },
            { -it.dateAdded },
        ),
    )

    /** 目录里的一行：够分组、够挑出保留哪份就行，别的列不读。 */
    private class Entry(val id: Long, val displayName: String, val dateAdded: Long)

    private fun query(collection: Uri, relativePath: String): List<Entry> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("$relativePath%")
        val entries = mutableListOf<Entry>()

        runCatching {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameColumn)?.takeIf { it.isNotBlank() } ?: continue
                    entries += Entry(
                        id = cursor.getLong(idColumn),
                        displayName = name,
                        dateAdded = cursor.getLong(dateColumn),
                    )
                }
            }
        }
        return entries
    }

    /**
     * 删一条。返回是否真的删掉了。
     *
     * 不归本应用所有的条目会抛 `RecoverableSecurityException`（需要系统确认框），
     * 这里不弹框：清重复是调试/维护动作，遇到这种就记一笔 [Result.blocked]，
     * 让用户知道「还有几份得你自己去相册删」，比打断他一次强。
     */
    private fun delete(collection: Uri, id: Long): Boolean {
        val uri = ContentUris.withAppendedId(collection, id)
        return runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }
}
