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

package com.hrsthrt74.nshelf.ui.gallery

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrsthrt74.nshelf.data.GalleryGrouping
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.GallerySortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme
import java.time.LocalDateTime

/** 用本地图标和模拟分组测试分页，不访问真机相册，也不依赖游戏封面网络。 */
class GalleryShelfTest {
    @get:Rule val compose = createComposeRule()

    private var games by mutableStateOf(
        listOf(GameFilter(SYSTEM_KEY, "系统", 2), GameFilter(OTHER_KEY, "其他", 1)),
    )
    private var active by mutableStateOf<String?>(SYSTEM_KEY)
    private var enabled by mutableStateOf(true)
    private var scrolling = false

    private fun showShelf() {
        compose.setContent {
            MochiTheme {
                val unit = 0.25.dp
                GalleryShelf(
                    games = games,
                    activeKey = active,
                    onSelect = { active = it },
                    onScrollingChange = { scrolling = it },
                    enabled = enabled,
                    unit = unit,
                    modifier = Modifier.fillMaxWidth().height(galleryShelfHeight(unit)).testTag("shelf"),
                )
            }
        }
    }

    /** 分类的语义节点覆盖整个封面，游戏的节点则只覆盖展开宽度四分之一的红色盒脊。 */
    private fun assertCentered(label: String) {
        compose.onNodeWithText(label).assertIsDisplayed()
        val shelf = compose.onNodeWithTag("shelf").fetchSemanticsNode().boundsInRoot
        val node = compose.onNodeWithContentDescription(label, useUnmergedTree = true).fetchSemanticsNode()
        val bounds = node.boundsInRoot
        val group = games.first { it.label == label }
        if (group.key == SYSTEM_KEY || group.key == OTHER_KEY) {
            assertEquals(shelf.center.x, bounds.center.x, 3f)
            assertEquals(with(compose.density) { 128.dp.toPx() }, bounds.width, 3f)
            // 项目数只有顶栏显示，分类封面和读屏描述都不再重复。
            compose.onNodeWithText("${group.count} 项", useUnmergedTree = true).assertDoesNotExist()
            assertTrue(SemanticsProperties.StateDescription !in node.config)
        } else {
            assertEquals(shelf.center.x, bounds.left + 2 * bounds.width, 3f)
        }
    }

    @Test
    fun latestImportMovesGameAheadOfLargerGroup() {
        // 模拟按拍摄时间浏览：刚导入的旧截图排在组尾，软件仍应升至第一位。
        fun item(id: String, added: Long) = GalleryItem(
            uri = Uri.parse("test:/$id/$added"), displayName = "$id.jpg", dateAdded = added,
            isVideo = false, titleId = id, gameName = id,
        )
        val a = "010000000000A000"
        val b = "010000000000B000"
        val before = listOf(item(a, 4), item(a, 3), item(a, 2), item(b, 1))
        assertEquals(a, groupEntries(before).first().first.key)
        val after = groupEntries(
            before + item(b, 5) + item("0100000000001000", 6) + item(a, 7).copy(titleId = null),
        )
        assertEquals(listOf(b, a, SYSTEM_KEY, OTHER_KEY), after.map { it.first.key })
        assertEquals(listOf(1L, 5L), after.first().second.map { it.dateAdded })
    }

