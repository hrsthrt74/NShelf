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

package com.hrsthrt74.nshelf.ui.settings

import android.content.ContextWrapper
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.hrsthrt74.nshelf.data.GameIconLoader
import com.hrsthrt74.nshelf.data.MediaUsage
import com.hrsthrt74.nshelf.data.MediaUsageReader
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme

/** 在真机上验证分段切换和清理流程，页面使用测试快照，清理只操作独立的临时目录。 */
class StoragePageTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun switchScopeAndConfirmClear() {
        var snapshot = MediaUsage(
            imageBytes = 12, imageCount = 1, videoBytes = 18, videoCount = 1,
            iconCacheBytes = 24, apkBytes = 32, otherBytes = 8,
        )
        var cleared = 0
        compose.setContent {
            MochiTheme {
                StoragePage(
                    onLoadUsage = { snapshot },
                    onClearIconCache = {
                        cleared++
                        snapshot = snapshot.copy(iconCacheBytes = 0)
                        true
                    },
                )
            }
        }

        // 分段控件依靠触摸事件切换，和用户手动点击走相同的路径。
        fun tap(label: String) = compose.onNodeWithText(label).performTouchInput { click() }
        val action = compose.onNodeWithText("清除游戏图标缓存")
        compose.onNodeWithText("统计").assertExists()
        compose.onNodeWithText("图片").assertExists()
        compose.onNodeWithText("视频").assertExists()
        action.assertDoesNotExist()
        tap("全部数据")
        for (label in listOf("已保存的媒体", "游戏图标缓存", "NShelf 应用数据", "其他数据", "30 B", "24 B")) {
            compose.onNodeWithText(label).assertExists()
        }

        // 取消不改变缓存，再次确认只清理一次，并从重新读取的快照中显示 0 B。
        action.performScrollTo().performTouchInput { click() }
        tap("取消")
        compose.runOnIdle { assertEquals(0, cleared) }
        action.performTouchInput { click() }
        tap("清除")
        compose.onNodeWithText("0 B").assertExists()
        compose.runOnIdle { assertEquals(1, cleared) }
        compose.onNodeWithText("媒体").performScrollTo().performTouchInput { click() }
        compose.onNodeWithText("图片").assertExists()
        action.assertDoesNotExist()
    }

    @Test
    fun emptyAlbumStillShowsAppData() {
        compose.setContent {
            MochiTheme {
                StoragePage(
                    onLoadUsage = { MediaUsage(apkBytes = 42) },
                    onClearIconCache = { error("没有图标可清理") },
                )
            }
        }
        compose.onNodeWithText("还没有保存过图片或视频").assertExists()
        compose.onNodeWithText("全部数据").performTouchInput { click() }
        compose.onNodeWithText("42 B").assertExists()
        compose.onNodeWithText("清除游戏图标缓存").performScrollTo().performTouchInput { click() }
        compose.onNodeWithText("清除游戏图标缓存？").assertDoesNotExist()
    }

    @Test
    fun privateFilesAreCountedOnceAndOnlyIconsAreRemoved() = runBlocking {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val root = Files.createTempDirectory(base.cacheDir.toPath(), "storage-test").toFile()
        // 重定向所有私有路径。用实际的统计和清理函数，但不接触用户的游戏图标、设置和临时文件。
        val context = object : ContextWrapper(base) {
            override fun getDataDir() = root
            override fun getFilesDir() = File(root, "files")
            override fun getExternalCacheDir(): File? = null
            override fun getExternalFilesDir(type: String?): File? = null
        }
        try {
            fun sample(path: String, size: Int) {
                val file = File(root, path)
                file.parentFile!!.mkdirs()
                file.writeBytes(ByteArray(size))
            }
            sample("files/game-icons/example.jpg", 100)
            sample("files/datastore/settings", 31)
            sample("cache/clipboard/example.jpg", 11)
            sample("code_cache/example", 7)

            val reader = MediaUsageReader(context)
            val before = reader.read()
            assertEquals(100L, before.iconCacheBytes)
            // 使用系统返回的实际安装路径核对 APK 体积，设置和两类缓存独立计入其他数据。
            val apkBytes = File(base.packageCodePath).length() +
                base.applicationInfo.splitSourceDirs.orEmpty().sumOf { File(it).length() }
            assertTrue(apkBytes > 0L)
            assertEquals(apkBytes, before.apkBytes)
            assertEquals(49L, before.otherBytes)
            assertEquals(apkBytes + 149L, before.totalBytes - before.mediaBytes)
            assertTrue(GameIconLoader.clearCache(context))
            val after = reader.read()
            assertEquals(0L, after.iconCacheBytes)
            assertEquals(before.apkBytes, after.apkBytes)
            assertEquals(before.otherBytes, after.otherBytes)
        } finally {
            root.deleteRecursively()
        }
    }
}
