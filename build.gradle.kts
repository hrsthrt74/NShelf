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

// Top-level build file where you can add configuration options common to all sub-projects/modules.

// AGP 9 内置 Kotlin 支持固定在 KGP 2.2.10，而 mochi-compose 是用 Kotlin 2.3 编译的
// （POM 依赖 kotlin-stdlib:2.3.0，metadata 版本 2.3）。2.2 编译器读不了 2.3 的 metadata，
// 所以这里把 KGP 顶到 2.3.x。版本必须和 libs.versions.toml 里的 kotlin 保持一致。
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.10")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // 只在这里登记版本，真正生效在 app 模块：许可数据是按变体生成的，挂在应用模块才有意义
    alias(libs.plugins.aboutlibraries.android) apply false
}
