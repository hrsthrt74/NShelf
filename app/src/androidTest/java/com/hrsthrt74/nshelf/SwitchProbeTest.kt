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

package com.hrsthrt74.nshelf

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/**
 * 连上 Switch 热点后运行：确认这台机器从「App 专属的本地网络」能不能打到 192.168.0.1。
 *
 * 跑法：手机连着 switch_ 热点，然后
 *   ./gradlew :app:connectedDebugAndroidTest
 * 结果看 logcat：`adb logcat -s NShelfProbe`
 */
@RunWith(AndroidJUnit4::class)
class SwitchProbeTest {

    private val connectivity: ConnectivityManager =
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(ConnectivityManager::class.java)

    @Test
    fun probeSwitch() {
        val network = localOnlyWifiNetwork()
        assertNotNull("没有找到 App 专属的本地 Wi-Fi 网络（先扫码连上热点）", network)

        val capabilities = connectivity.getNetworkCapabilities(network!!)!!
        val linkProperties = connectivity.getLinkProperties(network)
        Log.i(TAG, "network=$network caps=$capabilities")
        Log.i(TAG, "linkProperties=$linkProperties")

        val reachable = tcpConnect(network, HOST, 80, 8000)
        assertTrue("192.168.0.1:80 打不通（热点连着，但 Switch 的网页服务没有响应）", reachable)

        Log.i(TAG, "TCP 通了，接着请求 /data.json")
        Log.i(TAG, "GET /data.json ->\n" + httpGet(network, "/data.json"))
    }

    private fun localOnlyWifiNetwork(): Network? = connectivity.allNetworks.firstOrNull { candidate ->
        val caps = connectivity.getNetworkCapabilities(candidate) ?: return@firstOrNull false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun tcpConnect(network: Network, host: String, port: Int, timeoutMs: Int): Boolean = try {
        val socket = network.socketFactory.createSocket() as Socket
        socket.use {
            it.connect(InetSocketAddress(host, port), timeoutMs)
            Log.i(TAG, "TCP $host:$port 连接成功，本地地址 ${it.localAddress}:${it.localPort}")
            true
        }
    } catch (error: IOException) {
        Log.e(TAG, "TCP $host:$port 失败：${error.javaClass.simpleName}: ${error.message}")
        false
    }

    private fun httpGet(network: Network, path: String): String = try {
        val url = java.net.URL("http://$HOST$path")
        val connection = network.openConnection(url) as java.net.HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.requestMethod = "GET"
        val code = connection.responseCode
        val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        "HTTP $code\n${body.take(600)}"
    } catch (error: Exception) {
        "失败：${error.javaClass.simpleName}: ${error.message}"
    }

    private companion object {
        const val TAG = "NShelfProbe"
        const val HOST = "192.168.0.1"
    }
}
