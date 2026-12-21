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

package com.hrsthrt74.nshelf.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition.PRIMITIVE_CLICK
import android.os.VibrationEffect.Composition.PRIMITIVE_TICK
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInQuad
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.data.AppIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.prominent

/**
 * 设置 → 关于页。
 *
 * 单独一个文件，虽然内容不多：这一页是以后「加东西」的地方——开源许可、反馈渠道、
 * 检查更新之类都会往这里塞。放在外壳文件里的话，SettingsSheet.kt 会随着它一起长回去，
 * 拆分就白做了。
 */

/**
 * 关于页顶部那颗图标的边长。
 *
 * 比色卡里的 48dp 大一圈：这一页只有它一个视觉重心，太小会显得空。
 */
private val AboutIconSize = 72.dp

/**
 * 顶部图标的圆角。
 *
 * 跟着边长按比例走，和色卡那条曲率是同一个数：
 *   13dp（48dp 图标）× 72 / 48 = 19.5dp
 * 以后改 [AboutIconSize] 要一起重算，否则同一套图标在两页会显出两种圆角。
 */
private val AboutIconCorner = 19.5.dp

/** 图标和名字之间：留出一道呼吸，别让名字贴着图标底边 */
private val IconNameGap = 14.dp

/** 名字和版本号之间：这两行是一句话，贴紧一点才读成一组 */
private val NameVersionGap = 3.dp

/** QQ 交流群的加群短链，点击时用浏览器打开 */
private const val QQ_GROUP_URL = "https://qm.qq.com/q/L9LWOFM2Mc"

/** QQ 交流群的群号，点击时复制到剪贴板，方便粘贴进 QQ 的搜索/加群框 */
private const val QQ_GROUP_NUMBER = "903256563"

/**
 * 项目仓库地址，点击时交给系统打开（多半落到 GitHub App，没有则退到浏览器）。
 */
private const val GITHUB_URL = "https://github.com/hrsthrt74/NShelf/"

/**
 * 加 QQ 交流群的完整动作：复制群号 → 系统提示 → 打开加群短链。
 *
 * 有两处入口（关于页的「QQ 交流群」行、排查页的「点我反馈」行），动作完全一样，抽出来共用。
 * internal：同包的 `SettingsUploadTroublePage.kt` 也要用。
 */
internal fun joinQQGroup(context: android.content.Context) {
    // 先复制群号：就算用户取消跳转，群号也已经拿到手了
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(
        ClipData.newPlainText("QQ 群号", QQ_GROUP_NUMBER)
    )
    // 用系统 Toast 而不是 Mochi 的提示：点击后马上就跳去 QQ/浏览器了，
    // 应用内的提示会跟着面板一起留在后台，跳出去根本看不到，系统 Toast 才浮在别家界面上
    Toast.makeText(context, "群号已复制", Toast.LENGTH_SHORT).show()
    // ACTION_VIEW 交给系统解析：装了 QQ 时多半直接唤起加群，没装则落到浏览器
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(QQ_GROUP_URL)))
    }
}

/**
 * 封面卡片里上下的留白。
 *
 * 比列表行的 15dp 松一档：这张卡里放的是图标这种大块内容，按行高留白会显得内容快顶破卡片。
 */
private val AboutHeaderVerticalPadding = 20.dp

/**
 * 关于：图标 + 应用名 + 版本，下面接 QQ 群、GitHub 仓库、支持作者和开源许可。
 *
 * 顶部这一块是这一页的「封面」：一张**不带小标题**的分组卡片，里面居中竖排
 * 图标 / 应用名 / 版本三行。以前是「关于」分组里一行「版本」——小标题、卡片框、
 * 左边标题右边值，三样东西都在说同一件事，反而看不清这是个应用介绍。
 *
 * 图标用的是当前**已选中**的那套（[currentIcon]，由调用方从 PackageManager 读出来），
 * 画法和「个性化」里的色卡共用 [AppIconFace]：用户刚在那儿选完，切回这一页看到的必须是同一张脸。
 *
 * 版本号每次进面板现读一次（`getPackageInfo` 走 binder，放在 remember 里只读一次）。
 * 帮助那三条已经整体搬到首页「帮助」打开的帮助中心（`HelpCenterSheet.kt`），
 * 这一页只留应用信息和「用不着也得看一眼」的东西，不再复述怎么用。
 *
 * 打赏排在最后：它是这一页唯一和「用不着也得看一眼」无关的东西，垫底才不挡道。
 */
