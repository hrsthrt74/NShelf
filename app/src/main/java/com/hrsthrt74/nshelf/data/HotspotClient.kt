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

package com.hrsthrt74.nshelf.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import java.net.NetworkInterface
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

    /**
     * 系统一直不回调：请求在系统里卡住了。
     *
     * 表现是弹窗压根没出现，或者点了「连接」也没反应、`onAvailable` 和 `onUnavailable`
     * 一个都不来。App 这边清干净没用，得让用户把系统那边也清掉（开关一次 Wi-Fi）。
     */
    data object Stuck : HotspotResult

    /** 系统里挂着的请求太多，直接拒绝了这次。基本都是之前没注销的请求堆出来的。 */
    data object TooManyRequests : HotspotResult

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
 * 这套 API 会把系统搞脏，踩中一个就是「连的时候卡住，然后不重启手机再也连不上」：
 *
 * 1. **每个请求都必须在终态注销。** 系统给 specifier 请求基本只留一个槽位，
 *    上一个请求不 `unregisterNetworkCallback`，下一个连弹窗都不弹，回调也不会来。
 *    以前只在「超时」那一条路上注销，用户点「取消」和 `onLost` 都把请求留在了系统里。
 * 2. **手机已经连着同名热点时不要发请求。** 已连接状态下再发一次 specifier，系统会把
 *    确认框一直挂着，`onAvailable` / `onUnavailable` 一个都不回调。这种直接复用已有网络。
 * 3. **网络掉了要立刻解绑。** `bindProcessToNetwork` 是进程级的，网络死了不解绑，
 *    之后进程里所有 socket 都发不出去 —— 现象就是刷新永远超时，只能杀进程 / 重启手机。
 * 4. **别在系统确认框还开着的时候抢时间超时。** 交给系统的 timeout 参数收尾，
 *    我们只比它多等几秒做兜底。
 *
 * 另外 `requestNetwork` 之后**不能**马上 unregister，否则请求会在 `onAvailable` 之前被取消。
 * 确认框是独立界面，App 此时会收到 ON_STOP —— 上层必须知道这一点，别在那一刻 [release]。
 *
 * 部分 ROM（MIUI / HyperOS 等）会拦掉这个弹窗，所以调用方必须准备好 [openWifiSettings]
 * 这条退路。
 */
class HotspotClient(context: Context) {

    private val appContext: Context = context.applicationContext

    private val manager: ConnectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(WifiManager::class.java)

    /**
     * 网络连上之后又断了（Switch 退了分享 / 热点消失）。
     *
     * 回调在系统的 binder 线程上触发，上层要自己切回主线程。
     */
    var onNetworkLost: (() -> Unit)? = null

    private val lock = Any()

    /** 当前挂在系统里的那个请求。非空就表示「系统还欠我们一个回调」。 */
    private var callback: ConnectivityManager.NetworkCallback? = null

    /** 上一次拿到的网络。双 Wi-Fi 的机器上要优先用它，别被日常 Wi-Fi 抢了。 */
    @Volatile
    private var connectedNetwork: Network? = null

