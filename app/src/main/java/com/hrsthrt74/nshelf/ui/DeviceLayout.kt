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

package com.hrsthrt74.nshelf.ui

import android.view.WindowManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * 图库和各个面板共用平板判断。即使直接从小窗启动，也能拿到当前显示屏的最大窗口。
 * 配置变化时重新查询，展开折叠屏或切换屏幕后可以换档，普通分屏拖动不会改变判定依据。
 */
@Composable
internal fun rememberIsTablet(): Boolean {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current) {
        val metrics = context.getSystemService(WindowManager::class.java).maximumWindowMetrics
        val bounds = metrics.bounds
        isTabletDisplay(bounds.width(), bounds.height(), metrics.density)
    }
}

/** 用同一份最大窗口指标里的密度换算 600dp，取短边让横竖屏结果一致。 */
internal fun isTabletDisplay(widthPx: Int, heightPx: Int, density: Float): Boolean =
    minOf(widthPx, heightPx) >= 600f * density

/**
 * 平板面板的顶栏和正文共用 640dp 上限，包含各自原有的内边距。
 * 外层仍占满面板，wrapContentWidth 放松父级的固定宽度并把内层居中，
 * 再让内容用满上限内的可用宽度。小窗不足 640dp 时不会再扣一层边距。
 * 普通滚动列表把它放在 verticalScroll 之后，这样两侧留白也能上下滑动。
 */
@Composable
internal fun Modifier.sheetContentWidth(isTablet: Boolean = rememberIsTablet()): Modifier =
    if (isTablet) {
        fillMaxWidth().wrapContentWidth().widthIn(max = 640.dp).fillMaxWidth()
    } else {
        this
    }
