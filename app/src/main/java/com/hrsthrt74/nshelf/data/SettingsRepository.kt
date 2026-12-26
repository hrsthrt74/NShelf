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

package com.hrsthrt74.nshelf.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.PaletteStyle
import java.io.IOException

/**
 * 用户设置。
 *
 * 加设置项时只需要动两处：这里加字段，[SettingsRepository.settings] 里补一行映射。
 * 读取方拿到的永远是一份完整的 [AppSettings]，不用关心某个键存不存在。
 */
data class AppSettings(
    // 看过邀请只清角标，不代表同意。老版本升级也默认关闭。
    val analyticsEnabled: Boolean = false,
    val analyticsSeen: Boolean = false,
    // 邀请只在主动关闭或选择授权后收起，与角标是否已读无关。
    val analyticsInviteDismissed: Boolean = false,
    // 仅控制设置目录里的调试入口，独立于统计授权，重置邀请后仍保留。
    val debugUnlocked: Boolean = false,
    /**
     * 整体外观（主题）。
     *
     * 只有两套：Mochi 用自己的配色（种子色 / 算法 / 取色都生效），iOS 用 iOS 系统的语义色。
     * 布局、动效、手势两边完全一样，换的是配色和控件色。
     */
    val appearance: AppAppearance = AppAppearance.Mochi,
    // 两套外观共用这个偏好，旧版本升级时沿用原来的纯色材质。
    val liquidGlass: Boolean = false,
    /** VPN 提示里勾过「不再提示」，以后不再拦扫码。 */
    val vpnHintDismissed: Boolean = false,
    /**
     * 热点提示里勾过「不再提示」。
     *
     * 和 [vpnHintDismissed] 分开存：两条提醒对应两个不同的开关，用户可能常见 VPN、
     * 几乎不发热点，共用一个的话热点那条就永远等不到了。
     */
    val hotspotHintDismissed: Boolean = false,
    /**
     * 取景框缩放预设：扫码时默认几倍、双击在那几档之间轮换。
     *
     * 默认便携模式（1× 起步，1/2/5）：手持手机对着 Switch 扫，1 倍视野最宽、最容易找到码。
     * TV 模式（1.5× 起步，1.5/3/6）是给投到电视上、离得远的场景用的 ——
     * 那种情况下码在画面里很小，起步就放大一档，双击再按同样的节奏往上推。
     */
    val viewfinderZoomPreset: ViewfinderZoomPreset = ViewfinderZoomPreset.Portable,
    /** 配色模式：明暗（跟随系统 / 浅 / 深）× 是否从壁纸取色，合起来就是 mochi 的 ColorSchemeMode。 */
    val colorSchemeMode: ColorSchemeMode = ColorSchemeMode.MonetSystem,
    /** 种子色的 ARGB。null = 用户还没挑过，用库的默认种子色。 */
    val keyColor: Int? = null,
    /** 从种子色生成整套配色时用的算法（Tonal / Expressive / Vibrant 等）。 */
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    /** 默认使用展示架，选择标准模式后沿用用户保存的分组偏好。 */
    val galleryShelfMode: Boolean = DEFAULT_GALLERY_SHELF_MODE,
    /** 两种模式共用同一档列数，设置和双指缩放都能修改。 */
    val galleryColumns: Int = DEFAULT_GALLERY_COLUMNS,
    /** 图库的分段方式。默认不分组，切换展示架时保留标准模式的按软件分组偏好。 */
    val galleryGrouping: GalleryGrouping = GalleryGrouping.None,
    /**
     * 图库网格的排序方式：按拍摄时间（默认）还是按加入时间。
     *
     * 默认拍摄时间：一次传输往往把好几天的截图一起搬过来，按加入时间看会变成
     * 「同一天传的一堆，内部顺序全乱」；按拍摄时间才是主机相册里那种熟悉的一路往下翻。
     * 想看「最近传进来了什么」的人可以在三点菜单里切成加入时间。
     */
    val gallerySort: GallerySortOrder = GallerySortOrder.Captured,
    /**
     * 图库筛选到「其他」时，是否弹出那一句说明。
     *
     * 默认开：第一次筛到这一栏的人多半不知道里面为什么会有系统截图和体验版游戏，
     * 弹窗把这句话讲清楚。勾上弹窗里的「不再提示」就是关掉它（写 false），
     * 之后只从设置里把这个开关拨回来才会重新弹——和扫码前的两条提醒是同一个套路。
     */
    val galleryOtherTipVisible: Boolean = true,
    /**
     * 图库是否连「以前保存的旧文件」一起显示。
     *
     * 默认关：不申请任何相册权限时，Android 只让 App 看见自己写进 MediaStore 的条目，
     * 重装后就只剩个空图库。打开它 = 用户同意申请一次媒体读取权限，把 NShelf
     * 文件夹里那些「不再归属本应用」的旧文件一起读进来。
     *
     * 注意这只是「用户意愿」，实际能不能读还要看权限（见 hasMediaReadPermission）：
     * 用户在系统设置里把权限收回后，这个值会被调用方自动改回 false。
     */
    val showHistoricalMedia: Boolean = false,
    /** 下载限速，单位字节/秒，0 = 不限速（默认）。调试用，见 [DOWNLOAD_THROTTLE_STEPS]。 */
    val downloadThrottleBytesPerSecond: Long = 0L,
    /**
     * 录像循环播放：播完自动从头再来。
     *
     * 默认开 —— Switch 录屏普遍只有几秒，看完想再看一遍是最常见的动作，
     * 循环着比每次去点那个「重播」省事得多。关掉之后播完会停在最后一帧，图标变成重播键。
     */
    val loopVideo: Boolean = true,
    /** 打开录像就自动开始播放。默认开；关掉之后点开是暂停在第一帧，等用户按播放。 */
    val autoPlayVideo: Boolean = true,
    /** 录像默认静音播放。默认开：公共场合点开一段录屏，先出画面、不出声最稳。 */
    val muteVideo: Boolean = true,
    /**
     * 分享走哪条路：应用内的分享面板（默认），还是直接拉起系统分享。
     *
     * 默认应用内：面板里摆着微信 / QQ / 小红书这几处最常见的去处，一格点下去就发走了，
     * 比在系统选择器里再翻一遍快。嫌多这一层、或者要发给应用内面板里没列出来的 App，
     * 就切成系统。
     *
     * 影响的是**所有分享入口**：底栏 / 横屏顶栏的分享按钮，以及图片上滑手势（当它叫的是分享时）。
     * 切成系统之后，图片详情里上滑就不再升起面板，而是直接把当前这张交给系统选择器 ——
     * 具体见 [PreviewSwipeUpPanel] 和 `PreviewPage` 里那段手势注释。
     */
    val shareMode: ShareMode = ShareMode.InApp,
    /**
     * 图片详情里「上滑」叫起来的是哪块面板。
     *
     * 默认分享：存下来的截图十有八九是马上要发给别人的，上滑就是为了分享。
     * 常看图片参数（尺寸、路径、加入时间）的人可以改成信息面板，省一次「更多 → 图片信息」。
     * 只影响上滑手势本身 —— 底栏「分享」按钮永远开分享面板，「更多 → 图片信息」永远开信息面板。
     *
     * 和 [shareMode] 联动：那边选了系统、这里又是分享时，上滑不升面板，直接拉起系统分享。
     */
    val previewSwipeUpPanel: PreviewSwipeUpPanel = PreviewSwipeUpPanel.Share,
    /**
     * 游戏名优先显示哪门语言。
     *
     * 默认繁中（港区官方译名是唯一成体系的中文数据）。取不到时按
     * [GameNameLanguage.fallbackOrder] 依次回退到日文、英文。
     */
    val gameNameLanguage: GameNameLanguage = GameNameLanguage.Chinese,
    /**
     * 累计完整传完的次数（设置 → 使用统计用）。
     *
     * 一次「传输」= 一轮下载，不管这一批里是 1 张还是 10 张：用户在 Switch 上挑好东西、
     * 扫码、内容落到相册，这一整套算一次。中途取消、一张都没存下的不算。
     *
     * 它不是设置项，只是借设置这份 DataStore 存着：读写频率极低（每传完一批 +1），
     * 又需要让设置页订阅到变化，两件事用同一个流最省事。
     */
    val transferCount: Int = 0,
)

