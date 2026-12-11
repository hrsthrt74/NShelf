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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.data.SECONDS_SAVED_PER_TRANSFER
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.prominent

/**
 * 设置 → 使用统计。
 *
 * 内容就两块：一张「省下多少时间」的卡片，和一条「删除记录」（带确认弹窗）。
 * 数据是本地累计的传输次数（[com.hrsthrt74.nshelf.data.AppSettings.transferCount]）
 * 乘上每次的 [SECONDS_SAVED_PER_TRANSFER] 秒，不做任何联网上报 ——
 * 这些数字只在这台手机上算、也只给这台手机的主人看，所以清理起来也只是把这台手机上的计数抹掉。
 *
 * 单独一个文件：这一页以后还会继续加东西（节省的流量、传输次数曲线之类），
 * 塞进 SettingsSheet.kt 会把那个只负责「导航 + 外壳」的文件又撑回去。
 */

/**
 * 数字滚动持续多久（毫秒）。
 *
 * 进场和清空记录共用这一段：比页面推入的转场长一截，转场结束时数字还在滚，
 * 等它减速停住，正好看清「停下」这一下。
 */
private const val RollMillis = 700

/** 数字和它的单位之间：跟得紧一点，看起来才是一整个「3 小时」 */
private val UnitGap = 4.dp

/** 两段之间（「3 小时」和「12 分」）：留出一道空气，别把两个数读成一串 */
private val TimePartGap = 10.dp

/**
 * 单位往上提多少（底对齐的补偿）。
 *
 * 行盒的底边 = 基线 + descent，大字号的 descent 比小字号厚一截（36sp 约 9dp，13sp 约 3dp）。
 * 直接底对齐的话，单位会看着比数字矮半格，提 [UnitLift] 才落在同一条视觉基线上。
 */
private val UnitLift = 6.dp

/** 「/n次」同样要提，字号更小（12sp），补偿跟单位差不多。 */
private val CountLift = 6.dp

/**
 * 使用统计：一张「省下的时间」卡片 + 一条「删除记录」。
 *
 * 卡片排版刻意只有一个视觉重心 —— 那串时长。上面一句说明它是什么，
 * 同一行的右端用小字交代「这个数除以几次传输得来的」（两行字共用一条底边，
 * 数字再长也不会把卡片撑高），最外面的 footer 说明折算口径（每次 [SECONDS_SAVED_PER_TRANSFER] 秒），
 * 免得用户把它当成精确计时。
 *
 * 数字用 mochi 的 [MochiCounterText]：每一位是一个 0–9 的滚轮，值一变换数字真的滚过去。
 * 单位单独用 [MochiBlurText] 排小字号 —— 滚轮只能整串共用一个字阶，单位想小就得拆出来；
 * 换单位（秒 → 分 → 小时）时它自己做模糊替换，和滚轮是一路的质感。
 *
 * **进场先停在 0，再把真实值交给它**：滚轮只在「值变了」的时候滚，第一次组合出来是静止的，
 * 页面一打开就只看一眼的话，会以为它只是普通文字（看不出这是滚轮）。
 * 先按 0 画一帧、再滚到真实值，滚轮的存在感就有了；之后再有新传输，也是从当前值滚到新值。
 *
 * @param onClearUsage 「删除记录」确认之后要做的事：把本机累计的次数清零。写回由宿主负责，
 *   这一页只管在确认框里问一句 —— 删除是不可撤销的，问一次再动手。
 */
