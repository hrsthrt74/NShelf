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

package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.AppAppearance
import com.hrsthrt74.nshelf.data.AppIcon
import com.hrsthrt74.nshelf.data.AppSettings
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.picker.MochiSeedPalette
import ui.feice.mochi.picker.MochiSeedPaletteDefaults
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiHdr
import ui.feice.mochi.theme.PaletteStyle

/**
 * 设置 → 个性化页：配色、应用图标、实验性。
 *
 * 图标色卡那一大坨单独放在 SettingsIconSection.kt 里（它自成一个组件，还带一套尺寸公式），
 * 这里只管「这一页怎么排」和配色 / 实验性两块。
 */

/**
 * 个性化：所有「改样子」的设置。
 *
 * 三组都会当场给反馈（色板、图标预览、HDR 高光），所以挨在一起：调完不用翻页就能对比。
 */
@Composable
internal fun AppearancePage(
    settings: AppSettings,
    currentIcon: AppIcon,
    onAppearance: (AppAppearance) -> Unit,
    onColorSchemeMode: (ColorSchemeMode) -> Unit,
    onPaletteStyle: (PaletteStyle) -> Unit,
    onKeyColor: (Color) -> Unit,
    onHdrHighlight: (Boolean) -> Unit,
    onAppIcon: (AppIcon) -> Unit,
) {
    SettingsPageColumn {
        ColorSection(settings, onAppearance, onColorSchemeMode, onPaletteStyle, onKeyColor)
        IconSection(currentIcon, onAppIcon)
        ExperimentalSection(settings, onHdrHighlight)
    }
}

/**
 * 配色：整体外观 + 深浅 / 算法 + 主题色（跟随壁纸、种子色板）。
 *
 * 「外观」放最上面：它决定了下面这些配色项还生不生效 —— iOS 外观用的是系统语义色，
 * 种子色和算法在它下面不起作用，所以选中 iOS 时那两项直接不显示（而不是留个点了没反应的控件）。
 *
 * mochi 原本把「从壁纸取色」和「深浅」塞在同一个四选一里，选「浅」就意味着不取色，
 * 两件事互相顶掉，所以这里拆成两个开关。
 *
 * 配置和主题色同属一件事，合成一个分组，但**分两张卡片**：上面是模式类的选择，
 * 下面是主题色，色板变高变矮也不会把上面那张卡片一起撑长。
 */
@Composable
private fun ColorSection(
    settings: AppSettings,
    onAppearance: (AppAppearance) -> Unit,
    onColorSchemeMode: (ColorSchemeMode) -> Unit,
    onPaletteStyle: (PaletteStyle) -> Unit,
    onKeyColor: (Color) -> Unit,
) {
    val mode = settings.colorSchemeMode
    // iOS 外观下自定义主题色不起作用（配色来自 iOS 系统语义色），相关控件整块隐藏
    val isIos = settings.appearance == AppAppearance.Ios
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth
        // 分段控件的最大宽度要按卡片宽度算（标题 + 控件不能挤没），用 Local 传下去
        CompositionLocalProvider(LocalSettingsCardWidth provides cardWidth) {
            Column(Modifier.fillMaxWidth()) {
                MochiListSectionHeader("配色")
                // 同一分组里的两张卡片，间距比分组之间小一档
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MochiListCard {
                        // 外观：只留 Mochi / iOS 两套，布局和动效完全一样，换的是配色
                        SettingToggles(
                            label = "外观",
                            options = listOf(
                                "Mochi" to AppAppearance.Mochi,
                                "iOS" to AppAppearance.Ios,
                            ),
                            value = settings.appearance,
                            onChange = onAppearance,
                        )
                        SettingToggles(
                            label = "模式",
                            options = listOf(
                                "系统" to ColorSchemeMode.System,
                                "浅" to ColorSchemeMode.Light,
                                "深" to ColorSchemeMode.Dark,
                            ),
                            // 取色开关在下面那张卡片里，这条只管明暗那一维
                            value = mode.luminance,
                            onChange = { onColorSchemeMode(it.withMonet(mode.monet)) },
                        )
                        // 算法只影响 Mochi 自己的种子色配色，iOS 外观下没有意义
                        if (!isIos) {
                            SettingToggles(
                                label = "算法",
                                options = listOf(
                                    "Tonal" to PaletteStyle.TonalSpot,
                                    // Expressive 生成的配色太花，先不给选项（库还在，想恢复把这一行注释放开就行）
                                    // "Expressive" to PaletteStyle.Expressive,
                                    "Vibrant" to PaletteStyle.Vibrant,
                                ),
                                value = settings.paletteStyle,
                                onChange = onPaletteStyle,
                            )
                        }
                    }
                    // 取色和色板同理：iOS 外观的配色来自系统，这两项不生效，整张卡片不画
                    if (!isIos) {
                        MochiListCard {
                            MochiListRow(
                                title = "跟随壁纸",
                                trailing = {
                                    MochiSwitch(
                                        checked = mode.monet,
                                        onCheckedChange = { on -> onColorSchemeMode(mode.withMonet(on)) },
                                    )
                                },
                            )
                            // 取色开着时种子色由系统给，色板挑了也看不见，干脆不显示
                            if (!mode.monet) {
                                Box(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                                    MochiSeedPalette(
                                        selected = settings.keyColor?.let(::Color),
                                        onSelect = onKeyColor,
                                        seeds = SeedColors,
                                        style = settings.paletteStyle,
                                        swatchSize = 38.dp  // 为了显示两行且不出现bug（？）
                                    )
                                }
                            }
                        }
                    }
                }
                MochiListSectionFooter(
                    when {
                        isIos -> "iOS 外观使用 iOS 系统配色，自定义主题色不生效。"
                        mode.monet -> "已启用 Monet 取色。关闭「跟随壁纸」以自定义配色。"
                        else -> "自定义主题色。"
                    },
                )
            }
        }
    }
}

