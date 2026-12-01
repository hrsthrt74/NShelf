package com.hrsthrt74.nshelf.ui.gallery

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.provider.MediaStore
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.hrsthrt74.nshelf.data.GalleryImageCache
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.PreviewSwipeUpPanel
import com.hrsthrt74.nshelf.data.ShareMode
import com.hrsthrt74.nshelf.data.decodeUri
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupDropdownItem
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiBottomToolbar
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiConfirmationDialogBox
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.MochiTrigger
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiTitleBar
import ui.feice.mochi.navigation.MochiTitleBarDefaults
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import java.io.File

/** 预览按这个上限解码；Switch 截图本来就只有 1280 宽。 */
private const val PREVIEW_TARGET_PX = 1600

/** 双击放大到的倍率。2.5 看清截图上的小字刚好够用，再大就开始糊。 */
private const val DOUBLE_TAP_ZOOM = 2.5f

/** 双指缩放的倍率上限（相对图片原始尺寸）。 */
private const val MAX_ZOOM = 4f

/** 分享面板收起时估算的高度：量出真实高度之前先用它，够大就行（只要别露头）。 */
private val SHARE_PANEL_ESTIMATE_HEIGHT = 260.dp

/** 下滑关闭：拖过这么远松手就关（再往下基本就是明显想退出了）。 */
private val DISMISS_DRAG_THRESHOLD = 140.dp

/** 下滑关闭：或者往下甩过这个速度（dp/s）。 */
private val DISMISS_FLING_VELOCITY = 900.dp

/**
 * 横屏时顶栏离屏幕上边缘留的那一点空。
 *
 * 竖屏时这条空档由状态栏提供（[MochiTitleBar] 内部就是 `statusBarsPadding()`）；
 * 横屏把状态栏收起来之后（见 [LandscapeStatusBar]）那个 padding 变成 0，
 * 整条栏就贴到屏幕边上了 —— 44dp 的圆按钮上半圈看着像被切掉一块。
 *
 * 直接取和左右边距同一个值（[MochiButtonDefaults.BarHorizontalPadding]）：栏里的内容离四个边一样远，
 * 看着才是「一整条栏」，而不是左右有余量、上下贴边。mochi 哪天调了这个值，这里也跟着走。
 */
private val LANDSCAPE_TOP_GAP = MochiButtonDefaults.BarHorizontalPadding

/** 信息面板占「顶栏以下」空间的比例：剩下的留给图片，三段各占各的位置。 */
private const val INFO_PANEL_HEIGHT_RATIO = 0.55f

/**
 * 视频播起来之后多久把控件收掉。
 *
 * 3 秒：够看清进度条走到哪儿、时长多长，又不至于一直横在画面上。
 * 暂停状态不计时 —— 那时候进度条正是用户要看的东西。
 */
private const val VIDEO_AUTOHIDE_DELAY_MS = 3_000L

/**
 * 底栏「更多」里的操作。
 *
 * 顺序就是 onItemClick 分派用的索引；视频没有「复制到剪贴板」—— 剪贴板里放图片才有意义，
 * 录像在多数 App 的粘贴框里也放不进去。
 */
@Composable
private fun rememberMoreMenuItems(isVideo: Boolean): ImmutableList<MochiItem> = remember(isVideo) {
    buildList {
        add(
            MochiItem(
                label = "用其他应用打开",
                icon = { tint -> MochiIonicon("open", size = 20.dp, tint = tint) },
            ),
        )
        if (!isVideo) {
            add(
                MochiItem(
                    label = "复制到剪贴板",
                    icon = { tint -> MochiIonicon("copy", size = 20.dp, tint = tint) },
                ),
            )
        }
        add(
            MochiItem(
                // 录像的信息行里有时长、没有「拍摄时间」以外的图片专属项，叫「视频信息」更贴切
                label = if (isVideo) "视频信息" else "图片信息",
                icon = { tint -> MochiIonicon("information-circle", size = 20.dp, tint = tint) },
            ),
        )
    }.toPersistentList()
}