@Composable
internal fun UsagePage(transferCount: Int, onClearUsage: () -> Unit) {
    // 折算成秒：次数 × 每次省下的秒数。用 Long 存，攒到很大的数也不会溢出
    val targetSeconds = transferCount.toLong() * SECONDS_SAVED_PER_TRANSFER
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    // 滚轮「现在显示的数字」。和真实值的差，就是滚轮还要滚的距离
    var shownSeconds by remember { mutableLongStateOf(0L) }
    var shownTransfers by remember { mutableIntStateOf(0) }
    // 只在第一次进来时从 0 滚上来；之后真实值再变（清空记录），从当前值滚回去
    var entrance by remember { mutableStateOf(true) }

    // 确认框要不要弹。放在页面里而不住在宿主：它只服务这一页的这一个动作
    var confirmingClear by remember { mutableStateOf(false) }

    LaunchedEffect(targetSeconds, transferCount) {
        // 等首帧把「0」画出去：同一帧里就改值的话，滚轮没有可滚的起点
        withFrameNanos { }

        // 起点：进场从 0 起 —— 逐帧推它就会像老虎机一样一路转上来，减速到停时正好落在真实值上；
        // 之后的变化从当前显示值起 —— 清空记录时数字是「4 小时 → 0 秒」一路往下滚，而不是硬切成 0
        val fromSeconds = if (entrance) 0L else shownSeconds
        val fromTransfers = if (entrance) 0 else shownTransfers
        entrance = false

        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(RollMillis, easing = FastOutSlowInEasing),
        ) { fraction, _ ->
            shownSeconds = (fromSeconds + (targetSeconds - fromSeconds) * fraction).roundToLong()
            shownTransfers = (fromTransfers + (transferCount - fromTransfers) * fraction).roundToInt()
        }
        // 兜底：最后一帧的浮点值不一定正好落在 1f 上，差一秒就停不住
        shownSeconds = targetSeconds
        shownTransfers = transferCount
    }

    SettingsPageColumn {
        SettingsSection(
            // 不给小标题：卡片上那行「使用 NShelf 传输已为你省下」已经把话说完了，
            // 上面再挂一个「传输省下的时间」等于同一句说两遍
            title = null,
            footer = "按每次传输节省 ${SECONDS_SAVED_PER_TRANSFER} 秒计算，数据来自开发者自测",
        ) {
            Column(
                // 卡片是通用容器，行的边距由列表行自己给；这里放的是自绘内容，所以自己排：
                // - 左右按列表的边距（16）再松一点
                // - 上面还是 18、下面收到 14：滚轮行盒自带不小的上下留白（数字墨迹只占中间一段），
                //   再加码只会让卡片顶得更紧、底更空
                modifier = Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "使用 NShelf 传输已为你省下",
                    style = ts.subhead,
                    color = cs.onSurfaceVariant,
                )
                SavedTimeRow(
                    seconds = shownSeconds,
                    transfers = shownTransfers,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 删除记录：一个动作，不是开关。记录清空后这一行留在原地变灰（没有可删的了），
        // 而不是整块消失 —— 卡片高度不跳，上面那串数字滚回 0 的时候画面才是静的
        SettingsSection(
            title = null,
            footer = "不会清除已保存的媒体。",
        ) {
            MochiListRow(
                title = "删除记录",
                destructive = true,
                enabled = transferCount > 0,
                onClick = { confirmingClear = true },
            )
        }
    }

    // 删除确认：数字清零撤不回来，所以点一下不算数，得在框里再确认一次。
    // 用库里的 MochiConfirmationDialog（居中警告框），点框外等同取消
    MochiConfirmationDialog(
        visible = confirmingClear,
        onDismissRequest = { confirmingClear = false },
        title = "删除使用记录？",
        message = "将清零使用统计数据（$transferCount 次），此操作无法撤销。",
        actions = persistentListOf(
            // 红色那格：点了先清零，库随后再补一次 dismiss 把这个框收掉
            MochiDialogAction(label = "删除", role = MochiDialogActionRole.Destructive) {
                onClearUsage()
            },
            MochiDialogAction(label = "取消", role = MochiDialogActionRole.Cancel) { },
        ),
    )
}

/**
 * 时长 + 次数那一行。
 *
 * 左边是「数字 单位 数字 单位」，每个数字是一个滚轮、单位是小字号；中间一截弹到右边，
 * 右端是「/传输次数次」。整行底对齐、再各自补一点 descender 的差，落在同一条视觉基线上。
 *
 * 段数变化时按下标复用：第一段的滚轮还是同一个组合，它会接着当前的位置滚到新数字，
 * 而不是整段重建 —— 所以这里刻意不给每段加 key。
 */
@Composable
private fun SavedTimeRow(seconds: Long, transfers: Int, modifier: Modifier = Modifier) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles
    // 字号：displaySmall（36sp）再粗一档。比 headlineLarge 大一档、又不像 displayMedium 那样
    // 把一行顶满，单位缩到 footnote（13sp）之后比例也更顺眼
    val digitStyle = ts.displaySmall.prominent()
    val parts = savedTimeParts(seconds)

    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        parts.forEachIndexed { index, part ->
            if (index > 0) Spacer(Modifier.width(TimePartGap))
            // 数字：滚轮里只放数字，单位不进去（进去就会被一起撑成大字号）
            MochiCounterText(
                value = part.value,
                color = cs.onSurface,
                style = digitStyle,
                format = { it.toString() },
            )
            Spacer(Modifier.width(UnitGap))
            // 单位：小字号。换单位时模糊替换，不硬切
            MochiBlurText(
                text = part.unit,
                color = cs.onSurfaceVariant,
                style = ts.footnote,
                modifier = Modifier.padding(bottom = UnitLift),
            )
        }
        // 中间这截弹簧：数字长的时候自己缩短，两边各贴一边
        Spacer(Modifier.weight(1f))
        // 次数：这个时长是除以几次传输得来的。同样走滚轮，数字变的时候跟着转
        MochiCounterText(
            value = transfers.toLong(),
            color = cs.onSurfaceVariant,
            style = ts.bodySmall,
            modifier = Modifier.padding(start = 12.dp, bottom = CountLift),
            format = { "/${it}次" },
        )
    }
}

/** 显示用的一段：一个数字 + 跟它的单位。 */
private data class TimePart(val value: Long, val unit: String)

/**
 * 把秒数拆成「数字 + 单位」的几段，最多两段。
 *
 * - 不满一分钟只报秒：刚装好传完第一趟就能看见「20 秒」，不用等攒够一分钟
 * - 不满一小时报到秒：这一档每传一次都会变，数字一直在涨才有攒着的感觉
 * - 一小时以上只报到分：到了这个量级，秒位上那点变化已经没人看了，留着只会把一行撑得很长
 * - 正好整点（1 小时整、3 分整）不补「0 分 / 0 秒」：一行里挂着个零只显得啰嗦
 */
private fun savedTimeParts(seconds: Long): List<TimePart> {
    val total = seconds.coerceAtLeast(0L)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val rest = total % 60
    return when {
        hours > 0 -> if (minutes > 0) {
            listOf(TimePart(hours, "小时"), TimePart(minutes, "分"))
        } else {
            listOf(TimePart(hours, "小时"))
        }

        minutes > 0 -> if (rest > 0) {
            listOf(TimePart(minutes, "分"), TimePart(rest, "秒"))
        } else {
            listOf(TimePart(minutes, "分"))
        }

        else -> listOf(TimePart(rest, "秒"))
    }
}