@Composable
internal fun AboutPage(
    analyticsEnabled: Boolean,
    onAnalyticsChange: (Boolean) -> Unit,
    onUnlockDebug: () -> Unit,
    onOpenPermissions: () -> Unit,
    /** 当前正在用的桌面图标，和「个性化」页色卡里选中的是同一套 */
    currentIcon: AppIcon,
    /** 「给作者加个鸡腿」：在本面板里推进一页，内容是赞赏码（`SettingsDonatePage.kt`） */
    onOpenDonate: () -> Unit,
    /** 「开源许可」：在本面板里推进一页，内容是构建期生成的第三方组件清单（`SettingsLicensePage.kt`） */
    onOpenLicense: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }

    SettingsPageColumn {
        // 封面卡片：不挂小标题（「关于」两个字已经在顶栏上了，再写一遍是重复的），
        // 卡片本身留着——它和其它设置页用同一套容器，翻页、滚动时的节奏才对得上
        // 窄高的字形需要借用卡片上方的留白。与卡片同层绘制，避免被圆角裁掉。
        Box(contentAlignment = Alignment.TopCenter) {
            var reward by remember { mutableIntStateOf(0) }
            SettingsSection(title = null) {
                AboutHeader(icon = currentIcon, version = version, onOneUp = { reward++ }) {
                    // 连点只解锁菜单项，任何重置操作都需进入调试页主动执行。
                    onUnlockDebug()
                    Toast.makeText(context, "已解锁「设置 → 调试」", Toast.LENGTH_SHORT).show()
                }
            }
            // 上一条还没消失就又攒满八下时，从头播放，旧动画随 key 一起销毁。
            if (reward != 0) key(reward) {
                FloatingOneUp(onFinished = { reward = 0 })
            }
        }

        var expanded by rememberSaveable { mutableStateOf(false) }
        // 分组只测量一个纵向容器，避免展开动画的图层与作者行重叠。
        SettingsSection(title = null) {
            // 作者行和平台按钮嵌在同一个 Column 内，分组无法单独识别各自的边缘。
            // 在共同父层按卡片的实际高度裁剪，让按压高亮和水波纹都遵守外侧圆角。
            val cardShape = remember { MochiRoundedRectangle(MochiListDefaults.SectionCorner) }
            Column(Modifier.fillMaxWidth().clip(cardShape)) {
                MochiListRow(
                    title = "hrsthrt74",
                    subtitle = "主开发 / 设计",
                    // 默认符号槽会限制图片大小，切换到可指定边长的头像槽。
                    leadingStyle = MochiListLeadingStyle.Tile,
                    leadingSize = 44.dp,
                    leading = {
                        Image(
                            painter = painterResource(R.drawable.avatar),
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).clip(CircleShape),
                        )
                    },
                    modifier = Modifier.semantics { stateDescription = if (expanded) "已展开" else "已收起" },
                    onClick = { expanded = !expanded },
                    trailing = {
                        // 箭头朝下表示可展开，旋转半圈后朝上，点击范围仍是整行。
                        val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(220), label = "作者箭头")
                        val tint = MochiTheme.colorScheme.onSurfaceVariant
                        Canvas(Modifier.size(16.dp).graphicsLayer { rotationZ = angle }) {
                            val mid = Offset(size.width * .5f, size.height * .68f)
                            for (x in listOf(.16f, .84f)) {
                                drawLine(tint, Offset(size.width * x, size.height * .34f), mid, 1.6.dp.toPx(), StrokeCap.Round)
                            }
                        }
                    },
                )
                // 三个链接直接在署名下方展开，共用作者卡片，不额外占用导航层级。
                AnimatedVisibility(visible = expanded) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        AuthorPlatform(Modifier.weight(1f), R.drawable.ic_github, "GitHub", "https://github.com/hrsthrt74")
                        AuthorPlatform(Modifier.weight(1f), R.drawable.coolapk, "酷安", "https://www.coolapk.com/u/972147")
                        AuthorPlatform(Modifier.weight(1f), R.drawable.ic_bilibili, "Bilibili", "https://space.bilibili.com/12090372")
                    }
                }
            }
        }

        // 四个项目入口共用分组，由列表组件统一绘制行间分隔线。
        SettingsSection(title = null) {
            MochiListRow(
                title = "QQ 交流群",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
            MochiListRow(
                title = "GitHub 仓库",
                onClick = { context.openExternalLink(GITHUB_URL) },
                chevron = true,
            )
            MochiListRow(
                title = "支持作者",
                onClick = onOpenDonate,
                chevron = true,
            )
            MochiListRow(
                title = "开源许可",
                onClick = onOpenLicense,
                chevron = true,
            )
        }

        // 权限和分析选项放在项目链接下方，复用帮助中心的说明和首次邀请的授权开关。
        SettingsSection(title = null, footer = AnalyticsDescription) {
            MochiListRow(title = "权限说明", onClick = onOpenPermissions, chevron = true)
            MochiListRow(
                title = "匿名使用情况分析",
                trailing = {
                    MochiSwitch(checked = analyticsEnabled, onCheckedChange = onAnalyticsChange)
                },
            )
        }

        // 整页最后一行署名：不进卡片、不可点，纯粹留一句作者的话垫底。
        // 放在 SettingsPageColumn 的末尾，让它排在所有卡片之后。列表滚动到底
        // 看见它，就知道这页真的到头了；塞进任何一张卡片里都会让它看起来像个可点的设置项。
        //
        // 字号用 footnote（和封面版本号同一档），颜色取次要色压低存在感：这句是给愿意
        // 翻到底的人看的彩蛋，不该跟「QQ 交流群」「开源许可」这些正经入口抢注意力。
        // 居中靠 style 里的 textAlign：mochi 的 Text 没有 textAlign 参数（和帮助页一致），
        // 再配 fillMaxWidth 把宽度撑满，否则文字会贴着左边，读起来像漏了缩进的正文。
        Text(
            text = "Made with a ❤️ of a gamer",
            modifier = Modifier.fillMaxWidth(),
            style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.Center),
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 图标和文字所在的整列都能打开个人主页，复用关于页的外链处理，兼容没有浏览器的设备。 */
@Composable
private fun AuthorPlatform(modifier: Modifier, icon: Int, label: String, url: String) {
    val context = LocalContext.current
    Column(
        modifier = modifier.clickable { context.openExternalLink(url) }
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 酷安保留彩色原图，其余两个矢量图标跟随主题切换前景色。
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            colorFilter = if (icon == R.drawable.coolapk) null else ColorFilter.tint(MochiTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.height(8.dp))
        Text(text = label, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurface)
    }
}

/**
 * 关于页的封面：图标、应用名、「v1.0」竖排居中。
 *
 * 上方的 [AboutHeaderVerticalPadding] 也给图标跳起时留出空间。
 */
@Composable
private fun AboutHeader(icon: AppIcon, version: String, onOneUp: () -> Unit, onVersionTaps: () -> Unit) {
    // 连点版本号七次解锁调试页。停顿超过一秒重新计数，和图标彩蛋互不干扰。
    var taps by remember { mutableIntStateOf(0) }
    var lastTap by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AboutHeaderVerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AboutIcon(icon, onOneUp)
        Spacer(Modifier.height(IconNameGap))
        // 应用名：标题里字号最大的一档再压粗，和图标配起来才像「这是一个应用」
        Text(
            text = stringResource(R.string.app_name),
            style = ts.titleLarge.prominent(),
            color = cs.onSurface,
        )
        Spacer(Modifier.height(NameVersionGap))
        // 版本：小字次要色，读起来是名字的注解而不是第二个标题。
        // 前缀 v 恒带，版本号读不到时只留一个「—」，不显示成光秃秃的 v
        Text(
            text = "v" + version.ifEmpty { "—" },
            modifier = Modifier.clickable(interactionSource = null, indication = null) {
                val now = android.os.SystemClock.uptimeMillis()
                taps = if (now - lastTap > 1000L) 1 else taps + 1
                lastTap = now
                if (taps == 7) {
                    taps = 0
                    onVersionTaps()
                }
            },
            style = ts.footnote,
            color = cs.onSurfaceVariant,
        )
    }
}