@Composable
fun PreviewPage(
    items: List<GalleryItem>,
    startIndex: Int,
    /** 翻到另一张时告诉外面：当前是哪张（返回时缩回它那一格） */
    onCurrentUriChange: (String) -> Unit = {},
    /** 删掉了一张（系统已经确认过）：外面重新读一遍相册，列表缩小时这页会自己挪位 */
    onDeleted: () -> Unit = {},
    /** 顶部轻提示。宿主挂在导航之外（切页不重建），这里只是把话递上去 */
    onToast: (String) -> Unit = {},
    /** 录像循环播放（设置项）。只在这一页的播放器被创建时读一次 */
    loopVideo: Boolean = true,
    /** 点开录像就自动播（设置项） */
    autoPlayVideo: Boolean = true,
    /** 录像默认静音（设置项） */
    mutedVideo: Boolean = true,
    /**
     * 上滑叫起哪块面板（设置项）：分享（默认）或信息。
     *
     * 只管手势这一条入口。底栏「分享」按钮和「更多 → 图片信息」是明确指名道姓的操作，
     * 不管这个设置怎么选，点谁就开谁 —— 否则用户会以为按钮坏了。
     *
     * 和 [shareMode] 联动：那边选了系统、这里又是分享时，上滑不再升面板，直接拉起系统分享。
     */
    swipeUpPanel: PreviewSwipeUpPanel = PreviewSwipeUpPanel.Share,
    /**
     * 分享走哪条路（设置项）：应用内面板（默认）或直接拉起系统分享。
     *
     * 这一项换的是「分享」这个动作的落点，两个入口都跟着走：
     * - [ShareMode.InApp]：按分享升起那张图标墙，发送给谁在面板里挑；
     * - [ShareMode.System]：按分享直接拉起系统选择器，面板不再出现。上滑手势如果叫的是
     *   分享（[swipeUpPanel]），也一并改成直接分享 —— 「上滑 = 把这张发出去」这个意图
     *   比「上滑 = 开面板」更靠前，面板只是分享的一种呈现方式。
     *
     * 「更多 → 图片信息」「用其他应用打开」这些不受影响：它们本来就没走分享这条路。
     */
    shareMode: ShareMode = ShareMode.InApp,
) {
    // 删到一张不剩时图库会变空：这页没内容可看了，直接退回图库。
    // 判断放在最前面，是因为下面「空就直接 return」——一旦空了，后面的代码连同 effect 都不会再执行
    val nav = MochiNavigator.current
    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) nav?.pop()
    }
    if (items.isEmpty()) return

    // 触感：操作栏那几个按钮点一下给一声轻 click。
    // 用库里的统一实现，和设置页开关、菜单选项的震动手感一致
    // （API 33+ 走「组合原语」的短脉冲，老系统退回 performHapticFeedback）
    val haptics = rememberMochiHaptics()

    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex)) { items.size }

    // 翻页就把「返回要缩回哪一格」换成当前这张。currentPage 是跨过中点就变，
    // 正好和用户「已经在看这一张」的感觉对得上
    val currentPage = pagerState.currentPage
    LaunchedEffect(currentPage) {
        items.getOrNull(currentPage)?.let { onCurrentUriChange(it.uri.toString()) }
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    // 横屏：宽比高长。这里读系统配置的朝向 —— 和下面 BoxWithConstraints 量出来的尺寸同源，
    // 但状态栏的隐藏必须在布局之前就定下来（它会改变顶栏拿到的高度），所以得在这儿就算出来
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 信息面板要从顶栏下边缘铺到底，得知道顶栏占了多少（状态栏 + 栏本身）
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // ---------- 旋转屏幕 ----------
    // 系统那个「自动旋转」开关决定按钮画成什么样子（一把锁，还是带动画方向的手机），
    // 它不在本进程里，也不会有回调送上门，只能自己盯着（见 rememberSystemAutoRotate）
    val systemAutoRotate = rememberSystemAutoRotate()
    // 本页临时决定的方向。用 remember 而不是 rememberSaveable，是故意的：
    // - Manifest 里给 MainActivity 配了 configChanges，转屏幕不会重建这一页，remember 就够留住它；
    // - 记住它反而会出错：离开这一页时会把方向还给系统（见下面的 DisposableEffect），
    //   页面的可保存状态却还留着上一轮的「强制横屏」—— 再进来时图标说横屏、屏幕却是竖的
    var rotation by remember { mutableStateOf(PreviewRotation.FollowSystem) }
    // 方向只能通过 Activity 的 requestedOrientation 施加：Compose 里没有第二个入口
    val hostActivity = remember(context) { context.findActivityOrNull() }

    // 系统那边动了「自动旋转」，本页原先的临时决定就该跟着作废 —— 否则会卡在一个谁都说不清的状态里：
    //   - 系统放开了自由转，本页却还强制着横屏：用户转手机没反应，图标还一直指着反方向；
    //   - 系统把方向钉住了，本页再「临时锁」一遍：同一件事做两次，图标却显示成另一个意思。
    // 两种情况都退回「跟随系统」。这里必须真的写回 Activity，只改状态的话屏幕还钉在原处，图标就和实际对不上了
    LaunchedEffect(systemAutoRotate) {
        val forced = rotation == PreviewRotation.ForcedPortrait || rotation == PreviewRotation.ForcedLandscape
        if ((systemAutoRotate && forced) || (!systemAutoRotate && rotation == PreviewRotation.Locked)) {
            rotation = PreviewRotation.FollowSystem
            hostActivity?.applyPreviewRotation(PreviewRotation.FollowSystem)
        }
    }

    // 离开这一页就把方向还给系统：不然退回图库 / 设置时整个 App 还钉在横屏，
    // 网格横着铺一屏，缩略图全变形。
    //
    // 时机放在 onDispose，而不是「按下返回的那一刻」：mochi 的 pop 转场是整页缩回来源格子，
    // 转场跑到一半改屏幕方向，那一整套缩放和位移会按新尺寸重排，动画要跳一下。
    // 等这一页真正移出组合再还原，代价只是退回图库后头一帧左右还按横屏铺着
    //
    // 先看 isChangingConfigurations：Manifest 里那条 configChanges 决定了现在转屏幕不会重建这一页，
    // 但万一以后有人把它去掉，转屏幕就成了「销毁重建」，onDispose 也会跑一次 —— 那不是离开，
    // 新起来的 Activity 还要接着用这个方向，还原等于自己把自己转回去
    DisposableEffect(hostActivity) {
        onDispose {
            if (hostActivity?.isChangingConfigurations != true) {
                hostActivity?.applyPreviewRotation(PreviewRotation.FollowSystem)
            }
        }
    }
    // 面板高度由内容决定（一级和二级菜单条目数不同），量出来再回填。
    // 收起动画、手势换算、图片上推量都用这个值，所以一开始先给个偏大的估算
    var panelPx by remember {
        mutableFloatStateOf(with(density) { SHARE_PANEL_ESTIMATE_HEIGHT.toPx() })
    }
    // 信息面板的高度是按屏幕比例算的（见下面 BoxWithConstraints 里的 infoPanelHeight），
    // 只有那一层能读到 maxHeight；上滑手势在外面，要拿它换算「升起了多少」，所以用个
    // holder 把量好的像素值带出来。0 = 还没量过，那时宁可按分享面板的估算走，也别拿 0 去除
    val infoPanelPxHolder = remember { mutableFloatStateOf(0f) }

    // 分享面板的展开进度：0 = 完全收起，1 = 完全展开。手指拖动时直接改它，松手再吸附
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    // 面板基本展开后才接管点击：那一下「点图片」是用来关面板的，不该再传给 pager
    val panelOpen by remember { derivedStateOf { progress > 0.95f } }

    // 底部面板装两种内容：分享 / 信息。进度、上滑手势、收起动画都是同一套，
    // 只有内容不一样；换内容只在展开之前做（收起时点按钮），所以看不到切换那一下
    var panelKind by remember { mutableStateOf(PreviewPanel.Share) }
    // 「更多」那一格的下拉菜单还挂不挂着。点里面任何一项之后摘掉它：
    // mochi 的菜单是窗口级浮层（InWindowOverlay）在画按钮和面板，收起动画期间它画在整页之上，
    // 既不吃底栏的 alpha，也不会被升起来的面板盖住 —— 等它自己收完太慢，还会飘在面板上。
    // 直接摘掉组合，浮层跟着一起销毁，面板就能立刻升
    var moreMenuMounted by remember { mutableStateOf(true) }
    // 面板彻底落下之后再把下拉挂回来（不然这一格就永远不能点了）。
    // 用 derived 包一层：直接读 progress 会让整页每一帧都重组
    val panelFullyClosed by remember { derivedStateOf { progress <= 0.001f } }
    LaunchedEffect(panelFullyClosed) {
        if (panelFullyClosed) moreMenuMounted = true
    }

    // 当前这一张。翻页、删除之后都从这里取，别每处各算一遍
    val currentItem = items.getOrNull(pagerState.currentPage)
    // 「直接把当前这张交给系统分享」。设置切到系统分享之后，分享键和上滑手势共用这一个动作。
    //
    // 必须包 rememberUpdatedState：上滑那个 pointerInput 协程只在 key 变化时才重启，
    // 直接闭包捕获会一直分享翻页前那张；包一层之后每次重组换一份新 lambda，协程里读到的
    // 总是最新的。内部再按 pagerState.currentPage 现取一次，双保险 —— state 读本身就是最新的
    val shareCurrentToSystem: () -> Unit by rememberUpdatedState(
        {
            items.getOrNull(pagerState.currentPage)
                ?.let { shareTo(context, it, packageName = null) }
        },
    )
    // 「更多」菜单：视频少一项「复制到剪贴板」
    val moreItems = rememberMoreMenuItems(currentItem?.isVideo == true)

    // ---------- 沉浸看图 ----------
    // 点一下图片：顶栏隐去、底色换成纯黑，画面安安静静只剩这一张；再点一下全部回来。
    // 状态只活在这次预览里，退出再看图重新从「有 UI」开始（和系统相册一个手感）
    var immersive by remember { mutableStateOf(false) }

    // 上滑把分享面板叫起来时先把 UI 还回来：分享按钮在面板里，顶栏缺着会很怪。
    // 用 derived 而不是直接读 progress，免得拖动过程中每一帧都重启一次 effect
    val panelShowing by remember { derivedStateOf { progress > 0.02f } }
    LaunchedEffect(panelShowing) {
        if (panelShowing) immersive = false
    }

    // ---------- 视频页：播起来之后自动收起控件 ----------
    // 图片页只有「点一下」这一种进出沉浸的方式；视频在播的时候用户手是闲着的，
    // 几秒后自己把标题栏 / 底栏 / 控制条收掉，画面才干净。想操作点一下画面就都回来了
    val isVideoPage = currentItem?.isVideo == true
    // 播放器和控制条之间的那根线：pager 里的 VideoPlayer 往里写，底栏的 VideoControlBar 往外读
    val videoState = rememberVideoPlaybackState()
    // 由 VideoPlayer 上报。非当前页一律报 false，翻到图片页时这个计时自然会停
    var videoPlaying by remember { mutableStateOf(false) }
    // 手指正按在进度条上：这时候绝不能把控件收走，抢界面是最招人烦的
    var videoScrubbing by remember { mutableStateOf(false) }
    // 用户自己点出来的控件不自动收：他点这一下就是为了操作，几秒后抽走等于不给机会。
    // 换一条视频就重置，新视频从「自动收起」这个默认行为重新开始
    var controlsTouched by remember(currentItem?.uri) { mutableStateOf(false) }
    LaunchedEffect(isVideoPage, immersive, videoPlaying, panelShowing, videoScrubbing, controlsTouched) {
        if (isVideoPage && !immersive && videoPlaying &&
            !panelShowing && !videoScrubbing && !controlsTouched
        ) {
            delay(VIDEO_AUTOHIDE_DELAY_MS)
            immersive = true
        }
    }

    // ---------- 下滑关闭 ----------
    // 图片跟手下移的像素数（0 = 没在拖）。用手指直接改的普通状态而不是 Animatable：
    // 手势回调跑在 restricted 协程里，调不了 snapTo；回弹动画用 animate() 手动推进这个值，
    // 和下面分享面板的 progress 是同一套写法
    var dragPx by remember { mutableFloatStateOf(0f) }
    // 回弹 / 收尾动画的协程：手指再按住时要立刻掐掉，否则动画继续写值，跟手的位置会被它拽回去
    var dragJob by remember { mutableStateOf<Job?>(null) }
    // 已经松手并提交关闭：这之后不再接新手势（页面正在缩回去，再拖一次没有意义）
    var dismissing by remember { mutableStateOf(false) }
    // 松手判定用的两个门槛都是 dp：单位跟屏幕密度走，小屏上手不用拖得比大屏还远
    val dismissDistance = with(density) { DISMISS_DRAG_THRESHOLD.toPx() }
    val dismissVelocity = with(density) { DISMISS_FLING_VELOCITY.toPx() }

    // 松手：拖够远、或者往下甩得够快就关；否则弹回去
    val settleDrag: (Float) -> Unit = { velocity ->
        val dy = dragPx
        // 速度快但只挪了一点点（手抖/惯性擦过去）不算，要再有点位移才认
        val commit = dy > dismissDistance || (velocity > dismissVelocity && dy > dismissDistance * 0.25f)
        dragJob?.cancel()
        if (commit && nav?.pop() == true) {
            dismissing = true
            // 交给 mochi 的关闭转场（整页缩回来源格子）。我们只负责把自己的位移在差不多同一段时间里收回 0：
            // 两段叠在一起，看起来是从手指停住的位置继续缩回去，而不是先跳回屏幕正中再缩小
            dragJob = scope.launch {
                animate(
                    initialValue = dragPx,
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 280),
                ) { v, _ -> dragPx = v }
            }
        } else {
            dragJob = scope.launch {
                animate(
                    initialValue = dragPx,
                    targetValue = 0f,
                    animationSpec = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
                ) { v, _ -> dragPx = v }
            }
        }
    }

    // 下滑关闭的手势。挂在这层而不是最外层：它要跟页面顶部那块分享面板手势抢同一次纵向拖动，
    // 内层在 Main 阶段先收到事件，先一步 consume，外层的「已消费就放弃」自然让位
    val dismissDragModifier = dismissDragModifier(
        // 从当前位移接着拖：弹回动画跑到一半又按下去时，不会被拽回 0 再重新累积
        startOffset = {
            dragJob?.cancel()
            dragPx
        },
        onDrag = { dragPx = it },
        onRelease = settleDrag,
        // 分享面板升起来时往下拖是「收面板」，已经提交关闭之后就别再接了
        enabled = { !panelShowing && !dismissing },
    )

    // ---------- 底栏：分享 / 删除 / 更多 ----------
    // 删除是「移到回收站」：把 MediaStore 的 IS_TRASHED 置 1。
    // 本应用自己写进相册的文件可以直接改这一列（不需要任何存储权限，也不用弹系统框），
    // 文件会进系统回收站，30 天后系统自动清理，期间用户能在相册里恢复。
    // 只有极少数「不归本应用所有」的旧文件改不动，那时候才退回系统的回收站请求
    var deleteMenuExpanded by remember { mutableStateOf(false) }
    // 菜单从「删除」那一格长出来，展开的瞬间把当前这张记下来：
    // 面板开着的时候手指还能翻页，确认时要删的必须是按下那一刻看的那张
    var deleteTarget by remember { mutableStateOf<GalleryItem?>(null) }
    val trashFallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        // 用户在系统框里点了取消（或者系统那边失败）就当没发生过
        if (result.resultCode == Activity.RESULT_OK) onDeleted()
    }

    val moveToTrash: (GalleryItem) -> Unit = { item ->
        scope.launch {
            val trashed = withContext(Dispatchers.IO) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_TRASHED, 1)
                    }
                    context.contentResolver.update(item.uri, values, null, null) > 0
                }.getOrDefault(false)
            }
            if (trashed) {
                onDeleted()
            } else {
                // 改不动（安全异常 / 某些 ROM 不支持这一列）：退回系统请求，让它替我们挪。
                // 第三个参数 true = 写入 IS_TRASHED 1（移到回收站），false 反而是从回收站恢复
                val request = runCatching {
                    MediaStore.createTrashRequest(context.contentResolver, listOf(item.uri), true)
                }.getOrNull()
                if (request != null) {
                    runCatching {
                        trashFallbackLauncher.launch(IntentSenderRequest.Builder(request).build())
                    }
                }
            }
        }
    }

    // 「更多」菜单展开状态
    var moreExpanded by remember { mutableStateOf(false) }
    // 信息面板的行：面板打开着、或者翻到另一张时，按当前这张重新查一遍。
    // 查新行的这段时间先留着旧行，别先清空 —— 那会硬闪一下；
    // 真正变了的那些行会由面板里的 MochiBlurCrossfade 自己糊切过去
    var infoDetails by remember { mutableStateOf(MediaDetails()) }
    LaunchedEffect(panelKind, currentItem?.uri) {
        if (panelKind != PreviewPanel.Info) return@LaunchedEffect
        infoDetails = currentItem?.let { loadMediaDetails(context, it) } ?: MediaDetails()
    }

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

    // 背景跟着沉浸状态过渡：纯黑 ⇄ 主题的分组底色。
    // 用颜色动画而不是瞬切，点击的反馈才是「暗下去」而不是「闪一下」
    val themedBackground = MochiDefaults.groupedBackground()
    val background by animateColorAsState(
        targetValue = if (immersive) Color.Black else themedBackground,
        animationSpec = tween(durationMillis = 220),
        label = "preview-background",
    )
    // 背景变黑后系统栏那一排图标得跟着换浅色，否则浅色主题下直接看不见
    ImmersiveSystemBars(dark = immersive)
    // 横屏时状态栏整个收起来：横屏最缺的就是高度，那一条正好是白送的
    LandscapeStatusBar(hide = isLandscape)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(background)
            // 上滑开面板、下滑收面板。挂在最外层：图片没放大时 Telephoto 不吃纵向拖动，
            // pager 只管横向，所以纵向事件能一路传到这里；放大后拖动图片时 Telephoto 会消费掉，
            // 下面的「已消费就放弃」保证不会误开面板。
            //
            // key 里只放「决定这一下算什么」的三项：isLandscape（横屏禁上滑）、
            // swipeUpPanel（上滑开哪块面板）和 shareMode（上滑是升面板还是直接发出去）。
            // panelPx 不用当 key —— 坑位里存的是 state 对象，lambda 每次读到的都是最新值；
            // 放进去反而会让「拖动中面板高度变了」把手势掐断
            .pointerInput(isLandscape, swipeUpPanel, shareMode) {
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
                            // 横屏禁用「上滑叫起面板」：横屏本来就矮，面板一升起来图片几乎没地方待；
                            // 而且横屏的操作都搬进顶栏了，这个手势在这里只剩误触的份。
                            // 只拦上滑这一侧 —— 已经展开的面板照旧能下滑收掉
                            val trigger = if (opening) !isLandscape && dy < -slop else dy > slop
                            if (trigger) {
                                // 分享走了系统这一路、上滑又恰好是「分享」时，这一下滑出去的
                                // 是「把这张发出去」，而不是「看面板」：直接把当前这张交给系统
                                // 选择器，然后就地结束手势 —— 选择器马上就盖上来，后面的跟手位移、
                                // 吸附都没有意义，也不该再消费事件
                                if (opening && swipeUpPanel == PreviewSwipeUpPanel.Share &&
                                    shareMode == ShareMode.System
                                ) {
                                    haptics.confirm()
                                    shareCurrentToSystem()
                                    return@awaitEachGesture
                                }
                                claimed = true
                                // 从收起状态上滑：先把「要叫起来的是哪块面板」定下来，再开始跟手。
                                // 面板内容和它的高度必须同时换 —— 如果等松手才换，拖动这几帧
                                // 是按分享面板的高度换算的（信息面板会被拖着跳一下）；
                                // 而 onSizeChanged 也不可能提前量到还没组合的那块面板
                                if (opening) {
                                    panelKind = when (swipeUpPanel) {
                                        PreviewSwipeUpPanel.Share -> PreviewPanel.Share
                                        PreviewSwipeUpPanel.Info -> PreviewPanel.Info
                                    }
                                    // 信息面板的高度是按屏幕比例算的，不靠测量：从 holder 里取。
                                    // 还没写进 holder（理论上不会有）就接着用旧值，至少不会除出 0
                                    if (panelKind == PreviewPanel.Info) {
                                        infoPanelPxHolder.floatValue
                                            .takeIf { it > 0f }
                                            ?.let { panelPx = it }
                                    }
                                }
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
        // 页面可用高度先存下来：更深的 lambda 里接收者会被内层 Box 抢走，那时候读不到 maxHeight
        val availableHeight = maxHeight
        // 顶栏整体占多高：状态栏 + 栏本身 + 横屏时补的那点上边距。
        // 横屏把状态栏收起来了，topInset 是 0，那 8dp 得自己算进来 —— 不然图片区和信息面板
        // 都会以为顶栏比实际矮，升起来的时候正好压住顶栏的下沿
        val titleBarSpace = topInset + MochiTitleBarDefaults.Height +
            (if (isLandscape) LANDSCAPE_TOP_GAP else 0.dp)
        // 三段式里中间那段的信息面板高度：顶栏以下的空间分给它 55%，剩下的留给图片
        val infoPanelHeight = ((availableHeight - titleBarSpace) * INFO_PANEL_HEIGHT_RATIO)
            .coerceAtLeast(0.dp)
        val infoPanelHeightPx = with(density) { infoPanelHeight.toPx() }
        // 上滑手势在外层，读不到这里的 maxHeight：把算好的高度写进 holder 带出去。
        // SideEffect 在组合应用完之后立刻跑，赶在用户手指上滑之前就写好了
        SideEffect { infoPanelPxHolder.floatValue = infoPanelHeightPx }
        // 图片区收缩时要让开的就是上面那一段
        val topBarHeightPx = with(density) { titleBarSpace.toPx() }

        // ---------- 顶栏 / 底栏共用的那几个操作 ----------
        // 分享、删除、更多：竖屏排在底栏的胶囊里，横屏搬进顶栏的按钮组。位置和长相都不一样，
        // 但按下去之后干的事必须完全一样，所以动作先在这里做成一份，两边各自摆自己的样子
        val onShareAction: () -> Unit = {
            // 只是「按下去了」的确认，不预告任何结果
            haptics.confirm()
            if (shareMode == ShareMode.System) {
                // 设置选了系统分享：不升面板，直接把眼前这张交给系统选择器。
                // 震动是唯一的回执 —— 选择器盖上来之前那一下延迟，手感上得先有东西响
                shareCurrentToSystem()
            } else {
                // 面板升起是紧接着的视觉回执
                panelKind = PreviewPanel.Share
                settleTo(1f)
            }
        }
        val onDeleteExpandedChange: (Boolean) -> Unit = { expanded ->
            if (expanded) {
                // 「删除」那一格本身不是 clickable（点击由确认列接管），所以震动挂在这里：
                // 展开 = 用户刚刚点下去
                haptics.confirm()
                deleteTarget = items.getOrNull(pagerState.currentPage)
            }
            deleteMenuExpanded = expanded
        }
        val onMoreExpandedChange: (Boolean) -> Unit = { expanded ->
            // 同「删除」：这一格的点击由下拉接管，展开时才震，收起来（含点外面关掉）不震
            if (expanded) haptics.confirm()
            moreExpanded = expanded
        }
        val onMoreItemClick: (Int) -> Unit = { index ->
            val item = currentItem
            if (item != null) {
                when {
                    index == 0 -> openWithOtherApp(context, item)
                    // 视频没有「复制」那一项，索引 1 直接就是「视频信息」
                    index == 1 && !item.isVideo -> {
                        // 拷完再提示；失败（读不出来 / FileProvider 出问题）就安静地什么都不说
                        scope.launch {
                            if (copyImageToClipboard(context, item)) onToast("已复制图片")
                        }
                    }

                    else -> {
                        // 「图片信息」和分享走同一个底部面板，只是内容换成信息行
                        moreExpanded = false
                        moreMenuMounted = false
                        panelKind = PreviewPanel.Info
                        // 信息面板比分享面板高得多：先把高度估算改成它的大小，
                        // 否则升起的第一帧还按分享面板的高度算，会在屏幕下缘露出一块
                        panelPx = infoPanelHeightPx
                        settleTo(1f)
                    }
                }
            }
        }
        // 删除的确认列：「移到回收站 / 取消」这两项横竖两处共用，
        // 每次重组重建这个小列表不影响什么（MochiConfirmationDialogBox 内部照菜单项逐个比）
        val deleteActions = persistentListOf(
            MochiDialogAction("移到回收站", MochiDialogActionRole.Destructive) {
                val target = deleteTarget
                deleteTarget = null
                if (target != null) moveToTrash(target)
            },
            MochiDialogAction("取消", MochiDialogActionRole.Cancel) {
                deleteTarget = null
            },
        )

        // 旋转按钮此刻的样子：图标和文案都取决于「现在是什么状态」，点一下走到下一个状态。
        // onRotate 里读 isLandscape / rotation，每次重组都是新的 lambda，不会拿到上一帧的旧值
        val rotationIcon = rotation.iconFor(systemAutoRotate)
        val rotationLabel = rotation.labelFor(isLandscape, systemAutoRotate)
        val onRotate: () -> Unit = {
            val activity = hostActivity
            // 拿不到 Activity 就没法真的转（正常情况下不会）：那就连图标都不该变，
            // 否则会出现「按钮说已经锁上了、屏幕却还能随便转」这种对不上的状态
            if (activity != null) {
                // 和底栏那几个按钮同一套触感
                haptics.confirm()
                val previous = rotation
                val nextRotation = rotation.next(isLandscape, systemAutoRotate)
                rotation = nextRotation
                activity.applyPreviewRotation(nextRotation)
                // 锁定 / 解锁要说一声：屏幕上没有任何东西能表示「方向被按住了」，
                // 全靠图标那一把锁，嘴上再确认一句更踏实。转向不提示 —— 屏幕转过去本身就是最清楚的反馈
                when {
                    nextRotation == PreviewRotation.Locked -> onToast("方向已锁定")
                    previous == PreviewRotation.Locked -> onToast("方向锁定已解除")
                }
            }
        }

        // ---------- 图片区 ----------
        // 分享面板升起时把图片整体上推（上推半个面板高，视觉上像被面板托起来），尺寸不变；
        // 全在绘制层里读进度，拖动时不会重组
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .then(dismissDragModifier)
                // 信息面板打开时，图片区让出「顶栏下面 + 面板上面」这两段：
                // 高度随进度收缩，图跟着重新适配、居中在那一段里 —— 三段各占各的位置，谁也不压谁
                .layout { measurable, constraints ->
                    val shrinking = panelKind == PreviewPanel.Info
                    val topPx = if (shrinking) (topBarHeightPx * progress).roundToInt() else 0
                    val bottomPx = if (shrinking) (infoPanelHeightPx * progress).roundToInt() else 0
                    val height = (constraints.maxHeight - topPx - bottomPx).coerceAtLeast(0)
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth, height),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(0, topPx)
                    }
                }
                .graphicsLayer {
                    // 分享面板升起时把图片整体上推；信息面板不动它（上面那个 layout 已经给它让好位置了）
                    val lift = if (panelKind == PreviewPanel.Info) 0f else panelPx * progress * 0.5f
                    // 两段纵向位移叠在一起：面板托起的上推 + 下滑关闭跟手的下移
                    translationY = -lift + dragPx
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
                        VideoPlayer(
                            item = item,
                            // 被翻走的那一页会自己暂停，翻回来再接着放（见 VideoPlayer 里的 resumeOnReturn）
                            active = page == pagerState.currentPage,
                            state = videoState,
                            // 点画面只切「界面露不露面」，播放 / 暂停归底部控制条管
                            onTap = {
                                // 面板展开时点画面什么都不做：收面板只认下滑和返回键，
                                // 也不能把顶栏 / 控制条切成沉浸
                                if (!panelOpen) {
                                    immersive = !immersive
                                    // 变成「显示」是用户主动要的，标记一下，别再自动收走
                                    if (!immersive) controlsTouched = true
                                }
                            },
                            onPlayingChange = { videoPlaying = it },
                            // 双击中间播放 / 暂停之后把控件叫出来（本来就已经在显示时无感）
                            onShowControls = {
                                immersive = false
                                // 用户主动要的，标记一下，别再自动收走
                                controlsTouched = true
                            },
                            // 双击左右快进 / 倒退的提示，走宿主那套 mochi toast
                            onToast = onToast,
                            loop = loopVideo,
                            autoPlay = autoPlayVideo,
                            muted = mutedVideo,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        LocalImage(
                            item = item,
                            modifier = Modifier.fillMaxSize(),
                            // 被翻走的一瞬间把缩放还原，翻回来是正常大小
                            isActive = page == pagerState.currentPage,
                            // 单击 = 切换沉浸；双击缩放由 Telephoto 自己认，
                            // 它会等过双击窗口才把单击交出来，所以不会和缩放打架。
                            // 面板展开时点画面什么都不做，别把顶栏和底栏切成沉浸
                            onClick = { if (!panelOpen) immersive = !immersive },
                        )
                    }
                }
            }
        }

        // 面板展开时不铺全屏点击遮罩：那层会连按下事件一起吃掉，横滑就传不到 HorizontalPager。
        // 收面板只认两种操作：面板上的下滑手势、返回键。点图片空白处什么都不做。

        // 沉浸时整条栏淡出。用 AnimatedVisibility 而不是把 alpha 调成 0：
        // 淡出后它连同里面的返回按钮一起移出组合，不再吃点击，
        // 于是点屏幕顶部也能把 UI 叫回来（否则那一块永远是按钮，点了没反应）
        AnimatedVisibility(
            visible = !immersive,
            enter = fadeIn(tween(durationMillis = 200)),
            exit = fadeOut(tween(durationMillis = 160)),
        ) {
            MochiTitleBar(
                title = "${pagerState.currentPage + 1} / ${items.size}",
                // 横屏时把栏的内容往下推一点：mochi 的栏内边距全靠 statusBarsPadding，
                // 状态栏一收就归零了，整条栏会贴在屏幕边上（见 LANDSCAPE_TOP_GAP）。
                //
                // 底色必须写在 padding **前面**：背景按修饰符链从外往内画，写在前面的
                // 画的是「含 padding 的整块」，于是从屏幕顶边一路铺到栏底，
                // 不会在顶上留出一条透出图片的缝。竖屏不给，那段由状态栏自己占
                modifier = if (isLandscape) {
                    Modifier
                        .background(MochiDefaults.groupedBackground())
                        .padding(top = LANDSCAPE_TOP_GAP)
                } else {
                    Modifier
                },
                // 副标题不要文件名了，改成这张图的完整时间：文件名在「信息」面板里看得更清楚
                subtitle = currentItem?.let { formatFullTime(context, it.dateAdded * 1000L) },
                navigationIcon = { MochiBackButton(history = { "图库" }) },
                actions = {
                    // 旋转按钮自己站一颗：竖屏时右边就它一个，横屏时它和下面那组操作分开 ——
                    // 它管的是「这块画面怎么摆」，分享 / 删除 / 更多管的是「拿这张图做什么」，
                    // 混进同一枚胶囊会让人以为它们是一套东西
                    MochiBarIconButton(
                        onClick = onRotate,
                        // 拿不到宿主 Activity 就没法转（正常情况下不会），别让按钮点了没反应
                        enabled = hostActivity != null,
                    ) {
                        MochiIonicon(
                            name = rotationIcon,
                            size = 22.dp,
                            contentDescription = rotationLabel,
                        )
                    }
                    if (isLandscape) {
                        // 横屏：底栏那一条没地方待了（屏幕本来就矮），整组搬进顶栏 ——
                        // 三格共用一枚胶囊，贴屏幕右边缘收尾，和左边的返回按钮一左一右撑住顶栏
                        PreviewActionGroup(
                            onShare = onShareAction,
                            deleteExpanded = deleteMenuExpanded,
                            onDeleteExpandedChange = onDeleteExpandedChange,
                            deleteActions = deleteActions,
                            moreExpanded = moreExpanded,
                            onMoreExpandedChange = onMoreExpandedChange,
                            moreItems = moreItems,
                            onMoreItemClick = onMoreItemClick,
                            moreMounted = moreMenuMounted,
                        )
                    }
                },
                backgroundProgress = { 1f },
            )
        }

        // ---------- 底栏 ----------
        // 和顶栏共用同一个「沉浸时隐去」，淡出后一起移出组合
        AnimatedVisibility(
            visible = !immersive,
            enter = fadeIn(tween(durationMillis = 200)),
            exit = fadeOut(tween(durationMillis = 160)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // 视频页在这条底栏上面再长出一条控制条（播放 / 进度 / 静音）。
            // 整列的 alpha 跟着面板升降走 —— 分享面板升起来时，控制条也得一起退场，
            // 否则它会浮在面板上面，看着像穿帮
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = 1f - progress },
            ) {
                // 控制条的进出只由「是不是视频页」决定，用展开 / 收起动画。
                //
                // 这里**不能**给整列套 animateContentSize：那个东西会把「控制条自己被按住展开」
                // 也算成一次尺寸变化，然后按住高度不给，内容只能往下溢出去 ——
                // 表现就是拖进度时操作栏先被挤下去、再被顶回来。上面这一层只管页面切换，
                // 控制条内部的高度变化让它自己 immediate 地报给父级
                AnimatedVisibility(
                    visible = isVideoPage,
                    enter = fadeIn(tween(durationMillis = 160)) + expandVertically(tween(durationMillis = 200)),
                    exit = fadeOut(tween(durationMillis = 120)) + shrinkVertically(tween(durationMillis = 160)),
                ) {
                    // AnimatedVisibility 的 content 是叠着放的（多个子项会重叠），所以间距
                    // 用 padding 而不是再塞一个 Spacer —— 底部那 8dp 是它和操作栏之间的那条缝。
                    //
                    // 横屏没有操作栏兜底，底边直接就是屏幕：系统导航栏那一段得自己补回来，
                    // 否则手势条会压在进度条上（竖屏时这段由下面的 MochiBottomToolbar 给）
                    VideoControlBar(
                        state = videoState,
                        onScrubChange = { videoScrubbing = it },
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (isLandscape) navBottom + 8.dp else 8.dp,
                        ),
                    )
                }

                // 横屏时这一条整个让出来：操作栏已经搬进顶栏（见 MochiTitleBar 的 actions）。
                // 屏幕本来就不高，省下这一条画面能多露一截；图片页在横屏下于是没有任何底栏，
                // 画面一直铺到屏幕下缘
                if (!isLandscape) {
                    MochiBottomToolbar(
                        // 看图上没有可滚动的内容，不需要栏自带的那条往上渐隐底色
                        edgeColor = Color.Transparent,
                    ) {
                        Spacer(Modifier.weight(1f))
                        // 图标下面带文字（iOS 相册那种），所以不用固定高度的 MochiBarGroup，
                        // 自己拼一个胶囊：底色仍是栏按钮那套，跟着主题 / 玻璃走
                        Row(
                            modifier = Modifier
                                .clip(MochiCapsule)
                                .background(MochiButtonDefaults.barColors().container)
                                // 两端多留一点：第一格和最后一格的按压区不贴着胶囊边
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PreviewActionItem(
                                label = "分享",
                                icon = "share",
                                onClick = onShareAction,
                            )
                            // 「删除」自己不是按钮：点击从这一格长出一列操作确认（iOS 26 那种），
                            // 危险项标红、取消在最后，点外面就是取消
                            DeleteActionSlot(
                                expanded = deleteMenuExpanded,
                                onExpandedChange = onDeleteExpandedChange,
                                actions = deleteActions,
                                // 底栏这一格的高度由内容自己撑开（图标 + 一行字），不要按钮的最小高度
                                buttonMinHeight = 0.dp,
                            ) {
                                PreviewActionItem(label = "删除", icon = "trash", onClick = null)
                            }
                            // 「更多」自己不是按钮：点击交给下拉，面板从这一格长出来。
                            // 点掉菜单里的项之后先把下拉摘出组合（见 moreMenuMounted）：
                            // 不摘的话那层窗口级的浮层会一直飘在升起的面板上
                            if (moreMenuMounted) {
                                MoreActionSlot(
                                    expanded = moreExpanded,
                                    onExpandedChange = onMoreExpandedChange,
                                    items = moreItems,
                                    onItemClick = onMoreItemClick,
                                ) {
                                    PreviewActionItem(
                                        label = "更多",
                                        icon = "ellipsis-horizontal",
                                        onClick = null,
                                    )
                                }
                            } else {
                                // 下拉刚被摘掉、面板还在上面的时候这一格退化成静态格子：
                                // 尺寸和样式一模一样，胶囊不会忽然少一格
                                PreviewActionItem(
                                    label = "更多",
                                    icon = "ellipsis-horizontal",
                                    onClick = null,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // ---------- 底部面板（分享 / 信息）----------
        // 位置、量高、收起动画都在这一层：两种内容高度不同，换内容时 onSizeChanged 会重新量，
        // 收起动画和手势换算跟着更新
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { panelPx = it.height.toFloat() }
                // 完全收起时整块面板停在屏幕下方，一个像素都不露
                .graphicsLayer { translationY = panelPx * (1f - progress) },
        ) {
            when (panelKind) {
                PreviewPanel.Share -> SharePanel(
                    navBottom = navBottom,
                    onShare = { app, entry ->
                        currentItem?.let {
                            shareTo(
                                context = context,
                                item = it,
                                packageName = app.packageName,
                                component = entry?.component,
                            )
                        }
                        settleTo(0f)
                    },
                    onSystemShare = {
                        currentItem?.let { shareTo(context, it, packageName = null) }
                        settleTo(0f)
                    },
                )

                PreviewPanel.Info -> InfoPanel(
                    navBottom = navBottom,
                    // 一打开就能看见的那几行
                    rows = infoDetails.primary,
                    // 点了「更多信息」才展开的技术向字段
                    extraRows = infoDetails.extra,
                    // 同样收在「更多信息」里的文件路径（主色、可点复制）
                    path = infoDetails.path,
                    // 复制成功给一句提示，和上面「已复制图片」是同一个提示条
                    onToast = onToast,
                    // 顶栏和图片之间的那一段：图片区被 layout 压掉了同样多的高度，两者不重叠
                    height = infoPanelHeight,
                    // 第一行的游戏封面和标题从当前这张图取
                    item = currentItem,
                    // 面板里往下拖：位移换算成收起进度。换算用的 panelPx 还是 0 时先不管，
                    // 免得除出个 NaN 把进度弄坏
                    onDismissDrag = { dyPx ->
                        if (panelPx > 0f) progress = (progress - dyPx / panelPx).coerceIn(0f, 1f)
                    },
                    // 松手和从空白处拖是同一套吸附：过 70% 就收，否则弹回去
                    onDismissDragEnd = { settleTo(if (progress > 0.7f) 1f else 0f) },
                )
            }
        }
    }
}

@Composable
private fun LocalImage(
    item: GalleryItem,
    modifier: Modifier,
    /** 这一页是不是 pager 当前停住的那页；被翻走时把缩放还原 */
    isActive: Boolean,
    /** 单击图片：切换沉浸（收起 UI / 叫回 UI） */
    onClick: () -> Unit,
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
                decodeUri(
                    context.contentResolver,
                    item.uri,
                    PREVIEW_TARGET_PX,
                    // 大图必须 ARGB_8888：RGB_565 红蓝每通道只有 32 级色阶，
                    // 色彩丰富的图会看到一条条「色彩断层」，系统图库之所以平滑就是因为它按 8888 解码。
                    // 720p 一张约 3.5MB，内存完全扛得住。
                    Bitmap.Config.ARGB_8888,
                )?.asImageBitmap()
            }.getOrNull()
        }
        if (full != null) bitmap = full
    }

    bitmap?.let {
        ZoomableImage(
            bitmap = it,
            contentDescription = item.displayName,
            isActive = isActive,
            onClick = onClick,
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
    /** 单击回调：只认「点一下」，双击 / 缩放后拖动都不会走到这里 */
    onClick: () -> Unit,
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
            // 单击：切换沉浸。Telephoto 自己就有「等过双击窗口再算单击」的时序，
            // 所以和下面的双击缩放不会互相抢
            onClick = { onClick() },
            // 双击：1x ↔ 2.5x。已经放到更大时双击直接回原位
            onDoubleClick = DoubleClickToZoomListener.cycle(maxZoomFactor = DOUBLE_TAP_ZOOM),
        ),
    )
}

