package com.hrsthrt74.nshelf.ui.transfer

import android.app.Application
import android.net.Network
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hrsthrt74.nshelf.data.HotspotClient
import com.hrsthrt74.nshelf.data.HotspotResult
import com.hrsthrt74.nshelf.data.Http
import com.hrsthrt74.nshelf.data.MediaStoreSink
import com.hrsthrt74.nshelf.data.SwitchApi
import com.hrsthrt74.nshelf.data.SwitchSession
import com.hrsthrt74.nshelf.data.WifiCredentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

data class DownloadResult(
    val succeeded: Int,
    val failed: Int,
    val failures: List<String>,
)

data class TransferUiState(
    val phase: LinkPhase = LinkPhase.Idle,
    val busy: Boolean = false,
    val session: SwitchSession? = null,
    val message: String? = null,
    /** 需要用户去系统 Wi-Fi 设置里手动连的网络名。 */
    val pendingSsid: String? = null,
    val selected: Set<String> = emptySet(),
    val download: DownloadProgress? = null,
    val result: DownloadResult? = null,
    /** 系统里有 VPN 在跑时置位：它会把发往 192.168.0.1 的流量也带走。 */
    val vpnActive: Boolean = false,
    /** 上一次扫码拿到的热点名，用来在失败后一键重连，不必重新扫码。 */
    val lastSsid: String? = null,
    /** Wi-Fi 开关是不是打开的。关着的话根本不用尝试连接。 */
    val wifiEnabled: Boolean = true,
) {
    val downloading: Boolean get() = download != null
}

class TransferViewModel(application: Application) : AndroidViewModel(application) {

    private val hotspot = HotspotClient(application)

    var state: TransferUiState by mutableStateOf(TransferUiState())
        private set

    private var downloadJob: Job? = null

    /** 记住上次扫码的账号密码，Switch 重启分享后可以一键重连而不用重扫。 */
    private var lastCredentials: WifiCredentials? = null

