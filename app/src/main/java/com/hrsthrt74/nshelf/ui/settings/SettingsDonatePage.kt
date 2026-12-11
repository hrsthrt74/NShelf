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

package com.hrsthrt74.nshelf.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * 设置 → 关于 → 「给作者加个鸡腿」推进来的这一页：微信 / 支付宝两张收款码。
 *
 * 它不另开面板，而是走设置面板自己的导航栈（[SettingsRoute.Donate]）：
 * 顶栏的关闭就地变成返回，退一步还回到关于页，和「如何发送截图」那一页一个待遇。
 * 打赏不需要写回任何状态，所以这一页没有回调，纯展示。
 *
 * 这一页只有一张码，所以不套 [SettingsPageColumn]（那是给列表用的、从上往下排卡片）：
 * 内容要在顶栏以下的正中间，扫完码眼神才有个落点。
 *
 * 两张码用 mochi 的分段选择器切换（[MochiSegmentedControl]），换过去的那一张走
 * [MochiBlurCrossfade]：旧码变糊缩掉、新码从糊里清晰起来，占位高度在新旧之间平滑过渡，
 * 下面那段声明不会突然跳一截。只切码，感谢语和声明一直留在原位。
 */

/**
 * 一张收款码：分段选择器里的一项。
 *
 * @param label 分段选择器上的文字
 * @param image 收款码海报（图在 drawable 里，不联网）
 * @param aspect 高 / 宽。微信那张是正方形的（1），支付宝那张是 2:3 竖版（1.5）；
 *   按各自的形状算尺寸，图才不会被拉扁，也不会被方框裁掉角上的定位块
 * @param description 读屏用的说明
 */
private class DonateQrSource(
    val label: String,
    val image: Int,
    val aspect: Float,
    val description: String,
)

/**
 * 两张码的固定顺序：微信在前（用的人多，默认显示它），支付宝在后。
 *
 * 顺序改了要连着 [DonateContent] 里的 `selected` 初值一起想：初值 0 就是第一项。
 */
private val DonateQrSources = listOf(
    DonateQrSource(label = "微信", image = R.drawable.pic_donate_wx, aspect = 1f, description = "微信赞赏码"),
    DonateQrSource(label = "支付宝", image = R.drawable.pic_donate_alipay, aspect = 1.5f, description = "支付宝收款码"),
)

/**
 * 收款码短边（横的那一边）的上限。
 *
 * 再大也不会更好扫（手机相机的识别距离本来就够），只会把上面的感谢语和切换器顶出屏幕。
 */
private val DonateQrMaxShortSide = 320.dp

/**
 * 除收款码以外，这一页还要占的高度：感谢语 + 切换器 + 声明，连间距一起估。
 *
 * 二维码能用的高度 = 可用高度 − 这个数。用估算而不是比例，是因为两张码的形状差得远：
 * 按比例缩，正方形的微信码会白白损失一截高度，竖版的支付宝码又会顶到底。
 * 这一段只是给二维码让位的预算，估多了顶多让码小一点，不会把文字挤出屏幕。
 */
private val DonateChromeEstimate = 200.dp

/** 二维码高度预算的下限：屏幕再矮也让码至少有这么大，否则扫不动 */
private val DonateQrMinHeight = 160.dp

/**
 * 收款码的圆角。
 *
 * 图本身是带白底（微信还有黄色页脚）的海报，四周留白就是它的呼吸空间，
 * 所以只把四个角切圆、不再衬一层白卡片：再垫白底等于给页脚镶一圈白边。
 */
private val DonateQrCorner = 18.dp

/** 感谢语和切换器之间 */
private val ThanksToggleGap = 12.dp

/** 切换器和收款码之间：切换器是「选哪张」，得贴着它管的那张码 */
private val ToggleQrGap = 18.dp

/** 收款码和它下面那段声明之间 */
private val QrNoteGap = 16.dp

/**
 * 打赏页正文。
 *
 * 竖排居中：上下两块 weight 平分剩余空间，收款码那一组就落在视觉中心。
 *
 * 用 [BoxWithConstraints] 而不是写死尺寸，是因为收款码的边长要同时受宽度和高度约束，
 * 见 [DonateQrMaxShortSide] 和 [DonateChromeEstimate]。
 *
 * @param modifier 宿主给的尺寸约束：设置面板里是顶栏以下、整块剩余的屏幕
 */
@Composable
internal fun DonateContent(modifier: Modifier = Modifier) {
    val scheme = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles

    // 当前显示哪一张码。rememberSaveable：转屏、被系统回收再回来，选的还是原来那张
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.padding(horizontal = 20.dp)) {
        // 尺寸先在 BoxWithConstraints 的作用域里算好再往下传：模糊替换的内容 lambda 换了一层
        // 接收者，在里面直接读 maxWidth / maxHeight 编译不过
        val shortSide = minOf(maxWidth, DonateQrMaxShortSide)
        // 高度预算：可用高度去掉文字那几块（见 DonateChromeEstimate）
        val heightBudget = (maxHeight - DonateChromeEstimate).coerceAtLeast(DonateQrMinHeight)

        Column(
            // fillMaxSize 把这一列撑到宿主给的整块高度，下面的两块 weight 才算得清账
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))

            Text(
                text = "感谢有你，我才能走得更远～",
                // mochi 的 Text 没有 textAlign 参数，居中写在样式里（和帮助页的做法一致）
                style = styles.body.copy(textAlign = TextAlign.Center),
                color = scheme.onSurface,
            )

            Spacer(Modifier.height(ThanksToggleGap))

            // 微信 / 支付宝：只换下面那张码，别的都不动。
            // widthIn(min)：两个词都不长，不给个下限会缩成一枚小药丸，点起来也费劲
            MochiSegmentedControl(
                selectedIndex = selectedIndex,
                onSelect = { selectedIndex = it },
                items = DonateQrSources.map { it.label }.toImmutableList(),
                modifier = Modifier.widthIn(min = 200.dp),
            )

            Spacer(Modifier.height(ToggleQrGap))

            // 换码的动画：旧码变糊缩小淡出、新码从糊里清晰起来（模糊要 Android 12+，
            // 更低的系统只有淡入淡出和缩放，功能不受影响）
            MochiBlurCrossfade(
                targetState = selectedIndex,
                modifier = Modifier.fillMaxWidth(),
            ) { index ->
                val source = DonateQrSources[index]
                // 按这张图自己的宽高比算尺寸：高度先按预算封顶，宽度跟着比例走
                val qrHeight = minOf(shortSide * source.aspect, heightBudget)
                val qrWidth = qrHeight / source.aspect

                Image(
                    painter = painterResource(source.image),
                    contentDescription = source.description,
                    // 尺寸已经按图自己的宽高比算好，Fit 只是兜底，不会真的留边
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(qrWidth, qrHeight)
                        .clip(MochiRoundedRectangle(DonateQrCorner)),
                )
            }

            Spacer(Modifier.height(QrNoteGap))

            // 打赏声明
            Text(
                text = "打赏目标为 hrsthrt74。自愿打赏，不构成买卖或服务关系。" +
                        "本应用完全免费，无特性需要付费。" +
                        "不支持退款。\n未成年人请勿打赏。",
                style = styles.footnote.copy(textAlign = TextAlign.Center),
                color = scheme.onSurfaceVariant,
            )

            Spacer(Modifier.weight(1f))
        }
    }
}
