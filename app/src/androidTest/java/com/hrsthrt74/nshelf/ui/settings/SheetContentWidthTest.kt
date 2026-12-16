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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** 用布局节点的实际边界检查平板留白，测试窗口不依赖真机的屏幕尺寸。 */
class SheetContentWidthTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tabletCentersHeaderAndListWithoutShrinkingSmallWindowsOrPhones() {
        var tablet by mutableStateOf(true)
        var width by mutableStateOf(1143.dp)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(width, 360.dp))) {
                Column(Modifier.fillMaxSize().testTag("sheet")) {
                    Spacer(Modifier.sheetContentWidth(tablet).fillMaxWidth().height(44.dp).testTag("header"))
                    // 模拟设置列表的固定宽度约束、滚动层和卡片两侧各 16dp 的原有间距。
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .sheetContentWidth(tablet).padding(horizontal = 16.dp),
                    ) {
                        Spacer(Modifier.fillMaxWidth().height(60.dp).testTag("card"))
                    }
                }
            }
        }

        fun checkWidth(expectedDp: Int) {
            fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val sheet = bounds("sheet")
            val header = bounds("header")
            val card = bounds("card")
            // ForcedSize 会缩放密度，用面板自身宽度换算像素，允许边距逐侧取整。
            val density = sheet.width / width.value
            assertEquals(expectedDp * density, header.width, 2f)
            assertEquals((expectedDp - 32) * density, card.width, 3f)
            assertEquals(sheet.center.x, header.center.x, 1f)
            assertEquals(sheet.center.x, card.center.x, 1f)
        }

        checkWidth(640)
        compose.runOnIdle { width = 380.dp }
        checkWidth(380)
        compose.runOnIdle {
            tablet = false
            width = 800.dp
        }
        checkWidth(800)
    }
}