    /**
     * 当前是不是就挂在 Switch 的热点上。
     *
     * **纯本地判断，一个包都不发。** 三条依据取其一：
     * 1. 这张 Wi-Fi 的 SSID 以 `switch` 开头（SSID 每台机器固定，不会变）；
     * 2. 这张 Wi-Fi 没有通过联网校验（`VALIDATED`）—— Switch 热点不通外网，正是这个特征；
     * 3. 这张 Wi-Fi 连 INTERNET 能力都没有 —— 我们自己用 specifier 申请的网络就是这样。
     *
     * 拿不到 SSID（没有「附近的设备」权限时系统会返回 `<unknown ssid>`）就只能靠后两条，
     * 宁可多试一次，也不要在真连上的时候误判成没连。
     */
    fun isOnSwitchHotspot(): Boolean {
        val network = wifiNetwork() ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        val ssid = (capabilities.transportInfo as? WifiInfo)?.ssid?.trim('"')
        if (!ssid.isNullOrBlank() && ssid.startsWith(SWITCH_SSID_PREFIX, ignoreCase = true)) return true
        // 不能用 INTERNET 能力判断「用户手动连上的 Wi-Fi」：系统给所有普通 Wi-Fi 都打了
        // INTERNET，真正区分「能不能上网」的是 VALIDATED。
        return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Wi-Fi 开关有没有打开。
     *
     * 关着的时候 `requestNetwork` 会在几十毫秒内直接 `onUnavailable`，
     * 看起来像是「找不到热点」，其实是根本没开 Wi-Fi —— 一定要先问一句。
     */
    fun isWifiEnabled(): Boolean = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(false)

    /**
     * 「附近的设备」权限有没有给。
     *
     * targetSdk 33 起，[WifiNetworkSpecifier] 全靠这个权限。没给的时候系统**不一定**抛
     * `SecurityException`，很多时候只是安静地回一个 `onUnavailable`，看起来就像
     * 「热点扫不到」—— 所以连接前先单独问一句，好给出准确的提示。
     */
    fun hasWifiPermission(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.NEARBY_WIFI_DEVICES,
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * 「本地网络」权限有没有给（Android 17 / API 37 起新增）。
     *
     * 没有它，发往 `192.168.0.1` 的包会被系统直接丢掉：socket 不报错、不发 RST，
     * 表现就是连接永远卡到超时。命令行（shell）不受这条限制，很容易误判成「网络没问题」。
     *
     * **Android 16 及以下这个权限压根没定义**，[ContextCompat.checkSelfPermission] 会一直回
     * DENIED —— 所以必须先看系统版本，不然会把老系统直接锁死。
     */
    fun hasLocalNetworkPermission(): Boolean = hasLocalNetworkAccess(appContext)

    /**
     * 当前应该往哪儿发请求。
     *
     * 优先用 [connect] 拿到的那个（但必须先确认它还活着）；否则在系统里挑 Wi-Fi：
     * 名字带 `switch` 的最可信，其次优先挑**上不了网**的那个 ——
     * 双 Wi-Fi 时日常 Wi-Fi 一定是能上网的，Switch 热点永远不通外网。
     */
    fun wifiNetwork(): Network? {
        connectedNetwork?.let { network ->
            // 网络已经没了的时候 getNetworkCapabilities 会返回 null。
            // 这种死网络对象绝不能拿去发包，否则 socket 会绑在一个不存在的 netId 上。
            if (manager.getNetworkCapabilities(network) != null) return network
            connectedNetwork = null
        }
        val candidates = manager.allNetworks.mapNotNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return@mapNotNull null
            val ssid = (capabilities.transportInfo as? WifiInfo)?.ssid?.trim('"')
            WifiCandidate(
                network = network,
                // 「能上网」= 有 INTERNET 能力并且真的通过了联网校验。
                // 只看 INTERNET 会把所有普通 Wi-Fi 都算成能上网，选错网络。
                isOnline = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                isSwitchSsid = ssid?.startsWith(SWITCH_SSID_PREFIX, ignoreCase = true) == true,
            )
        }
        return candidates.firstOrNull { it.isSwitchSsid }?.network
            ?: candidates.minByOrNull { if (it.isOnline) 1 else 0 }?.network
    }

    suspend fun connect(ssid: String, password: String): HotspotResult {
        if (ssid.isBlank()) return HotspotResult.Unavailable

        // ① 系统里已经连着这张 Wi-Fi（多半是用户按提示在设置里手动连的）就直接拿来用。
        //   已连接状态下再发一次 specifier 请求，Android 上很容易出现「弹窗一直挂着、
        //   onAvailable / onUnavailable 都不回调」的经典故障，绕开它的唯一办法是根本不发请求。
        //   注意这一步要放在 release() 之前：刚注销掉的网络可能还在 allNetworks 里残留一瞬间。
        findWifi(ssid)?.let { network ->
            Log.i(TAG, "系统已连着 $ssid（$network），直接复用，不再发请求")
            connectedNetwork = network
            return HotspotResult.Connected(network)
        }

        // ② 换一张热点前先把上一个请求结清。系统基本只有一个槽位，旧的留着新的就排不上队。
        release()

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
                // 这里**不能**注销回调：一注销就等于主动放弃这张网络，连接会立刻断掉。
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
                // 请求已经是终态了：立刻注销把系统的槽位让出来。
                // 留着不管的话，下一次 requestNetwork 会排在一条死请求后面，永远等不到回调。
                unregister(this)
                outcome.complete(result)
            }

            override fun onLost(network: Network) {
                Log.w(TAG, "onLost network=$network")
                if (connectedNetwork == network) connectedNetwork = null
                unregister(this)
                if (!outcome.isCompleted) outcome.complete(HotspotResult.Unavailable)
                // 这张网络没了：必须让上层把进程绑定和 OkHttp 的 socketFactory 一起摘掉，
                // 否则之后所有请求都被钉在一条死掉的 netId 上，只能重启 App 才恢复。
                onNetworkLost?.invoke()
            }
        }

