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

package com.hrsthrt74.nshelf.data

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Switch 截图 / 录像的文件名解析，以及「capture id → title id」的解密。
 *
 * ## 文件名长什么样
 *
 * ```
 * 2026110710170900-E1033EFC50A7F34F49546B0E8F1A30D8.jpg
 * └── 14 位时间 ──┘└2位┘└────── 32 hex = capture id ──────┘
 * ```
 *
 * - 前 14 位是主机本地时间的 `yyyyMMddHHmmss`
 * - 后面固定两位 `00`（截图就是 00；录像同样是 00，只是扩展名变成 mp4）
 * - 32 位十六进制就是社区说的 capture id / encrypted title id
 *
 * ## capture id 是什么
 *
 * 它不是随机值，而是 game title id 的 AES 加密，算法来自固件 `capsrv` 模块：
 *
 * ```
 * captureId = AES-128-ECB(key, reverse(titleId 的 8 字节) ‖ 0x00 × 8)
 * ```
 *
 * 所以反过来解也行：
 *
 * ```
 * 明文 = AES-128-ECB-Decrypt(key, captureId)
 * 明文[8..15] 必须全 0          ← 结构校验，能确认密钥和解法都没错
 * titleId = reverse(明文[0..8])  ← 16 位十六进制
 * ```
 *
 * 密钥是固件里的常量，全主机通用（与账号、机器无关），所以同一款游戏在任何人的
 * 机器上生成的 capture id 都相同。这里直接从 22.5.0 固件的 capsrv NSO 里提出来的，
 * 校验值是 MD5 = 24e0dc62a15c11d38b622162ea2b4383。
 *
 * ## 为什么不用社区映射表
 *
 * 社区（nxshot / Switch-Screenshots）维护的是「capture id → 游戏名」的对照表，
 * 本质是拿名字反查 title id。它有两个毛病：新游戏要等别人补表；同名不同版本
 * （本体 / Demo / 各区服）会串。解密是确定性的一一映射，没有这两个问题。
 */
object CaptureId {

    /**
     * capsrv 的 AES 密钥。
     *
     * 来源：Switch 22.5.0 固件里 title id 0100000000000022 的 Program NCA，
     * 解出 exefs 的 main（NSO）→ 解 LZ4 → 偏移 0x7C838 处 16 字节。
     * 取出来之后用 MD5 = 24e0dc62a15c11d38b622162ea2b4383 校验过。
     */
    private val CAPS_KEY: ByteArray = hexToBytes("b7ed7a66c80b4b008baf7f0589c08224")

    /**
     * 文件名解析：14 位时间 + 固定 2 位 + `-` + 32 位 capture id。整串必须以它们开头。
     *
     * 结尾用 `(?=[.\s]|$)` 卡住：id 后面只可能是扩展名前的点、重复下载的 ` (1)` 前的空格，
     * 或者文件名到此结束。少了这个边界，33 位之类的畸形名字会被「吃掉前 32 位」
     * 而误判成合法截图。
     */
    private val FILE_NAME_PATTERN = Regex("""^(\d{14})\d{2}-([0-9A-Fa-f]{32})(?=[.\s]|$)""")

    /** 解密后再拼接显示的 title id 长度固定 16。 */
    private const val TITLE_ID_LENGTH = 16

    /**
     * 从文件名里解析出时间与 capture id。
     *
     * 只匹配开头：从相册重复下载时系统会加 ` (1)`、` (2)` 后缀，
     * 那些不影响前面的结构，所以不用先剥后缀。
     *
     * @return 解析失败（不是 Switch 的命名）返回 null
     */
    fun parse(fileName: String): ParsedCapture? {
        val match = FILE_NAME_PATTERN.find(fileName) ?: return null
        val capturedAt = runCatching {
            LocalDateTime.parse(match.groupValues[1], TIMESTAMP_FORMAT)
        }.getOrNull()
        val captureId = match.groupValues[2].uppercase()
        return ParsedCapture(
            capturedAt = capturedAt,
            captureId = captureId,
            titleId = decryptTitleId(captureId),
        )
    }