/** 存储兼容两类设备的全部档位。换屏或恢复备份时只限制显示值，保留原来的选择。 */
internal val STORED_GALLERY_COLUMN_RANGE = 1..4

/** 设置选项和双指缩放共用同一组档位，两种设备默认都显示 2 列。 */
internal fun galleryColumnRange(isTablet: Boolean): IntRange = if (isTablet) 2..4 else 1..3

/**
 * 整体外观。
 *
 * 两套都是 mochi 的布局和动效，差别只在配色来源：
 * - [Mochi]：应用自己的配色，种子色 / 取色算法 / 跟随壁纸都生效
 * - [Ios]：iOS 的系统语义色，自定义主题色在它下面不起作用
 */
enum class AppAppearance {
    Mochi,
    Ios,
}

/**
 * 取景框缩放预设：一组「起步倍数 + 双击档位」。
 *
 * 做成枚举而不是两个独立设置项：用户要的是两个成套的用法，分开存会导致
 * 「TV 模式却还停在 1 倍」这种半吊子组合。档位直接挂在枚举上，扫码那边
 * 只读 [zoomSteps] / [initialZoom]，不用再写一遍 when 判断。
 *
 * @param zoomSteps 双击轮换的档位，从小到大；相机到不了的高档位会被扫码页跳过。
 */
