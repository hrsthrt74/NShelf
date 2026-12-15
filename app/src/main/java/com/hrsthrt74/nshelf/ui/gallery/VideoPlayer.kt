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

package com.hrsthrt74.nshelf.ui.gallery

import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.hrsthrt74.nshelf.data.GalleryItem
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.rememberMochiHaptics
import kotlin.math.abs

/** 还不知道视频尺寸时，先按 Switch 录屏的 16:9 摆位，拿到真实尺寸再换。 */
internal const val DEFAULT_VIDEO_ASPECT = 16f / 9f

/** 进度多久刷新一次。200ms 够顺滑，又不至于每秒五次重组把进度条抖出毛刺。 */
private const val PROGRESS_TICK_MS = 200L

/**
 * 拖动预览的兜底超时：一次 seek 发出去之后，最多等这么久就把「名额」还回来。
 *
 * 正常节奏由 [VideoPlaybackState] 里那个 `onRenderedFirstFrame` 回调掌握 —— 那是「画面真的画出来了」
 * 的信号。万一某一次 seek 没能产生新帧（解码器抖一下、同一个帧被跳过），回调就不会来；
 * 没有这道兜底，预览会永远卡在那一帧上。400ms 比任何一次正常 seek 都宽裕，又短到用户只当成
 * 「这一下没跟上」，不会觉得卡死。
 */
private const val PREVIEW_SEEK_TIMEOUT_MS = 400L

/** 双击左右两侧快进 / 倒退的步长。 */
private const val DOUBLE_TAP_SEEK_MS = 5_000L

/**
 * 双击快进 / 倒退的热区宽度（占页面宽度的比例）。
 *
 * 比 YouTube 那套窄得多 —— 它左右各占三分之一，大到「想点画面把控件叫出来」都容易误触。
 * 这里只留 15% 一条窄边，中间 70% 全归「播放 / 暂停」：快进 / 倒退是「故意去找」的动作，
 * 播放暂停才是高频动作，宁可窄到要瞄一眼边，也不要让暂停被误触成跳 5 秒。
 */
private const val DOUBLE_TAP_EDGE_RATIO = 0.15f

/**
 * 视频页的「状态面板」：播放器把实时进度写进来，控制条读出去，两边不用互相认识。
 *
 * 为什么不让控制条自己持有 player：控制条画在**底栏那一层**（和操作栏上下叠着、一起淡入淡出），
 * 而 player 活在 pager 的某一页里 —— 两者不在同一棵子树，只能靠一个共享的壳子牵线。
 *
 * 只有 pager 当前那一页会往这里写（[VideoPlayer] 里带 `active` 判断），
 * 所以滑动经过的相邻页不会把进度搅乱。
 */
@Stable
internal class VideoPlaybackState {

    var isPlaying by mutableStateOf(false)
        internal set

    var ended by mutableStateOf(false)
        internal set

    var positionMs by mutableLongStateOf(0L)
        internal set

    var durationMs by mutableLongStateOf(0L)
        internal set

    var muted by mutableStateOf(false)
        internal set

    var failed by mutableStateOf(false)
        internal set

    /** 时长还没读出来（还在 prepare）时进度条没有意义，控制条据此先不画轨道。 */
    val hasDuration: Boolean get() = durationMs > 0L

    // 挂在当前这一页的 player 上的动作。换页 / 释放时清空，控制条点了也只会是空转
    private var toggleAction: (() -> Unit)? = null
    private var playAction: (() -> Unit)? = null
    private var pauseAction: (() -> Unit)? = null
    private var seekAction: ((Long) -> Unit)? = null
    private var muteAction: (() -> Unit)? = null
    private var previewSeekAction: ((Long) -> Unit)? = null

    // ---------- 拖动预览的状态机 ----------
    //
    // 预览不能靠固定间隔硬砸。720p 的精确 seek 要把「关键帧 → 目标帧」之间的所有帧解一遍，
    // 耗时随机器浮动（这段 Switch 录屏关键帧间隔 500ms，最坏 14 帧）；砸快了，解码器被反复打断，
    // 屏幕一直黑着 —— 之前 40ms 那次「有压力」大半是这种空转，而不是真的在解码。
    //
    // 改成「一次只放一个出去，等它画出画面再放下一个」：预览帧率自动等于设备跑得动的速度，
    // 不用调参，换机型也不会失手。

    /** 手上有一个 seek 还没画出画面。 */
    private var previewInFlight = false

