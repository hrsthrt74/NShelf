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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.data.AppIcon
import com.hrsthrt74.nshelf.data.AppSettings
import com.hrsthrt74.nshelf.data.DOWNLOAD_THROTTLE_STEPS
import com.hrsthrt74.nshelf.data.DuplicateCleaner
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.picker.MochiSeedPalette
import ui.feice.mochi.picker.MochiSeedPaletteDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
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
    /** 当前正在用的桌面图标，由调用方从 PackageManager 读出来传进来 */
    currentIcon: AppIcon,
    onColorSchemeMode: (ColorSchemeMode) -> Unit,
    onKeyColor: (Color) -> Unit,
    onPaletteStyle: (PaletteStyle) -> Unit,
    onHdrHighlight: (Boolean) -> Unit,
    onVpnHintDismissed: (Boolean) -> Unit,
    onAppIcon: (AppIcon) -> Unit,
    /** 「显示以前的图片」：打开时会去申请相册权限，真正写设置由调用方在拿到权限后做 */
    onShowHistoricalMedia: (Boolean) -> Unit,
    /** 下载限速（字节/秒），0 = 不限速。调试用。 */
    onDownloadThrottle: (Long) -> Unit,
    /**
     * 手动清一次 NShelf 目录里的重复文件，返回这次的结果。
     *
     * suspend：要查 MediaStore、逐条删，全在 IO 上跑；调用方（这里）负责在协程里等它。
     */
    onCleanDuplicates: suspend () -> DuplicateCleaner.Result,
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
                IconSection(currentIcon, onAppIcon)
                GallerySection(settings, onShowHistoricalMedia)
                ExperimentalSection(settings, onHdrHighlight)
                OtherSection(settings, onVpnHintDismissed)
                // 调试项放最后：平时不该被顺手拨到
                DebugSection(
                    throttle = settings.downloadThrottleBytesPerSecond,
                    onThrottleChange = onDownloadThrottle,
                    onCleanDuplicates = onCleanDuplicates,
                )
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
 * 这里画的是**假预览**，不是真的加载 adaptive-icon——`AdaptiveIconDrawable` 是 API 26 的
 * 运行时对象，`painterResource` 解析不了 `<adaptive-icon>` 这种 XML，硬加载会抛异常。
 * 所以预览用「背景色块 + 前景 vector」自己拼：好处是任何尺寸都清晰，
 * 加一套新图标也不用额外准备预览图，只要在 [AppIcon] 里补一行就行。
 *
 * 唯一的例外是多彩：它是位图（渐变画不出来），直接铺图。
 */
@Composable
private fun IconSection(current: AppIcon, onSelect: (AppIcon) -> Unit) {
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
    // 图标本体的圆角，和桌面上的 squircle 观感接近
    val iconShape = MochiRoundedRectangle(IconShapeRadius)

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
            Box(
                modifier = Modifier
                    .size(IconSize)
                    // 选中的时候色块缩一点，让外环和它之间露出缝。
                    // 用 scale 而不是改 size：只走图层，不触发布局，动画期间不抖。
                    // 缩放量走 [IconSelectedScale]，和外环圆角那条公式是绑定的，改一个要改两个。
                    .scale(1f + (IconSelectedScale - 1f) * sel)
                    .clip(iconShape)
                    .background(bg)
                    // 未选中时给一圈很淡的边：白底图标放在浅色卡片上本来就没边界，
                    // 不描一下会糊成一片。选中时不画，避免和外环叠成双层框
                    .then(
                        if (selected) Modifier
                        else Modifier.border(1.dp, ink.copy(alpha = 0.12f), iconShape),
                    ),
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
                        // 和上面 animateColorAsState 用同一套时长 + 缓动，两条动画才会同时起步、
                        // 同时收尾。Crossfade 默认是 300ms 线性，比 spring 慢，不同步很明显。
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
        Spacer(Modifier.height(6.dp))
        Text(
            text = icon.label,
            style = MochiTheme.textStyles.footnote,
            color = ink.copy(alpha = if (selected) 1f else 0.55f),
        )
    }
}

