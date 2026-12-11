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

import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * 全局 HTTP 客户端。
 *
 * Switch 开的那个 HTTP 服务**一次只处理一个请求**，所以这里把 Dispatcher 压到 1：
 * 下载、缩略图、data.json 共用同一个客户端，天然排队，不会把主机打爆。
 *
 * `WifiNetworkSpecifier` 拿到的是「只属于这个 App」的网络，请求必须显式绑上去才会走它。
 * 但**怎么绑**各家 ROM 差别很大：实测 HyperOS 上把整个进程 `bindProcessToNetwork` 之后，
 * 自己发出去的 TCP 包会被 netd 丢掉（ping 得通、HTTP 永远连不上），只有 socket 级绑定正常。
 * 所以这里保留多种传输方式，由上层失败重试去挑，挑中哪个就用哪个。
 */
object Http {

    /**
     * 把请求送上 Switch 那条网络的方式。
     *
     * - [SocketFactory]：OkHttp 用 `Network.socketFactory` 建 socket（socket 级绑定，不碰进程）
     * - [ProcessBound]：`bindProcessToNetwork` 把整个进程钉上去，OkHttp 用普通 socket
     * - [UrlConnection]：`Network.openConnection()`，走系统推荐的另一条代码路径
     */
    enum class Transport {
        SocketFactory,
        ProcessBound,
        UrlConnection,
    }

    /** 当前正在用的传输方式。下载、缩略图都跟着它走。 */
    @Volatile
    var transport: Transport = Transport.SocketFactory
        private set

    /** 当前要走的网络。[Transport.UrlConnection] 需要它，其余两种靠它重建客户端。 */
    @Volatile
    var network: android.net.Network? = null
        private set

    private val dispatcher = Dispatcher().apply {
        maxRequests = 1
        maxRequestsPerHost = 1
    }

    private val base: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        // Switch 的服务很脆弱，重试只会让它更难受
        .retryOnConnectionFailure(false)
        // 手机开着 Clash 之类的代理时，系统 HTTP 代理会指向 127.0.0.1，
        // OkHttp 默认会跟着走 —— 代理解析不了 192.168.0.1，只能直连。
        .proxy(Proxy.NO_PROXY)
        .build()

    @Volatile
    var client: OkHttpClient = base
        private set

    /**
     * 切到某种传输方式（[network] 传 null 就回到默认路由）。
     *
     * 注意只有 [Transport.ProcessBound] 需要动进程默认网络，其余两种一律不碰 ——
     * 进程级绑定在部分 ROM 上会让 TCP 包发不出去。
     */
    fun bind(network: android.net.Network?, mode: Transport = Transport.SocketFactory) {
        this.network = network
        transport = mode
        client = when {
            network == null -> base
            mode == Transport.SocketFactory -> base.newBuilder().socketFactory(network.socketFactory).build()
            else -> base
        }
    }
}