/**
 * 下滑关闭的手势。
 *
 * 只认「明显往下」的单指拖动：
 * - 横向拖动（翻页）、向上拖动（叫分享面板）都在判定阶段就放弃，一个像素都不消费；
 * - 更深的层已经消费了拖动（图片放大后平移、pager 正在翻页）也不抢；
 * - 一旦往下超过 touch slop 就消费掉，外面同一次拖动的手势（分享面板那个）看到「已消费」会自动让位。
 *
 * 位移直接写回调用方（普通状态），绘制层读它，拖动过程中不触发重组；
 * 松手只把速度交出去，关不关、怎么回弹由调用方决定。
 */
@Composable
private fun dismissDragModifier(
    /** 按下的这一刻位移已经是多少（上一次回弹动画还没跑完时，从那儿接着拖） */
    startOffset: () -> Float,
    /** 跟手位移（px，向下为正） */
    onDrag: (px: Float) -> Unit,
    /** 松手回调：竖直速度（px/s，向下为正） */
    onRelease: (velocity: Float) -> Unit,
    /** 此刻能不能接这个手势（分享面板开着时不能，那一下是用来收面板的） */
    enabled: () -> Boolean,
): Modifier {
    // pointerInput 的协程体只启动一次，捕获的 lambda 不会跟着重组更新，包一层保证读到最新的
    val latestEnabled by rememberUpdatedState(enabled)
    val latestStart by rememberUpdatedState(startOffset)
    val latestDrag by rememberUpdatedState(onDrag)
    val latestRelease by rememberUpdatedState(onRelease)

    return remember {
        Modifier.pointerInput(Unit) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!latestEnabled()) return@awaitEachGesture

                var dy = 0f
                var dx = 0f
                var base = 0f
                var claimed = false
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break

                    if (!claimed) {
                        if (change.isConsumed) return@awaitEachGesture
                        dy += change.position.y - change.previousPosition.y
                        dx += change.position.x - change.previousPosition.x
                        if (dy > slop && dy > abs(dx) * 1.2f) {
                            // 明显往下：这一下归我们
                            change.consume()
                            tracker.addPointerInputChange(change)
                            claimed = true
                            base = latestStart()
                            latestDrag(base + dy)
                        } else if (dy < -slop || abs(dx) > slop) {
                            // 往上 = 叫面板，横着 = 翻页
                            return@awaitEachGesture
                        }
                    } else {
                        tracker.addPointerInputChange(change)
                        change.consume()
                        dy += change.position.y - change.previousPosition.y
                        // 只允许往下：往上推没有「把图收回去」的语义，硬拉只会让画面飘走
                        latestDrag((base + dy).coerceAtLeast(0f))
                    }
                }

                if (!claimed) return@awaitEachGesture
                latestRelease(tracker.calculateVelocity().y)
            }
        }
    }
}

