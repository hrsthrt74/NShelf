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

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.zip.GZIPInputStream

/**
 * 游戏名展示语言。
 *
 * 顺序即默认回退顺序：优先繁中 → 再日文 → 最后英文。
 * 用户改了「优先语言」时，被选中的那门挪到最前面，其余的保持原来的相对顺序
 * （见 [GameNameLanguage.fallbackOrder]）。
 *
 * 为什么没有简体：任天堂的简体中文数据只在国行 eShop 里，而国行只有 109 个游戏，
 * 覆盖不了绝大多数卡带/外服数字版。港台繁中是从 eShop 官方数据里拿的，
 * 是唯一成体系的中文来源；机械繁转简会把官方译名改错（瑪利歐 → 玛利欧），
 * 所以这里不做转换，原样展示。
 */
enum class GameNameLanguage {
    Chinese,
    Japanese,
    English;

    /** 按「本语言优先」排出来的回退顺序。 */
    val fallbackOrder: List<GameNameLanguage>
        get() = when (this) {
            Chinese -> listOf(Chinese, Japanese, English)
            Japanese -> listOf(Japanese, Chinese, English)
            English -> listOf(English, Chinese, Japanese)
        }
}

/** 一个 title id 对应的三种语言名字，缺哪种就是 null。 */
data class GameNames(
    val zh: String?,
    val ja: String?,
    val en: String?,
) {
    /** 按给定顺序取第一个非空的。 */
    fun display(order: List<GameNameLanguage>): String? = order.firstNotNullOfOrNull { language ->
        when (language) {
            GameNameLanguage.Chinese -> zh
            GameNameLanguage.Japanese -> ja
            GameNameLanguage.English -> en
        }
    }
}

/**
 * 内置游戏名表。
 *
 * 数据来自 `assets/game-names.json.gz`（构建脚本见 `tools/build_game_names.py`），
 * 是 TitleDB 三套语言数据合并后的结果，约 2.4 万款游戏本体。
 *
 * 为什么要内置而不是按需下载：gzip 后只有 766KB，随包走可以让图库一打开就有名字；
 * 走网络则要处理首次加载、离线、和服务器的版本协商，对一个相册应用不划算。
 * 图标是另一回事 —— 两万多个图标不可能内置，那个按需下载（见 [GameIconLoader]）。
 *
 * 加载是懒的、且只会成功加载一次：图库第一次刷新时在 IO 线程解析，
 * 之后所有查询都走内存里的 Map。
 */
class GameCatalog(context: Context) {

    private val appContext = context.applicationContext

    /** 已经解析好的表；null 表示还没加载过。 */
    @Volatile
    private var names: Map<String, GameNames>? = null

    /** 保证并发调用时只解析一次。 */
    private val loadMutex = Mutex()

    /**
     * 确保数据已加载。重复调用是安全的，已经在加载时后来的调用会等它完成。
     *
     * 解析失败（assets 被裁掉、JSON 损坏）不会抛异常，只是让表保持为空，
     * 图库那边所有名字都会回落到「未知」，不至于让整个页面崩掉。
     */
    suspend fun loadIfNeeded() {
        if (names != null) return
        loadMutex.withLock {
            if (names != null) return
            names = withContext(Dispatchers.IO) { readAssets() }
        }
    }

    /** 按 title id 查三种语言的名字；表里没有就是 null。 */
    fun find(titleId: String): GameNames? = names?.get(titleId)

    /**
     * 直接拿展示用的名字。
     *
     * 系统 applet 优先于游戏表：它们本来就不在 TitleDB 里，名字来自
     * [CaptureId.APPLET_NAMES] 硬编码的那张表。
     */
    fun displayName(titleId: String, language: GameNameLanguage): String? {
        CaptureId.APPLET_NAMES[titleId]?.let { return it }
        return find(titleId)?.display(language.fallbackOrder)
    }

    /** 游戏库里一共有多少条（调试 / 空状态提示用）。 */
    val size: Int get() = names?.size ?: 0

    private fun readAssets(): Map<String, GameNames> {
        return runCatching {
            appContext.assets.open(ASSET_NAME).use { raw ->
                GZIPInputStream(raw).bufferedReader().use { reader ->
                    val array = JSONArray(reader.readText())
                    val result = HashMap<String, GameNames>(array.length() * 2)
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val id = item.optString("id").uppercase()
                        if (id.isEmpty()) continue
                        result[id] = GameNames(
                            zh = item.optString("zh").ifBlank { null },
                            ja = item.optString("ja").ifBlank { null },
                            en = item.optString("en").ifBlank { null },
                        )
                    }
                    result
                }
            }
        }.getOrDefault(emptyMap())
    }

    private companion object {
        /**
         * 构建脚本写出来的文件名，见 tools/build_game_names.py。
         *
         * 后缀刻意不是 `.gz`：AGP 会把 `.gz` 资源自动解压成明文再打进 APK，
         * 那时再拿 GZIPInputStream 去解就会直接抛异常。用普通后缀，
         * 文件里的 gzip 内容才会原样保留、由这里自己解。
         */
        const val ASSET_NAME = "game-names.dat"
    }
}