    /** 手指最后指到的位置。在途期间一直被刷新，画面出来之后直接追最新的那个。 */
    private var previewRequestedMs = -1L

    /** 上一次真正发出去的预览目标，用来跳过「还落在同一帧」的重复 seek。 */
    private var previewTargetMs = Long.MIN_VALUE

    /** 当前挂着动作的那个 player。预览的状态机在回调里要用到它。 */
    private var attachedPlayer: ExoPlayer? = null

    private var previewListener: AnalyticsListener? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    private val previewWatchdog = Runnable { releasePreviewSlot() }

    fun togglePlay() = toggleAction?.invoke() ?: Unit

    fun play() = playAction?.invoke() ?: Unit

    fun pause() = pauseAction?.invoke() ?: Unit

    fun seekTo(positionMs: Long) = seekAction?.invoke(positionMs) ?: Unit

    fun toggleMute() = muteAction?.invoke() ?: Unit

    /** 拖进度时的实时预览：把画面挪到 [positionMs]，节奏由 [releasePreviewSlot] 掌握。 */
    fun previewSeek(positionMs: Long) = previewSeekAction?.invoke(positionMs) ?: Unit

    /** 这一页成为当前页时挂上。重播也走 [togglePlay]：播完再点就是从头来。 */
    internal fun attach(player: ExoPlayer) {
        attachedPlayer = player
        // 预览要的是「手指指到的那一帧」，不是「最近的关键帧」。这段 Switch 录屏的关键帧间隔
        // 正好 500ms（15 帧一个 I 帧），跳关键帧的话整段 7.5 秒只有 15 张画面可换，
        // 手指划过去就是一格一格跳 —— 所以这里全程用精确 seek
        runCatching { player.setSeekParameters(SeekParameters.EXACT) }
        // 每画出一帧就还回一个名额：预览的节拍器就是这个回调。
        // 回调在 playback 线程上，而 player 是在主线程建的，两者是同一个线程，可以直接往下走
        val listener = object : AnalyticsListener {
            override fun onRenderedFirstFrame(
                eventTime: AnalyticsListener.EventTime,
                output: Any,
                renderTimeMs: Long,
            ) {
                releasePreviewSlot()
            }
        }
        player.addAnalyticsListener(listener)
        previewListener = listener

        toggleAction = {
            when {
                player.playbackState == Player.STATE_ENDED -> {
                    player.seekTo(0L)
                    positionMs = 0L
                    ended = false
                    player.play()
                }

                player.isPlaying -> pause(player)
                else -> player.play()
            }
        }
        playAction = {
            player.play()
            positionMs = player.currentPosition.coerceAtLeast(0L)
        }
        pauseAction = { pause(player) }
        seekAction = { target ->
            // 松手这一下要精确落点，先把预览那套「一次一个」的状态清干净：
            // 不清的话，在途的那次预览回来时还会再追一次旧目标，把刚定住的位置又拽回去
            cancelPreview()
            player.seekTo(target)
            // 松手后进度条读的就是这个值。不立刻回写的话，得等下一次轮询（最多 200ms）才追上，
            // 那一下在眼里就是「进度跳了一段」
            positionMs = target.coerceAtLeast(0L)
            ended = false
        }
        muteAction = {
            player.volume = if (player.volume > 0f) 0f else 1f
            // 音量是 player 上的普通字段，不是 Compose 状态，改了它不会有任何东西重组。
            // 不在这里手动写一次，图标就得等到下次播放 / 暂停（那时才有别的状态变化带动重组）才跟着变
            muted = player.volume <= 0f
        }
        // 拖进度时的实时预览：只登记「手指指到哪儿」，发的时机交给状态机
        previewSeekAction = { target ->
            previewRequestedMs = target
            // 在途就记下位置，等画面出来自然会追；不在途且确实换了帧，才发这一次
            if (!previewInFlight && !isSameFrame(player, target)) issuePreviewSeek(player, target)
        }
    }

    /** 发一次预览 seek，占住名额，再挂一个兜底超时。 */
    private fun issuePreviewSeek(player: ExoPlayer, target: Long) {
        // 预览只负责「挪到某一帧」，绝不能顺手把片子放起来。
        // playWhenReady 在播完之后仍然是 true，这时候 seek 会从新位置接着播 ——
        // 手指还按在进度条上、画面自己动起来，是最难理解的一种
        if (player.playWhenReady) player.pause()
        previewInFlight = true
        previewTargetMs = target
        runCatching { player.seekTo(target) }
        mainHandler.removeCallbacks(previewWatchdog)
        mainHandler.postDelayed(previewWatchdog, PREVIEW_SEEK_TIMEOUT_MS)
    }

