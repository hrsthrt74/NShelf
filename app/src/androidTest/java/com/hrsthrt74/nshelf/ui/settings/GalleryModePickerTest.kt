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

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.data.GalleryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme

class GalleryModePickerTest {
    @get:Rule val compose = createComposeRule()

    /** 用应用自己的位图资源模拟一张已保存的图片，不读取设备相册。 */
    private val photo = GalleryItem(
        uri = Uri.parse("android.resource://com.hrsthrt74.nshelf/${R.drawable.avatar}"),
        displayName = "测试图片",
        dateAdded = 1L,
        isVideo = false,
        titleId = "0100000000001234",
        gameName = "测试游戏",
    )

    /** 窄面板沿用设置页的纵向滚动约束，预览里的图片网格不能抢走单选点击。 */
    @Test
    fun frameLabelAndCheckSelectOnce() {
        var shelf by mutableStateOf(true)
        var columns by mutableIntStateOf(2)
        val changes = mutableListOf<Boolean>()
        compose.setContent {
            MochiTheme {
                Column(Modifier.width(280.dp).verticalScroll(rememberScrollState())) {
                    GalleryModePicker(shelf, columns, emptyList()) {
                        changes.add(it)
                        shelf = it
                    }
                }
            }
        }

        // 一个模式对应一个读屏节点，示例盒脊和框内的选择层不能变成额外选项。
        compose.onAllNodes(isSelectable()).assertCountEquals(2)
        val left = compose.onNodeWithText("展示架")
        val right = compose.onNodeWithText("标准")
        left.assertIsSelected()
        right.assertIsNotSelected()
        compose.onNodeWithText("左右滑动卡带盒，按游戏筛选照片和视频。").assertIsDisplayed()
        right.performTouchInput { click(Offset(center.x, height * 0.25f)) }
        right.assertIsSelected()
        left.assertIsNotSelected()
        compose.onNodeWithText("照片和视频平铺显示，可在菜单中按游戏筛选。").assertIsDisplayed()

        // 改列数不会更改图库模式。分别点勾选点、已选框和文字，只有切换时才通知保存。
        compose.runOnIdle { columns = 4 }
        left.performTouchInput { click(Offset(center.x, height - 12.dp.toPx())) }
        left.assertIsSelected()
        left.performTouchInput { click(Offset(center.x, height * 0.25f)) }
        compose.runOnIdle { columns = 1 }
        compose.onNodeWithText("标准", useUnmergedTree = true).performTouchInput { click() }
        right.assertIsSelected()
        compose.runOnIdle { assertEquals(listOf(false, true, false), changes) }
    }

    /** 「全部」是居中的第一项。空库用编号盒脊，有游戏后按最近加入顺序替换。 */
    @Test
    fun allComesBeforePlaceholdersAndRealGames() {
        var items by mutableStateOf(emptyList<GalleryItem>())
        compose.setContent {
            MochiTheme { GalleryModePicker(true, 2, items) {} }
        }
        fun cover(label: String) = compose.onNodeWithContentDescription(label, useUnmergedTree = true)
        fun bounds(label: String) = cover(label).fetchSemanticsNode().boundsInRoot
        fun x(label: String) = bounds(label).center.x
        // 用同一张卡内的相对尺寸验证缩放后的布局，避免依赖设备密度和设置面板宽度。
        val center = compose.onNodeWithText("展示架").fetchSemanticsNode().boundsInRoot.center.x
        assertEquals(center, x("全部"), 2f)
        val first = bounds("游戏1")
        // 展示架的设计稿中盒脊宽 128、间距 48，分类和游戏之间也保持相同间距。
        val gap = first.width * 48f / 128f
        assertEquals(gap, first.left - bounds("全部").right, 2f)
        assertEquals(gap, bounds("游戏2").left - first.right, 2f)
        assertTrue(x("全部") < x("游戏1") && x("游戏1") < x("游戏2") && x("游戏2") < x("游戏3"))
        compose.runOnIdle {
            items = listOf(
                photo,
                photo.copy(uri = Uri.EMPTY, isVideo = true),
                photo.copy(uri = Uri.parse("file:///new"), dateAdded = 2L, isVideo = true,
                    titleId = "0100000000005678", gameName = "新游戏"),
            )
        }
        cover("游戏1").assertDoesNotExist()
        assertEquals(center, x("全部"), 2f)
        assertTrue(x("全部") < x("新游戏") && x("新游戏") < x("测试游戏"))
    }

    /** 验证预览确实解码保存的图片，过滤视频，清空图库后不再保留旧图。 */
    @Test
    fun previewTracksSavedPhotos() {
        var items by mutableStateOf(listOf(photo.copy(uri = Uri.EMPTY, isVideo = true), photo))
        lateinit var photos: List<State<ImageBitmap?>>
        compose.setContent { photos = rememberPreviewPhotos(items, 2) }
        compose.waitUntil(5_000) { photos.singleOrNull()?.value != null }
        compose.runOnIdle { items = emptyList() }
        compose.runOnIdle { assertTrue(photos.isEmpty()) }
    }
}