enum class ViewfinderZoomPreset(val zoomSteps: List<Float>) {
    /** 便携模式：1 倍起步，双击 1 → 2 → 5 → 1。手持近距离扫，默认那档视野最宽。 */
    Portable(listOf(1f, 2f, 5f)),

    /** TV 模式：1.5 倍起步，双击 1.5 → 3 → 6 → 1.5。投屏后离得远，码本来就小。 */
    Tv(listOf(1.5f, 3f, 6f)),
    ;

    /** 打开取景框时的默认倍数，也就是这组档位的第一档。 */
    val initialZoom: Float get() = zoomSteps.first()
}

/**
 * 分享走哪条路。
 *
 * 枚举存进 DataStore 时写的是 `name`，改项名等于丢用户已存的设置。
 */
enum class ShareMode {
    /** 应用内分享面板（默认）：图标墙里直接挑微信 / QQ / 小红书，底下还有一格「系统分享」。 */
    InApp,

    /** 跳过应用内面板，直接拉起系统的分享选择器。 */
    System,
}

/**
 * 图片详情页上滑叫出来的面板。
 *
 * 两块面板共用同一套升起动画、手势和收起规则，所以这里只是一个「打开哪一个」的选择题；
 * 枚举存进 DataStore 时写的是 `name`，改项名等于丢用户已存的设置。
 *
 * 注意：选 [Share] 且 [AppSettings.shareMode] 是 [ShareMode.System] 时，上滑不升面板，
 * 而是直接拉起系统分享 —— 「上滑 = 分享」这件事不变，变的是分享最后走哪条路。
 */
enum class PreviewSwipeUpPanel {
    /** 分享面板（默认）：图标墙 + 系统分享入口。 */
    Share,

    /** 信息面板：当前这张图的尺寸、大小、路径这些。 */
    Info,
}

/** 「分组」子菜单的互斥选项。时间分组沿用当前排序选中的时间字段。 */
enum class GalleryGrouping { None, App, Time }

/**
 * 图库的排序方式。
 *
 * - [Captured]：按拍摄时间倒序（默认）。时间是文件名里的那 14 位（见
 *   [CaptureId.parse]），解不出来的文件退回加入时间，混杂物件也不会掉到最后。
 * - [Added]：按加入相册的时间倒序，也就是「最近传进来的排前面」。
 *
 * 分「拍摄 / 加入」两件事而不是一堆排序字段，是因为这两者才是用户真正会想区分的：
 * 一次传输常把好几天的截图一起搬过来，按加入时间看，同一天传进来的内部顺序是乱的。
 */
enum class GallerySortOrder {
    /** 按拍摄时间倒序。 */
    Captured,

    /** 按加入相册的时间倒序。 */
    Added,
}

/**
 * 下载限速的档位（字节/秒），从「不限速」到 2MB/s，呈倍数增长。
 *
 * 做成离散档位而不是连续值：限速是调试手段，真正有用的是「1KB/s 看清每一步」和
 * 「几百 KB/s 模拟慢网」这几个点，中间那些数没有意义；顺便滑块每过一格还能轻震一下，
 * 拨起来知道自己在第几档。
 *
 * 第一项 0 表示不限速，是和 [SwitchApi.throttleBytesPerSecond] 约定的「关」。
 */
