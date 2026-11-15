package com.hrsthrt74.nshelf.ui.gallery

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.hrsthrt74.nshelf.data.GalleryImageCache
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.decodeUri
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** 预览按这个上限解码；Switch 截图本来就只有 1280 宽。 */
private const val PREVIEW_TARGET_PX = 1600

/** 双击放大到的倍率。2.5 看清截图上的小字刚好够用，再大就开始糊。 */
private const val DOUBLE_TAP_ZOOM = 2.5f

/** 双指缩放的倍率上限（相对图片原始尺寸）。 */
private const val MAX_ZOOM = 4f

/** 分享面板收起时估算的高度：量出真实高度之前先用它，够大就行（只要别露头）。 */
private val SHARE_PANEL_ESTIMATE_HEIGHT = 260.dp

@Composable
fun PreviewPage(
    items: List<GalleryItem>,
    startIndex: Int,
    /** 翻到另一张时告诉外面：当前是哪张（返回时缩回它那一格） */
    onCurrentUriChange: (String) -> Unit = {},
) {
    if (items.isEmpty()) return

    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex)) { items.size }

    // 翻页就把「返回要缩回哪一格」换成当前这张。currentPage 是跨过中点就变，
    // 正好和用户「已经在看这一张」的感觉对得上
    val currentPage = pagerState.currentPage
    LaunchedEffect(currentPage) {
        items.getOrNull(currentPage)?.let { onCurrentUriChange(it.uri.toString()) }
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 面板高度由内容决定（一级和二级菜单条目数不同），量出来再回填。
    // 收起动画、手势换算、图片上推量都用这个值，所以一开始先给个偏大的估算
    var panelPx by remember {
        mutableFloatStateOf(with(density) { SHARE_PANEL_ESTIMATE_HEIGHT.toPx() })
    }

    // 分享面板的展开进度：0 = 完全收起，1 = 完全展开。手指拖动时直接改它，松手再吸附
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    // 面板基本展开后才接管点击：那一下「点图片」是用来关面板的，不该再传给 pager
    val panelOpen by remember { derivedStateOf { progress > 0.95f } }

    fun settleTo(target: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                animationSpec = spring<Float>(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) { v, _ ->
                progress = v
            }
        }
    }

    // 面板开着时按返回先收面板，不退出预览
    BackHandler(enabled = panelOpen) { settleTo(0f) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MochiDefaults.groupedBackground())
            // 上滑开面板、下滑收面板。挂在最外层：图片没放大时 Telephoto 不吃纵向拖动，
            // pager 只管横向，所以纵向事件能一路传到这里；放大后拖动图片时 Telephoto 会消费掉，
            // 下面的「已消费就放弃」保证不会误开面板
            .pointerInput(panelPx) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    settleJob?.cancel()
                    val start = progress
                    // 从「已经打开」的状态出发时，只有往下拖才收；否则往上拖才开。
                    // 这样在面板边缘继续同方向拖也不会突然反向
                    val opening = start < 0.5f
                    var dy = 0f
                    var claimed = false

                    do {
                        val event = awaitPointerEvent()
                        if (!claimed) {
                            // 图片正在缩放/拖图，或者 pager 正在翻页：这一下不属于面板
                            if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                            dy += event.calculatePan().y
                            val trigger = if (opening) dy < -slop else dy > slop
                            if (trigger) {
                                claimed = true
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (claimed) {
                            dy += event.calculatePan().y
                            event.changes.forEach { it.consume() }
                            progress = (start - dy / panelPx).coerceIn(0f, 1f)
                        }
                    } while (event.changes.any { it.pressed })

                    if (!claimed) return@awaitEachGesture
                    // 松手吸附：往上甩时过 30% 就展开，往下甩时要过 70% 才留着，收手不用那么费劲
                    val shouldOpen = if (dy < 0f) progress > 0.3f else progress > 0.7f
                    settleTo(if (shouldOpen) 1f else 0f)
                }
            },
    ) {
        // ---------- 图片区 ----------
        // 面板升起时把图片整体上推（上推半个面板高，视觉上像被面板托起来），尺寸不变；
        // 全在绘制层里读进度，拖动时不会重组
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    translationY = -panelPx * progress * 0.5f
                },
        ) {
            HorizontalPager(
                state = pagerState,
                // 内容在**整屏**里竖直居中，不给标题栏留边。
                // 之前是 padding(top = 标题栏高度) 再居中，等于把图片往下推了小半屏：
                // 静止时图看着偏下，转场时更像从容器偏下的位置冒出来（格子在图库第一行时尤其明显）。
                // 标题栏本来就浮在最上层，横图只有半屏高，压不到它
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (item.isVideo) {
                        VideoFallback(item)
                    } else {
                        LocalImage(
                            item = item,
                            modifier = Modifier.fillMaxSize(),
                            // 被翻走的一瞬间把缩放还原，翻回来是正常大小
                            isActive = page == pagerState.currentPage,
                        )
                    }
                }
            }
        }

        // 面板展开后，点画面上任意位置收面板（透明层，放在标题栏下面，返回按钮照常能点）
        if (panelOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { settleTo(0f) },
            )
        }

        MochiTitleBar(
            title = "${pagerState.currentPage + 1} / ${items.size}",
            subtitle = items[pagerState.currentPage].displayName,
            navigationIcon = { MochiBackButton(history = { "图库" }) },
            backgroundProgress = { 1f },
        )

        // ---------- 分享面板 ----------
        SharePanel(
            navBottom = navBottom,
            onShare = { app, entry ->
                shareTo(
                    context = context,
                    item = items[pagerState.currentPage],
                    packageName = app.packageName,
                    component = entry?.component,
                )
                settleTo(0f)
            },
            onSystemShare = {
                shareTo(context, items[pagerState.currentPage], packageName = null)
                settleTo(0f)
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // 高度由内容决定，量出来给收起动画和手势换算用
                .onSizeChanged { panelPx = it.height.toFloat() }
                // 完全收起时整块面板停在屏幕下方，一个像素都不露
                .graphicsLayer { translationY = panelPx * (1f - progress) },
        )
    }
}