/** 只给关于页的图标加彩蛋，个性化页共用的 [AppIconFace] 仍由色卡处理点击。 */
@Composable
private fun AboutIcon(icon: AppIcon, onOneUp: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = remember(context) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?.takeIf { it.hasVibrator() }
            ?.let { AboutIconHaptics(it) }
    }
    val scope = rememberCoroutineScope()
    val lift = remember { Animatable(0f) }
    var taps by remember { mutableIntStateOf(0) }

    AppIconFace(
        icon = icon,
        corner = AboutIconCorner,
        modifier = Modifier
            .size(AboutIconSize)
            .semantics { contentDescription = "应用图标" }
            // 点击区域保持在原位，手指连续点同一处就能一直顶。滚动取消的点击不计数。
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClickLabel = "顶起图标",
            ) {
                // 每八下奖励一次。计数跟点击走，动画中途被下一次点击打断也不会漏算。
                taps = (taps + 1) % 8
                if (taps == 0) onOneUp()

                if (view.isHapticFeedbackEnabled) haptics?.hit()
                scope.launch {
                    // Animatable 会取消上一轮动画及其落地振动。接近顶点时先短促回收，
                    // 给下一下留出上冲距离，避免快速连点时图标一直悬在最高处。
                    if (lift.value > 0.6f) lift.animateTo(0.5f, tween(28, easing = EaseInQuad))
                    lift.animateTo(1f, tween(75, easing = EaseOutQuad))
                    lift.animateTo(0f, tween(96, easing = EaseInQuad))
                    // 关闭系统动画后两段位移会立即结束，避免落地脉冲盖掉刚发出的敲击。
                    if (view.isHapticFeedbackEnabled && coroutineContext[MotionDurationScale]?.scaleFactor != 0f) {
                        haptics?.land()
                    }
                }
            }
            .graphicsLayer {
                // 位移和缩放共用同一条曲线，只更新图层，不挤动下方的名字和版本号。
                val height = lift.value
                translationY = -14.dp.toPx() * height
                scaleX = 1f + 0.07f * height
                scaleY = scaleX
            },
    )
}