    @Test
    fun cardWaitsForTrayAndFinishesOnItsOwnClock() {
        // 把内托停在临界点前，即使等很久也不应提前消耗翻转进度。
        var tray by mutableStateOf(0.69f)
        lateinit var flip: State<Float>
        compose.setContent { flip = rememberCardFlip("game", tray) }
        compose.mainClock.autoAdvance = false
        try {
            compose.mainClock.advanceTimeBy(500)
            assertEquals(0f, flip.value, 0f)
            // 内托刚好容得下卡片时就要起翻，无需等盒子彻底展开。
            compose.runOnIdle { tray = 0.70f }
            // 跟随实际时长在动画中段检查倾角，末尾为重组和动画首帧预留时间。
            val halfDuration = CARD_FLIP_MS / 2L
            compose.mainClock.advanceTimeBy(halfDuration)
            assertTrue(flip.value in 0.25f..0.8f)
            compose.runOnIdle { tray = 1f }
            compose.mainClock.advanceTimeBy(halfDuration + 48L)
            assertEquals(1f, flip.value, 0f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun firstAndLastCasesOpenInCenter() {
        showShelf()
        assertCentered("系统")
        compose.onNodeWithTag("shelf").performTouchInput { swipeLeft() }
        assertCentered("其他")
        compose.onNodeWithTag("shelf").performTouchInput { swipeRight() }
        assertCentered("系统")
    }

    @Test
    fun tappingOpensDestinationBeforeScrollFinishes() {
        // 用第三盒作参照：第二张分类封面展开时，两个左边缘之间的距离会逐渐增大。
        games = games + GameFilter("0100000000001000", "第三盒", 1)
        showShelf()
        assertCentered("系统")
        fun spine(label: String) = compose.onNodeWithContentDescription(label, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        fun gap() = spine("第三盒").left - spine("其他").left
        val closed = gap()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("其他", useUnmergedTree = true).performTouchInput { click() }
            compose.mainClock.advanceTimeBy(144)
            // 动画中途中心已经切换，图片尚未提交。间距应大于闭合时、小于完全展开时。
            compose.onNodeWithText("其他").assertIsDisplayed()
            assertEquals(SYSTEM_KEY, active)
            assertTrue(scrolling)
            val halfway = gap()
            assertTrue(halfway > closed)
            compose.mainClock.advanceTimeBy(300)
            assertTrue(gap() > halfway)
            assertCentered("其他")
            assertTrue(!scrolling)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun captionTracksFingerWithoutSwitchingGrid() {
        showShelf()
        assertCentered("系统")
        val shelf = compose.onNodeWithTag("shelf")
        shelf.performTouchInput {
            down(Offset(centerX, height / 3f))
            moveBy(Offset(-50.dp.toPx(), 0f))
        }
        // 手指还没抬起，游戏名应跟随当前中心页，图片仍然是原游戏的。
        compose.onNodeWithText("其他").assertIsDisplayed()
        assertEquals(SYSTEM_KEY, active)
        assertTrue(scrolling)
        shelf.performTouchInput { up() }
        assertCentered("其他")
        assertTrue(!scrolling)
    }

    @Test
    fun longMixedTitleStopsAfterOneEllipsis() {
        // 复现竖排段已截断、剩余空间又被英文段画了一次省略号的情况。
        val label = "槍彈辯駁 希望學園與絕望高中生 Anniversary Edition"
        var fitted = emptyList<Pair<String, Boolean>>()
        compose.setContent {
            MochiTheme {
                val style = MochiTheme.textStyles.body.copy(fontSize = 10.sp, lineHeight = 12.sp)
                fitted = fitSpineTitle(
                    label, with(LocalDensity.current) { 105.5.dp.roundToPx() }, style, rememberTextMeasurer(),
                )
            }
        }
        compose.runOnIdle {
            val text = fitted.joinToString("") { it.first }
            assertTrue(text.endsWith("⋮"))
            assertEquals(1, text.count { it == '⋮' || it == '…' })
            assertTrue(fitted.none { it.second })
        }
    }

    @Test
    fun englishRotatesAsOneLineAndMixedTitlesKeepUprightCharacters() {
        // 组合音标和词间空格必须留在同一行内，不能被截成多个独立字符。
        assertEquals(listOf("Cafe\u0301 Story 2" to true), spineRuns("Cafe\u0301 Story 2"))
        assertEquals(
            listOf("星\n空" to false, "Deluxe 2" to true, "版" to false),
            spineRuns("星空 Deluxe 2 版"),
        )
    }

    @Test
    fun fastFlickContinuesPastFiveCasesAfterRelease() {
        // 用系统分组的本地图标构造足够长的架子，避免在测试中发起封面下载。
        games = List(20) { index ->
            GameFilter((0x0100000000001000L + index).toString(16).padStart(16, '0').uppercase(), "Case $index", 1)
        }
        active = games.first().key
        showShelf()
        assertCentered("Case 0")
        // 以 1600dp/s 甩过 160dp（约 3.6 盒），松手后应继续越过旧版的五盒上限。
        compose.onNodeWithTag("shelf").performTouchInput {
            val start = Offset(centerX + 80.dp.toPx(), height / 3f)
            swipe(start, start - Offset(160.dp.toPx(), 0f), durationMillis = 100)
        }
        val index = compose.runOnIdle { games.indexOfFirst { it.key == active } }
        assertTrue("松手后滑行距离过短，停在第 $index 盒", index >= 9)
        assertCentered("Case $index")
        // 快甩期间标题可以短暂交叠，停稳后应只保留最终选中的标题。
        compose.onNodeWithText("Case ${index - 1}").assertDoesNotExist()
    }

    @Test
    fun shelfSharesScrollWithGridAndKeepsDateInTitle() {
        // 从「全部」出发，再从具体分类返回，覆盖空 key 的换图动画。
        games = listOf(GameFilter(null, "全部", 32), GameFilter(OTHER_KEY, "其他", 24))
        active = null
        // 使用固定的拍摄时间，避开模拟器所在时区和「今年省略年份」对断言的影响。
        val items = List(32) { index ->
            GalleryItem(
                Uri.parse("test:/$index"), "test-$index", 0, false,
                capturedAt = LocalDateTime.of(2001, 2, 3, 12, 0),
            )
        }
        val preview = GalleryPreviewState()
        var sort by mutableStateOf(GallerySortOrder.Captured)
        var grouping by mutableStateOf(GalleryGrouping.None)
        var shelfMode by mutableStateOf(true)
        compose.setContent {
            MochiTheme {
                // 模拟在拍摄次日查看这批媒体，验证按天分组后用「昨天」替换具体日期。
                val visible = if (active == OTHER_KEY) items.take(24) else items
                val sections = if (grouping == GalleryGrouping.Time) {
                    listOf(GalleryGroup(null, "昨天", 0, visible.size))
                } else emptyList()
                GalleryPage(
                    // 切换前后使用不同长度，验证淡出后提交的项目数确实来自新列表。
                    items = visible,
                    filters = games, shelfMode = shelfMode,
                    activeFilter = active, onSelectFilter = { active = it },
                    mediaFilter = MediaFilter.All, onSelectMediaFilter = {},
                    grouping = grouping, onSelectGrouping = { grouping = it },
                    sortOrder = sort, onSelectSort = { sort = it },
                    groups = sections, loading = false, preferredColumns = 2, onColumnsChange = {},
                    preview = preview, showHistoricalMedia = false,
                    editing = false, selectedUris = emptyList(),
                    onEnterEdit = {}, onToggleSelect = {}, onExitEdit = {},
                )
            }
        }
        compose.onNodeWithContentDescription("按游戏筛选").assertDoesNotExist()
        compose.onNodeWithText("2001年2月3日").assertIsDisplayed()
        compose.onNodeWithText("32 项").assertIsDisplayed()
        // 点击已被内托向右推开的盒脊，验证点击区域也随盒子移动。
        compose.onNodeWithContentDescription("其他", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("其他").assertIsDisplayed()
        compose.onNodeWithText("24 项").assertIsDisplayed()
        compose.onNodeWithContentDescription("全部", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("全部").assertIsDisplayed()
        compose.onNodeWithText("32 项").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.onNodeWithText("全部").assertIsNotDisplayed()
        compose.onNodeWithText("2001年2月3日").assertIsDisplayed()

        // 一级菜单只展示大类。展示架可以按时间分组，但不能再按软件分组。
        compose.onNodeWithContentDescription("更多设置").performTouchInput { click() }
        compose.onNodeWithText("按软件分组").assertDoesNotExist()
        compose.onNodeWithText("按时间分组").assertDoesNotExist()
        compose.onNodeWithText("不分组").assertDoesNotExist()
        compose.onNodeWithText("分组").performTouchInput { click() }
        compose.onNodeWithText("按软件分组").assertDoesNotExist()
        compose.onNodeWithText("不分组").assertIsDisplayed()
        compose.onNodeWithText("按时间分组").performTouchInput { click() }
        compose.runOnIdle { assertEquals(GalleryGrouping.Time, grouping) }
        compose.onNodeWithText("32 / 32 项").assertIsDisplayed()
        compose.onNodeWithText("2001年2月3日").assertDoesNotExist()

        // 更改排序后保留分组选择。
        compose.onNodeWithContentDescription("更多设置").performTouchInput { click() }
        compose.onNodeWithText("2 列").assertDoesNotExist()
        compose.onNodeWithText("筛选").assertIsDisplayed()
        compose.onNodeWithText("按加入时间").assertDoesNotExist()
        compose.onNodeWithText("排序").performTouchInput { click() }
        compose.onNodeWithText("按加入时间").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(GallerySortOrder.Added, sort)
            assertEquals(GalleryGrouping.Time, grouping)
            shelfMode = false
            active = null
        }
        // 标准模式的「按软件分组」也移到了二级菜单；选择不分组后取消时间分段。
        compose.onNodeWithContentDescription("按游戏筛选").assertIsDisplayed()
        compose.onNodeWithContentDescription("更多设置").performTouchInput { click() }
        compose.onNodeWithText("按软件分组").assertDoesNotExist()
        compose.onNodeWithText("2 列").assertDoesNotExist()
        compose.onNodeWithText("分组").performTouchInput { click() }
        compose.onNodeWithText("按软件分组").assertIsDisplayed()
        compose.onNodeWithText("按时间分组").assertIsDisplayed()
        compose.onNodeWithText("不分组").performTouchInput { click() }
        compose.runOnIdle { assertEquals(GalleryGrouping.None, grouping) }
        compose.onNodeWithText("32 项").assertIsDisplayed()
        compose.onNodeWithText("32 / 32 项").assertDoesNotExist()
    }

    @Test
    fun editingLocksSelectionAndReorderingKeepsGame() {
        showShelf()
        compose.runOnIdle { enabled = false }
        compose.onNodeWithTag("shelf").performTouchInput { swipeLeft() }
        assertCentered("系统")
        // 语言或媒体类型变化时的排序、新列表只剩一盒，都应按软件 ID 恢复。
        compose.runOnIdle {
            enabled = true
            games = games.reversed()
        }
        assertCentered("系统")
        compose.runOnIdle { games = games.takeLast(1) }
        assertCentered("系统")
    }
}
