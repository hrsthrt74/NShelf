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

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.data.AppIcon
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * 设置 → 个性化里的「应用图标」色卡。
 *
 * 单独一个文件：它是一整套自洽的组件（滚动色卡 + 选中环 + 深浅切换），还带一组
 * 互相绑定的尺寸常量，混在页面文件里会把「这页怎么排」淹掉。
 *
 * 图标本体怎么画（[AppIconFace]）也放在这里：关于页顶部那颗图标和色卡里的是同一个东西，
 * 只能有一份画法，否则两处一旦改漏就会长得不一样。
 */

/**
 * 图标切换深浅时的过渡时长（毫秒）。
 *
 * 矢量的颜色插值（animateColorAsState）和位图的交叉淡化（Crossfade）必须用同一个值，
 * 否则一个先到位、一个还在淡，看着就是不同步。
 * 觉得快了慢了只改这里一处，两边一起变。
 */
private const val IconFadeMillis = 240

/**
 * 图标色卡这一组尺寸，集中放一起方便整体缩放。
 *
 * 尺寸关系：外框 = 图标 + 8dp（上下左右各 4dp 呼吸位），槽位宽度 = 外框 + 8dp（触摸留白）。
 *
 * 圆角必须**同心**：外环半径 = 内圆角 × 选中缩放 + 两者间距。选中时图标缩到
 * [IconSelectedScale]，缝会变宽，所以要按「选中态」算，而不是静止态：
 *   13 × 0.9 + (56 − 48 × 0.9) / 2 = 11.7 + 6.4 ≈ 18
 * 环也只在选中时才可见，按选中态算才对得上。改任何一个尺寸都要重算这条。
 */
private val IconSlotWidth = 64.dp
private val IconRingSize = 56.dp
private val IconSize = 48.dp
private val IconShapeRadius = 13.dp
private val IconRingRadius = 18.dp

/** 选中时图标缩到原来的多少，留出缝让外环透出来 */
private const val IconSelectedScale = 0.9f

/**
 * 应用图标：横向滚动的色卡 + 上方的深浅切换。
 *
 * 结构是「默认」永远钉在最前面，它不参与深浅切换（红底白图只有一套）；
 * 后面用一条竖线隔开五个色相，最后是多姿。所以一屏最多看到 7 个，不会把卡片撑爆。
 *
 * 图标本体交给 [AppIconFace] 画（关于页用的也是它），这里只多套一层选中环和下面的名字。
 * 加一套新图标不用动这个文件 —— 只要在 [AppIcon] 里补一行。
 */