        return try {
            synchronized(lock) { callback = networkCallback }
            Log.i(TAG, "requestNetwork ssid=$ssid，等待系统确认框")
            // 超时交给系统自己收尾：它到点会回调 onUnavailable，不会出现
            // 「确认框还开着、请求却被我们单方面注销」这种把 WifiNetworkFactory 搞脏的局面。
            manager.requestNetwork(request, networkCallback, REQUEST_TIMEOUT_MS)
            val result = withTimeoutOrNull(REQUEST_TIMEOUT_MS + WATCHDOG_GRACE_MS) { outcome.await() }
            if (result == null) {
                // 系统本该在 REQUEST_TIMEOUT_MS 时就回调了，再等几秒还是没有 → 请求卡死
                Log.w(TAG, "系统 ${REQUEST_TIMEOUT_MS}ms 超时后仍无回调，判定请求卡住")
                release()
                HotspotResult.Stuck
            } else {
                result
            }
        } catch (error: SecurityException) {
            Log.e(TAG, "requestNetwork 被拒绝：缺权限", error)
            release()
            HotspotResult.Denied(error.message ?: "SecurityException")
        } catch (error: IllegalArgumentException) {
            // SSID 或密码格式不合法
            Log.e(TAG, "SSID/密码格式不合法 ssid=$ssid", error)
            release()
            HotspotResult.Unavailable
        } catch (error: IllegalStateException) {
            // 系统里挂着的请求太多时只能收到一个 IllegalStateException（没有公开的异常类型），
            // 靠 message 认一下；认不出来就当普通失败。
            val tooMany = error.message?.contains("Too many", ignoreCase = true) == true
            Log.e(TAG, "requestNetwork 失败（${if (tooMany) "请求太多" else "状态异常"}）", error)
            release()
            if (tooMany) HotspotResult.TooManyRequests else HotspotResult.Unavailable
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
     * 手机自己的热点（AP）是不是开着。
     *
     * 和 [isOnSwitchHotspot] 问的不是一回事：那个问「我是不是连在 Switch 的热点上」，
     * 这个问「我是不是自己正在发热点」。绝大多数机器上两者互斥 —— 发热点会把 Wi-Fi 关掉，
     * 而收不到 Wi-Fi 就扫不了 Switch 的码；少数能双频并发的机器上，热点和 Wi-Fi 抢同一块射频，
     * 连上也容易断。所以扫码前值得先问一句。
     *
     * 没有公开 API 可查：`WifiManager.isWifiApEnabled` 是隐藏接口，Android 10 之后对普通应用
     * 基本恒回 false，只能当补充。主路子是看网卡 —— 热点一开，系统会拉起一张名字带
     * `ap` / `swlan` / `softap` 的软 AP 网卡（各厂叫法不同）。Wi-Fi Direct 的 `p2p0`
     * 是另一回事，不算热点，别误伤。
     */
    fun hotspotActive(): Boolean = wifiApEnabledLegacy() || hasSoftApInterface()

    /**
     * 反射老接口 `WifiManager.isWifiApEnabled()`。
     *
     * 新系统上它被隐藏 API 策略拦着，认不出来就安静地当 false —— 反正还有 [hasSoftApInterface] 兜底。
     */
    private fun wifiApEnabledLegacy(): Boolean = runCatching {
        val wifi = wifiManager ?: return@runCatching false
        val method = WifiManager::class.java.getDeclaredMethod("isWifiApEnabled")
        method.isAccessible = true
        method.invoke(wifi) as? Boolean ?: false
    }.getOrDefault(false)

    /**
     * 系统里有没有一张「起来着的」软 AP 网卡。
     *
     * 加个「有地址」的条件：某些 ROM 关掉热点后网卡对象还留着（`isUp` 也是 true），
     * 只是没配 IP，光看名字会一直误报。
     */
    private fun hasSoftApInterface(): Boolean = runCatching {
        NetworkInterface.getNetworkInterfaces()
            ?.toList()
            .orEmpty()
            .any { nif ->
                nif.isUp &&
                    nif.interfaceAddresses.isNotEmpty() &&
                    SOFT_AP_PREFIXES.any { nif.name.lowercase().startsWith(it) }
            }
    }.getOrDefault(false)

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
        val pending = synchronized(lock) { callback.also { callback = null } } ?: return
        Log.i(TAG, "release：注销网络请求")
        runCatching { manager.unregisterNetworkCallback(pending) }
            .onFailure { Log.w(TAG, "注销网络请求失败（可能已经被系统收回）", it) }
    }

