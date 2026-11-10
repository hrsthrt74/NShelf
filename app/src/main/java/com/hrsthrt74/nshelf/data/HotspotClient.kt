package com.hrsthrt74.nshelf.data

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

sealed interface HotspotResult {
    data class Connected(val network: Network) : HotspotResult

    /**
     * 系统压根没扫到这个热点。
     *
     * 和 [Unavailable] 的区别看耗时：真正弹过框、用户点了取消至少要一两秒；
     * 几十毫秒就回调，只可能是扫描结果里没有这个 SSID。
     */
    data object NotFound : HotspotResult

    /** 弹了确认框但用户取消，或者关联失败。 */
    data object Unavailable : HotspotResult

    /** 弹了确认框但一直没结果。 */
    data object Timeout : HotspotResult

    /** 没有连接 Wi-Fi 的权限（[detail] 是系统给的原始说明，留着排查用）。 */
    data class Denied(val detail: String) : HotspotResult
}

/**
 * 连 Switch 开的热点。
 *
 * Android 10 起 App 不能自己 `addNetwork`，唯一受支持的方式是 [WifiNetworkSpecifier]：
 * 系统会弹一个确认框，用户同意后我们拿到一个「只属于本 App」的本地网络。
 * 这种网络不带 INTERNET 能力，请求必须绑到它的 socket 上才会走它。
 *
 * 两个容易踩的坑（都踩过）：
 * 1. `requestNetwork` 之后**不能**马上 unregister，否则请求会在 `onAvailable` 之前被取消。
 *    确认框是独立界面，App 此时会收到 ON_STOP —— 上层必须知道这一点，别在那一刻 [release]。
 * 2. `onAvailable` 只代表链路起来了，DHCP / ARP 可能还没通，第一次打 `192.168.0.1` 常常失败，要重试。
 *
 * 部分 ROM（MIUI / HyperOS 等）会拦掉这个弹窗，所以调用方必须准备好 [openWifiSettings] 这条退路。
 */
class HotspotClient(context: Context) {

    private val manager: ConnectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(WifiManager::class.java)

    private var callback: ConnectivityManager.NetworkCallback? = null

    /**
     * 当前是不是就挂在 Switch 的热点上。
     *
     * **纯本地判断，一个包都不发。** 两条依据取其一：
     * 1. 这张 Wi-Fi 的 SSID 以 `switch` 开头（SSID 每台机器固定，不会变）；
     * 2. 这张 Wi-Fi 没有 INTERNET 能力 —— Switch 热点不通外网，正是这个特征。
     *
     * 拿不到 SSID（没有「附近的设备」权限时系统会返回 `<unknown ssid>`）就只靠第 2 条，
     * 宁可多试一次，也不要在真连上的时候误判成没连。
     */
    fun isOnSwitchHotspot(): Boolean {
        val network = wifiNetwork() ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        val ssid = (capabilities.transportInfo as? WifiInfo)?.ssid?.trim('"')
        if (!ssid.isNullOrBlank() && ssid.startsWith(SWITCH_SSID_PREFIX, ignoreCase = true)) return true
        return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Wi-Fi 开关有没有打开。
     *
     * 关着的时候 `requestNetwork` 会在几十毫秒内直接 `onUnavailable`，
     * 看起来像是「找不到热点」，其实是根本没开 Wi-Fi —— 一定要先问一句。
     */
    fun isWifiEnabled(): Boolean = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(false)

    /** 上一次通过 [connect] 拿到的网络。双 Wi-Fi 的机器上要优先用它，别被日常 Wi-Fi 抢了。 */
    @Volatile
    private var connectedNetwork: Network? = null

    /**
     * 当前应该往哪儿发请求。
     *
     * 优先用 [connect] 拿到的那个；否则在系统里挑 Wi-Fi，并且**优先没有 INTERNET 能力的那个**
     * —— Switch 热点不通外网，正是这个特征；双 Wi-Fi 时日常 Wi-Fi 一定是带 INTERNET 的。
     */
    fun wifiNetwork(): Network? {
        connectedNetwork?.let { return it }
        val candidates = manager.allNetworks.mapNotNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return@mapNotNull null
            network to capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        return candidates.minByOrNull { (_, hasInternet) -> if (hasInternet) 1 else 0 }?.first
    }

    suspend fun connect(ssid: String, password: String): HotspotResult {
        release()
        if (ssid.isBlank()) return HotspotResult.Unavailable

        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid(ssid)
            .apply { if (password.isNotBlank()) setWpa2Passphrase(password) }
            .build()

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        val outcome = CompletableDeferred<HotspotResult>()
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Log.i(TAG, "onAvailable network=$network")
                connectedNetwork = network
                outcome.complete(HotspotResult.Connected(network))
            }

            override fun onUnavailable() {
                val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
                val result = if (elapsed < NOT_FOUND_THRESHOLD_MS) {
                    Log.w(TAG, "onUnavailable（${elapsed}ms，太快了，说明没扫到这个 SSID）")
                    HotspotResult.NotFound
                } else {
                    Log.w(TAG, "onUnavailable（${elapsed}ms，用户取消或关联失败）")
                    HotspotResult.Unavailable
                }
                if (!outcome.isCompleted) outcome.complete(result)
            }

            override fun onLost(network: Network) {
                Log.w(TAG, "onLost network=$network")
                if (!outcome.isCompleted) outcome.complete(HotspotResult.Unavailable)
            }
        }

