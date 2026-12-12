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

package com.hrsthrt74.nshelf.ui.transfer

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Network
import android.net.Uri
import android.net.wifi.WifiManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hrsthrt74.nshelf.data.HotspotClient
import com.hrsthrt74.nshelf.data.HotspotResult
import com.hrsthrt74.nshelf.data.Http
import com.hrsthrt74.nshelf.data.MediaStoreSink
import com.hrsthrt74.nshelf.data.SettingsRepository
import com.hrsthrt74.nshelf.data.SwitchApi
import com.hrsthrt74.nshelf.data.SwitchSession
import com.hrsthrt74.nshelf.data.VideoPoster
import com.hrsthrt74.nshelf.data.WifiCredentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class LinkPhase {
    Idle,

    /** 在等系统的 Wi-Fi 确认框。 */
    Connecting,

    /** 热点已经连上，在拉 `data.json`。 */
    Reading,

    Ready,
    Failed,
}

data class DownloadProgress(
    val index: Int,
    val total: Int,
    val fileName: String,
    val fraction: Float,
    val overall: Float,
)

/**
 * 一张已经落进相册、可以拿去分享的媒体。
 *
 * 分享要的是相册里的 content:// 地址，不是 Switch 那边的文件名：
 * 文件名拼不回 Uri（_ID 只有 MediaStore 知道），所以下载时顺手把地址带出来。
 */
data class SavedMedia(
    /** 相册里的 content:// 地址，分享 / 打开都靠它 */
    val uri: Uri,
    /** 这一张是录像还是图片：分享时的 MIME 类型按它定 */
    val isVideo: Boolean,
    /** Switch 给的文件名，用来做列表的稳定 key（不直接展示） */
    val fileName: String,
)

data class DownloadResult(
    /** 真正写进相册的条数。 */
    val succeeded: Int,
    val failed: Int,
    /**
     * 因为相册里已经有同名文件而跳过的条数。
     *
     * 同一张截图在 Switch 上「发送到智能设备」两次，文件名完全一样（以拍摄时间戳开头），
     * 这里就是用来把这些重复挡在相册外面的计数。全部跳过时 [succeeded] 会是 0，
     * 界面据此显示「N 项已在相册中」而不是「已保存 0 项」。
     */
    val skipped: Int = 0,
    val failures: List<String>,
    /**
     * 这一批里**在相册里躺着、可以分享**的那些，按 Switch 给的顺序排。
     *
     * 成功存下的和因为重复跳过都在里面（两者都已经在相册里），失败的没有。
     * 分享面板拿它当列表：勾哪张、发给谁，都从这份地址出发。
     */
    val saved: List<SavedMedia> = emptyList(),
)

data class TransferUiState(
    val phase: LinkPhase = LinkPhase.Idle,
    val busy: Boolean = false,
    val session: SwitchSession? = null,
    /**
     * 这次失败的原因（一句话，可以带 ssid、系统报错这类只有这里才知道的细节）。
     *
     * 只给 UI 的失败弹窗读：页面只在 `phase == Failed` 时展示它。
     * 呈现类的短文案 ——「正在连接热点」「正在下载 2/5」这些 —— 由页面自己写，别往这里塞：
     * 塞进来也没人显示，同一个意思两边各存一份，迟早会不一致。
     */
    val message: String? = null,
    /** 需要用户去系统 Wi-Fi 设置里手动连的网络名。 */
    val pendingSsid: String? = null,
    val download: DownloadProgress? = null,
    val result: DownloadResult? = null,
    /** 用户手动点了「取消」：既没有进度也不是正常结束，卡片标题据此显示「已停止下载」。 */
    val cancelled: Boolean = false,
    /** 系统里有 VPN 在跑时置位：它会把发往 192.168.0.1 的流量也带走。 */
    val vpnActive: Boolean = false,
    /** 手机自己在发热点时置位：发热点多半会把 Wi-Fi 关掉，和 Switch 的热点抢射频。 */
    val hotspotActive: Boolean = false,
    /** 上一次扫码拿到的热点名，用来在失败后一键重连，不必重新扫码。 */
    val lastSsid: String? = null,
    /** Wi-Fi 开关是不是打开的。关着的话根本不用尝试连接。 */
    val wifiEnabled: Boolean = true,
) {
    val downloading: Boolean get() = download != null
}

class TransferViewModel(application: Application) : AndroidViewModel(application) {

