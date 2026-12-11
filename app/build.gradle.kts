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

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // 构建期扫描依赖树与许可证，生成 res/raw/aboutlibraries.json 供「开源许可」页读取。
    // 不手写这份清单：依赖一变就必然漂移，而漏掉一个组件的许可在合规上是要出事的。
    alias(libs.plugins.aboutlibraries.android)
}

android {
    namespace = "com.hrsthrt74.nshelf"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.hrsthrt74.nshelf"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    // mochi-compose 与 io.github.kyant0:capsule 都是 Java 17 字节码
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

// AboutLibraries：离线模式。构建时只读本地 Gradle 缓存里的 POM 元数据，
// 不去 GitHub 抓许可证全文与资助信息 —— 构建不该依赖外网，也不该让发版卡在别人家的服务上。
aboutLibraries {
    offlineMode = true
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))

    // UI：mochi（不使用 Material3）
    implementation(libs.mochi.compose)
    implementation(libs.mochi.icons)
    // iOS 外观：设置里「主题」可以在 Mochi / iOS 之间切，iOS 那套配色来自这个模块
    implementation(libs.mochi.ios)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    // 启动画面：把「设置还没读出来」这段空窗期盖住，等主题定了再撤
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // 设置：DataStore（取代 SharedPreferences，以后设置页复用同一个文件）
    implementation(libs.androidx.datastore.preferences)

    // 网络：Switch 的 HTTP 服务一次只吃一个请求，用单一 Dispatcher 串行化
    implementation(libs.okhttp)

    // 播放：图库里的录像。本地 mp4 走系统硬解，控制条自己画（不引 media3-ui）
    implementation(libs.androidx.media3.exoplayer)

    // 预览页手势：双击放大 / 双指缩放 / 拖动（只取核心 zoomable，不含 Coil）
    implementation(libs.telephoto.zoomable)

    // 扫码
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode)

    // 开源许可：解析插件生成的 aboutlibraries.json（只引核心库，UI 用 mochi 自己画）
    implementation(libs.aboutlibraries.core)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
