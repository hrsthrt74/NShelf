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

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiTheme

/**
 * 设置页的公共件。
 *
 * 传输 / 图库 / 个性化等各页都要用同一套分组容器和行尾控件，所以统一放这里：
 * 塞进任意一页都会让那一页变成别页的依赖，读起来别扭。各页自己的分组都留在各自的文件里。
 */

/**
 * 分组：卡片 + 小标题 + 卡片外的说明。用法和 mochi demo 的 DemoSettingsSection 一致，
 * 只是不需要再算卡片宽度，所以这里直接包一层 [MochiListSection]。
 */
@Composable
internal fun SettingsSection(
    title: String?,
    footer: String? = null,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth
        // 分段控件的最大宽度要按卡片宽度算（标题 + 控件不能挤没），用 Local 传下去
        CompositionLocalProvider(LocalSettingsCardWidth provides cardWidth) {
            MochiListSection(header = title, footer = footer, content = content)
        }
    }
}

/** 在分组外单独使用时不额外限宽，仍会遵守父布局的测量约束。 */
internal val LocalSettingsCardWidth = staticCompositionLocalOf { Dp.Infinity }

/** 一行分段选项。每行自己处理值和下标的转换，方便把枚举、布尔和数字放在同一组。 */
internal class ToggleRow<T>(
    val label: String,
    val options: List<Pair<String, T>>,
    value: T,
    private val onChange: (T) -> Unit,
    /** 行下方的补充说明。null = 单行高度（标题自己就能说清时不用它） */
    val subtitle: String? = null,
    /**
     * 整行置灰、分段控件也不能拨。
     *
     * 用在「这一项现在拨了也没有意义」的时候（典型场景：它依赖的另一项选了别的值）。
     * 置灰比在下面写一段解释更直接 —— 看得见但按不动，比读一行字更快明白当前不该管它。
     */
    val enabled: Boolean = true,
) {
    val selectedIndex = options.indexOfFirst { it.second == value }.coerceAtLeast(0)

    fun select(index: Int) = onChange(options[index].second)
}

/**
 * 一次传入同组的所有分段行，隐藏的行传 null。先量文字再绘制，首帧就能对齐，
 * 也不会让已经隐藏的行继续占宽。各行仍直接放在卡片里，保留 mochi 的行间分隔线。
 */
@Composable
internal fun SettingToggles(vararg rows: ToggleRow<*>?) {
    val visible = rows.filterNotNull().filter { it.options.isNotEmpty() }
    if (visible.isEmpty()) return

    val behavior = MochiSegmentedDefaults.behavior(height = 32.dp, segmentPadding = 12.dp)
    // 配色组有 3 个标题和 7 个选项，缓存应能容纳整组，避免切换选项时反复排版。
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val titleStyle = MochiTheme.textStyles.body
    val optionStyle = MochiTheme.textStyles.footnote.copy(fontWeight = FontWeight.SemiBold)
    val cardWidth = LocalSettingsCardWidth.current
    val controlModifier = with(LocalDensity.current) {
        // MochiListRow 两侧各有一份行边距，标题和行尾控件之间还要留 16dp。
        val titleWidth = visible.maxOf { measurer.measure(it.label, titleStyle).size.width }
        val reserved = MochiListDefaults.RowPadding.roundToPx() * 2 + 16.dp.roundToPx() + titleWidth
        val limit = (cardWidth.roundToPx() - reserved).coerceAtLeast(0)
        if (visible.size == 1) {
            // 单行仍由控件按自身内容定宽。
            Modifier.widthIn(max = limit.toDp())
        } else {
            // 与 MochiSegmentedControl 一致，每段等宽，用最长文字加左右内边距，
            // 再给整条轨道两端各留 2dp。按选中时的字重预留，切换选项时宽度不跳。
            val padding = behavior.segmentPadding.roundToPx() * 2
            val widest = visible.maxOf { row ->
                val textWidth = row.options.maxOf { measurer.measure(it.first, optionStyle).size.width }
                (textWidth + padding) * row.options.size + 2.dp.roundToPx() * 2
            }
            Modifier.width(minOf(widest, limit).toDp())
        }
    }

    visible.forEach { row ->
        val labels = remember(row.options) { row.options.map { it.first }.toImmutableList() }
        MochiListRow(
            title = row.label,
            subtitle = row.subtitle,
            enabled = row.enabled,
            trailing = {
                MochiSegmentedControl(
                    selectedIndex = row.selectedIndex,
                    onSelect = row::select,
                    items = labels,
                    // 控件有独立的点击处理，置灰时也要一起禁用。
                    enabled = row.enabled,
                    modifier = controlModifier,
                    behavior = behavior,
                )
            },
        )
    }
}
