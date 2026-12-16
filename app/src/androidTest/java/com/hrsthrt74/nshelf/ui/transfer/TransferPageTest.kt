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

package com.hrsthrt74.nshelf.ui.transfer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.SwitchFileType
import com.hrsthrt74.nshelf.data.SwitchSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.navigation.LocalMochiBottomBarInset
import ui.feice.mochi.theme.MochiTheme

/** 只改变页面拿到的可用尺寸，验证分屏拖动时布局不依赖整台设备的方向。 */
class TransferPageTest {
    @get:Rule val compose = createComposeRule()

    // Mochi 的文字和可点击容器各有语义节点。测量整个按钮，才能检查描边所在的边界。
    private fun buttonBounds(label: String) = compose
        .onNode(hasClickAction() and hasAnyDescendant(hasText(label)))
        .assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    private fun showPage(size: () -> DpSize) {
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size())) {
                // 模拟浮动标签栏的占位，直接比较边界，避免用真机密度换算测试窗口里的 dp。
                val barHeight = 88.dp
                CompositionLocalProvider(LocalMochiBottomBarInset provides barHeight) {
                    Box(Modifier.fillMaxSize()) {
                        MochiTheme {
                            TransferPage(TransferUiState(), {}, {}, {}, {}, {})
                        }
                        Spacer(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .height(barHeight).testTag("bar"),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun landscapeKeepsIllustrationLeftOfAllActions() {
        showPage { DpSize(880.dp, 392.dp) }
        val image = compose.onNodeWithTag("transfer.illustration").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot
        val viewport = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        assertEquals("横屏插图下方无需额外留白", bar.top, image.bottom, 1f)
        assertEquals("滚动区域应占满右栏高度", image.height, viewport.height, 1f)
        // 按钮组不能再横跨插图所在的区域，下面两颗次按钮也应完整留在右栏。
        for (label in listOf("扫码连接", "帮助", "设置")) {
            val button = buttonBounds(label)
            assertTrue("$label 应位于插图右侧", button.left > image.right)
            assertTrue("$label 上下应有描边空间", button.top > viewport.top && button.bottom < viewport.bottom)
        }
        val scan = buttonBounds("扫码连接")
        assertEquals("主按钮应铺满右栏", image.width, scan.width, 1f)
    }

    @Test
    fun portraitKeepsIllustrationAboveActions() {
        showPage { DpSize(360.dp, 800.dp) }
        val image = compose.onNodeWithTag("transfer.illustration").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val scan = buttonBounds("扫码连接")
        assertTrue("竖屏扫码按钮应在插图下方", scan.top > image.bottom)
    }

    @Test
    fun onlyShortTabletPreviewUsesRowBeforeSharing() {
        // 用空的视频封面占位模拟多张卡片，只读内存，不向 Switch 请求图片。
        val state = TransferUiState(
            session = SwitchSession("测试", SwitchFileType.Movie, List(6) { "preview-$it.mp4" }),
        )
        var size by mutableStateOf(DpSize(686.dp, 1143.dp))
        var height by mutableStateOf(450.dp)
        var selecting by mutableStateOf(false)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
                MochiTheme {
                    Box(Modifier.fillMaxSize()) {
                        TransferDetails(
                            state = state,
                            bodyHeight = height,
                            selecting = selecting,
                            selection = { Spacer(Modifier.fillMaxWidth().height(74.dp).testTag("picking")) },
                        ) {
                            Spacer(Modifier.fillMaxWidth().height(48.dp).testTag("actions"))
                        }
                    }
                }
            }
        }

        // 同一宽度下，状态和按钮扣完能放下扇形时保留「+2」，高度变小时改为只读横排。
        compose.onNodeWithText("+2").assertIsDisplayed()
        compose.runOnIdle { height = 360.dp }
        compose.onNodeWithText("+2").assertDoesNotExist()
        compose.onNode(hasScrollAction()).assertIsDisplayed()
        compose.onNodeWithTag("picking").assertDoesNotExist()

        // 模拟平板横屏，再取消限高模拟手机；横向窗口自身不能触发手机改用横排。
        compose.runOnIdle {
            size = DpSize(1143.dp, 686.dp)
            height = 229.dp
        }
        val row = compose.onNode(hasScrollAction()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val actions = compose.onNodeWithTag("actions").fetchSemanticsNode().boundsInRoot
        assertTrue("横排应位于操作按钮上方", row.bottom < actions.top)
        compose.runOnIdle { height = Dp.Infinity }
        compose.onNodeWithText("+2").assertIsDisplayed()
        compose.onNode(hasScrollAction()).assertDoesNotExist()

        // 平板上预览已经横排，点分享仍需正常进入选图。
        compose.runOnIdle { height = 229.dp }
        compose.onNode(hasScrollAction()).assertIsDisplayed()
        compose.runOnIdle { selecting = true }
        compose.onNodeWithTag("picking").assertIsDisplayed()
    }

    @Test
    fun tabletAdaptsToRotationAndSplitScreen() {
        var size by mutableStateOf(DpSize(1143.dp, 686.dp))
        showPage { size }

        // 用占满窗口的底栏做参照，测试窗口缩放后实际像素密度也会随之改变。
        fun checkLayout(twoColumns: Boolean, expectedWidth: Int) {
            val bar = compose.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot
            val image = compose.onNodeWithTag("transfer.illustration").assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val scan = buttonBounds("扫码连接")
            val settings = buttonBounds("设置")
            assertEquals("操作区宽度应适应窗口", expectedWidth * bar.width / size.width.value, scan.width, 2f)
            assertTrue("次按钮应完整避开底栏", settings.bottom < bar.top)
            if (twoColumns) {
                assertTrue("横屏应左图右按钮", image.right < scan.left)
                assertEquals("两栏整体水平居中", bar.center.x, (image.left + scan.right) / 2, 1f)
                assertEquals("插图下方无额外间距", bar.top, image.bottom, 1f)
            } else {
                assertTrue("窄分屏和竖屏应上下排列", image.bottom < scan.top)
                assertEquals("插图居中", bar.center.x, image.center.x, 1f)
                assertEquals("操作区居中", bar.center.x, scan.center.x, 1f)
            }
        }

        checkLayout(twoColumns = true, expectedWidth = 480)
        compose.runOnIdle { size = DpSize(686.dp, 1143.dp) }
        checkLayout(twoColumns = false, expectedWidth = 480)
        // 左右分屏后改成单栏，窗口变宽、变矮时恢复双栏，按钮跟着可用宽度缩放。
        compose.runOnIdle { size = DpSize(380.dp, 686.dp) }
        checkLayout(twoColumns = false, expectedWidth = 348)
        compose.runOnIdle { size = DpSize(756.dp, 500.dp) }
        checkLayout(twoColumns = true, expectedWidth = 350)
    }
}
