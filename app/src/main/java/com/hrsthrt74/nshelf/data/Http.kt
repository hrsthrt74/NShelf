package com.hrsthrt74.nshelf.data

import com.hrsthrt74.nshelf.data.Http.bind
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * 全局 HTTP 客户端。
 *
 * Switch 开的那个 HTTP 服务**一次只处理一个请求**，所以这里把 Dispatcher 压到 1：
 * 下载、缩略图、data.json 共用同一个客户端，天然排队，不会把主机打爆。
 *
 * 另外 `WifiNetworkSpecifier` 拿到的是「只属于这个 App」的网络，不把 socket 绑上去请求根本不会走它，
 * 所以连上热点后要用 [bind] 换一份绑定好 socketFactory 的客户端。
 */
object Http {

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

    /** 绑定到某个网络（传 null 就回到默认路由）。 */
    fun bind(socketFactory: SocketFactory?) {
        client = if (socketFactory == null) base else base.newBuilder().socketFactory(socketFactory).build()
    }
}
