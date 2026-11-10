package com.hrsthrt74.nshelf

import com.hrsthrt74.nshelf.data.WifiQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Switch 第一张二维码的载荷在不同固件/资料里写法不一致，
 * 这里把已知的几种都钉住，改动解析器时先看这些用例还绿不绿。
 */
class WifiQrParserTest {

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