@Composable
internal fun IconSection(current: AppIcon, onSelect: (AppIcon) -> Unit) {
    // 初次进入按「当前用的那套」决定展开哪一组；之后完全交给用户点分段控件。
    // rememberSaveable 是为了转屏、进后台回来时别跳回浅色。
    var dark by rememberSaveable { mutableStateOf(current.isDark) }
    val scroll = rememberScrollState()

    // 两组按同一顺序声明（都是蓝橙绿红青），所以下标能直接配对。
    // 用「固定槽位 + 换参数」而不是让 filter 结果自己变，切换深浅时同一个位置的色卡
    // 才能原地做颜色过渡；否则 Compose 会认为整块内容都换了，直接重建，动画就没了。
    val lightGroup = remember {
        AppIcon.entries.filter { !it.isDark && it.fgArgb != null && it != AppIcon.Default }
    }
    val darkGroup = remember { AppIcon.entries.filter { it.isDark && it.fgArgb != null } }

    SettingsSection(
        title = "应用图标",
//        footer = "切换后桌面上的图标会先消失一下再出现，这是系统重新绑定启动入口的正常过程，" +
//            "不是出错。少数第三方桌面有图标缓存，可能要等几秒或者重启桌面才刷新。",
    ) {
        Column(
            // 下边距比上边距小一档：色卡下面那行文字本身带行高，上下留一样厚会显得空
            modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MochiSegmentedControl(
                selectedIndex = if (dark) 1 else 0,
                onSelect = { dark = it == 1 },
                items = remember { listOf("浅色", "深色").toImmutableList() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                // 和设置页其它分段控件一样的高度
                behavior = MochiSegmentedDefaults.behavior(height = 32.dp, segmentPadding = 12.dp),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // 横向滚动的两端渐隐，强度跟着滚动位置走：滚到头那一边就是实的。
                    // 渐隐长度取 16dp 和下面的左右内边距一致，滚到尽头时图标刚好贴着卡片边，
                    // 不会被吃掉半截。
                    .mochiScrollFadeMask(scroll, extent = 16.dp, vertical = false),
            ) {
                Row(
                    // 注意不能在这里加 fillMaxWidth：horizontalScroll 之后宽度约束是无限的，
                    // 再约束成父宽会让滚动失效
                    modifier = Modifier
                        .horizontalScroll(scroll)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    // 顶部对齐：色卡下面还有文字标签，居中对齐会把中间那条竖线压低半截
                    verticalAlignment = Alignment.Top,
                ) {
                    // 默认图标不分组，固定打头
                    IconSwatch(
                        icon = AppIcon.Default,
                        selected = current == AppIcon.Default,
                        onClick = { onSelect(AppIcon.Default) },
                    )

                    IconDivider()

                    // 五个色相：浅色组白底 + 原色，深色组黑底 + 亮一档的色板
                    lightGroup.forEachIndexed { index, lightIcon ->
                        val icon = if (dark) darkGroup[index] else lightIcon
                        IconSwatch(
                            icon = icon,
                            selected = icon == current,
                            onClick = { onSelect(icon) },
                        )
                    }

                    // 多彩跟着深浅走：浅色配白底那张，深色配黑底那张
                    val colorful = if (dark) AppIcon.ColorfulDark else AppIcon.Colorful
                    IconSwatch(
                        icon = colorful,
                        selected = current == colorful,
                        onClick = { onSelect(colorful) },
                    )
                }
            }
        }
    }
}

/**
 * 色卡之间的竖线，用来把「默认」和后面那组分开。
 *
 * 高度跟选中环外框一致（[IconRingSize]），顶端用 4dp padding 抵消色卡的垂直留白，
 * 这样线和色块是齐头齐尾的，不会像一根短了一截的虚线。
 */
@Composable
private fun IconDivider() {
    val ink = MochiTheme.colorScheme.onSurface
    Box(
        Modifier
            .padding(start = 6.dp, end = 6.dp, top = 4.dp)
            .width(1.5.dp)
            .height(IconRingSize)
            .clip(MochiRoundedRectangle(1.dp))
            .background(ink.copy(alpha = 0.16f)),
    )
}

/**
 * 单个图标预览。
 *
 * 交互完全照 [ui.feice.mochi.picker.MochiSeedSwatch] 来的，三件事缺一不可：
 * 1. [mochiPressDeform] 做按压形变（轻微缩小 + 跟手），替代 Material 涟漪
 * 2. `indication = null` 关掉水波纹——默认涟漪在深色卡片上会渲染成一块黑框，
 *    而 mochi 的色块一律用形变反馈
 * 3. 选中不是加一圈固定描边，而是让色块**缩小留出缝**、外环淡入，
 *    由 spring 驱动，所以按下去有轻微回弹
 *
 * 圆角用 [MochiRoundedRectangle]（Kyant0/Capsule 的 G2 连续曲率），不是 `RoundedCornerShape`：
 * 后者是普通圆弧，摆在 mochi 的其它控件旁边一眼就能看出曲率不一样。
 */
@Composable
private fun IconSwatch(icon: AppIcon, selected: Boolean, onClick: () -> Unit) {
    // 卡片里的正文色，明暗主题都跟着走，不用自己判断深色浅色
    val ink = MochiTheme.colorScheme.onSurface
    // 选中环用主题主色，和 MochiSeedSwatch 一致
    val ring = MochiTheme.colorScheme.primary

    // 切换深浅时，同一个槽位的 icon 从 WhiteXxx 换成 BlackXxx，
    // 背景和前景各自插值，看起来就是「白底沉成黑底、图形同时提亮」，而不是硬切。
    //
    // 时长和缓动写死成常量，和下面位图的 Crossfade 共用同一套参数。
    // 之前两套各用默认值（spring vs tween 300ms），颜色先到位、位图后到位，
    // 切换时肉眼能看出来「慢半拍」。
    val bg by animateColorAsState(
        targetValue = Color(icon.bgArgb),
        animationSpec = tween(durationMillis = IconFadeMillis, easing = FastOutSlowInEasing),
        label = "iconBg",
    )
    val fg by animateColorAsState(
        targetValue = Color(icon.fgArgb ?: 0xFFFFFFFF),
        animationSpec = tween(durationMillis = IconFadeMillis, easing = FastOutSlowInEasing),
        label = "iconFg",
    )

    // 选中进度：0 = 未选中，1 = 选中。和 MochiSeedSwatch 用同一个 spring，
    // 阻尼比 0.6 会过冲一点点，按下去有回弹感。
    val sel by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
        label = "iconSel",
    )

    val interaction = remember { MutableInteractionSource() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        // 固定宽度，横向滚动时每个色卡的间距才均匀；也防止下面文字长短不一把宽度撑变
        modifier = Modifier
            .width(IconSlotWidth)
            .mochiPressDeform()
            .clickable(
                interactionSource = interaction,
                // 关掉涟漪：默认的水波纹在深色卡片上就是一块黑框
                indication = null,
                onClick = onClick,
            )
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = "应用图标 ${icon.label}"
            }
            .padding(vertical = 4.dp, horizontal = 4.dp),
    ) {
        Box(
            modifier = Modifier.size(IconRingSize),
            contentAlignment = Alignment.Center,
        ) {
            // 外环：随 sel 淡入，画在色块外面一圈，和色块之间留出缝
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 2.5.dp,
                        color = ring.copy(alpha = sel.coerceIn(0f, 1f)),
                        shape = MochiRoundedRectangle(IconRingRadius),
                    ),
            )
            // 图标本体：底色 + 图形，和关于页顶部那颗是同一份画法（[AppIconFace]）。
            // 选中的时候色块缩一点，让外环和它之间露出缝。
            // 用 scale 而不是改 size：只走图层，不触发布局，动画期间不抖。
            // 缩放量走 [IconSelectedScale]，和外环圆角那条公式是绑定的，改一个要改两个。
            AppIconFace(
                icon = icon,
                modifier = Modifier
                    .size(IconSize)
                    .scale(1f + (IconSelectedScale - 1f) * sel),
                corner = IconShapeRadius,
                bg = bg,
                fg = fg,
                // 未选中时给一圈很淡的边：白底图标放在浅色卡片上本来就没边界，
                // 不描一下会糊成一片。选中时不画，避免和外环叠成双层框
                outline = if (selected) null else ink.copy(alpha = 0.12f),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = icon.label,
            style = MochiTheme.textStyles.footnote,
            color = ink.copy(alpha = if (selected) 1f else 0.55f),
        )
    }
}