@Composable
private fun LocalImage(
    item: GalleryItem,
    modifier: Modifier,
    /** 这一页是不是 pager 当前停住的那页；被翻走时把缩放还原 */
    isActive: Boolean,
) {
    val context = LocalContext.current
    // 先拿网格里已经解好的那张当占位：转场一走就是 300ms，等这页按 1600px 解完的话，
    // 前半程页面是空的（格子里的图已经跟着来源卡片淡掉了）。有大图再无缝换掉。
    var bitmap by remember(item.uri) {
        mutableStateOf<ImageBitmap?>(GalleryImageCache.get(item.uri))
    }

    LaunchedEffect(item.uri) {
        val full = withContext(Dispatchers.IO) {
            runCatching {
                decodeUri(context.contentResolver, item.uri, PREVIEW_TARGET_PX)?.asImageBitmap()
            }.getOrNull()
        }
        if (full != null) bitmap = full
    }

    bitmap?.let {
        ZoomableImage(
            bitmap = it,
            contentDescription = item.displayName,
            isActive = isActive,
            modifier = modifier,
        )
    }
}

/**
 * 可双击放大、双指缩放、放大后拖动看细节的图片。
 *
 * 手势全部交给 Telephoto 的 `Modifier.zoomable`：双击在两档之间切换、双指缩放（带橡皮筋）、
 * 放大后的单指平移与惯性甩动都现成，而且它内部用 `canConsumePanChange` 判断
 * 「这一下平移我吃得下吗」——没放大时不吃拖动，翻页和上滑开面板都不会被它挡住。
 *
 * 用法上有两个和普通 `Image` 不同的地方（都是 Telephoto 的要求）：
 * - `contentScale` 交给 `ZoomableState`，`Image` 自己用 [ContentScale.Inside] 原尺寸画，
 *   否则两边各缩放一次，位置会算错。
 * - 要告诉它内容在画面里的真实位置（[ZoomableContentLocation]），它才知道拖到哪儿该停住。
 */
