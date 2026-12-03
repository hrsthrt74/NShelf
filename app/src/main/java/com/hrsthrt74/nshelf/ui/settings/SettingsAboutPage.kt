package com.hrsthrt74.nshelf.ui.settings

import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hrsthrt74.nshelf.R
import com.hrsthrt74.nshelf.data.AppIcon
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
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
 * 关于：图标 + 应用名 + 版本，下面接帮助入口和支持作者。
 *
 * 顶部这一块是这一页的「封面」：一张**不带小标题**的分组卡片，里面居中竖排
 * 图标 / 应用名 / 版本三行。以前是「关于」分组里一行「版本」——小标题、卡片框、
 * 左边标题右边值，三样东西都在说同一件事，反而看不清这是个应用介绍。
 *
 * 图标用的是当前**已选中**的那套（[currentIcon]，由调用方从 PackageManager 读出来），
 * 画法和「个性化」里的色卡共用 [AppIconFace]：用户刚在那儿选完，切回这一页看到的必须是同一张脸。
 *
 * 版本号每次进面板现读一次（`getPackageInfo` 走 binder，放在 remember 里只读一次）。
 * 两条帮助都不再另开一张帮助面板，而是让调用方在设置面板里推进一页：
 * 「如何发送截图」的内容仍是 `HelpSheet.kt` 里的 `HelpContent`（和传输页那颗「帮助」同一份），
 * 「关于『其他』分类」则是 `SettingsOtherCategoryPage.kt` 里单独的一页。
 *
 * 打赏那一行排在最后：先讲怎么用（帮助），再讲怎么谢（打赏），
 * 而且打赏是这一页唯一和「用不着也得看一眼」无关的东西，垫底才不挡道。
 */
@Composable
internal fun AboutPage(
    /** 当前正在用的桌面图标，和「个性化」页色卡里选中的是同一套 */
    currentIcon: AppIcon,
    onOpenHelp: () -> Unit,
    /** 「无法发送截图？」：发送走不通时的排查页，推进本面板里的单独一页 */
    onOpenTrouble: () -> Unit,
    /** 「关于『其他』分类」：另一条独立的帮助条目，推进本面板里的单独一页 */
    onOpenOtherCategory: () -> Unit,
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
        SettingsSection(title = null) {
            AboutHeader(icon = currentIcon, version = version)
        }

        SettingsSection(title = "帮助") {
            MochiListRow(
                title = "如何发送截图？",
                onClick = onOpenHelp,
                chevron = true,
            )
            // 流程走不通时的排查页：紧跟标准流程，用户卡住了顺手就能找到
            MochiListRow(
                title = "无法发送截图？",
                onClick = onOpenTrouble,
                chevron = true,
            )
            // 和上面那条是并列的两份帮助，不是「如何发送截图」里的一节：
            // 那一页讲的是传输步骤，这一页讲图库里「其他」分组装的是什么
            MochiListRow(
                title = "关于「其他」分类",
                onClick = onOpenOtherCategory,
                chevron = true,
            )
        }

        // QQ 交流群：只有一行，同样不挂小标题。点击的完整动作（复制群号 + 系统提示 +
        // 打开加群短链）抽在 [joinQQGroup] 里，排查页的「点我反馈」用的是同一份
        SettingsSection(title = null) {
            MochiListRow(
                title = "QQ 交流群",
                onClick = { joinQQGroup(context) },
                chevron = true,
            )
        }

        // 打赏：只有一行，就不挂小标题了 —— 行文案自己说得清，加个「支持作者」的标题
        // 等于一句话说两遍；那个词交给推入那一页的顶栏（`SettingsRoute.Donate`）
        SettingsSection(title = null) {
            MochiListRow(
                title = "支持作者",
                onClick = onOpenDonate,
                chevron = true,
            )
        }

        // 开源许可：合规要求，位置放在最后 —— 平时没人看，但必须找得到。
        // 内容不是手写清单，而是构建期生成的第三方组件表，单独一页（`SettingsLicensePage.kt`）
        SettingsSection(title = null) {
            MochiListRow(
                title = "开源许可",
                onClick = onOpenLicense,
                chevron = true,
            )
        }
    }
}

/**
 * 关于页的封面：图标、应用名、「v1.0」竖排居中。
 *
 * 上下留得比列表行松（[AboutHeaderVerticalPadding]）：这一块里没有可点的东西，
 * 按行高留白会显得卡片被内容顶满。
 */
@Composable
private fun AboutHeader(icon: AppIcon, version: String) {
    val cs = MochiTheme.colorScheme
    val ts = MochiTheme.textStyles

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AboutHeaderVerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 和色卡同一个画法，只是尺寸和圆角更大；不传底色/前景色就用枚举里那套
        AppIconFace(
            icon = icon,
            modifier = Modifier.size(AboutIconSize),
            corner = AboutIconCorner,
        )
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
            style = ts.footnote,
            color = cs.onSurfaceVariant,
        )
    }
}