val DOWNLOAD_THROTTLE_STEPS: List<Long> = listOf(
    0L,                 // 不限速（默认）
    1 * 1024L,          // 1 KB/s —— 调试最常用：一眼看清进度条每一格
    2 * 1024L,
    4 * 1024L,
    8 * 1024L,
    32 * 1024L,
    128 * 1024L,
    512 * 1024L,
    2 * 1024L * 1024L,  // 2 MB/s
)

/** 没存过（或存的值不合法）时用这一档。 */
const val DEFAULT_GALLERY_COLUMNS = 2

/** 首帧和读取未设置的偏好时共用默认模式，避免首次打开时切换布局。 */
const val DEFAULT_GALLERY_SHELF_MODE = true

/**
 * 一次传输省下的时间，单位秒。
 *
 * 20 秒来自实测：同一批内容，走 Switch 的系统分享再手动存进相册，和在这一边扫一次码、
 * 内容自动落进相册，两者相差约 20 秒。注意这是**按「一次传输」（一整批）**算的，
 * 不是一张图 20 秒。使用统计页按这个数把传输次数折算成省下的时间，
 * 所以改这个数等于改统计口径 —— 想换口径只改这一处。
 *
 * 这个数改过一次（40 → 20）：那会儿应用还没对外发布，本机攒的旧次数没有「口径不同」的问题，
 * 所以不需要为老数据做任何换算。
 */
const val SECONDS_SAVED_PER_TRANSFER = 20L

/**
 * DataStore 一个进程只能有一个实例，所以挂在 Context 上：第一次读到的时候创建，之后复用。
 * 文件名固定为 settings —— 以后所有设置项都写进这一个文件。
 */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 设置仓库。
 *
 * 页面用 `collectAsStateWithLifecycle` 订阅 [settings]：写完之后 DataStore 自己把新值推过来，
 * 所以 UI 不用另存一份状态，也不会两边不同步。枚举存的是 `name`，改枚举项等于丢用户已存的设置。
 */
class SettingsRepository(private val context: Context) {
    // 只写已读位，避免延迟到达的已读事件覆盖刚选择的开关值。
    suspend fun markAnalyticsSeen() = write { it[Keys.AnalyticsSeen] = true }

    suspend fun unlockDebug() = write { it[Keys.DebugUnlocked] = true }

    // 一次事务恢复首次使用的三项默认值，避免已开启统计和未读邀请同时出现。
    // 不触碰本地传输次数、其他偏好或调试入口，也不尝试删除服务器上的历史记录。
    suspend fun resetAnalytics() = write {
        it.remove(Keys.AnalyticsSeen)
        it.remove(Keys.AnalyticsInviteDismissed)
        it.remove(Keys.AnalyticsEnabled)
    }

    // 明确允许、拒绝、点叉或主动关闭开关后都不再邀请。
    suspend fun setAnalyticsEnabled(enabled: Boolean) = write {
        it[Keys.AnalyticsSeen] = true
        it[Keys.AnalyticsEnabled] = enabled
        it[Keys.AnalyticsInviteDismissed] = true
    }


