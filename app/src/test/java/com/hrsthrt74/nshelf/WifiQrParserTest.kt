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

package com.hrsthrt74.nshelf

import com.hrsthrt74.nshelf.data.WifiQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Switch 第一张二维码的载荷在不同固件/资料里写法不一致，
 * 这里把已知的几种都钉住，改动解析器时先看这些用例还绿不绿。
 */
class WifiQrParserTest {

    @Test
    fun refreshRejectsOrdinaryAndHiddenNetworkNames() {
        // 冷启动没有扫码连接记录，普通 Wi-Fi 即使暂时不能上网也不能触发探测。
        for (ssid in listOf(null, "", "<unknown ssid>", "Home", "Switchboard", "switch_")) {
            assertFalse("不应识别为 Switch 热点：$ssid", WifiQrParser.isSwitchSsid(ssid))
        }
    }

    @Test
    fun refreshRecognizesManuallyConnectedSwitch() {
        // 手动连上后仍可刷新，兼容扫码解析器支持的两种分隔符和大小写。
        assertTrue(WifiQrParser.isSwitchSsid("switch_abc12345"))
        assertTrue(WifiQrParser.isSwitchSsid("Switch-abc12345"))
    }

    @Test
    fun standardWifiFormat() {
        val parsed = WifiQrParser.parse("WIFI:T:WPA;S:switch_abc12345;P:xy12zw34;;")
        assertEquals("switch_abc12345", parsed?.ssid)
        assertEquals("xy12zw34", parsed?.password)
    }

    @Test
    fun switchStyleWithLeadingKeyword() {
        val parsed = WifiQrParser.parse("WPA;switch_abc12345;xy12zw34;;")
        assertEquals("switch_abc12345", parsed?.ssid)
        assertEquals("xy12zw34", parsed?.password)
    }

    @Test
    fun bareSsidAndPassword() {
        val parsed = WifiQrParser.parse("switch_abc12345;xy12zw34")
        assertEquals("switch_abc12345", parsed?.ssid)
        assertEquals("xy12zw34", parsed?.password)
    }

    @Test
    fun keyedFieldsWithoutPrefix() {
        val parsed = WifiQrParser.parse("S:switch_abc12345;T:WPA;P:xy12zw34;;")
        assertEquals("switch_abc12345", parsed?.ssid)
        assertEquals("xy12zw34", parsed?.password)
    }

    @Test
    fun escapedSemicolonInPassword() {
        val parsed = WifiQrParser.parse("WIFI:T:WPA;S:switch_abc12345;P:ab\\;12zw34;;")
        assertEquals("switch_abc12345", parsed?.ssid)
        assertEquals("ab;12zw34", parsed?.password)
    }

    @Test
    fun secondQrCodeIsNotWifi() {
        // 第二张码是网页地址，扫到它要能被识别成「不是 Wi-Fi 码」
        assertNull(WifiQrParser.parse("http://192.168.0.1/index.html"))
    }

    @Test
    fun garbageIsRejected() {
        assertNull(WifiQrParser.parse("hello"))
        assertNull(WifiQrParser.parse(""))
        assertNull(WifiQrParser.parse(null))
    }
}
