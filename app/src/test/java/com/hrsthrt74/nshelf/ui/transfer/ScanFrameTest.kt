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

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test

/** 只测半屏布局的尺寸预算，不申请相机权限，也不需要连接 Switch。 */
class ScanFrameTest {
    @Test
    fun tabletFrameFitsMediumSheet() {
        // 平板旋转、分屏和任务栏显隐都会改变半屏可用高度。最后一组模拟放大字体。
        for ((height, navigation, line) in listOf(
            Triple(1143, 24, 18),
            Triple(686, 48, 18),
            Triple(500, 24, 18),
            Triple(686, 48, 30),
        )) {
            val side = scanFrameLimit(height.dp, navigation.dp, line.dp)
            val captionBottom = 70.dp + 16.dp + side + 16.dp + line.dp
            assertTrue("取景框与提示应避开任务栏和面板下沿", captionBottom + maxOf(28.dp, navigation.dp) <= height.dp / 2)
        }
    }

    @Test
    fun shortSplitKeepsPreviewVisible() {
        // 上下分屏时优先显示完整取景框，提示可以上拉查看。
        val side = scanFrameLimit(340.dp, 24.dp, 18.dp)
        assertTrue("预览应留出双层描边内的画面", side > 20.dp)
        assertTrue("取景框不应超出面板", 70.dp + 16.dp + side <= 170.dp - 8.dp)
    }

    @Test
    fun phonePortraitShrinksOnlyWhenNeeded() {
        // 同样是 360dp 宽的手机，长屏可以沿用原宽，短屏搭配三键导航时应为提示和导航栏腾出空间。
        val preferred = 360.dp * 0.75f
        val tall = scanFrameLimit(880.dp, 24.dp, 18.dp)
        val short = scanFrameLimit(720.dp, 48.dp, 18.dp)
        assertTrue("长屏不应额外缩小取景框", tall >= preferred)
        assertTrue("短屏应按高度收窄", short < preferred)
        assertTrue("提示应在三键导航栏上方", 70.dp + 16.dp + short + 16.dp + 18.dp <= 360.dp - 48.dp)
    }

    @Test
    fun phoneLandscapeKeepsFrameAboveSheetEdge() {
        // 手机横屏时半屏高度很小，优先保证方框完整可见，再通过上拉查看下方提示。
        for (height in listOf(320, 360, 392, 432)) {
            val side = scanFrameLimit(height.dp, 24.dp, 18.dp)
            assertTrue("横屏取景框应保留可见画面", side > 20.dp)
            assertTrue("横屏取景框应避开下沿", 70.dp + 16.dp + side <= height.dp / 2 - 8.dp)
        }
    }

    @Test
    fun centeredSheetUsesVisibleBodyHeight() {
        // 平板横屏居中面板约 622dp 高：扣掉 54dp 标题栏后 Box 量到 568dp，正文再去掉上下 36dp 留白 = 532dp。
        // 取景框应能放大到接近正文全高，而不是沿用半屏公式算出的 ~195dp。
        for (line in listOf(18, 30)) {
            val body = 532.dp
            val side = centeredScanFrameLimit(body, line.dp)
            assertTrue("居中面板取景框应明显大于旧的半屏值", side > 400.dp)
            assertTrue("取景框和提示仍要留在正文内", side + 16.dp + line.dp <= body)
        }
    }

    @Test
    fun centeredSheetShortWindowStillKeepsCaptionVisible() {
        // 上下分屏等矮窗口下按实际剩余高度收窄，不挤掉提示；极矮时至少保留完整画面。
        val body = 200.dp
        val side = centeredScanFrameLimit(body, 30.dp)
        assertTrue("矮窗口下取景框加提示不超过正文", side + 16.dp + 30.dp <= body)
        assertTrue("极矮窗口仍保留基本取景框", centeredScanFrameLimit(60.dp, 30.dp) >= 64.dp)
    }
}