/** 按参考图在 360 × 260 的画布上勾出字形。竖笔从底到顶向右偏约 14 个单位。 */
private val OneUpGlyphs = Path().apply {
    // 1 的左上角只伸出一小截平头，底部没有横杠。
    moveTo(36f, 32f)
    lineTo(89f, 32f)
    lineTo(75f, 222f)
    lineTo(39f, 222f)
    lineTo(50f, 74f)
    lineTo(33f, 74f)
    close()

    // U 内侧收成窄平底，外侧用两段曲线接成圆弧，略低于两边的字脚。
    moveTo(134f, 32f)
    lineTo(169f, 32f)
    lineTo(158f, 184f)
    lineTo(174f, 184f)
    lineTo(185f, 32f)
    lineTo(220f, 32f)
    lineTo(209f, 182f)
    cubicTo(207f, 208f, 187f, 227f, 162f, 227f)
    cubicTo(137f, 227f, 120f, 208f, 122f, 182f)
    close()

    // P 的下弧在竖笔前收住，留出参考图里那道斜缝。
    moveTo(246f, 32f)
    lineTo(292f, 32f)
    cubicTo(319f, 32f, 334f, 48f, 332f, 73f)
    lineTo(327f, 134f)
    cubicTo(325f, 158f, 306f, 176f, 278f, 177f)
    lineTo(281f, 139f)
    quadraticTo(291f, 139f, 292f, 129f)
    lineTo(296f, 76f)
    quadraticTo(296f, 71f, 291f, 71f)
    lineTo(280f, 71f)
    lineTo(269f, 222f)
    lineTo(232f, 222f)
    close()
}