    /**
     * 一次预览结束了（画面出来或者超时）：把名额还回去，再追用户最后指到的位置。
     *
     * 这是整个预览的节拍器 —— 速率不写死，设备快就快，设备慢就慢，永远不会积压。
     */
    private fun releasePreviewSlot() {
        if (!previewInFlight) return
        previewInFlight = false
        mainHandler.removeCallbacks(previewWatchdog)
        val player = attachedPlayer ?: return
        val next = previewRequestedMs
        if (next >= 0L && !isSameFrame(player, next)) issuePreviewSeek(player, next)
    }

    /** 收摊：松手定稿、翻页、释放时都走这里，把四个状态一次性归零。 */
    private fun cancelPreview() {
        previewInFlight = false
        previewRequestedMs = -1L
        previewTargetMs = Long.MIN_VALUE
        mainHandler.removeCallbacks(previewWatchdog)
    }

    /**
     * [target] 是不是还落在上一次预览的那一帧上。
     *
     * 30fps 一帧 33ms，慢速拖动时手指常常在同一帧里挪十几毫秒 —— 目标和上次只差这么点，
     * 画面根本不会变，seek 一次只是让解码器从关键帧重解一遍，纯浪费。帧率从播放器自己的
     * [ExoPlayer.getVideoFormat] 里读，不用猜。
     */
    private fun isSameFrame(player: ExoPlayer, target: Long): Boolean {
        if (previewTargetMs == Long.MIN_VALUE) return false
        val fps = player.videoFormat?.frameRate ?: 0f
        // 读不到帧率就按 30fps 估：宁可多解一次，也别把真的换帧当成重复跳过去
        val frameMs = if (fps > 1f) (1000f / fps).toLong() else 33L
        return abs(target - previewTargetMs) < frameMs
    }

    /** 暂停并把读数定死在当时那一位：等回调再回写要隔一帧，那一帧里进度条还在按旧值画。 */
    private fun pause(player: ExoPlayer) {
        player.pause()
        positionMs = player.currentPosition.coerceAtLeast(0L)
    }

    /** 这一页被翻走 / 被回收时摘掉，顺手把读数归零，免得控制条停在上一条视频的进度上。 */
    internal fun detach(player: ExoPlayer) {
        previewListener?.let { runCatching { player.removeAnalyticsListener(it) } }
        previewListener = null
        attachedPlayer = null
        cancelPreview()
        toggleAction = null
        playAction = null
        pauseAction = null
        seekAction = null
        muteAction = null
        previewSeekAction = null
        isPlaying = false
        ended = false
        positionMs = 0L
        durationMs = 0L
        muted = false
        failed = false
    }
}

/** 预览页持有一份，传给 pager 里的每一页和底部的控制条。 */
@Composable
internal fun rememberVideoPlaybackState(): VideoPlaybackState = remember { VideoPlaybackState() }

/**
 * 一段录像的画面。只负责「放」和「画」，控件全在 [VideoControlBar] 那一层。
 *
 * 生命周期：跟着 pager 页走。`remember(item.uri)` 建、`DisposableEffect` 释放，
 * 翻页把这一页回收时连接一起断掉，不会留一个在后台出声的实例。
 *
 * @param active 这一页是不是 pager 当前停住的那页；翻走时暂停，翻回来接着放
 * @param state 当前页才往里写：进度、播放状态、静音状态、能不能播
 * @param onTap 点了画面（**不暂停**，只是把标题栏 / 底栏 / 控制条叫回来）
 * @param onPlayingChange 播放状态变了：外面用它决定「播起来几秒后自动收起控件」
 * @param loop 播完从头再来（设置项）。关掉时播完停在最后一帧，图标变成重播键
 * @param autoPlay 这一页第一次成为当前页时自己开始播（设置项）
 * @param muted 创建时就静音（设置项）。之后用户可以在控制条上随时改
 * @param onShowControls 双击中间播放 / 暂停之后把控件叫出来：停住的画面上没有控件，
 *   用户不知道下一步该点哪儿
 * @param onToast 双击左右快进 / 倒退的提示。走宿主那套 mochi toast，和别处一致
 */