/**
 * 主题色板里的种子色。
 *
 * mochi 默认给 10 颗，加上最后一颗「自定义」的彩虹球是 11 个——在 6 列的宽度下差一个才摆满两行。
 * 这里补一颗偏红的（夹在橙和品红之间，跟现有的都不撞），共 12 个，两行刚好齐。
 */
private val SeedColors = (MochiSeedPaletteDefaults.Seeds + Color(0xFFB2454F)).toImmutableList()

/** 这个模式是不是从壁纸取色。 */
private val ColorSchemeMode.monet: Boolean
    get() = this == ColorSchemeMode.MonetSystem || this == ColorSchemeMode.MonetLight || this == ColorSchemeMode.MonetDark

/** 只留明暗那一维（跟随系统 / 浅 / 深），丢掉「取不取色」。 */
private val ColorSchemeMode.luminance: ColorSchemeMode
    get() = when (this) {
        ColorSchemeMode.MonetSystem -> ColorSchemeMode.System
        ColorSchemeMode.MonetLight -> ColorSchemeMode.Light
        ColorSchemeMode.MonetDark -> ColorSchemeMode.Dark
        else -> this
    }

/** 换上新的取色开关状态，明暗不动。 */
private fun ColorSchemeMode.withMonet(monet: Boolean): ColorSchemeMode = when (luminance) {
    ColorSchemeMode.Light -> if (monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
    ColorSchemeMode.Dark -> if (monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
    else -> if (monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
}

/**
 * 实验性里可能出现的开关。以后加新实验项：往枚举里加一个值，
 * 再在 [available] 和 [ExperimentalSection] 的 when 里各补一行——两边是穷尽匹配，漏了编译不过。
 */
private enum class ExperimentalItem(val title: String) {
    HdrHighlight("HDR 高光");

    /**
     * 这台设备能不能用这一项。
     *
     * 不支持的项目**根本不列出来**，而不是给一个灰开关：灰开关看着像坏了，
     * 用户还会一直找「怎么才能打开」，不如让它不存在。
     */
    val available: Boolean
        get() = when (this) {
            // 系统和屏幕支不支持 HDR 界面，由 mochi 在主题开起来时探到；这里读的是同一份状态
            HdrHighlight -> MochiHdr.supported
        }
}

/**
 * 实验性：只列当前设备上能用的项。
 *
 * 一项都没有就**整节不画**（标题、卡片、脚注统统不出现），不会剩下一个空标题或者一张灰卡片。
 * 好处是以后往里加实验项时，老设备上这一项自动消失、整节没东西时自动整节消失，
 * 不用在别处再补「要不要显示」的判断。
 */
@Composable
private fun ExperimentalSection(settings: AppSettings, onHdrHighlight: (Boolean) -> Unit) {
    val available = ExperimentalItem.entries.filter { it.available }
    if (available.isEmpty()) return

    SettingsSection(
        title = "实验性",
        // 说明跟它自己那一项走：HDR 不在列表里，这句「可能增加耗电」就不出现
        footer = if (ExperimentalItem.HdrHighlight in available) {
            "为按压高光等效果添加 HDR。可能增加耗电。"
        } else {
            null
        },
    ) {
        available.forEach { item ->
            when (item) {
                ExperimentalItem.HdrHighlight -> MochiListRow(
                    title = item.title,
                    // 能进到这个列表就说明设备支持，开关不用再置灰
                    trailing = {
                        MochiSwitch(
                            checked = settings.hdrHighlight,
                            onCheckedChange = onHdrHighlight,
                        )
                    },
                )
            }
        }
    }
}