/** 从图标中央向上弹出，在卡片顶部的留白里停一拍，再往上飘一点淡出。 */
@Composable
private fun FloatingOneUp(onFinished: () -> Unit) {
    val rise = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        rise.animateTo(1f, tween(300, easing = EaseOutQuad))
        // 停留时间独立于系统动画倍率，关闭动画时也能读到奖励。
        delay(480)
        fade.animateTo(1f, tween(220))
        onFinished()
    }

    Canvas(
        modifier = Modifier
            .semantics {
                contentDescription = "1UP"
                liveRegion = LiveRegionMode.Polite
            }
            .size(36.dp, 26.dp)
            .graphicsLayer {
                // 以卡片顶边为原点，从图标中心升到离图标顶边 2dp 的位置。
                val iconTop = AboutHeaderVerticalPadding.toPx()
                val start = iconTop + (AboutIconSize.toPx() - size.height) / 2f
                val end = iconTop - size.height - 2.dp.toPx()
                translationY = start + (end - start) * rise.value - 2.dp.toPx() * fade.value
                scaleX = 0.65f + 0.35f * rise.value
                scaleY = scaleX
                alpha = 1f - fade.value
            },
    ) {
        // 三个字共用一圈厚描边，右下略加深。最后统一填绿色，保留细窄的字间隙。
        scale(size.width / 360f, size.height / 260f, pivot = Offset.Zero) {
            val outline = Stroke(width = 48f, join = StrokeJoin.Round)
            translate(left = 4f, top = 7f) {
                drawPath(OneUpGlyphs, Color(0xFF0E1520), style = outline)
            }
            drawPath(OneUpGlyphs, Color(0xFF14211C), style = outline)
            drawPath(OneUpGlyphs, Color(0xFF45FF6B))
        }
    }
}

/** 顶起时只敲一记重脉冲，立即收住。等图标真正落地，再补一记清脆的轻响。 */
private class AboutIconHaptics(private val vibrator: Vibrator) {
    // 按触摸反馈交给系统调节强度。硬件能力和波形只在进入页面时准备一次。
    private val touch = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
    private val impact: VibrationEffect
    private val landing: VibrationEffect

    init {
        // 有些马达支持厂商调校的重击，却不提供组合原语，单独检查两种能力。
        // 优先用硬件重击，去掉会把撞击感拖软的低频余振和渐弱尾巴。
        val (click, tick) = vibrator.arePrimitivesSupported(PRIMITIVE_CLICK, PRIMITIVE_TICK)
        val heavyClick = vibrator.areAllEffectsSupported(VibrationEffect.EFFECT_HEAVY_CLICK)
        impact = when {
            heavyClick == Vibrator.VIBRATION_EFFECT_SUPPORT_YES ->
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            click -> VibrationEffect.startComposition().addPrimitive(PRIMITIVE_CLICK, 1f).compose()
            vibrator.hasAmplitudeControl() -> VibrationEffect.createOneShot(10, 255)
            else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        }
        // 落地只给一个短促的小顿点，和起跳的重击拉开力度差。
        landing = if (tick) {
            VibrationEffect.startComposition().addPrimitive(PRIMITIVE_TICK, 0.45f).compose()
        } else {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
    }

    fun hit() = vibrator.vibrate(impact, touch)
    fun land() = vibrator.vibrate(landing, touch)
}