/**
 * 横屏时把状态栏收起来。
 *
 * 横屏本来就是「想把画面看大一点」，而横屏最缺的正是高度 —— 状态栏那一条是白送的。
 * 收起来之后不用再补偿任何东西：[MochiTitleBar] 内部的 `statusBarsPadding()` 读的就是这个 inset，
 * 系统不报状态栏的高度了，顶栏自己就贴到屏幕顶部；下面图片区、信息面板用的 [topInset] 同理。
 *
 * 没有把系统栏设成「永久隐藏」（`BEHAVIOR_SHOW_BARS_BY_SWIPE` 那种）：看时间、看电量还是偶尔要做的事，
 * 手指从顶边往下划一下能临时叫出来，过一会儿自己再缩回去，这个分寸刚好。
 *
 * 转回竖屏、或者离开这一页时必须把状态栏叫回来 —— 否则图库页顶上会光秃秃的。
 */
@Composable
private fun LandscapeStatusBar(hide: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, hide) {
        val controller = view.context.findActivityOrNull()
            ?.window
            ?.let { WindowCompat.getInsetsController(it, view) }
        if (hide && controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            // 新建的组合一挂上就会先 dispose 掉旧的：hide 从 true 变成 false 时，
            // 这里是「先叫回来」再按新状态什么都不做，同一帧里完成，看不到闪
            controller?.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}

/**
 * 沉浸看图时把状态栏 / 导航栏的图标换成浅色。
 *
 * 背景一旦变成纯黑，主题里那套「浅色主题用深色图标」就看不见了，所以这里临时接管一次：
 * 沉浸时强制浅色图标，退出沉浸或离开预览页时还给主题（主题是深色就还是浅色）。
 *
 * 只写窗口的图标深浅，不动透明度 / 安全区 —— mochi 的 edge-to-edge 保持不变。
 */
@Composable
private fun ImmersiveSystemBars(dark: Boolean) {
    val view = LocalView.current
    // 主题本身是深色时图标本来就是浅色，不用跟着沉浸状态再动一次
    val themeIsDark = MochiTheme.colorScheme.isDark
    val lightIcons = dark || themeIsDark

    DisposableEffect(view, lightIcons, themeIsDark) {
        val controller = view.context.findActivityOrNull()
            ?.window
            ?.let { WindowCompat.getInsetsController(it, view) }
        controller?.apply {
            isAppearanceLightStatusBars = !lightIcons
            isAppearanceLightNavigationBars = !lightIcons
        }
        onDispose {
            // 离开预览（或明暗切换）时还原：键一变就是"先还原再按新值设置"，
            // 这两步发生在同一次组合里，不会渲染出中间态
            controller?.apply {
                isAppearanceLightStatusBars = !themeIsDark
                isAppearanceLightNavigationBars = !themeIsDark
            }
        }
    }
}

/**
 * 底栏的一格：图标在上、文字在下（iOS 相册那种）。
 *
 * 固定 66dp 宽是为了三格等宽 —— 文字长短不同也不会让整条胶囊抖；
 * 高度交给内容（25dp 图标 + 一行 11sp 文字），比 Mochi 那个 44dp 见方的纯图标按钮高一点，
 * 所以这里没用固定高度的 MochiBarGroup，胶囊和底色在外面自己拼。
 *
 * @param onClick null = 这一格本身不是按钮，点击交给外面包着它的下拉菜单
 */
@Composable
private fun PreviewActionItem(
    label: String,
    icon: String,
    onClick: (() -> Unit)?,
) {
    val content = MochiButtonDefaults.barColors().content
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
        modifier = Modifier
            .width(66.dp)
            // 按压反馈也裁成胶囊：胶囊里的格子再用圆角矩形会显得方
            .clip(MochiCapsule)
            // 和分享面板里的格子一样用基础 clickable：要的是整格点击区，不要额外的底色
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
    ) {
        MochiIonicon(
            name = icon,
            size = 25.dp,
            tint = content,
            // 下面就有文字，读屏读文字即可
            contentDescription = null,
        )
        Text(
            text = label,
            style = MochiTheme.textStyles.labelSmall,
            color = content,
        )
    }
}