    /**
     * capture id → title id。
     *
     * 解出来的明文后 8 字节必须全是 0，否则说明这不是这套算法产生的 id
     * （比如 Switch 2 换了密钥、或文件名被改过），此时返回 null 而不是硬凑一个。
     */
    fun decryptTitleId(captureId: String): String? {
        if (captureId.length != 32) return null
        val cipherText = runCatching { hexToBytes(captureId) }.getOrNull() ?: return null
        val plain = runCatching {
            val cipher = Cipher.getInstance("AES/ECB/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(CAPS_KEY, "AES"))
            cipher.doFinal(cipherText)
        }.getOrNull() ?: return null

        // 结构校验：后 8 字节是补位的 0
        for (index in 8 until 16) {
            if (plain[index] != 0.toByte()) return null
        }
        // 前 8 字节是反转过的 title id，翻回来再转十六进制
        val titleId = StringBuilder(TITLE_ID_LENGTH)
        for (index in 7 downTo 0) {
            val value = plain[index].toInt() and 0xFF
            titleId.append(HEX_CHARS[value ushr 4]).append(HEX_CHARS[value and 0x0F])
        }
        return titleId.toString()
    }

    /**
     * 系统 applet 的名字表。
     *
     * 这些不是游戏，而是 Switch 的系统界面（HOME 菜单、相册、设置……）。
     * 它们也走同一套截图机制，所以会以 `01000000000010xx` 这种 title id 出现在
     * 截图文件名里。`1000`～`1013` 的名称取自 yuzu / Citron 的 `am_types.h` 里
     * `AppletProgramId` 枚举；`103C`、`1048` 是枚举里没有的，由真机截图的
     * capture id 解出来后补上，名字按功能叫。
     *
     * 图标是另一回事：这些 id 在游戏库里查不到图，现在先用 mochi 的图标顶着，
     * 映射表见 `ui/gallery/AppletIcons.kt`。以后要换成自己画的，改那张表就行。
     *
     * 枚举名与中文名的对照（id 前缀统一 `010000000000`）：
     *
     * | title id              | 枚举名                     | 中文                       |
     * |-----------------------|----------------------------|----------------------------|
     * | 0100000000001000      | QLaunch                    | HOME 菜单                  |
     * | 0100000000001001      | Auth                       | 账户授权                   |
     * | 0100000000001002      | Cabinet                    | amiibo                     |
     * | 0100000000001003      | Controller                 | 手柄                       |
     * | 0100000000001004      | DataErase                  | 数据删除                   |
     * | 0100000000001005      | Error                      | 错误提示                   |
     * | 0100000000001006      | NetConnect                 | 网络连接                   |
     * | 0100000000001007      | ProfileSelect              | 用户选择                   |
     * | 0100000000001008      | SoftwareKeyboard           | 软键盘                     |
     * | 0100000000001009      | MiiEdit                    | Mii 编辑                   |
     * | 010000000000100A      | Web                        | 浏览器                     |
     * | 010000000000100B      | Shop                       | eShop                      |
     * | 010000000000100C      | OverlayDisplay             | 叠加显示                   |
     * | 010000000000100D      | PhotoViewer                | 相册                       |
     * | 010000000000100E      | Settings                   | 系统设置                   |
     * | 010000000000100F      | OfflineWeb                 | 离线浏览器                 |
     * | 0100000000001010      | LoginShare                 | 登录分享                   |
     * | 0100000000001011      | WebAuth                    | Web 认证                   |
     * | 0100000000001012      | Starter                    | 启动器                     |
     * | 0100000000001013      | MyPage                     | 用户页面                   |
     * | 010000000000103C      | Nintendo Switch Online App | Nintendo Switch Online App |
     * | 0100000000001048      | GameShare                  | 游戏分享                   |
     */
    val APPLET_NAMES: Map<String, String> = mapOf(
        "0100000000001000" to "HOME 菜单",
        "0100000000001001" to "账户授权",
        "0100000000001002" to "amiibo",
        "0100000000001003" to "手柄",
        "0100000000001004" to "数据删除",
        "0100000000001005" to "错误提示",
        "0100000000001006" to "网络连接",
        "0100000000001007" to "用户选择",
        "0100000000001008" to "软键盘",
        "0100000000001009" to "Mii 编辑",
        "010000000000100A" to "浏览器",
        "010000000000100B" to "eShop",
        "010000000000100C" to "叠加显示",
        "010000000000100D" to "相册",
        "010000000000100E" to "系统设置",
        "010000000000100F" to "离线浏览器",
        "0100000000001010" to "登录分享",
        "0100000000001011" to "Web 认证",
        "0100000000001012" to "启动器",
        "0100000000001013" to "用户页面",
        // 下面两条不在 yuzu 的 AppletProgramId 枚举里，是从真机截图的 capture id 解出来的
        "010000000000103C" to "Nintendo Switch Online App",
        "0100000000001048" to "游戏分享",
    )

    /** title id 是否属于系统 applet（而不是游戏）。 */
    fun isApplet(titleId: String): Boolean = titleId in APPLET_NAMES

    /** 文件名解析的结果。 */
    data class ParsedCapture(
        /** 截图时间，取文件名前 14 位（主机本地时区）；解析失败为 null。 */
        val capturedAt: LocalDateTime?,
        /** 32 位加密 id，原样保留（查询、排错都要用）。 */
        val captureId: String,
        /** 解密出的 title id；解不出来为 null。 */
        val titleId: String?,
    )

    private val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    private const val HEX_CHARS = "0123456789ABCDEF"

    private fun hexToBytes(text: String): ByteArray {
        require(text.length % 2 == 0) { "十六进制串长度必须是偶数: $text" }
        return ByteArray(text.length / 2) { index ->
            val high = Character.digit(text[index * 2], 16)
            val low = Character.digit(text[index * 2 + 1], 16)
            require(high >= 0 && low >= 0) { "不是合法的十六进制: $text" }
            ((high shl 4) or low).toByte()
        }
    }
}