    /** 在系统已有的 Wi-Fi 里找一张和 [ssid] 同名的（用户手动连上的那种）。 */
    private fun findWifi(ssid: String): Network? {
        val wanted = ssid.trim('"')
        if (wanted.isEmpty()) return null
        return manager.allNetworks.firstOrNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return@firstOrNull false
            val info = capabilities.transportInfo as? WifiInfo ?: return@firstOrNull false
            // 没有「附近的设备」权限时 SSID 会是 <unknown ssid>，此时一律认不出来
            info.ssid?.trim('"')?.equals(wanted, ignoreCase = true) == true
        }
    }

    /** 注销某个请求并清掉引用；已经注销过的再调一次也是安全的。 */
    private fun unregister(target: ConnectivityManager.NetworkCallback) {
        synchronized(lock) { if (callback === target) callback = null }
        runCatching { manager.unregisterNetworkCallback(target) }
            .onFailure { Log.w(TAG, "注销网络请求失败（可能已经被系统收回）", it) }
    }

    /** 挑网络时用的小包裹，避免在 lambda 里塞 Triple 读起来费劲。 */
    private data class WifiCandidate(
        val network: Network,
        /** 能不能真的上网（INTERNET 能力 + 联网校验都通过）。 */
        val isOnline: Boolean,
        /** SSID 是不是 `switch_` 开头的；拿不到 SSID 时是 false。 */
        val isSwitchSsid: Boolean,
    )

    private companion object {
        const val TAG = "NShelfHotspot"

        /**
         * 系统侧的超时：够用户看清弹窗、点确认，到点系统会自己放弃这次请求。
         *
         * 30 秒是权衡过的：实测（Android 14 / 16 / 17）点了「连接」到 onAvailable 只要 5 秒左右，
         * 而错过弹窗的话原来要干等 45 秒 —— 白等的时间比成功路径长得多，不划算。
         */
        const val REQUEST_TIMEOUT_MS = 30_000

        /** 系统超时之后再宽限这么久，还没任何回调就认定请求卡死。 */
        const val WATCHDOG_GRACE_MS = 5_000L

        /** 小于这个耗时的 onUnavailable 一定是「没扫到 SSID」，不是用户取消。 */
        const val NOT_FOUND_THRESHOLD_MS = 1_000L

        /** Switch 热点的 SSID 前缀，每台机器固定。 */
        const val SWITCH_SSID_PREFIX = "switch"

        /**
         * 软 AP 网卡的名字前缀（小写比较）。
         *
         * 收集自各家的叫法：原生 / 多数国产机是 `ap0`，三星是 `swlan0`，
         * 还有 `softap0` 这种。Wi-Fi Direct 的 `p2p0` 故意不列 —— 它不是热点。
         */
        val SOFT_AP_PREFIXES = listOf("ap", "swlan", "softap")
    }
}

/**
 * Android 17（API 37）—— 「本地网络访问」权限从这一版才有。
 *
 * 常量名还没进 [android.os.Build.VERSION_CODES]，所以直接写数字。
 */
const val SDK_ANDROID_17 = 37

/**
 * 「本地网络」权限是否已经满足。
 *
 * **Android 17 以下一律返回 true**：那些系统里 `ACCESS_LOCAL_NETWORK` 连定义都没有，
 * `checkSelfPermission` 永远回 DENIED，拿它当门槛会把本来能用的老机器全锁死。
 */
fun hasLocalNetworkAccess(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < SDK_ANDROID_17) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_LOCAL_NETWORK,
    ) == PackageManager.PERMISSION_GRANTED
}

/** 这个系统是不是需要「本地网络」权限（用来决定要不要把它塞进申请列表）。 */
fun requiresLocalNetworkPermission(): Boolean = Build.VERSION.SDK_INT >= SDK_ANDROID_17

/**
 * 打开系统的网络面板；拿不到就一级级退到 Wi-Fi 设置页。
 *
 * 系统里的 `WifiNetworkSpecifier` 请求卡死时，用户在里面关一次开一次就能清掉，不用重启手机。
 */
fun openWifiSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.Panel.ACTION_WIFI),
        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
        Intent(Settings.ACTION_WIFI_SETTINGS),
    )
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}