    private val hotspot = HotspotClient(application)

    /**
     * 使用统计的落点。
     *
     * 这里另 new 一份没问题：DataStore 的实例是挂在 Context 上的单例（见
     * `Context.settingsDataStore`），所以和 NShelfApp 那份读写的是同一个文件、同一份状态，
     * 只是两个对象各自订一个流。
     */
    private val settingsRepo = SettingsRepository(application)

    var state: TransferUiState by mutableStateOf(TransferUiState())
        private set

    private var downloadJob: Job? = null

    /**
     * 已经自动传过的那批文件名。
     *
     * 连上之后是自动开传的，所以必须记住「这一批传过了」：
     * 否则用户点「重新检查」重读一遍列表，就会把同样的东西再下一遍。
     * 收尾的时候要放掉（见 [clearFinished] / [forgetLastShare]），不然「再传一批」
     * 恰好挑到同样几个文件时，什么都没发生 —— 界面还停在上一轮的「已保存」。
     */
    private var autoDownloadedShare: Set<String>? = null

    /** 当前请求要走的网络（Switch 那条）。null 表示还没连上。 */
    private var activeNetwork: Network? = null

    /** 记住上次扫码的账号密码，Switch 重启分享后可以一键重连而不用重扫。 */
    private var lastCredentials: WifiCredentials? = null