@Composable
internal fun VideoPlayer(
    item: GalleryItem,
    thumbnail: ImageBitmap?,
    active: Boolean,
    state: VideoPlaybackState,
    onTap: () -> Unit,
    onPlayingChange: (Boolean) -> Unit,
    loop: Boolean,
    autoPlay: Boolean,
    muted: Boolean,
    onShowControls: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // 双击的两种动作都带触感：一条片子看下来，手指是唯一能确认「点到了」的反馈
    val haptics = rememberMochiHaptics()

    // 播放器跟着这一条视频走：换文件就换实例，旧的在 DisposableEffect 里释放。
    // 音频焦点交给 ExoPlayer 自己管（第二个参数），否则和后台音乐一起响；
    // 拔耳机的广播也接上，拔掉就暂停 —— 外放出声比什么都不放更难堪
    val player = remember(item.uri) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(item.uri))
                // 循环：播完直接从头来。开着的时候播放器永远不会进 ENDED 状态，
                // 控制条那个「重播」图标也就不会冒出来
                repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                // 静音就是音量 0：控制条读的是 player.volume，图标状态自然对得上，
                // 不需要另存一个「我静音了」的标记
                volume = if (muted) 0f else 1f
                // 只有这一页本来就是当前页、而且开着自动播放才直接播：
                // 滑动途中被组合出来的相邻页先安静待着，不然手指还没停，声音先出来了
                playWhenReady = active && autoPlay
                prepare()
            }
    }

    var isPlaying by remember(player) { mutableStateOf(false) }
    var ended by remember(player) { mutableStateOf(false) }
    var failed by remember(player) { mutableStateOf(false) }
    // 播放器准备好和首帧真正显示之间还有间隔。这期间让网格里的封面跟着图片区一起放大。
    var firstFrameRendered by remember(player) { mutableStateOf(false) }
    var durationMs by remember(player) { mutableLongStateOf(0L) }
    // 画面比例：拿到真实尺寸之前按 16:9 摆，免得第一帧跳一下
    var aspect by remember(player) { mutableFloatStateOf(DEFAULT_VIDEO_ASPECT) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                ended = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) {
                    durationMs = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val width = videoSize.width
                val height = videoSize.height
                if (width > 0 && height > 0) {
                    aspect = width * videoSize.pixelWidthHeightRatio / height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // 当前页才接管控制条：翻走的页既不写进度，也不响应控制条上的按钮
    DisposableEffect(active, player) {
        if (active) state.attach(player)
        onDispose { if (active) state.detach(player) }
    }

    // 每次重组后把「播放 / 结束 / 时长」推给控制条。
    // 用 SideEffect 而不是 LaunchedEffect：这里只是把已有值搬过去，不需要额外的调度轮次。
    //
    // 注意 progress 不在这里同步：它是唯一一处「这边写、那边也写」的数据，
    // 一旦放进这个无脑覆盖的 SideEffect，seek 立刻回写的位置会在下一次重组时被这里的旧值盖掉，
    // 表现就是「松手后进度跳一下又跳回来」。进度只由下面的轮询和 [VideoPlaybackState.seekTo] 写
    if (active) {
        SideEffect {
            state.isPlaying = isPlaying
            state.ended = ended
            state.durationMs = durationMs
            state.muted = player.volume <= 0f
            state.failed = failed
        }
    }

    // 翻走就暂停，翻回来再接着放 —— 但只恢复「自己因为翻页才停的」那一次。
    // 用户手动暂停后翻走再翻回来，还是应该停着等他点，不能自作主张响起来。
    // firstEnter 管的是另一件事：这一页可能是滑动途中才被组合出来的（那时 active 还是 false），
    // 真正停下来成为当前页时要补一次播放，否则会出现「画面在、但一直不播」
    var resumeOnReturn by remember(player) { mutableStateOf(false) }
    var firstEnter by remember(player) { mutableStateOf(true) }
    LaunchedEffect(active) {
        if (active) {
            if (firstEnter) {
                // 第一次成为当前页：自动播放关着就停在第一帧，等用户自己按播放。
                // 注意 firstEnter 无论如何都要清掉，不然每次重组都会再来问一遍
                firstEnter = false
                if (autoPlay) player.play()
            } else if (resumeOnReturn) {
                // 用户本来在看，翻走又翻回来：接着放。这是「继续」而不是「自动播放」，
                // 所以不看 autoPlay —— 是他自己按过播放的
                resumeOnReturn = false
                player.play()
            }
        } else {
            // 注意别在这里动 firstEnter：滑动途中被组合出来的页只经过这一支，
            // 清掉的话等它真正成为当前页时就再也不会自动播了
            resumeOnReturn = player.playWhenReady
            player.pause()
        }
    }

    // ---------- 退到后台：别让录像在兜里继续出声 ----------
    // 上面那段 active 只管 pager 翻页，管不到 App 切后台：按 Home / 锁屏 / 切应用时这一页
    // 依然是 active，播放器会一路播下去。桌面不抢音频焦点，handleAudioFocus 也救不了这一下。
    // 用 Activity 生命周期补上：ON_STOP 暂停并记「是自己按停的」，ON_START 只恢复这一类 ——
    // 用户手动暂停的、翻页停的，都不该被「回到前台」这件事自作主张地放起来。
    var resumeAfterBackground by remember(player) { mutableStateOf(false) }
    // 回调触发时可能已经不是 effect 建立那一帧了，active 读最新的
    val latestActive by rememberUpdatedState(active)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // 只有当前页、真的在播，才记这一笔。非当前页本来就是停的；
        // 已经被音频焦点按停的（切去了别的播放器）也不记：回来时焦点未必拿得回来，别硬放
        resumeAfterBackground = latestActive && player.isPlaying
        if (player.isPlaying) player.pause()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (resumeAfterBackground) {
            resumeAfterBackground = false
            // 极少数情况下回前台时这页已经不是当前页（后台被系统重建），就别放了
            if (latestActive) player.play()
        }
    }

    // 进度：只在「当前页 + 正在播」时轮询，并且**只往 state 里写**（局部不再留一份副本）。
    // 暂停时不动它，用户拖到哪儿就停在哪儿；循环靠 LaunchedEffect 的取消，不用自己维护 flag
    LaunchedEffect(player, active, isPlaying) {
        while (active && isPlaying) {
            state.positionMs = player.currentPosition.coerceAtLeast(0L)
            delay(PROGRESS_TICK_MS)
        }
        // 停下 / 恢复的那一帧把位置校准一次：轮询是 200ms 一跳，不收尾的话
        // 暂停瞬间的读数是上一次跳的样子，和画面差着一截
        if (active) state.positionMs = player.currentPosition.coerceAtLeast(0L)
    }

    // 报告播放状态。非当前页一律报 false：不然翻到图片页了，外面还在等视频的自动收控件
    LaunchedEffect(active, isPlaying) {
        onPlayingChange(active && isPlaying)
    }

    // 双击左右：按步长跳一段，跳到了报一声。
    // 走 state 的接口而不是直接碰 player —— 进度回写、取消在途的预览这些那边已经处理好了
    val seekByGesture: (Long) -> Unit = { delta ->
        val current = player.currentPosition.coerceAtLeast(0L)
        val duration = state.durationMs
        val raw = (current + delta).coerceAtLeast(0L)
        val target = if (duration > 0L) raw.coerceAtMost(duration) else raw
        val moved = target - current
        // 已经在两端了（比如开头再往回退）：什么都没发生，就别弹「倒退 5 秒」骗人
        if (moved != 0L) {
            haptics.tick()
            // 贴边时实际跳的没有 5 秒，提示就报真实数字
            onToast(if (moved > 0) "快进 ${moved / 1000} 秒" else "倒退 ${-moved / 1000} 秒")
            state.seekTo(target)
        }
    }

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // 画面按视频自己的比例在容器里最大化（ContentScale.Fit 的手算版）：
        // 比容器「宽」就让宽度吃满，比容器「高」就让高度吃满，另一边留白 —— 留白是页面背景，不是黑边
        val containerAspect = maxWidth / maxHeight
        val videoModifier = if (aspect >= containerAspect) {
            Modifier.fillMaxWidth().aspectRatio(aspect)
        } else {
            Modifier.fillMaxHeight().aspectRatio(aspect)
        }

        AndroidView(
            factory = { ctx ->
                // TextureView 而不是 SurfaceView：SurfaceView 是独立 Surface 打洞，
                // 标题栏 / 底栏 / 控制条这些 Compose 内容叠上去会打架。
                // 代价是多一次纹理拷贝，播一段 Switch 录屏完全无感
                TextureView(ctx).also { player.setVideoTextureView(it) }
            },
            onRelease = { view -> runCatching { player.clearVideoTextureView(view) } },
            modifier = videoModifier,
        )

        if (!firstFrameRendered && !failed && thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = videoModifier,
            )
        }

        if (failed) {
            VideoErrorHint(item)
        } else {
            // 点击层铺满整页而不是只盖画面：画面外那圈留白点一下也该能叫回控件。
            // 这里刻意不用 Modifier.clickable / detectTapGestures —— 它们会在按下瞬间 consume，
            // pager 就再也收不到那次拖动，左右翻页直接失效。手写一份「不消费、只看位移」的判定。
            //
            // 单击 = 把界面叫出来 / 收回去（和看图时点一下的行为对齐）。
            // 双击 = 中间播放暂停、左右各快进倒退 [DOUBLE_TAP_SEEK_MS]。
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(active, onTap, onShowControls) {
                        awaitEachGesture {
                            // 第一下：拖过、或者被 pager 吃掉，就不算点击
                            if (awaitCleanTap() == null) return@awaitEachGesture

                            // 等第二下。等不到才是单击 —— 这一下必须等：
                            // 不等的话双击的第一下已经先把界面切了，第二下再补动作，看起来就是「闪一下又回去」
                            var secondWasDrag = false
                            val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                                awaitCleanTap().also { if (it == null) secondWasDrag = true }
                            }

                            if (second != null) {
                                if (!active) return@awaitEachGesture
                                // 按第二下的落点分区：靠边是快进 / 倒退，中间是播放 / 暂停。
                                // 用第二下而不是第一下：两下都落在同一块区域时结果一样，
                                // 落在不同区域时以「最后一次意图」为准，更符合直觉
                                val edge = size.width * DOUBLE_TAP_EDGE_RATIO
                                when {
                                    second.x < edge -> seekByGesture(-DOUBLE_TAP_SEEK_MS)
                                    second.x > size.width - edge -> seekByGesture(DOUBLE_TAP_SEEK_MS)
                                    else -> {
                                        haptics.confirm()
                                        // 先叫控件再切播放：暂停之后画面是静止的，
                                        // 控件不出来的话用户不知道下一步该点哪儿
                                        onShowControls()
                                        state.togglePlay()
                                    }
                                }
                            } else if (!secondWasDrag) {
                                // 等不到第二下：这一下就是单击，切界面。
                                // 反过来，第二下如果变成了拖动，就交给 pager 翻页，自己什么都不做 ——
                                // 手指已经在滑了，再把界面切一下是最讨厌的那种「自作聪明」
                                onTap()
                            }
                        }
                    },
            )
        }
    }
}