@Composable
private fun ZoomableImage(
    bitmap: ImageBitmap,
    contentDescription: String?,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = rememberZoomableState(
        zoomSpec = ZoomSpec(maxZoomFactor = MAX_ZOOM),
    )

    // 内容尺寸给 Telephoto：它按这个算边界，拖到图片边缘就停住
    SideEffect {
        state.contentScale = ContentScale.Fit
        state.setContentLocation(
            ZoomableContentLocation.scaledInsideAndCenterAligned(
                Size(bitmap.width.toFloat(), bitmap.height.toFloat()),
            ),
        )
    }

    // 翻到别的页就把这张还原，翻回来不会莫名其妙停在放大状态
    LaunchedEffect(isActive) {
        if (!isActive) state.resetZoom()
    }

    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        contentScale = ContentScale.Inside,
        modifier = modifier.zoomable(
            state = state,
            // 双击：1x ↔ 2.5x。已经放到更大时双击直接回原位
            onDoubleClick = DoubleClickToZoomListener.cycle(maxZoomFactor = DOUBLE_TAP_ZOOM),
        ),
    )
}

/**
 * 底部上滑出来的分享面板（自绘，不是 Mochi 的 Sheet）。
 *
 * 微信 / QQ 的图标直接从系统里读对方应用自己的图标（`ApplicationInfo.loadIcon`），
 * 没装就整项不显示——比自己贴一张 logo 靠谱，也不用管版权。
 */
@Composable
private fun SharePanel(
    navBottom: Dp,
    /** @param entry 细分场景；null = 直接分享给这个 App */
    onShare: (app: ShareApp, entry: ShareEntry?) -> Unit,
    onSystemShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MochiTheme.colorScheme
    val apps = rememberShareApps()

    Column(
        modifier
            .background(
                color = scheme.surfaceContainerHigh,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            )
            .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = navBottom + 16.dp),
    ) {
        Text(
            text = "分享",
            style = MochiTheme.textStyles.titleSmall,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // 只画装了的：图标还在读的时候也不占位，免得面板忽然"长"出一项
            apps.forEach { target ->
                ShareAppTarget(app = target, onShare = onShare)
            }
            ShareMoreTarget(onClick = onSystemShare)
        }
    }
}

/**
 * 一级菜单里的一个 App 图标（图标用它自己安装包里的，形状也按它自己的来）。
 *
 * 有细分渠道的（微信、QQ）用 Mochi 的 [MochiDropdown] 包住图标：点一下从图标上方长出菜单，
 * 手指都不用抬，按住滑到某一项松手就选中。没有细分的直接分享。
 */
@Composable
private fun ShareAppTarget(
    app: ShareApp,
    onShare: (app: ShareApp, entry: ShareEntry?) -> Unit,
) {
    if (app.entries.isEmpty()) {
        ShareTargetShell(label = app.label, onClick = { onShare(app, null) }) {
            AppIcon(app)
        }
        return
    }

    var expanded by remember { mutableStateOf(false) }
    val scheme = MochiTheme.colorScheme
    val items = remember(app) {
        app.entries
            .map { entry ->
                MochiItem(
                    label = entry.label,
                    icon = { tint -> MochiIonicon(entry.icon, size = 20.dp, tint = tint) },
                )
            }
            .toPersistentList()
    }

    MochiDropdown(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        items = items,
        onItemClick = { index -> onShare(app, app.entries[index]) },
        // 按钮就是图标本身：底色透明，图标和文字颜色跟面板走
        colors = MochiDropdownDefaults.dropdownColors(
            buttonColor = Color.Transparent,
            buttonContentColor = scheme.onSurfaceVariant,
        ),
        // Detach：面板在图标外面长出来（中间有一段融球颈），图标本身留在原位不被盖住
        behavior = MochiDropdownDefaults.iconBehavior(
            openMode = MochiOpenMode.Detach,
            align = MochiAlign.Start,
        ),
        menuWidth = 196.dp,
        buttonPadding = PaddingValues(0.dp),
        buttonMinWidth = 0.dp,
        buttonMinHeight = 0.dp,
    ) {
        ShareTargetShell(label = app.label) {
            AppIcon(app)
        }
    }
}

