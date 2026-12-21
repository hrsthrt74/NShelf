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

package com.hrsthrt74.nshelf.data

data class WifiCredentials(val ssid: String, val password: String)

/**
 * Switch 屏幕上的第一张二维码里是「连这个热点」的配置。
 *
 * 它不是标准 `WIFI:` 格式：实测载荷以 `WPA` 开头、用分号分隔、末尾两个分号，
 * 但不同固件和不同资料里的写法并不完全一致（有的干脆就是 `switch_xxx;密码`）。
 * 所以这里做三路容错解析，宁可宽松也不要在扫到正确的码之后还连不上。
 */
object WifiQrParser {

    private val SWITCH_SSID = Regex("^switch[_-].+", RegexOption.IGNORE_CASE)
    private val EIGHT_ALNUM = Regex("^[A-Za-z0-9]{8}$")

    /**
     * 扫码和手动连接后的刷新共用同一条热点名称规则。
     * 系统隐藏名称时可能返回 null 或 `<unknown ssid>`，都不能用来确认热点身份。
     */
    internal fun isSwitchSsid(ssid: String?): Boolean = ssid != null && SWITCH_SSID.matches(ssid)

    /** 出现在载荷里、但显然不是 SSID/密码的标记。 */
    private val KEYWORDS = setOf(
        "wpa", "wpa2", "wpa3", "wpa2-psk", "wpa-psk", "wep", "nopass", "sae",
        "wifi", "t", "s", "p", "h", "e", "i", "ph2", "true", "false",
    )

    fun parse(raw: String?): WifiCredentials? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return parseStandardFormat(text) ?: parseLoose(text)
    }

    /** 标准 `WIFI:T:WPA;S:xxx;P:yyy;;`，分号与反斜杠有转义。 */
    private fun parseStandardFormat(text: String): WifiCredentials? {
        if (!text.startsWith("WIFI:", ignoreCase = true)) return null
        val fields = mutableMapOf<Char, String>()
        splitEscaped(text.substring(5)).forEach { token ->
            val index = token.indexOf(':')
            if (index <= 0) return@forEach
            val key = token.substring(0, index).trim().uppercase()
            if (key.length == 1) fields[key[0]] = token.substring(index + 1)
        }
        val ssid = fields['S']?.takeIf(String::isNotBlank) ?: return null
        return WifiCredentials(ssid, fields['P'].orEmpty())
    }

    private fun splitEscaped(text: String): List<String> {
        val out = mutableListOf<String>()
        val buffer = StringBuilder()
        var index = 0
        while (index < text.length) {
            when (val char = text[index]) {
                '\\' -> {
                    if (index + 1 < text.length) {
                        buffer.append(text[index + 1])
                        index += 2
                    } else {
                        index++
                    }
                }

                ';' -> {
                    out += buffer.toString()
                    buffer.clear()
                    index++
                }

                else -> {
                    buffer.append(char)
                    index++
                }
            }
        }
        if (buffer.isNotEmpty()) out += buffer.toString()
        return out
    }

    /**
     * 非标准载荷：按分号切开后找 `switch_` 开头的名字当 SSID，
     * 紧随其后的、看起来像密码的那一段当密码。
     */
    private fun parseLoose(text: String): WifiCredentials? {
        val tokens = text.split(';').map(String::trim).filter(String::isNotEmpty)
        if (tokens.isEmpty()) return null

        // 有的写法带 S:/P: 前缀
        val prefixedSsid = tokens.firstOrNull { it.startsWith("S:", ignoreCase = true) }
            ?.substring(2)?.takeIf(String::isNotBlank)
        val prefixedPassword = tokens.firstOrNull { it.startsWith("P:", ignoreCase = true) }
            ?.substring(2)
        if (prefixedSsid != null && prefixedPassword != null) return WifiCredentials(prefixedSsid, prefixedPassword)

        val ssidIndex = tokens.indexOfFirst(::isSwitchSsid)
        val ssid = when {
            ssidIndex >= 0 -> tokens[ssidIndex]
            prefixedSsid != null -> prefixedSsid
            else -> tokens.firstOrNull { it.length in 4..32 && !it.isKeyword() }
        } ?: return null
        if (!isSwitchSsid(ssid)) return null

        val password = tokens.drop(ssidIndex + 1)
            .firstOrNull { !it.isKeyword() && it.length in 8..63 }
            ?: tokens.firstOrNull { EIGHT_ALNUM.matches(it) && it != ssid }
            ?: prefixedPassword?.takeIf(String::isNotBlank)
            ?: return null

        return WifiCredentials(ssid, password)
    }

    private fun String.isKeyword(): Boolean = lowercase() in KEYWORDS || startsWith("WIFI", ignoreCase = true)
}