    /**
     * 探一下 `192.168.0.1` 通不通。
     *
     * **先做纯本地判断**：NS 的分享是一次性的、密码每次都变，没连 `switch_` 热点的时候
     * 去戳这个地址只会白等一个连接超时。所以先看当前是不是真挂在 Switch 热点上，
     * 不是就一个包都不发。
     */
    fun probe(silent: Boolean = true) {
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
                    message = if (!silent && wifiEnabled) "当前没连 switch_ 热点，先扫码连接。" else null,
                    wifiEnabled = wifiEnabled,
                    vpnActive = hotspot.vpnActive(),
                )
                return@launch
            }

            state = state.copy(busy = true, vpnActive = hotspot.vpnActive(), wifiEnabled = true)
            applyNetwork(hotspot.wifiNetwork())
            loadSession(silent = silent)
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
                    message = "Wi-Fi 是关着的。打开 Wi-Fi 才能连上 ${credentials.ssid}。",
                )
                return@launch
            }
            state = state.copy(
                busy = true,
                phase = LinkPhase.Connecting,
                message = "在系统弹窗里点「连接」",
                pendingSsid = null,
                lastSsid = credentials.ssid,
                vpnActive = hotspot.vpnActive(),
                wifiEnabled = true,
            )
            when (val outcome = hotspot.connect(credentials.ssid, credentials.password)) {
                is HotspotResult.Connected -> {
                    applyNetwork(outcome.network)
                    state = state.copy(phase = LinkPhase.Reading, message = "热点已连上，正在读取分享列表")
                    loadSession(silent = false, attempts = 3, hotspotReady = true)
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
                            "如果手机自己开着个人热点，先关掉它——多数机型热点和 Wi-Fi 不能同时工作。",
                    )
                }

                HotspotResult.Timeout -> {
                    applyNetwork(hotspot.wifiNetwork())

                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "等系统确认框超时了。也可以到系统设置里手动连接 ${credentials.ssid}。",
                    )
                }

                else -> {
                    applyNetwork(hotspot.wifiNetwork())

                    state = state.copy(
                        busy = false,
                        phase = LinkPhase.Failed,
                        pendingSsid = credentials.ssid,
                        message = "这次连接没有成功（确认框被取消，或者关联失败）。可以重试，或者到系统 Wi-Fi 设置里手动连接 ${credentials.ssid}。",
                    )
                }
            }
        }
    }

    /**
     * 拉一次 `data.json`。
     *
     * 刚连上热点时链路刚起来，DHCP / ARP 可能还没通，第一次打 192.168.0.1 常常失败，
     * 所以 [attempts] > 1 时会在失败后等一会儿重试。
     */
    /**
     * 用上次扫码的账号密码重连一次。
     *
     * 用在「Switch 那边重启了分享会话」之后：热点会换一张新网络，旧的那张已经作废，
     * 只重试 HTTP 是没用的，必须重新申请一次连接。
     */
    fun reconnect() {
        lastCredentials?.let(::connect)
    }

    private suspend fun loadSession(silent: Boolean, attempts: Int = 1, hotspotReady: Boolean = false) {
        var lastError: Throwable? = null
        for (attempt in 1..attempts) {
            try {
                val session = SwitchApi.fetchSession()
                val names = session.items.map { it.fileName }.toSet()
                // 同一批分享再探一次时保留下载结果，否则「已保存 N 项 / 去图库」会被刷没
                val sameShare = names == state.session?.items?.map { it.fileName }?.toSet()
                state = state.copy(
                    busy = false,
                    phase = LinkPhase.Ready,
                    session = session,
                    message = null,
                    pendingSsid = null,
                    result = if (sameShare) state.result else null,
                    // 默认全选：多数情况下用户就是想把这一次分享的都拿走
                    selected = if (sameShare) state.selected else names,
                )
                return
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                lastError = error
                Log.w("NShelfTransfer", "第 $attempt/$attempts 次拉取 data.json 失败：${error.message}")
                if (attempt < attempts) delay(900L * attempt)
            }
        }

        state = if (silent) {
            state.copy(busy = false, phase = if (state.session == null) LinkPhase.Idle else state.phase)
        } else {
            state.copy(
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
    }

    fun toggleSelection(fileName: String) {
        val selected = state.selected
        state = state.copy(
            selected = if (fileName in selected) selected - fileName else selected + fileName,
        )
    }

    fun selectAll() {
        val session = state.session ?: return
        state = state.copy(selected = session.items.map { it.fileName }.toSet())
    }

    fun clearSelection() {
        state = state.copy(selected = emptySet())
    }

    fun download() {
        val session = state.session ?: return
        if (state.downloading) return
        val targets = session.items.filter { it.fileName in state.selected }
        if (targets.isEmpty()) return

        val resolver = getApplication<Application>().contentResolver

        downloadJob = viewModelScope.launch {
            var succeeded = 0
            val failures = mutableListOf<String>()
            state = state.copy(result = null, message = null)
            try {
                targets.forEachIndexed { index, item ->
                    state = state.copy(
                        download = DownloadProgress(
                            index = index,
                            total = targets.size,
                            fileName = item.fileName,
                            fraction = 0f,
                            overall = index / targets.size.toFloat(),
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
                                        overall = (index + fraction) / targets.size,
                                    ),
                                )
                            }
                        }
                        succeeded++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        failures += "${item.fileName}：${error.toFriendlyMessage()}"
                    }
                }
                state = state.copy(
                    download = null,
                    result = DownloadResult(succeeded, failures.size, failures),
                )
            } finally {
                if (state.downloading) state = state.copy(download = null)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    /**
     * App 退到后台（ON_STOP）时做的清理。
     *
     * 这里有个坑：`WifiNetworkSpecifier` 的系统确认框是独立界面，它一出现本 Activity 就会 ON_STOP。
     * 如果这时把网络请求注销掉，连接会在 onAvailable 之前被取消 —— 弹窗还在，请求已经死了。
     * 所以「连接中」和「下载中」都绝对不能动。
     */
    fun onLeftForeground() {
        if (state.phase == LinkPhase.Connecting || state.phase == LinkPhase.Reading || state.downloading) return
        hotspot.release()
        applyNetwork(null)
    }

    /** 请求路由和进程默认网络一起切到某个 Wi-Fi；传 null 回到系统默认。 */
    private fun applyNetwork(network: Network?) {
        Http.bind(network?.socketFactory)
        hotspot.bindProcessTo(network)
    }

    override fun onCleared() {
        hotspot.release()
        applyNetwork(null)
        super.onCleared()
    }
}

internal fun Throwable.toFriendlyMessage(): String = when (this) {
    is UnknownHostException -> "解析不到 Switch 的地址"
    is SocketTimeoutException -> "Switch 没有响应，确认它还在「发送到智能设备」页面"
    is ConnectException -> "连不上 192.168.0.1，先确认手机连的是 switch_ 开头的热点"
    is IOException -> message ?: "网络出错"
    else -> message ?: this::class.java.simpleName
}
