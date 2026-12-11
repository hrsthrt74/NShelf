/*
 * NShelf - A personal shelf app for Android.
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

package com.hrsthrt74.nshelf

import com.hrsthrt74.nshelf.data.CaptureId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 文件名解析 + capture id 解密。
 *
 * 用的都是真机导出的文件名，包括「同一张图重复下载」带 ` (1)` 后缀的那种。
 */
class CaptureIdTest {

    @Test
    fun parsesWonderScreenshot() {
        val parsed = CaptureId.parse("2026110710170900-E1033EFC50A7F34F49546B0E8F1A30D8.jpg")
        assertEquals(LocalDateTime.of(2026, 11, 7, 10, 17, 9), parsed?.capturedAt)
        assertEquals("E1033EFC50A7F34F49546B0E8F1A30D8", parsed?.captureId)
        // 这条解密出来是系统 applet（Starter，启动器），不是游戏
        assertEquals("0100000000001012", parsed?.titleId)
    }

    @Test
    fun decryptsMarioWonder() {
        // 手机里那张惊奇：title id 010015100B514000 加密成 E5B04B40...
        assertEquals(
            "010015100B514000",
            CaptureId.decryptTitleId("E5B04B40CFD924420DF6142200E473B4"),
        )
    }

    @Test
    fun decryptsRhythmHeaven() {
        assertEquals(
            "0100D9F01D474000",
            CaptureId.decryptTitleId("620DEDD799C167AA5DC21748D308AA77"),
        )
    }

    @Test
    fun decryptsAllKnownSamples() {
        // 手机里 12 个不同 id 的全量校验：全部都能解出 title id 且结构校验通过
        val expected = mapOf(
            "E5B04B40CFD924420DF6142200E473B4" to "010015100B514000",
            "57B4628D2267231D57E0FC1078C0596D" to "0100000000001000",
            "00D3E5613E7FE063538F981B90721C1A" to "010091D01A57E000",
            "CCFA659F4857F96DDA29AFEDB2E166E6" to "0100000000001013",
            "A6DC14A9679BC66A83D595C7ED85B90E" to "0100000000001009",
            "CF99E5A89997DEB91E571D16DB468578" to "0100000000001007",
            "E1033EFC50A7F34F49546B0E8F1A30D8" to "0100000000001012",
            "620DEDD799C167AA5DC21748D308AA77" to "0100D9F01D474000",
            "EC2B8EC91F48C9C9BF2B6F94A7511346" to "0100A5400AC86000",
            "CC64E6DBAFB6C141E8EC190C49C72668" to "0100BF70140EE000",
            "1032E3AC30A8EEDD1470330E7036649B" to "01008DC0119A4000",
            "086DF39CD192A602AC5FCC0A86B84396" to "0100FC60185AE000",
            // 后来补的两个系统 applet：名字表里原本没有，从 capture id 解出 title id
            "F73C0D2C1BF077F7763DDFFEF1389765" to "0100000000001048",
            "76ABD1FB8107400EA366E7B6FBE45ABB" to "010000000000103C",
        )
        expected.forEach { (captureId, titleId) ->
            assertEquals(captureId, titleId, CaptureId.decryptTitleId(captureId))
        }
    }

    @Test
    fun toleratesDuplicateDownloadSuffix() {
        // 相册里重名时系统会加 " (1)"，前面的结构不变，不该因此解析失败
        val parsed = CaptureId.parse(
            "2026110714503200-CCFA659F4857F96DDA29AFEDB2E166E6 (2).jpg",
        )
        assertEquals("0100000000001013", parsed?.titleId)
    }

    @Test
    fun handlesVideoFileNames() {
        // 录像同样是这套命名，只是扩展名变成 mp4
        val parsed = CaptureId.parse("2026110809544900-620DEDD799C167AA5DC21748D308AA77.mp4")
        assertEquals("0100D9F01D474000", parsed?.titleId)
        assertEquals(LocalDateTime.of(2026, 11, 8, 9, 54, 49), parsed?.capturedAt)
    }

    @Test
    fun rejectsNonSwitchNames() {
        assertNull(CaptureId.parse("IMG_20261107_101709.jpg"))
        assertNull(CaptureId.parse("screenshot.png"))
        // 长度不对（31 / 33 位）也不算
        assertNull(CaptureId.parse("2026110710170900-E1033EFC50A7F34F49546B0E8F1A30D.jpg"))
        assertNull(CaptureId.parse("2026110710170900-E1033EFC50A7F34F49546B0E8F1A30D88.jpg"))
    }

    @Test
    fun rejectsTamperedCaptureId() {
        // 改掉一个字节，明文后 8 字节就不再全 0，结构校验会把它挡下来
        assertNull(CaptureId.decryptTitleId("E5B04B40CFD924420DF6142200E473B5"))
        // 长度不对直接拒绝
        assertNull(CaptureId.decryptTitleId("E5B04B40"))
        // 不是十六进制
        assertNull(CaptureId.decryptTitleId("ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ"))
    }

    @Test
    fun recognizesSystemApplets() {
        assertTrue(CaptureId.isApplet("0100000000001000"))
        assertEquals("HOME 菜单", CaptureId.APPLET_NAMES["0100000000001000"])
        assertEquals("Mii 编辑", CaptureId.APPLET_NAMES["0100000000001009"])
        // 后来从 capture id 解出来的两个
        assertTrue(CaptureId.isApplet("010000000000103C"))
        assertEquals("Nintendo Switch Online App", CaptureId.APPLET_NAMES["010000000000103C"])
        assertTrue(CaptureId.isApplet("0100000000001048"))
        assertEquals("游戏分享", CaptureId.APPLET_NAMES["0100000000001048"])
        // 游戏不是 applet，也不该在表里
        assertFalse(CaptureId.isApplet("010015100B514000"))
        assertNull(CaptureId.APPLET_NAMES["010015100B514000"])
    }
}