        return try {
            callback = networkCallback
            Log.i(TAG, "requestNetwork ssid=$ssid，等待系统确认框")
            manager.requestNetwork(request, networkCallback)
            val result = withTimeoutOrNull(TIMEOUT_MS) { outcome.await() } ?: HotspotResult.Timeout
            if (result is HotspotResult.Timeout) {
                Log.w(TAG, "等待确认超时（${TIMEOUT_MS}ms）")
                release()
            }
            result
        } catch (error: SecurityException) {
            Log.e(TAG, "requestNetwork 被拒绝：缺权限", error)
            release()
            HotspotResult.Denied(error.message ?: "SecurityException")
        } catch (error: IllegalArgumentException) {
            // SSID 或密码格式不合法
            Log.e(TAG, "SSID/密码格式不合法 ssid=$ssid", error)
            release()
            HotspotResult.Unavailable
        }
    }

    /**
     * 有没有 VPN 在跑。
     *
     * Clash 一类的全局 VPN 会挂一条 `0.0.0.0/0 -> tun0` 的路由，把本机和 Switch 之间的
     * 局域网流量也一起卷走，表现就是「热点连上了，但 192.168.0.1 永远超时」。
     */
    fun vpnActive(): Boolean = manager.allNetworks.any { network ->
        manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    /**
     * 让整个进程默认走这个网络。
     *
     * `Network.socketFactory` 只覆盖我们自己建的那个 OkHttp 客户端；进程级绑定是第二道保险，
     * 某些 ROM 上只靠 socketFactory 会出现「连上了但请求不走它」。
     */
    fun bindProcessTo(network: Network?) {
        runCatching { manager.bindProcessToNetwork(network) }
            .onFailure { Log.w(TAG, "bindProcessToNetwork($network) 失败", it) }
    }

    /**
     * 断开这个 App 申请的网络，并把进程默认路由还回系统。
     *
     * **不要在连接过程中调用**：会把还在等用户确认的请求一起取消掉。
     */
    fun release() {
        bindProcessTo(null)
        connectedNetwork = null
        val pending = callback ?: return
        callback = null
        Log.i(TAG, "release：注销网络请求")
        runCatching { manager.unregisterNetworkCallback(pending) }
    }

    private companion object {
        const val TAG = "NShelfHotspot"

        /** 够用户看清弹窗、点确认；超时后系统会自己放弃这次请求。 */
        const val TIMEOUT_MS = 45_000L

        /** 小于这个耗时的 onUnavailable 一定是「没扫到 SSID」，不是用户取消。 */
        const val NOT_FOUND_THRESHOLD_MS = 1_000L

        /** Switch 热点的 SSID 前缀，每台机器固定。 */
        const val SWITCH_SSID_PREFIX = "switch"
    }
}

/** 打开系统的 Wi-Fi 面板；拿不到就退到完整的 Wi-Fi 设置页。 */
fun openWifiSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.Panel.ACTION_WIFI),
        Intent(Settings.ACTION_WIFI_SETTINGS),
    )
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}