/** 从 Compose 的 Context 往上找出宿主 Activity（状态栏相关只能通过它的 window 拿）。 */
private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

/**
 * 横屏时顶栏右侧那一组操作：分享 / 删除 / 更多。
 *
 * 转过方向之后底栏那一条没地方待了（横屏本来就矮），这三格搬进顶栏、共用一枚胶囊
 * （[MochiBarGroup] 的规矩：几格挨在一起，底色只画一份），贴在屏幕右边缘收尾，
 * 和左边的返回按钮一左一右把顶栏撑住。
 *
 * 旋转按钮不在这里 —— 它是单独一颗，见 MochiTitleBar 的 actions。
 *
 * @param moreMounted 「更多」的下拉还挂不挂着：点掉菜单里任何一项之后它会暂时被摘出组合
 *   （见 PreviewPage 里的 moreMenuMounted），那段时间这一格退化成静态图标，胶囊不会忽然少一格
 */
@Composable
private fun PreviewActionGroup(
    onShare: () -> Unit,
    deleteExpanded: Boolean,
    onDeleteExpandedChange: (expanded: Boolean) -> Unit,
    deleteActions: ImmutableList<MochiDialogAction>,
    moreExpanded: Boolean,
    onMoreExpandedChange: (expanded: Boolean) -> Unit,
    moreItems: ImmutableList<MochiItem>,
    onMoreItemClick: (index: Int) -> Unit,
    moreMounted: Boolean,
) {
    MochiBarGroup {
        MochiBarGroupItem(onClick = onShare) {
            MochiIonicon(name = "share", size = 22.dp, contentDescription = "分享")
        }
        // 删除：外面套一列确认，和底栏那份是同一套
        DeleteActionSlot(
            expanded = deleteExpanded,
            onExpandedChange = onDeleteExpandedChange,
            actions = deleteActions,
            // 和旁边几格一样高：栏按钮那个 44dp，矮一截会让胶囊看着缺角
            buttonMinHeight = MochiButtonDefaults.BarItemSize,
        ) {
            BarIconCell(icon = "trash", label = "删除")
        }
        // 更多：用组里的下拉，菜单展开时整枚胶囊会变形成菜单（组自动让位）
        if (moreMounted) {
            MochiBarGroupDropdownItem(
                expanded = moreExpanded,
                onExpandedChange = onMoreExpandedChange,
                items = moreItems,
                onItemClick = onMoreItemClick,
            ) {
                MochiIonicon(name = "ellipsis-horizontal", size = 22.dp, contentDescription = "更多")
            }
        } else {
            // 下拉被摘掉、面板正在升起的那一小会儿：画成静态格子，组的宽度不跳
            BarIconCell(icon = "ellipsis-horizontal", label = "更多")
        }
    }
}