/** 多彩那两套的位图来源。黑底版是单独导的一张图，不是同一张染色的。 */
private fun bitmapRes(icon: AppIcon): Int = when (icon) {
    AppIcon.ColorfulDark -> R.mipmap.ic_fg_colorful_dark
    else -> R.mipmap.ic_fg_colorful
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

/**
 * 图库：把「以前保存的旧文件」也读进来。
 *
 * 这是整个设置页里唯一会**申请权限**的一项，所以单独占一个分组、说明写细一点：
 * 用户基本只在「重装完发现图库空了」的时候才会找过来，得让他一眼看懂发生了什么、
 * 以及为什么需要相册权限。
 *
 * 文案上没有用「导入」：这里不复制、不移动任何文件，只是把本来就在文件夹里的东西
 * 读出来显示。说「显示」才不会让人以为会多出一份副本。
 */
@Composable
private fun GallerySection(settings: AppSettings, onShowHistoricalMedia: (Boolean) -> Unit) {
    SettingsSection(
        title = "图库",
        footer = "重装应用后，以前保存的文件还留在 NShelf 文件夹里，但系统不再把它们算作" +
            "本应用的数据，所以图库会变空。打开这个开关并允许访问相册即可找回。",
    ) {
        MochiListRow(
            title = "显示以前的图片",
            subtitle = "连同 NShelf 文件夹里的旧文件一起显示",
            trailing = {
                MochiSwitch(
                    checked = settings.showHistoricalMedia,
                    onCheckedChange = onShowHistoricalMedia,
                )
            },
        )
    }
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
 * 调试：清理重复文件 + 下载限速。
 *
 * 限速：拨到哪一档就把 [com.hrsthrt74.nshelf.data.SwitchApi] 的下载速率压到那里，
 * 用来重现慢网下的进度条、取消、中断这些平时一闪而过的路径。最左是「不限速」，也就是默认行为。
 *
 * 拖动中只改本地状态、**松手才落盘**：滑块一秒要回调几十次，每次都写 DataStore 既费 IO，
 * 又会让 settings 流不停推新值、整页跟着重组（配色/图标那些分组也会跟着白算一遍）。
 *
 * 清理：保存时已经默认去重了，但**以前留下的账**还在 —— 早先版本重传同一张截图会存成
 * `xxx (1).jpg`、`xxx (2).jpg`。点这一行扫一遍目录，每组只留最新的一份，其余删掉。
 * 这是个动作而不是开关：不会常驻影响正常保存流程，也不需要记进设置里。
 */
@Composable
private fun DebugSection(
    throttle: Long,
    onThrottleChange: (Long) -> Unit,
    onCleanDuplicates: suspend () -> DuplicateCleaner.Result,
) {
    // 存的字节数换算成档位下标。读设置时已经过滤过非法值，这里还是兜一下，免得以后改档位炸在 UI 上
    val savedIndex = DOWNLOAD_THROTTLE_STEPS.indexOf(throttle).takeIf { it >= 0 } ?: 0
    // 以「已保存的档位」为 key：外面把值改了（比如以后从别处改），滑块位置也跟着对齐
    var index by remember(savedIndex) { mutableFloatStateOf(savedIndex.toFloat()) }
    val rounded = index.roundToInt().coerceIn(DOWNLOAD_THROTTLE_STEPS.indices)

    // 清理是 IO 活儿（查目录 + 逐条删），在页面自己的协程里跑，跑完把结果留在副标题上
    val scope = rememberCoroutineScope()
    // 进行中：行尾转圈、整行置灰 —— 删一条是一条，连点会重复扫、重复删
    var cleaning by remember { mutableStateOf(false) }
    // 上一次的结果常驻，省得用户点完只看到转圈消失、不知道到底删了几张
    var lastResult by remember { mutableStateOf<DuplicateCleaner.Result?>(null) }

    // 两张卡片：清理单独一张，说明才紧跟在它下面；限速另起一张，不与它共用脚注。
    // 合成一张时 footer 挂在整张卡片的最底下，说明会跑到限速滑块下面去。
    SettingsSection(
        title = "调试",
        footer = "清除可能的重复文件。被删除的文件会被移动到系统回收站。",
    ) {
        MochiListRow(
            title = "清理重复文件",
            // 行内不再放常驻说明（那段已经挪到卡片下面），副标题只在清完之后报告上一次的数字。
            // 没清过就是 null，这一行缩成单行高度，看着像一颗按钮。
            subtitle = lastResult?.let(::cleanResultText),
            onClick = {
                if (!cleaning) {
                    cleaning = true
                    scope.launch {
                        lastResult = onCleanDuplicates()
                        cleaning = false
                    }
                }
            },
            loading = cleaning,
            enabled = !cleaning,
            // 会删东西的行用警示色标题，和「退出登录」那种一样，避免手滑
            destructive = true,
        )
    }

    // 限速不再带标题：它和上面同属「调试」，中间隔一条卡片间隙就够了，不用把标题写两遍
    SettingsSection(title = null) {
        MochiListSliderRow(
            title = "下载限速",
            // 显示的是吸附后的档位，拖动时跟着走，不会出现「3.7 KB/s」这种拨不到的数
            valueText = formatThrottle(DOWNLOAD_THROTTLE_STEPS[rounded]),
            value = index,
            onValueChange = { index = it },
            valueRange = 0f..DOWNLOAD_THROTTLE_STEPS.lastIndex.toFloat(),
            // 刻度数 = 档位数 − 2：两端本身不算「两端之间」的刻度
            steps = DOWNLOAD_THROTTLE_STEPS.size - 2,
            onValueChangeFinished = {
                val settled = index.roundToInt().coerceIn(DOWNLOAD_THROTTLE_STEPS.indices)
                onThrottleChange(DOWNLOAD_THROTTLE_STEPS[settled])
            },
        )
    }
}

/**
 * 清理结果转成一行副标题。
 *
 * 三种情况分开说：
 * - 什么都没删 → 「没发现重复」比「已清理 0 项」更像话
 * - 有删不掉的 → 必须说清楚是权限/归属问题，不然用户会以为功能坏了
 * - 正常 → 就报个数
 */
private fun cleanResultText(result: DuplicateCleaner.Result): String = when {
    result.nothingToDo -> "没有发现重复文件"
    result.blocked > 0 ->
        "已清理 ${result.removed} 项，另有 ${result.blocked} 项不归本应用所有，需到相册里手动删除"
    else -> "已清理 ${result.removed} 项重复副本"
}

/** 限速档位转成人看的文字。 */
private fun formatThrottle(bytesPerSecond: Long): String = when {
    bytesPerSecond <= 0L -> "不限速"
    bytesPerSecond >= 1024 * 1024 -> "${bytesPerSecond / (1024 * 1024)} MB/s"
    else -> "${bytesPerSecond / 1024} KB/s"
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
