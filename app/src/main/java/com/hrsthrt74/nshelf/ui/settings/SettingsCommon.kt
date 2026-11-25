package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
 * 通用 / 个性化 / 关于三页都要用同一套分组容器和行尾控件，所以统一放这里：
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

/** 卡片宽度：分段控件要按它算行尾可用宽度。 */
internal val LocalSettingsCardWidth = staticCompositionLocalOf { Dp.Unspecified }

/** 行尾分段控件。值相等就算选中，所以直接传枚举。 */
@Composable
internal fun <T> SettingToggles(
    label: String,
    options: List<Pair<String, T>>,
    value: T,
    onChange: (T) -> Unit,
    /** 行下方的补充说明。null = 单行高度（标题自己就能说清时不用它） */
    subtitle: String? = null,
) {
    val labels = remember(options) { options.map { it.first }.toImmutableList() }
    val cardWidth = LocalSettingsCardWidth.current
    val maxWidth = cardWidth.takeIf { it != Dp.Unspecified }?.let { settingsControlWidth(label, it) }
    MochiListRow(
        title = label,
        subtitle = subtitle,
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