    /** 设置的流。读不出来（文件损坏等）时按默认设置继续跑，别让页面崩在这儿。 */
    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            AppSettings(
                appearance = prefs[Keys.Appearance].toEnum(AppAppearance.Mochi),
                liquidGlass = prefs[Keys.LiquidGlass] ?: false,
                vpnHintDismissed = prefs[Keys.VpnHintDismissed] ?: false,
                analyticsEnabled = prefs[Keys.AnalyticsEnabled] ?: false,
                analyticsSeen = prefs[Keys.AnalyticsSeen] ?: false,
                // 旧版只有已读位，无法区分看过和点叉。未授权时恢复卡片，保留角标状态。
                analyticsInviteDismissed = prefs[Keys.AnalyticsInviteDismissed] ?: false,
                debugUnlocked = prefs[Keys.DebugUnlocked] ?: false,
                hotspotHintDismissed = prefs[Keys.HotspotHintDismissed] ?: false,
                // 默认便携模式：老用户没有这个键时，取景框行为和以前一模一样
                viewfinderZoomPreset = prefs[Keys.ViewfinderZoomPreset]
                    .toEnum(ViewfinderZoomPreset.Portable),
                colorSchemeMode = prefs[Keys.ColorSchemeMode].toEnum(ColorSchemeMode.MonetSystem),
                keyColor = prefs[Keys.KeyColor],
                paletteStyle = prefs[Keys.PaletteStyle].toEnum(PaletteStyle.TonalSpot),
                // 夹一下范围：万一以后改了档位，旧值也不会把网格撑成 0 列或 7 列
                galleryShelfMode = prefs[Keys.GalleryShelfMode] ?: DEFAULT_GALLERY_SHELF_MODE,
                galleryColumns = (prefs[Keys.GalleryColumns] ?: DEFAULT_GALLERY_COLUMNS)
                    .coerceIn(STORED_GALLERY_COLUMN_RANGE),
                // 老版本只存了「按软件分组」开关。首次选择新分组前沿用旧值，升级后不丢偏好。
                galleryGrouping = prefs[Keys.GalleryGrouping].toEnum(
                    if (prefs[Keys.GalleryGroupByApp] == true) GalleryGrouping.App else GalleryGrouping.None,
                ),
                // 默认按拍摄时间：和主机相册的顺序一致；存的值不认识就退回默认
                gallerySort = prefs[Keys.GallerySort].toEnum(GallerySortOrder.Captured),
                // 默认开；老用户没有这个键时也能看到一次说明
                galleryOtherTipVisible = prefs[Keys.GalleryOtherTipVisible] ?: true,
                // 默认关：要多申请一次权限，用户自己开
                showHistoricalMedia = prefs[Keys.ShowHistoricalMedia] ?: false,
                // 存的必须是现有档位之一：以后删档位时，旧值直接退回「不限速」，
                // 而不是拿一个拨不到的数去限速（界面上滑块会停在两格之间，看着像坏了）
                downloadThrottleBytesPerSecond = (prefs[Keys.DownloadThrottle] ?: 0L)
                    .takeIf { it in DOWNLOAD_THROTTLE_STEPS } ?: 0L,
                // 三个视频偏好默认都开：循环、点开就播、静音播
                loopVideo = prefs[Keys.LoopVideo] ?: true,
                autoPlayVideo = prefs[Keys.AutoPlayVideo] ?: true,
                muteVideo = prefs[Keys.MuteVideo] ?: true,
                // 分享默认走应用内面板：常用去处都摆好了，少一层系统选择器
                shareMode = prefs[Keys.ShareMode].toEnum(ShareMode.InApp),
                // 上滑默认叫分享面板：存下来的截图最常见的下一步就是发出去
                previewSwipeUpPanel = prefs[Keys.PreviewSwipeUpPanel]
                    .toEnum(PreviewSwipeUpPanel.Share),
                // 默认繁中：中文用户看官方港版译名最顺眼，日/英作为回退
                gameNameLanguage = prefs[Keys.GameNameLanguage]
                    .toEnum(GameNameLanguage.Chinese),
                // 累计传输次数：老用户一开始是 0，之后每完整传完一批往上加 1
                transferCount = prefs[Keys.TransferCount] ?: 0,
            )
        }

    /** 记住「VPN 提示别再弹了」。设置页里的开关也用这个接口，不用另加。 */
    suspend fun setVpnHintDismissed(dismissed: Boolean) = write { prefs ->
        prefs[Keys.VpnHintDismissed] = dismissed
    }

    /** 记住「热点提示别再弹了」。和 VPN 那条各存各的，理由见 [AppSettings.hotspotHintDismissed]。 */
    suspend fun setHotspotHintDismissed(dismissed: Boolean) = write { prefs ->
        prefs[Keys.HotspotHintDismissed] = dismissed
    }

    /**
     * 记住取景框用哪套缩放档位。
     *
     * 下次打开扫码面板就按新预设起步；如果面板正开着，扫码页也会立刻把倍数
     * 重置到新预设的默认档（见 ScanPage 里挂预设的那个 effect）。
     */
    suspend fun setViewfinderZoomPreset(preset: ViewfinderZoomPreset) = write { prefs ->
        prefs[Keys.ViewfinderZoomPreset] = preset.name
    }

    /** 换整体外观（Mochi / iOS）。写完设置流推回去，整棵树按新外观重装。 */
    suspend fun setAppearance(appearance: AppAppearance) = write { prefs ->
        prefs[Keys.Appearance] = appearance.name
    }

    // 单独写入材质偏好，切换外观或明暗模式时不覆盖它。
    suspend fun setLiquidGlass(enabled: Boolean) = write { prefs ->
        prefs[Keys.LiquidGlass] = enabled
    }

    suspend fun setColorSchemeMode(mode: ColorSchemeMode) = write { prefs ->
        prefs[Keys.ColorSchemeMode] = mode.name
    }

    /** 存挑中的种子色；传 null 表示回到「还没挑过」，用库的默认种子色。 */
    suspend fun setKeyColor(argb: Int?) = write { prefs ->
        if (argb == null) prefs.remove(Keys.KeyColor) else prefs[Keys.KeyColor] = argb
    }

    suspend fun setPaletteStyle(style: PaletteStyle) = write { prefs ->
        prefs[Keys.PaletteStyle] = style.name
    }

    /** 单独存模式，避免来回切换时覆盖「按软件分组」。 */
    suspend fun setGalleryShelfMode(enabled: Boolean) = write { prefs ->
        prefs[Keys.GalleryShelfMode] = enabled
    }

    /** 设置页和图库手势都写入原有的列数键，升级后沿用之前的选择。 */
    suspend fun setGalleryColumns(columns: Int) = write { prefs ->
        prefs[Keys.GalleryColumns] = columns.coerceIn(STORED_GALLERY_COLUMN_RANGE)
    }

    /** 三种分组共用一个枚举键。选过一次后就不再需要旧版的布尔键。 */
    suspend fun setGalleryGrouping(grouping: GalleryGrouping) = write { prefs ->
        prefs[Keys.GalleryGrouping] = grouping.name
        prefs.remove(Keys.GalleryGroupByApp)
    }

    /** 记住图库的排序方式：三点菜单里选一次写一次，下次冷启动还是这一种。 */
    suspend fun setGallerySort(order: GallerySortOrder) = write { prefs ->
        prefs[Keys.GallerySort] = order.name
    }

    /** 记住「其他」分类说明弹窗的开关：「不再提示」和设置里的开关共用这一处。 */
    suspend fun setGalleryOtherTipVisible(visible: Boolean) = write { prefs ->
        prefs[Keys.GalleryOtherTipVisible] = visible
    }

    /**
     * 记住「图库是否显示以前的图片」。
     *
     * 只记用户意愿，不碰权限：真正的权限申请在调用方（设置开关那一段）做完、
     * 确认拿到手之后，才把这个值写成 true。
     */
    suspend fun setShowHistoricalMedia(enabled: Boolean) = write { prefs ->
        prefs[Keys.ShowHistoricalMedia] = enabled
    }

    /**
     * 存下载限速（字节/秒）。
     *
     * 传 0 或负数直接删键 —— 「不限速」是默认值，没必要占一行存储，
     * 也让「用户从没碰过这个设置」和「明确关掉」在文件里长得一样。
     */
    suspend fun setDownloadThrottle(bytesPerSecond: Long) = write { prefs ->
        if (bytesPerSecond <= 0L) {
            prefs.remove(Keys.DownloadThrottle)
        } else {
            prefs[Keys.DownloadThrottle] = bytesPerSecond
        }
    }

    /** 循环播放：播完从头再来。 */
    suspend fun setLoopVideo(enabled: Boolean) = write { prefs ->
        prefs[Keys.LoopVideo] = enabled
    }

    /** 打开录像就自动播。 */
    suspend fun setAutoPlayVideo(enabled: Boolean) = write { prefs ->
        prefs[Keys.AutoPlayVideo] = enabled
    }

    /** 录像默认静音播放。 */
    suspend fun setMuteVideo(enabled: Boolean) = write { prefs ->
        prefs[Keys.MuteVideo] = enabled
    }

    /** 记住分享走哪条路。下次按分享（或上滑分享）就按新的走，不用重启。 */
    suspend fun setShareMode(mode: ShareMode) = write { prefs ->
        prefs[Keys.ShareMode] = mode.name
    }

    /** 记住上滑叫哪块面板。下次打开图片详情就按新的走，不用重启。 */
    suspend fun setPreviewSwipeUpPanel(panel: PreviewSwipeUpPanel) = write { prefs ->
        prefs[Keys.PreviewSwipeUpPanel] = panel.name
    }

    /** 记住游戏名优先显示哪门语言。改完由 settings 流推回去，图库名字跟着变。 */
    suspend fun setGameNameLanguage(language: GameNameLanguage) = write { prefs ->
        prefs[Keys.GameNameLanguage] = language.name
    }

    /**
     * 使用统计：完整传完了一批，记一次传输。
     *
     * 累加放在 DataStore 的同一个事务里（读旧值 + 写新值原子完成），所以连传几批
     * 一前一后写进来也不会互相覆盖。
     */
    suspend fun addTransfer() = write { prefs ->
        prefs[Keys.TransferCount] = (prefs[Keys.TransferCount] ?: 0) + 1
    }

    /**
     * 使用统计：清空累计次数（设置 → 使用统计 → 删除记录）。
     *
     * 直接删键而不是写 0：从没传过的用户和刚清空过的用户在文件里长得一样，都是「没有这条记录」。
     * 写完 settings 流把 0 推回页面，那串时长自己滚回「0 秒」，不用调用方再刷新。
     *
     * 只动这一个键 —— 相册里已经存下的图片、视频，以及传输本身都不受影响。
     */
    suspend fun clearTransferCount() = write { prefs ->
        prefs.remove(Keys.TransferCount)
    }

    /** 所有写操作都是「读当前值 → 改一个键 → 写回」，统一走这里，省得每处都写 edit {}。 */
    private suspend fun write(block: (MutablePreferences) -> Unit) {
        context.settingsDataStore.edit { prefs -> block(prefs) }
    }

    /** 存进 DataStore 的键名。改名等于丢用户已存的设置，别随便动。 */
    private object Keys {
        val Appearance = stringPreferencesKey("appearance")
        val LiquidGlass = booleanPreferencesKey("liquid_glass")
        val VpnHintDismissed = booleanPreferencesKey("vpn_hint_dismissed")
        val AnalyticsSeen = booleanPreferencesKey("analytics_seen")
        val AnalyticsInviteDismissed = booleanPreferencesKey("analytics_invite_dismissed")
        val AnalyticsEnabled = booleanPreferencesKey("analytics_enabled")
        val DebugUnlocked = booleanPreferencesKey("debug_unlocked")
        val HotspotHintDismissed = booleanPreferencesKey("hotspot_hint_dismissed")
        /** 取景框缩放预设（portable / tv）。键名别动，改了等于把用户选的预设退回默认。 */
        val ViewfinderZoomPreset = stringPreferencesKey("viewfinder_zoom_preset")
        val ColorSchemeMode = stringPreferencesKey("color_scheme_mode")
        val KeyColor = intPreferencesKey("key_color")
        val PaletteStyle = stringPreferencesKey("palette_style")
        // Mochi 0.4 移除了 HDR 高光。和 serif_display、predictive_back 一样，
        // 保留旧版写入的 hdr_highlight，不再读取或写入，也不需要迁移其他偏好。
        val GalleryShelfMode = booleanPreferencesKey("gallery_shelf_mode")
        val GalleryColumns = intPreferencesKey("gallery_columns")
        val GalleryGroupByApp = booleanPreferencesKey("gallery_group_by_app")
        val GalleryGrouping = stringPreferencesKey("gallery_grouping")
        /** 图库排序（captured / added）。键名别动，改了等于把用户选的顺序退回默认。 */
        val GallerySort = stringPreferencesKey("gallery_sort")
        /** 「其他」分类说明弹窗要不要弹。键名别动，改了等于把用户关掉的提示又弹出来。 */
        val GalleryOtherTipVisible = booleanPreferencesKey("gallery_other_tip_visible")
        val ShowHistoricalMedia = booleanPreferencesKey("show_historical_media")
        val DownloadThrottle = longPreferencesKey("download_throttle_bytes_per_second")
        val LoopVideo = booleanPreferencesKey("loop_video")
        val AutoPlayVideo = booleanPreferencesKey("auto_play_video")
        val MuteVideo = booleanPreferencesKey("mute_video")
        /** 分享走应用内面板还是系统分享（in_app / system）。键名别动，改了等于把用户的选择退回默认。 */
        val ShareMode = stringPreferencesKey("share_mode")
        /** 图片详情上滑叫哪块面板（share / info）。键名别动，改了等于把用户的选择退回默认。 */
        val PreviewSwipeUpPanel = stringPreferencesKey("preview_swipe_up_panel")
        val GameNameLanguage = stringPreferencesKey("game_name_language")
        /** 使用统计：累计传完的批数。键名别动，改了等于把用户攒的统计清零。 */
        val TransferCount = intPreferencesKey("transfer_count")
    }
}

/** 存的枚举名转回枚举；名字对不上（降级、改过名）就退回默认值。 */
private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    enumValues<T>().firstOrNull { it.name == this } ?: fallback
