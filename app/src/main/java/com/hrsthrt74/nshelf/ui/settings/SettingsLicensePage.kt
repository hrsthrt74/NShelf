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

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.ui.sheetContentWidth
import com.hrsthrt74.nshelf.R
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiTheme

/**
 * 设置 → 关于 → 「开源许可」推进来的这一页：第三方组件清单 + 游戏数据来源。
 *
 * 页面分两块，因为出处不一样：下面那张长清单是**代码依赖**，由 AboutLibraries 扫依赖树生成；
 * 最前面那张「数据来源」是**数据依赖**（游戏名来自社区项目 TitleDB、图标来自 nlib 的公开接口），
 * 插件扫不到它们 —— 它们是 JSON 和图片，不是 Gradle 依赖 —— 所以只能手写，
 * 而手写的东西只有在用户点得到链接时才有意义，因此两行都挂了 ↗。
 *
 * 数据不是手写的，而是 AboutLibraries 插件在 **构建期** 扫依赖树生成的
 * `res/raw/aboutlibraries.json`（见 `app/build.gradle.kts` 里的插件与 `offlineMode`）。
 * 这样加一个依赖、升一个库版本，这一页自动跟着变，不存在「清单忘了更新」的漏网之鱼。
 *
 * 为什么用 LazyColumn 而不是别的设置页那套 [SettingsPageColumn]：
 * 组件数量随依赖树走（现在几十条，以后只会更多），一次性全组合进一个 Column 纯属浪费；
 * 而 mochi 的 [mochiListSection] 就是给这种「一个分组、几百行也照懒加载」的场景准备的，
 * 首行上圆角、末行下圆角、行间分隔线和别处的列表卡完全一致，视觉上没有第二种风格。
 *
 * 每一行点一下打开该组件的源码仓库/主页（没有链接就禁用点击，不会跳空地址）。
 * 许可全文没有塞进 JSON：离线模式下抓不到全文，塞一堆法律条文进 APK 也不划算，
 * 需要看原文的人从仓库那一跳就到位了。
 */

/**
 * 这一页的滚动内容。
 *
 * 左右留白与其它设置页一致（16dp）；上下用 LazyColumn 的 contentPadding 给，
 * 而不是在内容外面套一层 padding —— 套一层会让滚动条的渐隐区把空白也算进去。
 * 上下渐变遮罩沿用设置面板其它页的 [mochiScrollFadeMask]：内容和顶栏之间不会出现一条硬裁切线。
 */