/**
 * 「删除」那一格：点一下从格子上方长出一列确认（iOS 26 那种），危险项标红、取消在最后，
 * 点外面就是取消。
 *
 * 横屏时这一格在顶栏、竖屏时在底栏。长出来的确认列、背后真正干的活（移到回收站）必须一模一样，
 * 所以整套包在这里，只有「这一格长什么样」交给调用方（[content]）。
 *
 * @param buttonMinHeight 这一格的最小高度：底栏的格子由内容自己撑开（0dp），
 *   顶栏的要和 44dp 的栏按钮对齐
 */
@Composable
private fun DeleteActionSlot(
    expanded: Boolean,
    onExpandedChange: (expanded: Boolean) -> Unit,
    actions: ImmutableList<MochiDialogAction>,
    buttonMinHeight: Dp,
    content: @Composable () -> Unit,
) {
    MochiConfirmationDialogBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        actions = actions,
        title = "要移到回收站吗？",
        message = "30 天后自动清理，期间可以在系统相册里恢复。",
        // 这一格自己不画底色：底栏那枚胶囊 / 顶栏那枚按钮组已经是底了
        colors = MochiDropdownDefaults.dropdownColors(
            buttonColor = Color.Transparent,
            buttonContentColor = MochiButtonDefaults.barColors().content,
        ),
        // Detach：确认列在格子外面长出来，格子本身留在原位不被盖住
        behavior = MochiDropdownDefaults.iconBehavior(
            openMode = MochiOpenMode.Detach,
            align = MochiAlign.Center,
        ),
        buttonPadding = PaddingValues(0.dp),
        buttonMinHeight = buttonMinHeight,
    ) {
        content()
    }
}

/**
 * 「更多」那一格：点一下从格子上方长出一列菜单（用其他应用打开 / 复制到剪贴板 / 信息）。
 *
 * 和 [DeleteActionSlot] 同一套思路 —— 横竖两处共用这一份，只有格子的长相不同。
 * 顶栏那边没用它：组里的下拉要用 [MochiBarGroupDropdownItem]，菜单展开时整组才能变形成菜单。
 */
@Composable
private fun MoreActionSlot(
    expanded: Boolean,
    onExpandedChange: (expanded: Boolean) -> Unit,
    items: ImmutableList<MochiItem>,
    onItemClick: (index: Int) -> Unit,
    content: @Composable () -> Unit,
) {
    MochiDropdown(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        items = items,
        onItemClick = onItemClick,
        // 格子自己不画底色（底栏的胶囊已经是底），图标色跟栏按钮走
        colors = MochiDropdownDefaults.dropdownColors(
            buttonColor = Color.Transparent,
            buttonContentColor = MochiButtonDefaults.barColors().content,
        ),
        behavior = MochiDropdownDefaults.iconBehavior(
            openMode = MochiOpenMode.Detach,
            align = MochiAlign.Center,
        ),
        menuWidth = 196.dp,
        buttonPadding = PaddingValues(0.dp),
        buttonMinWidth = 0.dp,
        buttonMinHeight = 0.dp,
    ) {
        content()
    }
}

/**
 * 顶栏按钮组里的一格纯图标（横屏时「删除」「更多」退化成静态格子的那种情况也用它）。
 *
 * 尺寸严格对齐 [MochiBarGroupItem] 的 44dp 见方：组里混着下拉格的时候，
 * 它不能比旁边几格瘦一圈，否则胶囊里的图标疏密不匀。
 */
@Composable
private fun BarIconCell(icon: String, label: String) {
    Box(
        Modifier.size(MochiButtonDefaults.BarItemSize),
        contentAlignment = Alignment.Center,
    ) {
        MochiIonicon(
            name = icon,
            size = 22.dp,
            // 一格只有图标没有文字，读屏得靠这个描述
            contentDescription = label,
        )
    }
}

/**
 * 面板顶部那条小横杆（纯视觉，跟 mochi 的 [ui.feice.mochi.basic.MochiSheet] 同款）。
 *
 * 规格对齐 mochi：宽 36dp、高 5dp、两端半圆、离面板顶边 6dp、居中；
 * 颜色取 `onSurfaceVariant` 35% —— 有形状但不抢内容，暗示「这块可以往下拖」。
 *
 * 为什么是「画」而不是摆一个 Box：摆进布局就要占 5dp 加上下边距，
 * 分享面板的标题、信息面板的首行会被整体推下去，本来正好卡在圆角里的排版就散了。
 * 画在所有内容之上、不参与测量，位置固定；内容的 content padding 里本来就留了这一段空白。
 *
 * 只管长相，手势还是外面那一份（见 PreviewContent 的 pointerInput 和 InfoPanel 里的下滑判定）。
 */
@Composable
private fun Modifier.panelGrabber(): Modifier {
    // 颜色在组合期取好：draw 阶段读不到 MochiTheme
    val color = MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    return drawWithContent {
        drawContent()
        val width = 36.dp.toPx()
        val height = 5.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset((size.width - width) / 2f, 6.dp.toPx()),
            size = Size(width, height),
            cornerRadius = CornerRadius(height / 2f),
        )
    }
}

/**
 * 预览页底部面板装什么。
 *
 * 两种内容共用同一块面板：同一个升起进度、同一套上滑手势、同一个收起动画，
 * 差别只在里面画的东西。
 */
private enum class PreviewPanel { Share, Info }

/**
 * 底部「信息」面板：和分享面板同一块底、同一个升起动画，区别是它有固定高度 ——
 * 从屏幕底部一直到顶栏下边缘（顶层那个 `maxHeight - 状态栏 - 顶栏` 传进来），
 * 撑满中间这一整块，内容多了在里面滚。
 *
 * 没有标题栏：内容直接铺满，滚动视口就是整块面板，边距只用 content padding；
 * 滚到边上由 mochi 的列表渐隐收住，不靠一条硬边切开。
 *
 * 行数由 [loadMediaDetails] 决定：常用的直接列出来，技术向的（类型、尺寸、修改时间）收在
 * 「更多信息」后面，点一下才展开，免得一打开就是一整页数字。
 */
