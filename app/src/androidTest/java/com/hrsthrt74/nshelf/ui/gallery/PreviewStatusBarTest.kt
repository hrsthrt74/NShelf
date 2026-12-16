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

package com.hrsthrt74.nshelf.ui.gallery

import android.content.res.Configuration
import android.net.Uri
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.hrsthrt74.nshelf.data.GalleryItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.theme.MochiTheme

/** 用真实窗口的状态栏可见性验证转场时序，不需要读相册或截屏。 */
class PreviewStatusBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun landscapeRestoresStatusBarBeforePreviewFinishesClosing() {
        val activity = compose.activity
        val preview = GalleryPreviewState()
        val items = listOf(GalleryItem(Uri.parse("test:/preview"), "测试图片", 0, false))
        compose.setContent {
            // 只给预览提供横屏配置，保持设备的方向和自动旋转设置不变。
            val configuration = LocalConfiguration.current
            val landscape = remember(configuration) {
                Configuration(configuration).apply { orientation = Configuration.ORIENTATION_LANDSCAPE }
            }
            CompositionLocalProvider(LocalConfiguration provides landscape) {
                MochiTheme {
                    if (preview.index >= 0) PreviewPage(items, preview)
                }
            }
        }

        fun awaitStatusBar(visible: Boolean) {
            compose.waitUntil(timeoutMillis = 3000) {
                compose.runOnUiThread {
                    activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.statusBars()) == visible
                }
            }
        }

        awaitStatusBar(true)
        // 状态栏最后不可见并不能说明首次打开没有渐隐。记录系统实际分发的动画时长，
        // 保留对子视图的分发，让 Compose 继续像正常页面一样接收窗口边距。
        var statusDuration: Long? = null
        compose.runOnUiThread {
            activity.window.decorView.setWindowInsetsAnimationCallback(
                object : WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    override fun onPrepare(animation: WindowInsetsAnimation) {
                        if (animation.typeMask and WindowInsets.Type.statusBars() != 0) {
                            statusDuration = animation.durationMillis
                        }
                    }

                    override fun onProgress(
                        insets: WindowInsets,
                        runningAnimations: MutableList<WindowInsetsAnimation>,
                    ) = insets
                },
            )
        }
        // 同一窗口连续打开两次，分别覆盖首次申请控制权和再次进入。
        repeat(2) {
            compose.runOnIdle {
                statusDuration = null
                preview.index = 0
            }
            compose.waitForIdle()
            awaitStatusBar(false)
            compose.runOnIdle { assertEquals("第 ${it + 1} 次打开应直接隐藏", 0L, statusDuration) }

            // 暂停 Compose 的时钟，让缩回动画只走开头几帧。若恢复仍依赖预览卸载，
            // 即使系统动画有足够时间运行，下面的可见性检查也不会通过。
            compose.mainClock.autoAdvance = false
            try {
                compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
                compose.mainClock.advanceTimeBy(64)
                awaitStatusBar(true)
                assertEquals(0, preview.index)
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.runOnIdle { assertEquals(-1, preview.index) }
        }
    }
}