/** App 图标：直接用安装包里那张，圆角按它自己的来。 */
@Composable
private fun AppIcon(app: ShareApp) {
    Image(
        bitmap = app.icon,
        contentDescription = null,
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(14.dp)),
    )
}

/** 「更多」：调系统分享菜单。 */
@Composable
private fun ShareMoreTarget(onClick: () -> Unit) {
    val scheme = MochiTheme.colorScheme
    ShareTargetShell(label = "更多", onClick = onClick) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            MochiIonicon(
                name = "ellipsis-horizontal",
                size = 26.dp,
                tint = scheme.onSurfaceVariant,
                // 图标旁边就有文字，读屏只读文字即可
                contentDescription = null,
            )
        }
    }
}

/** 图标 + 文字，整块都是点击区。onClick 为 null 时只画内容（点击交给外面的 MochiDropdown）。 */
@Composable
private fun ShareTargetShell(
    label: String,
    onClick: (() -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    val scheme = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            // 用基础 clickable 而不是 Mochi 的按钮：这里要的是「图标 + 文字」整块的点击区，
            // 不要按钮的底色和内边距
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        icon()
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 应用图标的读取结果：还在读、没装、拿到了。 */
private sealed interface AppIconState {
    data object Loading : AppIconState
    data object NotInstalled : AppIconState
    data class Installed(val icon: ImageBitmap) : AppIconState
}

/**
 * 读一个已安装应用自己的图标。
 *
 * `loadIcon` 是磁盘 + 解码的活，放 IO 线程；返回的 Drawable 可能是自适应图标（AdaptiveIconDrawable），
 * 所以统一 `toBitmap` 成位图再交给 Compose。没装 / 读失败都归到 [AppIconState.NotInstalled]，
 * 面板那边看到这个就不画那一项。
 */
@Composable
private fun rememberAppIcon(packageName: String): AppIconState {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 56.dp.roundToPx() }

    return produceState<AppIconState>(AppIconState.Loading, packageName, sizePx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val info = pm.getApplicationInfo(packageName, 0)
                AppIconState.Installed(
                    info.loadIcon(pm).toBitmap(sizePx, sizePx).asImageBitmap(),
                )
            }.getOrDefault(AppIconState.NotInstalled)
        }
    }.value
}

private const val WECHAT_PACKAGE = "com.tencent.mm"
private const val QQ_PACKAGE = "com.tencent.mobileqq"
private const val WEIBO_PACKAGE = "com.sina.weibo"
private const val WEIBO_LITE_PACKAGE = "com.sina.weibolite"
private const val XHS_PACKAGE = "com.xingin.xhs"

/** 分享面板里的一个 App。图标是从它自己的安装包里读的，没装就不会出现在列表里。 */
private class ShareApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    /** 细分分享场景；空表示点一下就直接分享，不再弹二级菜单 */
    val entries: List<ShareEntry>,
)

/** 二级菜单里的一行。 */
private class ShareEntry(
    val label: String,
    val icon: String,
    /**
     * 目标 App 里的具体界面（显式组件名）；null = 只给包名，让对方 App 自己弹分享面板。
     *
     * 微信这两个组件名是它客户端里长期存在的公开可调界面，很多 App 都在用：
     * `ShareImgUI`（发送给朋友）、`ShareToTimeLineUI`（分享到朋友圈）。
     * 属于未公开 API，微信改版后可能失效——调用失败会自动退回「只给包名」那一档。
     */
    val component: String? = null,
)

/** 微信能拿一张图干的事：两个是真能直达的，收藏只能落到微信自己的面板。 */
private val WECHAT_ENTRIES = listOf(
    ShareEntry("发送给朋友", "person", "com.tencent.mm.ui.tools.ShareImgUI"),
    ShareEntry("分享到朋友圈", "aperture", "com.tencent.mm.ui.tools.ShareToTimeLineUI"),
)

