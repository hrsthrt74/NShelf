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

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Switch 一次分享只会有一种类型：一次最多 10 张截图，或者 1 段视频。 */
enum class SwitchFileType(val isVideo: Boolean, val label: String) {
    Photo(false, "截图"),
    Movie(true, "视频");

    companion object {
        fun of(raw: String?): SwitchFileType = when (raw?.trim()?.lowercase()) {
            "movie", "video" -> Movie
            else -> Photo
        }
    }
}

data class SwitchMediaItem(
    val fileName: String,
    val type: SwitchFileType,
) {
    val isVideo: Boolean get() = type.isVideo

    val extension: String
        get() = fileName.substringAfterLast('.', "").lowercase()
            .ifBlank { if (isVideo) "mp4" else "jpg" }

    val mimeType: String
        get() = when (extension) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            else -> if (isVideo) "video/mp4" else "image/jpeg"
        }

    /** Switch 相册的文件名以 yyyyMMddHHmmss 开头，取不到就返回 null。 */
    val capturedAt: LocalDateTime?
        get() {
            val digits = fileName.takeWhile(Char::isDigit)
            if (digits.length < 14) return null
            return runCatching {
                LocalDateTime.parse(digits.substring(0, 14), CAPTURED_AT_FORMAT)
            }.getOrNull()
        }

    /** 卡片上的副标题：有拍摄时间就显示时间，否则显示扩展名。 */
    val caption: String
        get() = capturedAt?.format(CAPTION_FORMAT) ?: extension.uppercase()

    private companion object {
        val CAPTURED_AT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
        val CAPTION_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    }
}

/** `GET http://192.168.0.1/data.json` 的结果。 */
data class SwitchSession(
    val consoleName: String,
    val fileType: SwitchFileType,
    val fileNames: List<String>,
) {
    val items: List<SwitchMediaItem> = fileNames.map { SwitchMediaItem(it, fileType) }

    val count: Int get() = fileNames.size
}
