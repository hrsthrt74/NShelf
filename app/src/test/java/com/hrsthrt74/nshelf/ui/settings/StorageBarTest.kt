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

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** 用扣除间隔后的净宽度验证绘制比例，确保提高可见性不改变图例中的原始字节数。 */
class StorageBarTest {
    @Test
    fun tinySegmentRemainsVisibleInEitherOrder() {
        // 376 MB 对 365 KB，按原始比例小段在 300 dp 的条里只有约 0.28 dp。
        val sizes = listOf(376L * 1024 * 1024, 365L * 1024)
        assertArrayEquals(floatArrayOf(288f, 12f), storageBarWidths(sizes, 300f, 12f), 0.001f)
        assertArrayEquals(floatArrayOf(12f, 288f), storageBarWidths(sizes.reversed(), 300f, 12f), 0.001f)
    }

    @Test
    fun remainingSpacePreservesProportions() {
        // 最小的两段各留 12，剩余 276 按 2:1 分配，结果仍按图例顺序排列。
        val result = storageBarWidths(listOf(2000L, 1L, 1000L, 2L), 300f, 12f)
        assertArrayEquals(floatArrayOf(184f, 12f, 92f, 12f), result, 0.001f)
    }

    @Test
    fun emptySegmentsAndNarrowTracksDoNotOverflow() {
        val sizes = listOf(0L, 1L, 3L, 0L)
        assertArrayEquals(floatArrayOf(0f, 25f, 75f, 0f), storageBarWidths(sizes, 100f, 12f), 0.001f)
        assertArrayEquals(floatArrayOf(0f, 9f, 9f, 0f), storageBarWidths(sizes, 18f, 12f), 0.001f)
        assertArrayEquals(floatArrayOf(0f, 0f), storageBarWidths(listOf(0L, 0L), 100f, 12f), 0.001f)
    }
}