@Composable
internal fun LicensePage() {
    val context = LocalContext.current
    // 解析本地 raw 资源：文件只有几十 KB，remember 里同步读一次就够，
    // 不必为了它另起一个带 loading 的 Flow（翻页动画期间多一次转圈反而更晃眼）
    val libraries = remember(context) {
        runCatching {
            // 直接引用插件生成的资源 ID，让 release 资源压缩器能追踪到许可清单。
            // 读取后交给 AboutLibraries 解析，避免按名称查找时因资源被裁剪而返回空列表。
            val json = context.resources.openRawResource(R.raw.aboutlibraries)
                .bufferedReader().use { it.readText() }
            Libs.Builder().withJson(json).build().libraries
        }
            .getOrDefault(emptyList())
            // 固定按名字排序：JSON 里的顺序跟着依赖解析走，换个构建环境就可能变，
            // 排序后同一份依赖在任何人手机上看到的名次都一样，找起来有肌肉记忆
            .sortedBy { it.name.lowercase() }
    }

    val listState = rememberLazyListState()

    // 渐隐的那一层要包在滚动容器外面（和 [SettingsPageColumn] 一个道理）：
    // 遮的是「这个视口画出来的东西」，套在 LazyColumn 里面就只管到了某一项。
    // 还能往下滚时底边渐隐、滚到底变实；顶边同理
    Box(Modifier.fillMaxSize().mochiScrollFadeMask(listState)) {
        LazyColumn(
            state = listState,
            // 许可页用独立的懒列表，和普通设置页共用正文宽度。
            modifier = Modifier.fillMaxSize().sheetContentWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        ) {
            // 数据来源卡：上面这张清单是「代码依赖」，这一张是「数据依赖」，出处不同所以分开。
            // 放在最前：清单几十行，想知道「图库里的名字和图标哪来的」的人不该先滚完整份组件表
            item(key = "data-sources") {
                SettingsSection(
                    title = "数据来源",
                    footer = "游戏名与图标来自社区项目，非任天堂官方提供。",
                ) {
                    MochiListRow(
                        title = "游戏名 · TitleDB",
                        subtitle = "blawar/titledb",
                        chevron = true,
                        onClick = {
                            context.openExternalLink("https://github.com/blawar/titledb")
                        },
                    )
                    MochiListRow(
                        title = "游戏图标 · nlib",
                        subtitle = "api.nlib.cc",
                        chevron = true,
                        onClick = { context.openExternalLink("https://api.nlib.cc") },
                    )
                }
                // LazyColumn 的 item 之间没有自动间距，所以卡片后面自己补一段：
                // 跟设置页各分组之间的 28dp 对齐，不补就会和下面那张组件卡贴在一起
                Spacer(Modifier.height(MochiListDefaults.SectionSpacing))
            }

            if (libraries.isEmpty()) {
                // 理论上不会走到：JSON 是构建期生成的，跟着 APK 一起装进来。
                // 真为空多半是插件没跑（比如手工改了工程），给一句话比给一片空白强
                item(key = "empty") { EmptyLicenseHint() }
            } else {
                // 不挂小标题：这一页整页就是清单，顶栏已经写着「开源许可」，
                // 再来一句「第三方组件」等于同一件事说两遍
                mochiListSection(
                    key = "licenses",
                    // 说明写成「这是什么 + 能点什么」，比单说一句「共 N 个」有用
                    footer = "共 ${libraries.size} 个组件，点击条目查看源代码仓库",
                ) {
                    rows(libraries, key = { it.uniqueId }) { library ->
                        // 没有仓库也没有主页的组件：不给点击，chevron 也一并收掉，
                        // 免得让用户以为「点不动是我手的问题」
                        val url = library.repoUrl()
                        MochiListRow(
                            title = library.name,
                            subtitle = library.licenseSummary(),
                            chevron = url != null,
                            enabled = url != null,
                            onClick = url?.let { target -> { context.openExternalLink(target) } },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 解析失败/资源缺失时的占位。
 *
 * 居中、次要色、小字：这一页本来就是一屏清单，中间出现一行正文级别的「暂无」反而抢戏。
 */
@Composable
private fun EmptyLicenseHint() {
    val cs = MochiTheme.colorScheme
    Box(
        // 不用 fillMaxSize：这一行在 LazyColumn 里，撑满会把「空」画成一整屏的空白居中，
        // 上下给一段固定留白，视觉上就是「这里本该有清单，但没有」
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "暂无开源许可信息",
            style = MochiTheme.textStyles.footnote,
            color = cs.onSurfaceVariant,
        )
    }
}

/**
 * 行副标题：「作者 · 许可证」。
 *
 * 作者优先取 pom 的 developers，没有就退回 organization；许可证优先 SPDX 标识（`Apache-2.0`
 * 这种一眼能认的写法），没有就用名称。任一段缺失时只留有值的部分，
 * 免得出现「Apache-2.0」前面挂一个孤零零的分隔点。
 */
private fun Library.licenseSummary(): String {
    val author = developers
        .mapNotNull { it.name?.takeIf(String::isNotBlank) }
        .ifEmpty { listOfNotNull(organization?.name?.takeIf(String::isNotBlank)) }
        .joinToString(", ")
    val license = licenses
        .map { it.spdxId?.takeIf(String::isNotBlank) ?: it.name }
        .distinct()
        .joinToString(", ")
    return listOf(author, license)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
}

/**
 * 打开仓库的地址：优先 `scm.url`（源码仓库），回退 `website`（项目主页）。
 *
 * `scm.connection` 这类 `scm:git:...` 协议串浏览器不认，明确排除；
 * 空串也当没有，否则点下去是一片空白页。
 */
private fun Library.repoUrl(): String? =
    scm?.url?.takeIf { it.isNotBlank() && !it.startsWith("scm:") }
        ?: website?.takeIf { it.isNotBlank() }

/**
 * 用系统浏览器打开外部链接。
 *
 * 不用 Custom Tabs：这一页点出去的多半是 GitHub，用户十有八九装着对应的 App，
 * 交给系统解析能直接落到 App 里；没有 App 才退到浏览器。跑不起来时静默放弃 ——
 * 许可页点不动不算致命，不值得为它弹一个崩溃提示。
 *
 * internal：关于页的「GitHub 仓库」行也是同一个动作，共用这一份，别各写一遍。
 */
internal fun android.content.Context.openExternalLink(url: String) {
    runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
