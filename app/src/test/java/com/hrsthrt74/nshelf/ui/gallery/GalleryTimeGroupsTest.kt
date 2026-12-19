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

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** 用固定的本地日期和时区验证每日段首、数量和标题，测试结果不受运行机器时间影响。 */
class GalleryTimeGroupsTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    /** 输入为相对今天的天数，按时间倒序排列。恰好在本地零点的媒体属于新的一天。 */
    private fun groups(date: String, vararg daysAgo: Int): List<GalleryGroup> {
        val today = LocalDate.parse(date)
        return timeGroups(daysAgo.size, today, zone) { index ->
            today.minusDays(daysAgo[index].toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        }
    }

    @Test
    fun eachDayWithMediaGetsOneSection() {
        // 同一天的媒体共用标题，即使同属本周或上个月，不同日期也各自成段。
        assertEquals(
            listOf(
                GalleryGroup(null, "今天", 0, 2),
                GalleryGroup(null, "昨天", 2, 1),
                GalleryGroup(null, "12月17日", 3, 2),
                GalleryGroup(null, "12月14日", 5, 1),
                GalleryGroup(null, "11月30日", 6, 1),
                GalleryGroup(null, "11月29日", 7, 1),
            ),
            groups("2026-12-19", 0, 0, 1, 2, 2, 5, 19, 20),
        )
    }

    @Test
    fun localMidnightStartsANewDay() {
        // 上海零点前后仍是同一个 UTC 日期，应以手机时区切分，且没有今天的图片时不占位。
        val today = LocalDate.parse("2026-12-14")
        val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val times = listOf(midnight + 1, midnight, midnight - 1)
        assertEquals(
            listOf(GalleryGroup(null, "今天", 0, 2), GalleryGroup(null, "昨天", 2, 1)),
            timeGroups(times.size, today, zone) { times[it] },
        )
        assertEquals(listOf(GalleryGroup(null, "昨天", 0, 1)), groups("2026-12-14", 1))
        assertEquals(emptyList<GalleryGroup>(), groups("2026-12-14"))
    }

    @Test
    fun yesterdayTakesPrecedenceOverPreviousYear() {
        // 元旦前一天仍显示昨天，再早的每一天都要明确写出年份。
        assertEquals(
            listOf(
                GalleryGroup(null, "昨天", 0, 1),
                GalleryGroup(null, "2025年12月30日", 1, 2),
                GalleryGroup(null, "2025年12月29日", 3, 1),
            ),
            groups("2026-01-01", 1, 2, 2, 3),
        )
    }
}
