package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.AppSettings
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.picker.MochiSeedPalette
import ui.feice.mochi.picker.MochiSeedPaletteDefaults
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiHdr
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.PaletteStyle

/**
 * 设置面板。
 *
 * 结构照搬 mochi demo 的「主题」页：分组卡片（[MochiListSection]）+ 卡片外的小标题和说明，
 * 一行里的多选是分段控件，单个开关是 [MochiSwitch]。只抄了跟这个 app 有关的部分
 * （配色 / 实验性 / 其它），液态玻璃、多套主题这些没搬：那需要额外的
 * mochi-ios、mochi-nothing 依赖，这里用不上。
 *
 * 面板本身是全屏 sheet（只有 Large 一档），不是半屏：设置要一屏一屏地读，半屏会一直要你往上拉。
 */
@Composable
fun SettingsSheet(
    sheet: MochiSheetState,
    settings: AppSettings,
    onColorSchemeMode: (ColorSchemeMode) -> Unit,
    onKeyColor: (Color) -> Unit,
    onPaletteStyle: (PaletteStyle) -> Unit,
    onHdrHighlight: (Boolean) -> Unit,
    onVpnHintDismissed: (Boolean) -> Unit,
) {
    MochiSheet(sheet) {
        MochiSheetHeader(
            title = "设置",
            navigationIcon = {
                MochiBarIconButton(onClick = { sheet.hide() }) {
                    MochiIonicon("close", contentDescription = "关闭")
                }
            },
        )
        // 这里没用 MochiSheetContent：它内部自己 remember 一个 ScrollState，外面拿不到，
        // 上下渐变就没办法跟着滚动位置走。自己滚一个，才能用 mochiScrollFadeMask：
        // 还能往下滚时底边渐隐、滚到底变实，顶边同理。
        val scroll = rememberScrollState()
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // 渐隐的那一层要包在滚动容器外面，遮的是「这个视口画出来的东西」
                .mochiScrollFadeMask(scroll),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    // 左右比面板内缩一点，和列表卡片在页面上的边距一致
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing),
            ) {
                ColorSection(settings, onColorSchemeMode, onPaletteStyle, onKeyColor)
                ExperimentalSection(settings, onHdrHighlight)
                OtherSection(settings, onVpnHintDismissed)
            }
        }
    }
}

/**
 * 配色：深浅 / 算法 + 主题色（跟随壁纸、种子色板）。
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
    onColorSchemeMode: (ColorSchemeMode) -> Unit,
    onPaletteStyle: (PaletteStyle) -> Unit,
    onKeyColor: (Color) -> Unit,
) {
    val mode = settings.colorSchemeMode
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth
        // 分段控件的最大宽度要按卡片宽度算（标题 + 控件不能挤没），用 Local 传下去
        CompositionLocalProvider(LocalSettingsCardWidth provides cardWidth) {
            Column(Modifier.fillMaxWidth()) {
                MochiListSectionHeader("配色")
                // 同一分组里的两张卡片，间距比分组之间小一档
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MochiListCard {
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
                MochiListSectionFooter(
                    if (mode.monet) {
                        "已启用 Monet 取色。关闭「跟随壁纸」以自定义配色。"
                    } else {
                        "自定义主题色。"
                    },
                )
            }
        }
    }
}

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

/** 实验性：HDR 高光。不支持 HDR 的设备上开关置灰，说明写在卡片下面。 */
@Composable
private fun ExperimentalSection(settings: AppSettings, onHdrHighlight: (Boolean) -> Unit) {
    // 系统和屏幕支不支持 HDR 界面，由 mochi 在主题开起来时探到；不支持时这里同步会重组
    val supported = MochiHdr.supported
    SettingsSection(
        title = "实验性",
        footer = if (supported) {
            "为按压高光等效果添加 HDR。可能增加耗电。"
        } else {
            "HDR 高光需要 Android 14 以上和支持 HDR 的屏幕，这台设备上不可用。"
        },
    ) {
        MochiListRow(
            title = "HDR 高光",
            trailing = {
                MochiSwitch(
                    checked = settings.hdrHighlight && supported,
                    onCheckedChange = onHdrHighlight,
                    enabled = supported,
                )
            },
            enabled = supported,
        )
    }
}

/** 其它：VPN 提醒开关 + 版本号。 */
@Composable
private fun OtherSection(settings: AppSettings, onVpnHintDismissed: (Boolean) -> Unit) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }

    SettingsSection("其它") {
        MochiListRow(
            title = "VPN 提醒",
            subtitle = "扫到 VPN 开着时先提醒一次，不会拦住扫码",
            trailing = {
                // 开关表示「还会提醒」，所以存的是它的反
                MochiSwitch(
                    checked = !settings.vpnHintDismissed,
                    onCheckedChange = { onVpnHintDismissed(!it) },
                )
            },
        )
        MochiListRow(title = "版本", value = version.ifEmpty { "—" })
    }
}

/**
 * 分组：卡片 + 小标题 + 卡片外的说明。用法和 mochi demo 的 DemoSettingsSection 一致，
 * 只是不需要再算卡片宽度，所以这里直接包一层 [MochiListSection]。
 */
@Composable
private fun SettingsSection(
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

/** 卡片宽度：分段控件要按它算行尾可用宽度。 */
private val LocalSettingsCardWidth = staticCompositionLocalOf { Dp.Unspecified }

/**
 * 主题色板里的种子色。
 *
 * mochi 默认给 10 颗，加上最后一颗「自定义」的彩虹球是 11 个——在 6 列的宽度下差一个才摆满两行。
 * 这里补一颗偏红的（夹在橙和品红之间，跟现有的都不撞），共 12 个，两行刚好齐。
 */
private val SeedColors = (MochiSeedPaletteDefaults.Seeds + Color(0xFFB2454F)).toImmutableList()

/** 行尾分段控件。值相等就算选中，所以直接传枚举。 */
@Composable
private fun <T> SettingToggles(
    label: String,
    options: List<Pair<String, T>>,
    value: T,
    onChange: (T) -> Unit,
) {
    val labels = remember(options) { options.map { it.first }.toImmutableList() }
    val cardWidth = LocalSettingsCardWidth.current
    val maxWidth = cardWidth.takeIf { it != Dp.Unspecified }?.let { settingsControlWidth(label, it) }
    MochiListRow(
        title = label,
        trailing = {
            MochiSegmentedControl(
                selectedIndex = options.indexOfFirst { it.second == value }.coerceAtLeast(0),
                onSelect = { onChange(options[it].second) },
                items = labels,
                modifier = if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier,
                // 设置行里的控件比默认矮一点，和 iOS 设置里的一致
                behavior = MochiSegmentedDefaults.behavior(height = 32.dp, segmentPadding = 12.dp),
            )
        },
    )
}

/** 给标题留出实际字宽，控件只能用剩下的宽度，不能把标题挤进圆角或挤没。 */
@Composable
private fun settingsControlWidth(label: String, cardWidth: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelWidth = with(density) { measurer.measure(label, MochiTheme.textStyles.body).size.width.toDp() }
    return (cardWidth - MochiListDefaults.TextRowPadding * 2 - labelWidth - 8.dp).coerceAtLeast(0.dp)
}