    /**
     * WLAN 总开关的系统广播接收器。
     *
     * 只在 [WifiManager.WIFI_STATE_ENABLED] / [WifiManager.WIFI_STATE_DISABLED] 两个终态上动作：
     * ENABLING / DISABLING 只是过渡态，下一秒还会来终态，早一步改界面只会闪。
     */
    private val wifiStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != WifiManager.WIFI_STATE_CHANGED_ACTION) return
            when (intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1)) {
                WifiManager.WIFI_STATE_ENABLED -> applyWifiState(true)
                WifiManager.WIFI_STATE_DISABLED -> applyWifiState(false)
                else -> Unit
            }
        }
    }

    init {
        // 连上之后网络又断了（Switch 退了分享、热点消失）。
        // 这里必须立刻把进程绑定摘掉：bindProcessToNetwork 是进程级的，网络死了还不解绑，
        // 之后进程里所有 socket 都会被钉在一条不存在的 netId 上 ——
        // 现象就是怎么刷新都超时，只能杀进程或重启手机。
        hotspot.onNetworkLost = {
            viewModelScope.launch {
                Log.w("NShelfTransfer", "和 Switch 的热点断开了，清掉网络绑定")
                // 不管当时在干什么，进程绑定都必须先摘掉：
                // 挂着一条死网络，之后所有请求都会静默超时。
                applyNetwork(null)
                // 还在「连接中 / 读取中」就掉线的话，交给 connect() 自己的失败分支，
                // 这里只处理「已经能用了才开始掉」的情况。
                if (state.phase != LinkPhase.Ready) return@launch

                if (state.result != null) {
                    // 这一批已经传完了：掉线是预期的收尾 —— 用户多半已经在 Switch 上退出了分享。
                    // 此时再弹「连接已断开」纯属噪音，安安静静回到未连接就好。
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Idle,
                        session = null,
                        result = null,
                        message = null,
                        pendingSsid = null,
                    )
                } else {
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        session = null,
                        // 让「重新连接 xxx」那张卡片出现，不用重新扫码
                        pendingSsid = state.lastSsid,
                        result = null,
                        message = "与 Switch 的连接已断开。它可能已经退出「发送到智能设备」。",
                    )
                }
            }
        }

        // WLAN 总开关的变化要立刻反映到界面上：用户从通知栏关掉 WLAN，页面不能还写着「已连接」。
        // 回前台才读一次的老做法，用户点完开关要先切出去再回来才能看到变化。
        ContextCompat.registerReceiver(
            application,
            wifiStateReceiver,
            IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // 启动时只读一次本机状态（WLAN 开关、VPN），一个网络包都不发。
        syncLocalState()
    }

    /**
     * 只读本机状态，不发任何网络请求。
     *
     * 启动、以及回到前台时调它。这两处只应该「看一眼现状」——
     * 连不连 Switch、什么时候连，必须由用户点「扫码连接」决定（见 [connect]）。
     * 以前回前台会直接 [probe]，于是打开 App 就在戳 192.168.0.1，
     * 没权限时还会立刻弹一个「缺本地网络权限」的失败弹窗，非常莫名其妙。
     *
     * @return WLAN 现在是不是开着。刚从系统 WLAN 面板回来的调用方靠它判断
     *   「用户到底把开关打开没有」，好决定要不要接着把扫码面板拉起来。
     */
    fun syncLocalState(): Boolean {
        val wifiEnabled = hotspot.isWifiEnabled()
        if (state.downloading) return wifiEnabled
        state = state.copy(
            wifiEnabled = wifiEnabled,
            vpnActive = hotspot.vpnActive(),
            hotspotActive = hotspot.hotspotActive(),
        )
        return wifiEnabled
    }

    /**
     * WLAN 总开关变了。
     *
     * 关掉就等于所有连接都没了：系统会连我们申请的那条网络一起收回，
     * 所以这里顺手把界面状态、网络绑定和正在跑的下载一起收干净 ——
     * 不然页面会挂着「已连接」，进度条则永远停在原地。
     */
    private fun applyWifiState(enabled: Boolean) {
        if (state.wifiEnabled == enabled) return

        if (enabled) {
            // 打开只更新状态：不自动连任何东西，等用户自己发起
            state = state.copy(
                wifiEnabled = true,
                vpnActive = hotspot.vpnActive(),
                hotspotActive = hotspot.hotspotActive(),
            )
            return
        }

        if (state.downloading) downloadJob?.cancel()
        hotspot.release()
        applyNetwork(null)
        state = state.copy(
            wifiEnabled = false,
            busy = false,
            phase = LinkPhase.Idle,
            session = null,
            result = null,
            message = null,
            pendingSsid = null,
        )
    }

    /**
     * 探一下 `192.168.0.1` 通不通。
     *
     * 只有两种时机该调它：用户点了页面右上角的「重新检查」，或者用户刚被送去系统 WLAN 面板、
     * 手动连好热点又回来了。启动和普通的回前台不调 —— 连接必须由用户发起。
     *
     * **先做纯本地判断**：NS 的分享是一次性的、密码每次都变，没连 `switch_` 热点的时候
     * 去戳这个地址只会白等一个连接超时。所以先看当前是不是真挂在 Switch 热点上，
     * 不是就一个包都不发。
     */
    fun probe() {
        if (state.busy || state.downloading) return
        viewModelScope.launch {
            val wifiEnabled = hotspot.isWifiEnabled()
            val onHotspot = wifiEnabled && hotspot.isOnSwitchHotspot()

            if (!wifiEnabled || !onHotspot) {
                state = state.copy(
                    busy = false,
                    phase = LinkPhase.Idle,
                    session = null,
                    result = null,
                    // 回到 Idle 说明上一轮的失败已经过去了，顺手清掉诊断；
                    // 「没连上热点」这句提示归页面写（它知道当前该摆什么口径）
                    message = null,
                    wifiEnabled = wifiEnabled,
                    vpnActive = hotspot.vpnActive(),
                    hotspotActive = hotspot.hotspotActive(),
                )
                return@launch
            }

            state = state.copy(
                busy = true,
                vpnActive = hotspot.vpnActive(),
                hotspotActive = hotspot.hotspotActive(),
                wifiEnabled = true,
            )
            // 权限缺了就别试了：四种方式都会白等 20 秒，最后给个看不懂的超时
            if (!hotspot.hasLocalNetworkPermission()) {
                state = state.copy(
                    busy = false,
                    phase = LinkPhase.Failed,
                    message = NEEDS_LOCAL_NETWORK,
                )
                return@launch
            }
            applyNetwork(hotspot.wifiNetwork())
            loadSession()
        }
    }

    /** 扫码拿到热点账号密码后走这条路。 */
    fun connect(credentials: WifiCredentials) {
        if (state.busy || state.downloading) return
        lastCredentials = credentials
        viewModelScope.launch {
            val wifiEnabled = hotspot.isWifiEnabled()
            if (!wifiEnabled) {
                state = state.copy(
                    busy = false,
                    phase = LinkPhase.Failed,
                    pendingSsid = credentials.ssid,
                    lastSsid = credentials.ssid,
                    wifiEnabled = false,
                    message = "WLAN 是关着的，连不上 ${credentials.ssid}。",
                )
                return@launch
            }
            if (!hotspot.hasWifiPermission()) {
                // 没有「附近的设备」权限时，系统不会给你连 Wi-Fi，而且多半只安静地回一个
                // onUnavailable —— 看起来就像「扫不到热点」，很容易误判成 Switch 那边的问题。
                state = state.copy(
                    busy = false,
                    phase = LinkPhase.Failed,
                    pendingSsid = credentials.ssid,
                    lastSsid = credentials.ssid,
                    message = "「附近的设备」权限被关掉了，系统不允许 App 连 WLAN。" +
                        "到系统设置里给 NShelf 打开这个权限，再扫一次码。",
                )
                return@launch
            }
            if (!hotspot.hasLocalNetworkPermission()) {
                // Android 16+ 访问 192.168.x.x 必须有这个权限，没有的话包会被系统静默丢掉，
                // 连上热点也会一直超时 —— 这种失败最容易背锅给 Switch。
                state = state.copy(
                    busy = false,
                    phase = LinkPhase.Failed,
                    pendingSsid = credentials.ssid,
                    lastSsid = credentials.ssid,
                    message = NEEDS_LOCAL_NETWORK,
                )
                return@launch
            }
            state = state.copy(
                busy = true,
                phase = LinkPhase.Connecting,
                // 开新一轮连接：把上一轮的失败诊断清掉，免得失败弹窗拿旧文案再来一次
                message = null,
                pendingSsid = null,
                lastSsid = credentials.ssid,
                vpnActive = hotspot.vpnActive(),
                hotspotActive = hotspot.hotspotActive(),
                wifiEnabled = true,
                // 上一批的内容也别留在界面上：扫了新码就是新的一轮，
                // 不然连接那一两秒里下面还挂着上一次的相片堆和「已保存 N 项」
                session = null,
                result = null,
                cancelled = false,
            )
            when (val outcome = hotspot.connect(credentials.ssid, credentials.password)) {
                is HotspotResult.Connected -> {
                    applyNetwork(outcome.network)
                    state = state.copy(phase = LinkPhase.Reading)
                    loadSession(hotspotReady = true)
                }

                is HotspotResult.Denied -> {
                    Log.e("NShelfTransfer", "连接被系统拒绝：${outcome.detail}")
                    applyNetwork(hotspot.wifiNetwork())
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "系统拒绝了连接请求。可以到系统设置里手动连接 ${credentials.ssid}。",
                    )
                }

                HotspotResult.NotFound -> {
                    applyNetwork(hotspot.wifiNetwork())
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "系统扫不到 ${credentials.ssid}。确认 Switch 还停在「发送到智能设备」那一屏；" +
                            "如果手机自己开着个人热点，先关掉它——多数机型热点和 WLAN 不能同时工作。",
                    )
                }

                HotspotResult.Stuck -> {
                    // 系统那条请求卡住了：弹窗没出现，或者点了「连接」也没反应。
                    // App 这边已经清干净了，但系统那边还挂着 —— 只能靠用户手动连 / 开关一次 Wi-Fi 清掉。
                    applyNetwork(hotspot.wifiNetwork())
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "系统的 WLAN 请求卡住了：既没弹确认框，也没有失败回调。" +
                            "可以到系统 WLAN 设置里手动连 ${credentials.ssid}；" +
                            "如果设置里也连不上，把 WLAN 关掉再打开一次——这一步能清掉系统里卡住的请求，不用重启手机。",
                    )
                }

                HotspotResult.TooManyRequests -> {
                    applyNetwork(hotspot.wifiNetwork())
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "系统里积压了太多网络请求，拒绝了这次连接。" +
                            "把 WLAN 关掉再打开一次就能清干净，然后重新扫码。",
                    )
                }

                else -> {
                    applyNetwork(hotspot.wifiNetwork())

                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "这次连接没有成功（确认框被取消，或者关联失败）。可以重试，或者到系统 WLAN 设置里手动连接 ${credentials.ssid}。",
                    )
                }
            }
        }
    }

    /**
     * 用上次扫码的账号密码重连一次。
     *
     * 用在「Switch 那边重启了分享会话」之后：热点会换一张新网络，旧的那张已经作废，
     * 只重试 HTTP 是没用的，必须重新申请一次连接。
     */
    fun reconnect() {
        lastCredentials?.let(::connect)
    }

    /**
     * 依次试几种「把请求送进 Switch 那条网络」的方式，哪种能通就用哪种。
     *
     * 这不是过度设计。实测同一台手机上：把进程 `bindProcessToNetwork` 钉过去之后，
     * TCP 包会彻底发不出去（ping 得通、HTTP 永远 5 秒超时）；换个绑定方式就正常。
     * 挑中的方式会留在 [Http.transport]，后面的缩略图和下载都跟着用它。
     */
    private suspend fun loadSession(hotspotReady: Boolean = false) {
        var lastError: Throwable? = null
        for ((transport, attempts) in TRANSPORT_PLAN) {
            applyTransport(transport)
            for (attempt in 1..attempts) {
                try {
                    val session = SwitchApi.fetchSession()
                    val names = session.items.map { it.fileName }.toSet()
                    // 探测到的是不是上一次那批文件：是的话所有「已下载」相关状态都得留着
                    val sameShare = names == state.session?.items?.map { it.fileName }?.toSet()
                    Log.i("NShelfTransfer", "$transport 读到 data.json 了（第 $attempt 次尝试）")
                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Ready,
                        session = session,
                        message = null,
                        pendingSsid = null,
                        // 同一批分享再探一次时保留下载结果，否则「已保存 N 项 / 去图库」会被刷没
                        result = if (sameShare) state.result else null,
                        cancelled = if (sameShare) state.cancelled else false,
                    )
                    // Switch 那边是「挑好了再分享」，扫到列表就等于用户已经确认过要传这些，
                    // 所以这里直接开传，不再让用户点一次「下载」。
                    autoDownload(names)
                    return
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    lastError = error
                    Log.w("NShelfTransfer", "$transport 第 $attempt/$attempts 次失败：${error.message}")
                    if (attempt < attempts) delay(600L)
                }
            }
        }

        // 走到这里说明这次探测彻底失败，界面直接进失败态 ——
        // 全是用户主动发起的（点「重新检查」/ 扫码 / 从 WLAN 面板回来），失败必须让他看见
        state = state.copy(
            busy = false,
            phase = LinkPhase.Failed,
            message = if (hotspotReady) {
                // 网络通到 Switch 了，卡在最后一步：说明问题在 Switch 那边
                "热点已连上，但 192.168.0.1 没响应。确认 Switch 还停在二维码那一屏，" +
                    "必要时按 B 退出「发送到智能设备」再重新分享一次。"
            } else {
                lastError?.toFriendlyMessage() ?: "拉取列表失败"
            },
        )
    }

    /**
     * 连接成功、拿到分享列表后就立刻开始下载。
     *
     * 这里是「不再二次确认」的落点：用户是在 Switch 相册里挑完才点「发送到智能设备」的，
     * 扫到列表就等价于已经确认过要传这些内容，再让他点一次按钮纯属多余。
     *
     * 同一批文件只自动传一次 —— 用户点「重新检查」会重新读一遍列表，
     * 不挡一下就会把已经下过的内容反复往相册里塞。
     */
    private fun autoDownload(names: Set<String>) {
        if (names.isEmpty()) return
        if (names == autoDownloadedShare) return
        autoDownloadedShare = names
        download()
    }

    /**
     * 把这次分享的内容全部下载下来。
     *
     * 已经没有「选中」这一步了，所以直接照单全收：读到分享列表就自动开传。
     *
     * **同名文件不重复保存**：开传前先读一次相册目录，名字已经在里面的就跳过，
     * 连字节都不下载 —— 同一张截图在 Switch 上重传时文件名一模一样，
     * 以前不做这一步，相册里就会凭空多出 `xxx (1).jpg`、`xxx (2).jpg`。
     */
    fun download() {
        val session = state.session ?: return
        if (state.downloading) return
        val targets = session.items
        if (targets.isEmpty()) return

        val resolver = getApplication<Application>().contentResolver

        downloadJob = viewModelScope.launch {
            var succeeded = 0
            var skipped = 0
            val failures = mutableListOf<String>()
            // 已经躺在相册里、可以分享的那些。成功和「重复跳过」都往里放，顺序跟着 Switch 给的那批
            val saved = mutableListOf<SavedMedia>()
            state = state.copy(result = null, message = null, cancelled = false)

            // 相册里已有的文件（已归一，`xxx (1).jpg` 和 `xxx.jpg` 视为同一份）→ 地址。
            // 一批只会是一种类型（要么截图要么录像），按第一项判断查哪个目录就够了。
            val savedEntries = withContext(Dispatchers.IO) {
                MediaStoreSink.savedEntries(resolver, targets.first().isVideo)
            }

            // 录像要先花一秒去切片解封面（见下），这段时间界面不能停在「已连接」上 ——
            // 一颗静止的 Wi-Fi 图标看着就像卡死了。
            //
            // 这一段也算进总进度，占前面的 [PREPARE_SHARE]：切片没有字节数可报，
            // 就按时间让它**慢慢爬**上去（每 [PREPARE_TICK_MS] 蹭一点），
            // 爬到 9% 左右停住等切片结束，补满 10% 之后再由真实字节接管剩下的 90%。
            // 一下跳满 10% 再干等，和卡在 0% 是同一个观感，只是数字好看点。
            val first = targets.first()
            val willProbe = first.isVideo && MediaStoreSink.baseNameOf(first.fileName) !in savedEntries
            val baseShare = if (willProbe) PREPARE_SHARE else 0f

            /** 把「第 [index] 项走到 [fraction]」折算成整体百分比（含前面那一段准备期）。 */
            fun overallAt(index: Int, fraction: Float): Float =
                baseShare + (1f - baseShare) * ((index + fraction) / targets.size)

            try {
                // 准备期：切片取封面。进度自己往上蹭，蹭的幅度只到 90% 的位置，
                // 剩下那一点留给「真正的下载刚开始」—— 那一下的推进才说明链路真的在跑。
                if (willProbe) {
                    state = state.copy(
                        download = DownloadProgress(
                            index = 0,
                            total = targets.size,
                            fileName = first.fileName,
                            fraction = 0f,
                            overall = 0f,
                        ),
                    )
                    var creeped = 0f
                    val creep = launch {
                        val ceiling = baseShare * CREEP_LIMIT
                        while (isActive) {
                            delay(PREPARE_TICK_MS.toLong())
                            // 渐近而不是匀速：每一格只走「离上限还差的那段」的 [CREEP_RATE]。
                            // 于是前面走得顺、越接近 9% 越慢，切片拖多久都一直在动 ——
                            // 匀速会爬到顶然后死死停住，那又变成「卡住」了。
                            creeped += (ceiling - creeped) * CREEP_RATE
                            state = state.copy(
                                download = DownloadProgress(
                                    index = 0,
                                    total = targets.size,
                                    fileName = first.fileName,
                                    fraction = 0f,
                                    overall = creeped,
                                ),
                            )
                        }
                    }
                    // 录像的封面：把首尾两小块要过来切片解一帧（见 [VideoPoster]）。
                    // 必须排在真正下载前面 —— Switch 的服务一次只伺候一个请求，
                    // 排在后面就等于排在整段视频后面，封面还是要等到最后才出。
                    runCatching {
                        VideoPoster.captureRemote(first.fileName, getApplication<Application>().cacheDir)
                    }
                    creep.cancel()
                    // 准备期收尾：补满这 10%，后面按真实字节接着走
                    state = state.copy(
                        download = DownloadProgress(
                            index = 0,
                            total = targets.size,
                            fileName = first.fileName,
                            fraction = 0f,
                            overall = baseShare,
                        ),
                    )
                }

                targets.forEachIndexed { index, item ->
                    val key = MediaStoreSink.baseNameOf(item.fileName)

                    // 相册里已经有同名文件：这张图传过，直接跳过。
                    // 进度条要跟着往前走一格，否则下一张开始时进度会突然窜一大截
                    if (key in savedEntries) {
                        // 跳过不等于不能用：相册里那一份就在那儿，分享列表里照样要有它
                        savedEntries[key]?.let { uri ->
                            saved += SavedMedia(uri, item.isVideo, item.fileName)
                            // 录像之前就存过：相册里那份是完整的，封面直接从这里取
                            if (item.isVideo) {
                                runCatching { VideoPoster.captureSaved(resolver, uri, item.fileName) }
                            }
                        }
                        skipped++
                        state = state.copy(
                            download = DownloadProgress(
                                index = index,
                                total = targets.size,
                                fileName = item.fileName,
                                fraction = 1f,
                                overall = overallAt(index, 1f),
                            ),
                        )
                        return@forEachIndexed
                    }

                    state = state.copy(
                        download = DownloadProgress(
                            index = index,
                            total = targets.size,
                            fileName = item.fileName,
                            fraction = 0f,
                            overall = overallAt(index, 0f),
                        ),
                    )
                    val sink = MediaStoreSink(resolver, item)
                    try {
                        SwitchApi.download(item, sink) { written, total ->
                            val fraction = if (total > 0) (written.toFloat() / total).coerceIn(0f, 1f) else 0f
                            withContext(Dispatchers.Main.immediate) {
                                state = state.copy(
                                    download = DownloadProgress(
                                        index = index,
                                        total = targets.size,
                                        fileName = item.fileName,
                                        fraction = fraction,
                                        overall = overallAt(index, fraction),
                                    ),
                                )
                            }
                        }
                        succeeded++
                        // 存下来的地址就是分享要用的那个；顺手记进 entries ——
                        // 同一批里如果出现两次同名文件，第二份会走上面的「跳过」，不会连着存两遍
                        sink.uri?.let { uri ->
                            saved += SavedMedia(uri, item.isVideo, item.fileName)
                            savedEntries[key] = uri
                            // 文件完整了，封面这一步必成：途中没抽到（索引在尾部）的那些就等这一下
                            if (item.isVideo) {
                                runCatching { VideoPoster.captureSaved(resolver, uri, item.fileName) }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        failures += "${item.fileName}：${error.toFriendlyMessage()}"
                    }
                }
                state = state.copy(
                    download = null,
                    result = DownloadResult(
                        succeeded = succeeded,
                        failed = failures.size,
                        skipped = skipped,
                        failures = failures,
                        saved = saved,
                    ),
                )
                // 使用统计：这一批完整走完了，算一次传输 —— 一批不管几张都只记一次。
                // 一张都没存下（全部跳过 / 全部失败）说明这一趟没帮上忙，不记。
                // 中途取消走下面的 catch 分支，也不记：那一趟没跑完。
                if (succeeded > 0) settingsRepo.addTransfer()
            } catch (stop: CancellationException) {
                // 用户点了「取消」：进度条收掉，同时留个标记 ——
                // 下载按钮已经删了，不把这个状态露出来，这一页就再没有能继续的操作了。
                state = state.copy(download = null, cancelled = true)
                throw stop
            } finally {
                if (state.downloading) state = state.copy(download = null)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    /**
     * 这一轮结束了（传完了 / 停了 / 没连上），把界面收回到「可以再扫一次」的样子。
     *
     * 面板一关就调它。以前什么都不收：于是「已保存 5 项」会一直挂在面板里，
     * 首页那颗按钮也一直叫「查看传输进度」，用户找不到「再来一次」在哪儿。
     *
     * 正在下载、正在连的时候不动（传一半把面板关掉，进度得留着，回来还能看）；
     * 已经连上的那条网络也不放（Switch 还开着分享，重新扫码更快）。
     */
    fun clearFinished() {
        if (state.downloading || state.busy) return
        if (state.phase == LinkPhase.Connecting || state.phase == LinkPhase.Reading) return
        // 「这批传过了」的记忆跟着这一轮一起作废，否则下一批挑到同样的文件会被跳过
        autoDownloadedShare = null
        // 这一批的录像封面也一并扔掉：下一个分享换个视频，留着旧封面只会在文件名相撞时张冠李戴
        VideoPoster.clear()
        state = state.copy(
            phase = LinkPhase.Idle,
            session = null,
            result = null,
            cancelled = false,
            message = null,
            pendingSsid = null,
            vpnActive = hotspot.vpnActive(),
            hotspotActive = hotspot.hotspotActive(),
        )
    }

    /**
     * 「再传一批」：把「这批传过了」的记忆清掉。
     *
     * 用户在 Switch 上重新挑了内容、扫了新码，Switch 给的文件名很可能和上一批一模一样
     * （同一张截图再发一次），不清掉的话 [autoDownload] 会当成「已经传过」直接跳过 ——
     * 表现就是扫完码什么都没发生，界面还停在上一轮的「已保存」。
     */
    fun forgetLastShare() {
        autoDownloadedShare = null
    }

    /**
     * App 退到后台（ON_STOP）时做的清理。
     *
     * 这里有个坑：`WifiNetworkSpecifier` 的系统确认框是独立界面，它一出现本 Activity 就会 ON_STOP。
     * 如果这时把网络请求注销掉，连接会在 onAvailable 之前被取消 —— 弹窗还在，请求已经死了。
     * 所以「连接中」和「下载中」都绝对不能动。
     *
     * 已经连上（Ready）也不能动：现在回到前台只读本机状态、不再自动探测，
     * 一旦在这里把网络放掉，界面会挂着「已连接」而实际上什么都不通。
     * 真正断开的清理交给 `onNetworkLost`，彻底放开网络在 [onCleared]。
     */
    fun onLeftForeground() {
        if (state.phase != LinkPhase.Idle && state.phase != LinkPhase.Failed) return
        hotspot.release()
        applyNetwork(null)
    }

    /**
     * 网络换了：记住它，并按当前传输方式重新绑一次。
     *
     * 传 null 表示回到系统默认路由。
     */
    private fun applyNetwork(network: Network?) {
        activeNetwork = network
        applyTransport(Http.transport)
    }

    /**
     * 换一种把请求送上 Switch 那条网络的方式，并重新绑定。
     *
     * 只有 [Http.Transport.ProcessBound] 需要动进程默认网络，其余方式一律不碰 ——
     * 进程级绑定在部分 ROM 上会让 TCP 包发不出去。
     */
    private fun applyTransport(transport: Http.Transport) {
        Http.bind(activeNetwork, transport)
        hotspot.bindProcessTo(if (transport == Http.Transport.ProcessBound) activeNetwork else null)
    }

    override fun onCleared() {
        // 接收器挂在 Application 的 context 上，不注销会跟着进程活到下次启动
        runCatching { getApplication<Application>().unregisterReceiver(wifiStateReceiver) }
        hotspot.release()
        applyNetwork(null)
        super.onCleared()
    }

    private companion object {
        /**
         * 缺「本地网络」权限的说明。
         *
         * `probe()` 和 `connect()` 都会碰到这种情况，所以只写一份 —— 之前两处各写一遍，
         * 措辞还不一样。Android 16+ 访问 192.168.x.x 必须有这个权限，
         * 没有的话包会被系统静默丢掉，看起来就像 Switch 不回话。
         */
        const val NEEDS_LOCAL_NETWORK = "缺「本地网络」权限：系统会拦掉所有发往 192.168.0.1 的请求，" +
            "热点连着也读不到列表。到系统设置里给 NShelf 打开它。"

        /**
         * 传输方式的尝试顺序。
         *
         * [Http.Transport.SocketFactory] 给两次机会：刚连上热点时 ARP 可能还没通，
         * 第一次失败很常见。剩下两种各给一次，够用且不至于让用户等太久。
         */
        val TRANSPORT_PLAN = listOf(
            Http.Transport.SocketFactory to 2,
            Http.Transport.ProcessBound to 1,
            Http.Transport.UrlConnection to 1,
        )

        /**
         * 录像切封面那一步占总进度的多少。
         *
         * 切片要 4MB、大概一秒，而整段视频二三十 MB —— 按字节算不到 20%，按时间算也就几十分之一。
         * 定成 10% 是为了让进度圈一开始就明确「动起来了」，又不至于把后面真实字节的刻度压得太扁：
         * 这个数越大，剩下 90% 里每一格代表的字节就越多，进度条反而更不跟手。
         */
        const val PREPARE_SHARE = 0.1f

        /** 准备期的刷新间隔。60ms 一格，2~3 倍屏上看着是连续的，也不至于把主线程刷爆。 */
        const val PREPARE_TICK_MS = 60

        /**
         * 准备期每格往上蹭多少：每次只走「离上限还差的那一段」的这个比例。
         *
         * 60ms 一格、0.07 的系数，时间常数大约半秒多 —— 开头走得顺，之后越来越慢，但**一直在动**。
         * 匀速会爬到顶然后死死停住，那又变成「卡住」了。这个数调小 = 更慢更含蓄，调大 = 更快。
         */
        const val CREEP_RATE = 0.07f

        /** 自己蹭的上限（占 [PREPARE_SHARE] 的比例）：剩下的留给「真下载刚开始」那一下。 */
        const val CREEP_LIMIT = 0.9f
    }
}

internal fun Throwable.toFriendlyMessage(): String = when (this) {
    is UnknownHostException -> "解析不到 Switch 的地址"
    is SocketTimeoutException -> "Switch 没有响应，确认它还在「发送到智能设备」页面"
    is ConnectException -> "连不上 192.168.0.1，先确认手机连的是 switch_ 开头的热点"
    is IOException -> message ?: "网络出错"
    else -> message ?: this::class.java.simpleName
}