/**
 * 等一次「干净的点击」，返回抬起时的位置。
 *
 * 干净 = 按下到抬起之间没有移动超过 touch slop、而且没被别人（pager）消费。
 * 拖过 / 被吃掉就返回 null —— 调用方据此知道这一下不是点击，不该触发任何动作。
 *
 * 全程不 consume：这是整页唯一的点击层，一消费 pager 就再也收不到拖动，
 * 左右翻页直接失效（这也是不能用 detectTapGestures 的原因，它按下就消费）。
 */
private suspend fun AwaitPointerEventScope.awaitCleanTap(): Offset? {
    val down = awaitFirstDown(requireUnconsumed = false)
    val slop = viewConfiguration.touchSlop
    var moved = false
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (!change.pressed) {
            // 抬起时还在原地、而且没被吃掉：这才算「点了一下」
            return if (moved || change.isConsumed) null else change.position
        }
        val dx = change.position.x - down.position.x
        val dy = change.position.y - down.position.y
        if (dx * dx + dy * dy > slop * slop) moved = true
    }
}

/** 播不了的时候别留一块黑屏：告诉用户怎么回事，再指一条「交给别的 App」的退路。 */
@Composable
private fun VideoErrorHint(item: GalleryItem) {
    val scheme = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(32.dp),
    ) {
        MochiLucideIcon("circle-exclamation-point", size = 40.dp, tint = scheme.onSurfaceVariant)
        Text(
            text = "这段视频播不了",
            style = MochiTheme.textStyles.titleSmall,
            color = scheme.onSurface,
        )
        Text(
            text = item.displayName,
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
        )
        Text(
            text = "可以在底栏「更多」里用其他应用打开",
            style = MochiTheme.textStyles.footnote,
            color = scheme.onSurfaceVariant,
        )
    }
}
