plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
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

    testImplementation(libs.junit)
    testImplementation(libs.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