/** QQ：JumpActivity 是它通用的「发送给」入口，会先让用户选会话。 */
private val QQ_ENTRIES = listOf(
    ShareEntry("发送给好友", "person", "com.tencent.mobileqq.activity.JumpActivity"),
    ShareEntry("发送到我的电脑", "desktop"),
)

/**
 * 组装一级菜单的目标列表：装了才出现，顺序固定为 微信 → QQ → 微博 → 小红书。
 *
 * 微博有极速版优先规则：`com.sina.weibolite` 装了就用它（图标、包名一起换），
 * 没装才退回完整版 `com.sina.weibo`。
 */
@Composable
private fun rememberShareApps(): List<ShareApp> {
    val wechat = rememberAppIcon(WECHAT_PACKAGE)
    val qq = rememberAppIcon(QQ_PACKAGE)
    val weiboLite = rememberAppIcon(WEIBO_LITE_PACKAGE)
    val weibo = rememberAppIcon(WEIBO_PACKAGE)
    val xhs = rememberAppIcon(XHS_PACKAGE)

    return buildList {
        (wechat as? AppIconState.Installed)?.let {
            add(ShareApp(WECHAT_PACKAGE, "微信", it.icon, WECHAT_ENTRIES))
        }
        (qq as? AppIconState.Installed)?.let {
            add(ShareApp(QQ_PACKAGE, "QQ", it.icon, QQ_ENTRIES))
        }
        when {
            weiboLite is AppIconState.Installed ->
                add(ShareApp(WEIBO_LITE_PACKAGE, "微博", weiboLite.icon, emptyList()))
            weibo is AppIconState.Installed ->
                add(ShareApp(WEIBO_PACKAGE, "微博", weibo.icon, emptyList()))
        }
        (xhs as? AppIconState.Installed)?.let {
            add(ShareApp(XHS_PACKAGE, "小红书", it.icon, emptyList()))
        }
    }
}

/**
 * 把当前这张图分享出去。
 *
 * @param packageName 目标应用；null = 走系统分享菜单
 * @param component 目标应用里的具体界面（细分渠道）；null = 只给包名
 *
 * 三级降级：显式界面 → 只给包名的 ACTION_SEND → 系统分享菜单。
 * 微信/QQ 改版、或者没装，都能落到下一档，不会「点了没反应」。
 * clipData 和 FLAG_GRANT_READ_URI_PERMISSION 都要给：少了任何一个，
 * 对方都可能拿到一个读不了的 content:// 地址。
 */
private fun shareTo(
    context: Context,
    item: GalleryItem,
    packageName: String?,
    component: String? = null,
) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, item.uri)
        clipData = ClipData.newRawUri(null, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    when {
        packageName == null -> {
            runCatching { context.startActivity(Intent.createChooser(send, "分享到")) }
            return
        }

        component != null -> {
            val explicit = Intent(send).setComponent(ComponentName(packageName, component))
            if (runCatching { context.startActivity(explicit) }.isSuccess) return
        }
    }

    // 显式界面不存在（或没走到）：只给包名，让对方自己决定落在哪
    if (runCatching { context.startActivity(Intent(send).setPackage(packageName)) }.isSuccess) return
    // 连这个 App 都没有：退到系统分享菜单
    runCatching { context.startActivity(Intent.createChooser(send, "分享到")) }
}

@Composable
private fun VideoFallback(item: GalleryItem) {
    val context = LocalContext.current
    val scheme = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(32.dp),
    ) {
        MochiIonicon("videocam", size = 44.dp, tint = scheme.onSurfaceVariant)
        Text(
            "视频没有内置播放器",
            style = MochiTheme.textStyles.titleSmall,
        )
        Text(
            item.displayName,
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
        )
        MochiButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(item.uri, "video/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { context.startActivity(intent) }
            },
        ) {
            Text("用其他应用打开")
        }
    }
}
