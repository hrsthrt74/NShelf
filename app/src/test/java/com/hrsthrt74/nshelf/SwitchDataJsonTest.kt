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

package com.hrsthrt74.nshelf

import com.hrsthrt74.nshelf.data.SwitchApi
import com.hrsthrt74.nshelf.data.SwitchFileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * `GET /data.json` 的字段契约。字段名或大小写变了，这里会先炸。
 */
class SwitchDataJsonTest {

    @Test
    fun parsesPhotoSession() {
        val session = SwitchApi.parseSession(
            """
            {
              "ConsoleName": "Living Room",
              "FileType": "photo",
              "FileNames": ["2026010112000000-aaa.jpg", "2026010112010000-bbb.jpg"],
              "DownloadMes": "Download",
              "PhotoHelpMes": "Tap and hold"
            }
            """.trimIndent(),
        )
        assertEquals("Living Room", session.consoleName)
        assertEquals(SwitchFileType.Photo, session.fileType)
        assertEquals(2, session.count)
        assertEquals("2026010112000000-aaa.jpg", session.items.first().fileName)
    }

    @Test
    fun parsesMovieSession() {
        val session = SwitchApi.parseSession(
            """{"ConsoleName":"NS","FileType":"movie","FileNames":["clip.mp4"]}""",
        )
        assertEquals(SwitchFileType.Movie, session.fileType)
        assertTrue(session.items.single().isVideo)
        assertEquals("video/mp4", session.items.single().mimeType)
    }

    @Test
    fun derivesCaptionFromFileTimestamp() {
        val item = SwitchApi.parseSession(
            """{"ConsoleName":"NS","FileType":"photo","FileNames":["2026031509301200-x.jpg"]}""",
        ).items.single()
        assertEquals("03-15 09:30", item.caption)
    }

    @Test
    fun fallsBackWhenConsoleNameIsBlank() {
        val session = SwitchApi.parseSession("""{"FileType":"photo","FileNames":["a.jpg"]}""")
        assertEquals("Nintendo Switch", session.consoleName)
    }

    @Test(expected = IOException::class)
    fun emptyFileListIsAnError() {
        SwitchApi.parseSession("""{"ConsoleName":"NS","FileType":"photo","FileNames":[]}""")
    }

    @Test
    fun unknownFileTypeDefaultsToPhoto() {
        val session = SwitchApi.parseSession("""{"FileType":"weird","FileNames":["a.jpg"]}""")
        assertEquals(SwitchFileType.Photo, session.fileType)
        assertNull(session.items.single().capturedAt)
    }
}