@Composable
private fun InfoPanel(
    navBottom: Dp,
    rows: List<Pair<String, String>>,
    /** 收在「更多信息」后面的那几行；空的话那条入口就不显示 */
    extraRows: List<Pair<String, String>>,
    /** 文件路径：也收在「更多信息」里，单独渲染成可点复制的一行；null 就不显示 */
    path: String?,
    /** 复制完给一句提示（「已复制路径」） */
    onToast: (String) -> Unit,
    /** 当前这张图：第一行的游戏封面和标题都从它取 */
    item: GalleryItem?,
    /** 面板整体高度：顶栏下边缘到底部，两边对齐，看着像一整页信息 */
    height: Dp,
    /** 面板内往下拖：位移交给上层换算成收起进度 */
    onDismissDrag: (dyPx: Float) -> Unit,
    /** 松手：由上层按当前进度决定收起还是弹回去 */
    onDismissDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MochiTheme.colorScheme
    // 面板的圆角形状：底色的形状和内容的裁剪共用同一份，圆角处不会露出方角
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    // 滚动状态自己拿着：渐隐那层要读它的位置来算每条边的深浅
    val scroll = rememberScrollState()
    // 「更多信息」有没有展开。面板本身关掉再开就重置了，不跨图记忆 ——
    // 大多数人要看的还是上面那几行
    var extraExpanded by remember { mutableStateOf(false) }

    // 面板本身只负责底色：内容区铺满整块面板（上下都到边），
    // 边距交给滚动内容自己的 padding —— 不再用一个内缩的视口把内容硬切在一条边上
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(color = scheme.surfaceContainerHigh, shape = shape)
            // 顶部小横杆：画在内容之上，不占布局
            .panelGrabber()
            // 面板里的下滑收面板。内容区现在铺满了整块面板，纵向拖动全被里面的列表接走，
            // 最外层那个手势收不到了，所以在这里补一份：
            // 放在 Initial 里先看一眼（在列表之前拿到事件），
            // 列表已经滚到顶、手指还在往下拖 → 这一下算收面板，把事件吃掉；
            // 其余情况原样放行，列表照常滚
            .pointerInput(scroll) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    // 按下也在 Initial 里拿：后面每一帧都读 Initial，前后保持在同一个 pass 里判断
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var dy = 0f
                    var claimed = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (!claimed) {
                            // 上层已经处理过了，或者列表没在顶部：都不归面板管
                            if (event.changes.any { it.isConsumed } || scroll.value > 0) {
                                return@awaitEachGesture
                            }
                            dy += event.calculatePan().y
                            when {
                                // 往上拖 = 继续看下面的内容，放给列表
                                dy < -slop -> return@awaitEachGesture
                                // 过了触摸阈值还在往下拖：从现在起归面板，列表不许跟着动
                                dy > slop -> {
                                    claimed = true
                                    event.changes.forEach { it.consume() }
                                    onDismissDrag(dy)
                                }
                            }
                        } else {
                            val pan = event.calculatePan().y
                            dy += pan
                            event.changes.forEach { it.consume() }
                            onDismissDrag(pan)
                        }
                    } while (event.changes.any { it.pressed })

                    // 只有真的拖动过才吸附：点一下列表（比如点「更多信息」）不能被当成收面板
                    if (claimed) onDismissDragEnd()
                }
            },
    ) {
        // 滚动视口 = 整块面板。拖动会被这里吃掉，外层那个「下滑收面板」看到已消费就不会跟着动
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 按面板圆角裁一下：滚上来的内容不会从圆角外面露出来
                .clip(shape)
                // mochi 的列表渐隐：还能往那边滚，那一边就渐隐；滚到头那一边就是实的
                .mochiScrollFadeMask(scroll)
                // 视口先铺满，再滚；padding 写在 verticalScroll 后面，
                // 相当于 LazyColumn 的 contentPadding —— 跟着内容一起滚，而不是切一刀
                .verticalScroll(scroll)
                // 四边用同一个 24dp：上下和左右一致，滚到底 / 滚到顶的时候，
                // 内容离边的距离和左右两边看起来一样远（底边还要再加系统导航栏那一段）
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = navBottom + 24.dp),
        ) {
            // 第一行：游戏封面 + 游戏名。封面走 GameIcon（筛选菜单里同款，按 titleId
            // 从网络/缓存取），标题用这张图按语言偏好解出来的游戏名。
            // 解不出游戏名（用户改过名、归到「其他」=未知游戏）就整栏不显示，
            // 免得摆一张没内容的灰块占位，还白占地方。
            //
            // 只按游戏本身做模糊替换：横滑到同一游戏的另一张截图时 key 不变，封面和标题纹丝不动；
            // 换了游戏才由 Mochi 糊一下交叉过去。targetState 存的是值本身，退场的旧槽位
            // 拿到的是旧值，不会被下一张图中途改掉
            MochiBlurCrossfade(
                targetState = item?.titleId to item?.gameName,
                modifier = Modifier.fillMaxWidth(),
                transition = MochiBlurTransitions.Subtle,
                contentAlignment = Alignment.CenterStart,
            ) { (titleId, gameName) ->
                if (gameName != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 和下面元数据之间多留点空，封面不至于贴着信息行
                            .padding(bottom = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val coverSize = 88.dp
                        if (titleId != null) {
                            // 大封面用更小的圆角（8%），比筛选菜单的小图标方一点、更像封面
                            GameIcon(titleId = titleId, size = coverSize, cornerRatio = 0.08f)
                        } else {
                            // 有游戏名但没 titleId：留同尺寸占位，标题起始位置才不会跳
                            Box(
                                Modifier
                                    .size(coverSize)
                                    .clip(RoundedCornerShape(coverSize * 0.08f))
                                    .background(scheme.onSurfaceVariant.copy(alpha = 0.16f)),
                            )
                        }
                        Text(
                            text = gameName,
                            style = MochiTheme.textStyles.titleMedium,
                            color = scheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 其余元数据行：主信息里剩下的都在这儿，均分两列排布。
            // 标签固定不动，只有这一项的值真的变了才做模糊替换：
            // 同一游戏里横滑，名称、大小这些多数都一样，就只有时间/大小那几行轻轻过渡，
            // 整块面板和没变的行都保持清晰
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { (label, value) -> InfoRow(label = label, value = value) }
            }

            // ---------- 更多信息 ----------
            // 技术向的字段（类型、尺寸、修改时间）平时收起来：一打开就是满满一页数字，
            // 没几个人看得下去。要查的时候点一下「更多信息」再展开
            if (extraRows.isNotEmpty() || path != null) {
                // 整块高度在长 / 在收，不是同一帧里硬闪出来
                AnimatedVisibility(
                    visible = extraExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(
                        // 上间距放在这一块里面：收起来时跟着一起消失，不会留一条空档
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        extraRows.forEach { (label, value) -> InfoRow(label = label, value = value) }
                        // 路径排最后：字多、换行，放中间会把别的行挤散
                        if (path != null) InfoPathRow(path = path, onToast = onToast)
                    }
                }
                Text(
                    text = if (extraExpanded) "收起" else "更多信息",
                    style = MochiTheme.textStyles.footnote,
                    color = scheme.primary,
                    modifier = Modifier
                        // 自己带上间距：上面那块展开 / 收起时高矮变化，这条的位置跟着挪，间距不变
                        .padding(top = 12.dp)
                        // 点击区上下各扩 6dp，手指好戳；圆角只为了让涟漪不方
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { extraExpanded = !extraExpanded }
                        .padding(vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * 「更多信息」里的文件路径行。
 *
 * 和普通行长得不一样：值用主色（一眼看出这是能操作的东西），整行可点，点一下把完整路径
 * 塞进剪贴板 —— 排查问题、发给别人「这张图在哪」的时候要的就是这一串。
 *
 * 路径比较长，允许换行，不省略：省略成 `…/NShelf/2026…jpg` 就白给了。
 */
@Composable
private fun InfoPathRow(path: String, onToast: (String) -> Unit) {
    val scheme = MochiTheme.colorScheme
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 整行都能点，不用非得戳中那一长串字；圆角只为了让涟漪不方
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val copied = clipboard != null && runCatching {
                    clipboard.setPrimaryClip(ClipData.newPlainText("文件路径", path))
                }.isSuccess
                if (copied) onToast("已复制路径")
            }
            // 点击区上下各扩 4dp：文字换行后行高本来就不小，再大就散了
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "路径",
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.width(76.dp),
        )
        Text(
            text = path,
            style = MochiTheme.textStyles.footnote,
            color = scheme.primary,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 信息面板里的一行：左边固定宽度的标签，右边是值。
 *
 * 值用 [MochiBlurCrossfade] 包着：横滑到同一游戏的另一张图时，多数行都一样、
 * 保持清晰，只有真的变了的那几行糊切过去。
 */
@Composable
private fun InfoRow(label: String, value: String) {
    val scheme = MochiTheme.colorScheme
    // 用标签做身份：视频比图片多一行「时长」时，插入那一行不会把后面的值串到别人身上
    key(label) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = label,
                style = MochiTheme.textStyles.footnote,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.width(76.dp),
            )
            MochiBlurCrossfade(
                targetState = value,
                modifier = Modifier.weight(1f),
                transition = MochiBlurTransitions.Subtle,
                contentAlignment = Alignment.CenterStart,
            ) { text ->
                Text(
                    text = text,
                    style = MochiTheme.textStyles.footnote,
                    color = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 顶栏副标题、信息行里的完整时间：年月日 + 时分，跟着系统区域设置。 */
private fun formatFullTime(context: Context, millis: Long): String = DateUtils.formatDateTime(
    context,
    millis,
    DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
)

/** 录像时长：不足一小时用「分:秒」，超过一小时的头部自然就变成「时:分:秒」。 */
private fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/** MediaStore 里这一条能读到的元数据；查不到 / 为空的项留 null 或 0。 */
private class MediaMeta(
    val mime: String? = null,
    val size: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val dateTaken: Long = 0,
    val dateModified: Long = 0,
    val duration: Long = 0,
    /** 绝对路径（DATA 列）；部分机型 / 权限状态下会是 null */
    val data: String? = null,
    /** `Pictures/NShelf/` 这种相对目录，末尾带斜杠 */
    val relativePath: String? = null,
)

/**
 * 信息面板要显示的内容，按「要不要点开才给看」分两撮：
 * - [primary]：一打开就摆出来的，多数时候人想知道的就这几行
 * - [extra]：技术向 / 少用的字段，收在「更多信息」后面，点了才展开
 */
private class MediaDetails(
    val primary: List<Pair<String, String>> = emptyList(),
    val extra: List<Pair<String, String>> = emptyList(),
    /**
     * 文件在手机上的路径。
     *
     * 不放进 [extra] 里：它要单独渲染（主色、整行可点复制），不是普通的「标签 → 值」。
     * 拿不到（查询失败、列被裁掉）就是 null，面板少这一行。
     */
    val path: String? = null,
)

/**
 * 把一张图 / 一段录像能拿到的信息都读出来，拼成「标签 to 值」。
 *
 * 全部走 MediaStore 的列，不解码图片本身：快，也不会把大图整张读进内存。
 * 只有视频才有的列（时长）按类型分开查，免得在 Images 表上找不到 DURATION 直接抛异常。
 * 查询失败就只剩最基本的两三条（名称、加入时间、URI），面板不至于空着。
 */
// DATA 列在 API 29 起标了废弃，但它是唯一能直接拿到绝对路径的办法，
// 替代方案（按 volume 自己拼）反而更容易和系统登记的路径不一致
@Suppress("DEPRECATION")
private suspend fun loadMediaDetails(
    context: Context,
    item: GalleryItem,
): MediaDetails = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val columns = mutableListOf(
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.WIDTH,
        MediaStore.MediaColumns.HEIGHT,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.DATE_TAKEN,
        // 拼文件路径用：DATA 是绝对路径（已废弃但 MediaStore 里仍然有值），
        // RELATIVE_PATH 是退路（拿不到 DATA 时至少能给出「Pictures/NShelf/xxx.jpg」）
        MediaStore.MediaColumns.DATA,
        MediaStore.MediaColumns.RELATIVE_PATH,
    )
    if (item.isVideo) columns += MediaStore.MediaColumns.DURATION

    val meta = runCatching {
        resolver.query(item.uri, columns.toTypedArray(), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null

            fun text(column: String): String? {
                val index = cursor.getColumnIndex(column)
                if (index < 0 || cursor.isNull(index)) return null
                return cursor.getString(index)
            }

            fun number(column: String): Long {
                val index = cursor.getColumnIndex(column)
                if (index < 0 || cursor.isNull(index)) return 0L
                return cursor.getLong(index)
            }

            MediaMeta(
                mime = text(MediaStore.MediaColumns.MIME_TYPE),
                size = number(MediaStore.MediaColumns.SIZE),
                width = number(MediaStore.MediaColumns.WIDTH).toInt(),
                height = number(MediaStore.MediaColumns.HEIGHT).toInt(),
                dateTaken = number(MediaStore.MediaColumns.DATE_TAKEN),
                dateModified = number(MediaStore.MediaColumns.DATE_MODIFIED),
                duration = number(MediaStore.MediaColumns.DURATION),
                data = text(MediaStore.MediaColumns.DATA),
                relativePath = text(MediaStore.MediaColumns.RELATIVE_PATH),
            )
        }
    }.getOrNull() ?: MediaMeta()

    // 一打开就看得见的那几行：名称、大小、时长、拍摄时间、加入相册
    val primary = buildList {
        add("名称" to item.displayName)
        // 游戏名不再单独列一行：它和封面已经提到面板第一行的标题里了，
        // 避免同一款游戏在面板里出现两次（见 InfoPanel 的首行）
        if (meta.size > 0) add("大小" to Formatter.formatShortFileSize(context, meta.size))
        if (meta.duration > 0) add("时长" to formatDuration(meta.duration))
        // DATE_TAKEN 只有相机拍 / 部分来源会写，没有就不显示
        if (meta.dateTaken > 0) add("拍摄时间" to formatFullTime(context, meta.dateTaken))
        // 加入相册留着：「这张图什么时候到我手机上的」下载 / 接收来的图只有它说得清，
        // 而且拍摄时间缺失时（截图、转发图）它就是唯一的时间线索。它比修改时间有用得多
        add("加入相册" to formatFullTime(context, item.dateAdded * 1000L))
    }

    // 收在「更多信息」后面的：类型、尺寸都是技术字段，日常看图的没人关心；
    // 修改时间更没用 —— 没编辑过的图，它就等于文件落盘时间，和上面两行基本重复，
    // 真改过的图又极少，为它常驻一行不值
    val extra = buildList {
        add("类型" to (meta.mime ?: if (item.isVideo) "video" else "image"))
        if (meta.width > 0 && meta.height > 0) add("尺寸" to "${meta.width} × ${meta.height}")
        if (meta.dateModified > 0) add("修改时间" to formatFullTime(context, meta.dateModified * 1000L))
    }

    // 文件路径（单独渲染，主色 + 可点复制）：优先 DATA 的绝对路径；
    // 拿不到就退成「Pictures/NShelf/xxx.jpg」这种相对路径，至少还能看出在哪个相册文件夹里
    val path = meta.data?.takeIf { it.isNotBlank() }
        ?: meta.relativePath?.takeIf { it.isNotBlank() }?.let { "$it${item.displayName}" }

    // withContext 的最后一个表达式就是返回值，这里不能写 return
    MediaDetails(primary = primary, extra = extra, path = path)
}

/** 分享面板里一个图标（含「更多」那格底色块）的边长 */
private val APP_ICON_SIZE = 48.dp

/** 图标圆角：跟着边长走，和系统分享面板一个比例 */
private val APP_ICON_CORNER = 12.dp

/** 横向滚动两侧渐隐的长度：比 24dp 的内边距短一点，滚到边上时图标不会被糊掉大半 */
private val FADE_EDGE = 20.dp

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
            .fillMaxWidth()
            .background(
                color = scheme.surfaceContainerHigh,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            )
            // 顶部小横杆：和分享面板、信息面板同一条，画出来不占布局
            .panelGrabber(),
    ) {
        Text(
            text = "分享",
            style = MochiTheme.textStyles.titleSmall,
            color = scheme.onSurface,
            // 标题不属于滚动区，左右的 24dp 自己带
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp),
        )
        Spacer(Modifier.height(16.dp))

        // 图标横向排开，一屏放不下就左右滑：微信 / QQ / 微博 / 小红书全装了的时候，
        // 竖屏一行排到「更多」早出屏幕了，滑一下才能看见它
        val scroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 左右两边的渐变遮罩：内容滑到边上就渐隐成透明，不会有半截图标被生硬切断。
                // 跟着滚动位置走 —— 滚到头的那一边就是实的，只有确实还有内容的那边才遮
                // （放在 horizontalScroll 外面，遮的是这一行自己画出来的像素）
                .mochiScrollFadeMask(state = scroll, extent = FADE_EDGE, vertical = false)
                // 滚动区保持整屏宽，左右内边距写在 horizontalScroll 里面：
                // 滑到头时图标可以一直滑到屏幕边缘，不会在 24dp 那里被硬切一刀
                .horizontalScroll(scroll)
                .padding(start = 24.dp, end = 24.dp, bottom = navBottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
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
 * 有细分渠道的（微信、QQ）用 Mochi 的 [MochiDropdown] 包住图标：长按从图标上方长出菜单，
 * 手指都不用抬，按住滑到某一项松手就选中；轻点则直接分享给这个 App（让它自己弹分享面板）。
 * 没有细分的直接分享。
 *
 * 用长按而不是按下即开：图标排在一行里（还能左右滑），一摸到就弹菜单会让人没法好好滑，
 * 也容易误触。mochi 的 demo 里这两种触发方式都有，这里选「按下即开」的反面。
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
        // Detach：面板在图标外面长出来（中间有一段融球颈），图标本身留在原位不被盖住。
        // trigger = LongPress：长按才弹菜单，摸着图标不会立刻跳出来（图标行本身还能左右滑）
        behavior = MochiDropdownDefaults.iconBehavior(
            openMode = MochiOpenMode.Detach,
            align = MochiAlign.Start,
        ).copy(trigger = MochiTrigger.LongPress),
        // 长按模式下轻点不会开菜单，正好拿来做「直接分享」：不选渠道，交给 App 自己弹面板
        onClick = { onShare(app, null) },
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
            .size(APP_ICON_SIZE)
            .clip(RoundedCornerShape(APP_ICON_CORNER)),
    )
}

/** 「更多」：调系统分享菜单。 */
@Composable
private fun ShareMoreTarget(onClick: () -> Unit) {
    val scheme = MochiTheme.colorScheme
    ShareTargetShell(label = "更多", onClick = onClick) {
        Box(
            modifier = Modifier
                .size(APP_ICON_SIZE)
                .clip(RoundedCornerShape(APP_ICON_CORNER))
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            MochiIonicon(
                name = "ellipsis-horizontal",
                size = 22.dp,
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
            .clip(RoundedCornerShape(APP_ICON_CORNER))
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
    val sizePx = with(LocalDensity.current) { APP_ICON_SIZE.roundToPx() }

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
        // 录像给 video/*，图片给 image/*：写死 image 的话，微信 / QQ 拿到一段 mp4
        // 会当成非法附件直接吞掉，点了像没反应
        type = if (item.isVideo) "video/*" else "image/*"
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

/**
 * 用别的应用打开这一张：图片给 image 类型，录像给 video 类型。
 *
 * 底栏「更多」里的那一项：把 uri 交给系统选择器，失败（没装能处理的应用）就安静地什么都不做。
 * 视频播不了的时候（编解码不认），这也是唯一的一条退路。
 */
private fun openWithOtherApp(context: Context, item: GalleryItem) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(item.uri, if (item.isVideo) "video/*" else "image/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(intent) }
}

/**
 * 把这张图放进系统剪贴板。
 *
 * 做法是「拷一份到缓存目录，再用 FileProvider 换成 content:// 地址」：
 * - 直接把 MediaStore 的地址丢进剪贴板，部分 App（微信之类）粘贴时读不出来，
 *   因为系统授出去的是那一条媒体项自己的 URI，对方拿不到读权限；
 * - 走 FileProvider 的地址，粘贴时系统会按 clip 里的 URI 临时授权，兼容性好得多。
 *
 * 拷的是**原始字节**（openInputStream → copyTo），不解码再编码：画质一点不掉，
 * 也不用把整张图读进内存。Switch 截图 720p 也就几百 KB，这点 IO 是瞬时的。
 * 每次复制先把上一次的副本删掉 —— 剪贴板同一时刻只装得下一张。
 *
 * @return 真的写进剪贴板了才 true（中间任何一步失败都返回 false，调用方据此决定要不要提示）
 */
private suspend fun copyImageToClipboard(context: Context, item: GalleryItem): Boolean {
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "clipboard")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }

            val target = File(dir, item.displayName.ifBlank { "image" })
            context.contentResolver.openInputStream(item.uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.takeIf { it.length() > 0L }
        }.getOrNull()
    } ?: return false

    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull() ?: return false

    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    // newUri 会顺带按 FileProvider 的映射填好 MIME（image/jpeg 之类），粘贴方按这个类型识别
    return runCatching {
        clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, item.displayName, uri))
    }.isSuccess
}