/**
 * 应用图标的样子：圆角底色 + 居中放的图形。不带选中环、不带名字。
 *
 * 两个地方用它，而且是**故意共用**的：
 * - 「个性化」里的色卡（[IconSwatch]）——用户在这里选图标
 * - 「关于」页顶部——用户在这里确认「我现在用的是这个」
 * 两处必须长得一模一样，所以缩图比例、位图淡入淡出这些细节只能在这里写一次。
 *
 * 画的仍然是**假预览**，不是真去加载 adaptive-icon：`AdaptiveIconDrawable` 是运行时对象，
 * `painterResource` 解析不了 `<adaptive-icon>` 这种 XML，硬加载会抛异常。
 * 所以用「背景色块 + 前景 vector」自己拼：任何尺寸都清晰，加一套新图标也不用准备预览图。
 * 唯一的例外是多彩：它是位图（渐变画不出来），只能直接铺图。
 *
 * @param corner 圆角，由调用方按自己的尺寸给（曲率要跟着边长走，见 [IconShapeRadius] 那条注释）
 * @param bg 底色。传动画值进来时，换图标会自己做颜色过渡
 * @param fg 图形色。[AppIcon.Colorful] / [AppIcon.ColorfulDark] 是位图，用不到它
 * @param outline 未选中时那圈很淡的描边色，null 表示不画
 */
@Composable
internal fun AppIconFace(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    corner: Dp = IconShapeRadius,
    bg: Color = Color(icon.bgArgb),
    fg: Color = Color(icon.fgArgb ?: 0xFFFFFFFF),
    outline: Color? = null,
) {
    // 圆角用 [MochiRoundedRectangle]（Kyant0/Capsule 的 G2 连续曲率），不是 `RoundedCornerShape`：
    // 后者是普通圆弧，摆在 mochi 的其它控件旁边一眼就能看出曲率不一样
    val shape = MochiRoundedRectangle(corner)

    Box(
        // 顺序不能换：先裁形状，再铺底色，最后描边（描边要压在底色上面才看得见）
        modifier = modifier
            .clip(shape)
            .background(bg)
            .then(if (outline == null) Modifier else Modifier.border(1.dp, outline, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (icon.fgArgb == null) {
            // 多彩是整张位图，没法用 tint 上色，所以让白底版和黑底版互相淡入淡出。
            // 两张图都是不透明铺满的，交叉淡化时背景看起来就是白→黑的渐变。
            //
            // scale(1.5f) 不能省：位图里图形同样只占画布 43.7%，跟矢量一样要放大到 65%
            // 才和别的图标等大；放大的那部分是把白底/黑底撑出边界，反正外面有 clip 裁着，
            // 露出来的正好是色块本身。
            Crossfade(
                targetState = icon,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.5f),
                // 和调用方的 animateColorAsState 用同一套时长 + 缓动，两条动画才会同时起步、
                // 同时收尾。Crossfade 默认是 300ms 线性，比颜色那路慢，不同步很明显。
                animationSpec = tween(durationMillis = IconFadeMillis, easing = FastOutSlowInEasing),
                label = "iconBitmap",
            ) { target ->
                Image(
                    painter = painterResource(bitmapRes(target)),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        } else {
            // 所有单色前景共用 ic_fg_white 这一份白色图形，颜色交给 tint 给。
            // 好处是同一槽位换色时 tint 能连续插值；若每色一个 drawable，
            // 换的时候是整张图替换，只能硬切，做不出渐变。
            Image(
                painter = painterResource(R.drawable.ic_fg_white),
                contentDescription = null,
                // vector 里的图形只占画布 43.7%，而桌面上看到的是「图形 47dp / 可见区 72dp」≈ 65%，
                // 所以这里乘 1.5 让预览占比和真实图标一致，不然预览会显得比桌面上的小
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.5f),
                colorFilter = ColorFilter.tint(fg),
            )
        }
    }
}

/** 多彩那两套的位图来源。黑底版是单独导的一张图，不是同一张染色的。 */
private fun bitmapRes(icon: AppIcon): Int = when (icon) {
    AppIcon.ColorfulDark -> R.mipmap.ic_fg_colorful_dark
    else -> R.mipmap.ic_fg_colorful
}
