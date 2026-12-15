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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme

/** 用选项中心的距离验证轨道宽度，不依赖控件内部的布局节点层数。 */
class SettingTogglesTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun groupFollowsWidestVisibleControl() {
        var showWide by mutableStateOf(true)
        var narrow by mutableStateOf(false)
        compose.setContent {
            MochiTheme {
                Column(Modifier.width(if (narrow) 220.dp else 360.dp)) {
                    SettingsSection(title = null) {
                        SettingToggles(
                            ToggleRow("模式", listOf("浅" to 0, "深" to 1), 0, {}),
                            ToggleRow("图片上滑打开", listOf("分享" to 0, "信息" to 1), 0, {}),
                            if (showWide) ToggleRow(
                                "语言", listOf("繁中" to 0, "日文" to 1, "英文" to 2), 0, {},
                            ) else null,
                        )
                    }
                    // 另一张卡片保留自然宽度，用它验证第一组确实取了最长项。
                    SettingsSection(title = null) {
                        SettingToggles(
                            ToggleRow("参照", listOf("中文" to 0, "法文" to 1, "德文" to 2), 0, {}),
                        )
                    }
                }
            }
        }

        // 等分轨道去掉两侧留白后，首尾选项中心相距 (n - 1) / n 个轨道宽度。
        fun center(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.center.x
        fun span(first: String, last: String, count: Int = 2) =
            (center(last) - center(first)) * count / (count - 1)

        val natural = span("中文", "德文", 3)
        assertEquals(natural, span("繁中", "英文", 3), 4f)
        assertEquals(natural, span("浅", "深"), 4f)
        assertEquals(natural, span("分享", "信息"), 4f)

        // 隐藏最长行后剩余两行一起缩短，另一组不受影响。
        compose.runOnIdle { showWide = false }
        val shorter = span("浅", "深")
        assertTrue(shorter < natural)
        assertEquals(shorter, span("分享", "信息"), 4f)
        assertEquals(natural, span("中文", "德文", 3), 4f)

        // 窄屏由最长标题限制整组，两个同为两段的控件应逐段对齐。
        compose.runOnIdle { narrow = true }
        assertTrue(span("浅", "深") < shorter)
        assertEquals(center("浅"), center("分享"), 2f)
        assertEquals(center("深"), center("信息"), 2f)
    }
}
