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

import com.hrsthrt74.nshelf.data.DEFAULT_GALLERY_COLUMNS
import com.hrsthrt74.nshelf.data.STORED_GALLERY_COLUMN_RANGE
import com.hrsthrt74.nshelf.data.galleryColumnRange
import com.hrsthrt74.nshelf.ui.isTabletDisplay
import org.junit.Assert.assertEquals
import org.junit.Test

/** 测试传入最大窗口的像素尺寸。当前小窗的宽高不参与列数选择。 */
class GalleryColumnsTest {
    @Test
    fun phoneKeepsThreeChoicesInLandscape() {
        // 横屏后宽度超过 600dp，短边仍为 360dp，不能开启平板的 4 列。
        for ((width, height) in listOf(1080 to 2400, 2400 to 1080)) {
            val range = galleryColumnRange(isTabletDisplay(width, height, 3f))
            assertEquals(1..3, range)
            assertEquals(3, 4.coerceIn(range))
        }
    }

    @Test
    fun tabletStartsAt600DpAndAcceptsFourColumns() {
        // 用同一密度检查临界值，避免把像素直接当作 dp，或把等于 600dp 的平板漏掉。
        assertEquals(1..3, galleryColumnRange(isTabletDisplay(1199, 1920, 2f)))
        for ((width, height) in listOf(1200 to 1920, 1920 to 1200)) {
            val range = galleryColumnRange(isTabletDisplay(width, height, 2f))
            assertEquals(2..4, range)
            // 旧偏好在平板上显示成 2 列，主动选择的 4 列经过存储层后仍能恢复。
            assertEquals(DEFAULT_GALLERY_COLUMNS, 1.coerceIn(range))
            assertEquals(4, 4.coerceIn(STORED_GALLERY_COLUMN_RANGE).coerceIn(range))
        }
    }
}
