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

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hrsthrt74.nshelf.data.CaptureId
import com.hrsthrt74.nshelf.data.DEFAULT_GALLERY_COLUMNS
import com.hrsthrt74.nshelf.data.DEFAULT_GALLERY_SHELF_MODE
import com.hrsthrt74.nshelf.data.GalleryGrouping
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.GalleryRepository
import com.hrsthrt74.nshelf.data.GallerySortOrder
import com.hrsthrt74.nshelf.data.GameCatalog
import com.hrsthrt74.nshelf.data.GameNameLanguage
import com.hrsthrt74.nshelf.data.STORED_GALLERY_COLUMN_RANGE
import com.hrsthrt74.nshelf.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 顶栏三点菜单里的媒体类型过滤。
 *
 * 和游戏筛选是两个独立维度：游戏筛选按 title id 分组，这个按图片 / 视频分，
 * 两者是「与」的关系（见 [GalleryViewModel.visibleItems]）。
 *
 * 三项在「筛选」子菜单里互斥选择。
 */
enum class MediaFilter { All, Images, Videos }

/**
 * 图库顶栏筛选菜单的一项。
 *
 * [key] 为 null 表示「全部」；[SYSTEM_KEY] 表示「系统」（Switch 系统界面的截图，
 * 比如 HOME 菜单、相册、Mii 编辑）；[OTHER_KEY] 表示「其他」（文件名对不上、
 * 或者游戏库里查不到名字的）；其余都是真实的 title id。
 *
 * [count] 是**当前媒体过滤之后**这一组的数量，和网格里实际能看到的一致——
 * 选了「仅显示视频」时，菜单里的数字也要跟着变成视频数，不然点进去会少一大截。
 */
data class GameFilter(
    val key: String?,
    val label: String,
    val count: Int,
)

/**
 * 网格里的一个软件或时间段。
 *
 * [start] 是这一组的第一张图在 [GalleryViewModel.visibleItems] 里的下标，[count] 是这一组的张数。
 * 之所以用「起点 + 数量」而不是直接塞一份图列表：网格要和预览页共用同一个扁平列表，
 * 按下标翻页、跳转全都是同一套；分组信息只有「第几张到第几张」这一种角色。
 *
 * 软件段沿用 [GameFilter.key] 来画图标。时间段没有对应的软件，[appKey] 为 null。
 */
data class GalleryGroup(
    val appKey: String?,
    val label: String,
    val start: Int,
    val count: Int,
)

/**
 * 「系统」分组的固定 key。
 *
 * 系统界面（applet）的截图不属于任何游戏，混在游戏列表里既排不上号也认不出，
 * 所以整组归到这一项，见 [CaptureId.APPLET_NAMES]。
 */
const val SYSTEM_KEY = "system"

/** 「其他」分组的固定 key。真实 title id 是 16 位十六进制，不会撞上。 */
const val OTHER_KEY = "other"

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GalleryRepository(application)
    private val settingsRepository = SettingsRepository(application)

    /** 内置游戏名表。懒加载，第一次刷新时才解析 assets。 */
    private val catalog = GameCatalog(application)

    /** 全量列表（带 gameName），顺序是 Repository 给的（加入时间倒序）；展示用的顺序见 [sortedState]。 */
    var items: List<GalleryItem> by mutableStateOf(emptyList())
        private set

    var loading: Boolean by mutableStateOf(true)
        private set

    /**
     * 用户选择的列数，默认 2 列。页面按当前屏幕限制显示范围，换屏时保留这份偏好。
     *
     * 启动时从设置里读一次，之后本地这份就是真相：切列数立即生效，再异步写回 DataStore。
     */
    var columns: Int by mutableIntStateOf(DEFAULT_GALLERY_COLUMNS)
        private set

    /** 两种模式分别记住选中的软件，切回标准模式时也能恢复「全部」。 */
    var shelfMode by mutableStateOf(DEFAULT_GALLERY_SHELF_MODE)
        private set
    private var standardKey by mutableStateOf<String?>(null)
    private var shelfKey by mutableStateOf<String?>(null)

    // 两种模式都从「全部」开始，切换模式时各自保留所选分类。
    val filterKey: String? get() = if (shelfMode) shelfKey else standardKey

    /** 当前游戏名的语言偏好（来自设置，改了会重新算一遍名字）。 */
    var nameLanguage: GameNameLanguage by mutableStateOf(GameNameLanguage.Chinese)
        private set

    /** 媒体类型过滤，默认全部。 */
    var mediaFilter: MediaFilter by mutableStateOf(MediaFilter.All)
        private set

    // 展示架本身就能切换软件。只在显示时把「按软件分组」映射为「不分组」，
    // 这样切回标准模式仍能恢复原来的分段，菜单的选中项也始终与展示架一致。
    private var preferredGrouping by mutableStateOf(GalleryGrouping.None)
    val grouping: GalleryGrouping
        get() = if (shelfMode && preferredGrouping == GalleryGrouping.App) GalleryGrouping.None
        else preferredGrouping

    // 即使媒体列表完全没变，跨过本地午夜也要重新划分「今天」「昨天」。
    // 时区还会影响文件名中的拍摄时间与媒体库加入时间的先后顺序。
    private var zone by mutableStateOf(ZoneId.systemDefault())
    private var today by mutableStateOf(LocalDate.now(zone))
    private val dateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            zone = ZoneId.systemDefault()
            today = LocalDate.now(zone)
        }
    }

    /**
     * 排序方式：默认按拍摄时间，三点菜单里可以切成按加入时间。
     *
     * 只影响展示顺序，不动 [items] 本身——排好序的列表见 [sortedState]，
     * 之后的所有过滤 / 分组都是在那一份上做的。
     */
    var sortOrder: GallerySortOrder by mutableStateOf(GallerySortOrder.Captured)
        private set

    // ---------- 编辑态（长按图片进入的多选）----------
    // 状态放在这里而不是页面里：删除之后要重读相册（refresh），选中集合得跟着新列表一起收口；
    // 而且顶栏、网格、底栏三处都要读同一份，页面里 remember 的话切页回来就丢了。

    /** 是不是编辑态。编辑态下网格显示复选框、顶栏换成「已选择 n 项」，筛选和双指缩放都停用。 */
    var editing: Boolean by mutableStateOf(false)
        private set

    /**
     * 编辑态里选中的那几张（存 uri 字符串）。
     *
     * 用 uri 而不是下标：图库刷新会让下标整体位移（删掉一张、或者从 Switch 又拉了一批回来），
     * 同一张图的 uri 不会变——按下标记的话，删完第一张剩下的勾就全错位了。
     */
    val selectedUris: SnapshotStateList<String> = mutableStateListOf()

    /** 长按某一张：进入编辑态并把这一张选中（iOS 相册的手感：长按的那张自动打勾）。 */
    fun enterEdit(uri: String) {
        editing = true
        if (!selectedUris.contains(uri)) selectedUris.add(uri)
    }

    /** 编辑态里点一张：选中 / 取消选中。 */
    fun toggleSelect(uri: String) {
        if (!editing) return
        if (selectedUris.contains(uri)) selectedUris.remove(uri) else selectedUris.add(uri)
    }

    /** 退出编辑态并清空选择。 */
    fun exitEdit() {
        editing = false
        selectedUris.clear()
    }

    /** 当前选中的那几张（按 [visibleItems] 的顺序，不是点选的顺序）。 */
    val selectedItems: List<GalleryItem>
        get() = visibleItems.filter { selectedUris.contains(it.uri.toString()) }

    /**
     * 按 [sortOrder] 排好的全量列表。
     *
     * 排序放在这一层而不是 Repository：Repository 只管把「库里有什么」读出来，
     * 排法跟着用户设置走，设置一变就得原地重排，没必要为此再查一遍 MediaStore。
     */
    private val sortedState = derivedStateOf { sortItems(items) }

    /** 设置页预览的是「全部」，沿用图库排序，不受当前游戏或媒体类型筛选影响。 */
    internal val sortedItems: List<GalleryItem> get() = sortedState.value

    /**
     * 只按媒体类型过滤后的列表，游戏筛选还没叠上来。
     *
     * 单独抽一层是因为**筛选菜单的数量也得按它算**：选了「仅显示视频」还显示
     * 「惊奇 11 项」的话，点进去只剩 2 张，数字和画面对不上。
     */
    private val mediaFilteredState = derivedStateOf {
        val sorted = sortedState.value
        when (mediaFilter) {
            MediaFilter.All -> sorted
            MediaFilter.Images -> sorted.filter { !it.isVideo }
            MediaFilter.Videos -> sorted.filter { it.isVideo }
        }
    }

    /**
     * 筛选菜单的选项：全部 + 各游戏 + 系统 + 其他。
     *
     * 用 derivedStateOf 缓存：菜单只在 [items]、媒体过滤或语言变化时重算，
     * 而不是每次重组都把几千张图重新分组一次。
     */
    private val filterState = derivedStateOf {
        val source = mediaFilteredState.value
        buildList {
            add(GameFilter(null, "全部", source.size))
            groupEntries(source).forEach { (filter, _) -> add(filter) }
        }
    }
    val filters: List<GameFilter> get() = filterState.value

    /**
     * 网格要渲染的东西：一份扁平列表 + 分段信息。
     *
     * 两者必须一次算出来：分组模式下列表的顺序就是「一组接一组」，分组只知道自己的
     * 起点和长度；分开算的话，列表和分组之间任何一个下标错位，标题就会画到别人的图上。
     */
    private class GalleryLayout(val items: List<GalleryItem>, val groups: List<GalleryGroup>)

    /**
     * 网格实际渲染的列表：排序 [sortOrder]、游戏筛选 [filterKey]、媒体类型 [mediaFilter]、
     * 分组 [grouping] 几个维度叠加。排序和媒体过滤已在 [mediaFilteredState] 里完成。
     * 只过滤不改 [items] 本身——预览页也用这一份，翻页范围跟着一起收窄。
     */
    private val layoutState = derivedStateOf { buildLayout(mediaFilteredState.value) }
    val visibleItems: List<GalleryItem> get() = layoutState.value.items

    /** 网格里的段首和数量，空列表表示连续展示。 */
    val groups: List<GalleryGroup> get() = layoutState.value.groups

    init {
        // 系统日期变更时只更新分段所用的日历，无需重新查询媒体库。
        application.registerReceiver(dateReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }, Context.RECEIVER_NOT_EXPORTED)
        // 设置页可以随时切换模式，只订阅这一项，避免改其他设置时打断浏览。
        viewModelScope.launch {
            settingsRepository.settings.map { it.galleryShelfMode }.distinctUntilChanged().collect {
                if (shelfMode != it) {
                    if (editing) exitEdit()
                    shelfMode = it
                }
            }
        }
        // 只取第一个值，不订阅整个 settings 流——主题、VPN 提示那些无关的写入
        // 没必要把列数也跟着重算一遍
        viewModelScope.launch {
            columns = settingsRepository.settings.first().galleryColumns
        }
        // 分组方式只读一次，之后以本地状态为准（切完立即生效）。
        viewModelScope.launch {
            preferredGrouping = settingsRepository.settings.first().galleryGrouping
        }
        // 排序同理：启动读一次，之后切一次写一次
        viewModelScope.launch {
            sortOrder = settingsRepository.settings.first().gallerySort
        }
        // 语言要持续订阅：用户在设置里换了语言，图库里的名字要跟着变
        viewModelScope.launch {
            settingsRepository.settings
                .map { it.gameNameLanguage }
                .distinctUntilChanged()
                .collect { language ->
                    nameLanguage = language
                    if (items.isNotEmpty()) items = withNames(items, language)
                }
        }
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(dateReceiver)
        super.onCleared()
    }

    /**
     * 设置页和双指缩放都传最终选中的列数。旧偏好可能和屏幕上显示的列数不同，
     * 例如平板把旧的 1 列显示成 2 列，此时捏合一档应直接保存 3 列。
     */
    fun setColumnCount(count: Int) {
        val next = count.coerceIn(STORED_GALLERY_COLUMN_RANGE)
        if (next == columns) return
        // 先改本地再写盘：等 DataStore 落完再动 UI，双指切换会顿一下
        columns = next
        viewModelScope.launch { settingsRepository.setGalleryColumns(next) }
    }

    /** 展示架停稳和标准模式的筛选菜单共用入口。多选中不允许切到另一组。 */
    fun setFilter(key: String?) {
        if (editing) return
        if (shelfMode) shelfKey = key else standardKey = key
    }

    /** 同步检查两种模式，所选分组已没有媒体时退回「全部」，重排不影响选择。 */
    private fun validateFilters() {
        val source = mediaFilteredState.value
        if (standardKey != null && source.none { groupKeyOf(it) == standardKey }) standardKey = null
        if (shelfKey != null && source.none { groupKeyOf(it) == shelfKey }) shelfKey = null
    }

    /** 三点菜单里选择媒体类型。 */
    fun chooseMediaFilter(filter: MediaFilter) {
        mediaFilter = filter
        // 换档后可能整组都没内容了（比如某个游戏只截了图、没录像，切到「仅视频」时
        // 它的菜单项会消失）。选中的分组一旦不在菜单里，网格就会是空的，
        // 用户还以为图库坏了——退回「全部」，和 refresh() 里的处理保持一致。
        validateFilters()
    }

    /** 先更新网格再异步保存。重复点击当前选项时保留标准模式原有的偏好。 */
    fun chooseGrouping(next: GalleryGrouping) {
        if (next == grouping) return
        preferredGrouping = next
        viewModelScope.launch { settingsRepository.setGalleryGrouping(next) }
    }

    /**
     * 三点菜单里切换排序方式。
     *
     * 和别的开关一样「先改本地再写盘」：换排序只重排一遍列表，本地状态一改
     * [sortedState] 立刻算出来，等 DataStore 落盘的话网格会先卡一下。
     */
    fun chooseSort(order: GallerySortOrder) {
        if (order == sortOrder) return
        sortOrder = order
        viewModelScope.launch { settingsRepository.setGallerySort(order) }
    }

    /**
     * 按当前 [sortOrder] 重排一遍。
     *
     * 两种排法都是「新的在上」：
     * - [GallerySortOrder.Captured]：按拍摄时间倒序。时间是文件名里那 14 位，
     *   按手机时区解释成绝对时刻；解析不出来的文件（手动改过名、非 Switch 命名）
     *   退回加入时间，这样不会整批掉到最底下。
     * - [GallerySortOrder.Added]：按加入相册的时间倒序，也就是「最近传进来的在前」。
     *
     * 排序是稳定的，同时间戳的两张保持原来的先后；再看一秒级的 dateAdded 兜底，
     * 所以一批同秒加入的图不会在重排后乱跳。
     *
     * 拍摄时间先算成毫秒键再排（而不是在比较器里现算）：几千张图要比较上万次，
     * 每次都 atZone 一下会白白多出几万次对象分配，而这段是跑在主线程上的。
     */
    private fun sortItems(source: List<GalleryItem>): List<GalleryItem> = when (sortOrder) {
        GallerySortOrder.Added -> source.sortedByDescending { it.dateAdded }
        GallerySortOrder.Captured -> source
            .map { capturedMillis(it) to it }
            .sortedWith(
                compareByDescending<Pair<Long, GalleryItem>> { it.first }
                    .thenByDescending { it.second.dateAdded },
            )
            .map { it.second }
    }

    /**
     * 拍摄时间 → 毫秒时间戳，用来比较先后。
     *
     * 文件名里的时间是主机本地时间（没有时区信息），按手机当前时区解释；
     * 解析不出来就退回 [GalleryItem.dateAdded]（秒 → 毫秒），保证可比。
     */
    private fun capturedMillis(item: GalleryItem): Long = item.capturedAt
        ?.atZone(zone)
        ?.toInstant()
        ?.toEpochMilli()
        ?: item.dateAdded * 1000L

    private var job: Job? = null

    /**
     * 重新读一遍相册。
     *
     * 每次都取消上一次：下载刚写完就切到图库时，可能上一次查询还在路上，
     * 用的是旧结果——直接丢掉重来，保证看到的永远是最新一次。
     */
    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            // 名字表要先就位，否则第一屏全是「未知」，再刷新一次才会变
            catalog.loadIfNeeded()
            items = withNames(repository.load(), nameLanguage)
            // 选中的游戏可能被删光了（或者重装后文件换了），这时退回「全部」，
            // 否则用户会看到一个空网格，还以为图库坏了
            validateFilters()
            pruneSelection()
            loading = false
        }
    }

    /**
     * 「显示以前的图片」刚打开（或权限刚拿到）时走这条：先让系统补扫一遍 NShelf 目录，再刷新。
     *
     * 和 [refresh] 分开是因为扫描要遍历磁盘、几百毫秒起步：切页、下载完成这些日常刷新
     * 只查库就够了。而卸载重装遗留的旧文件往往连 MediaStore 记录都没了，
     * 不扫一遍的话，就算权限给足了图库还是空的。
     */
    fun refreshWithRescan() {
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            catalog.loadIfNeeded()
            repository.rescanFolders()
            items = withNames(repository.load(), nameLanguage)
            validateFilters()
            pruneSelection()
            loading = false
        }
    }

    /**
     * 刷新之后把选中集合收口：已经不在列表里的 uri（刚被删掉的那几张）要摘掉，
     * 一张都不剩了就连编辑态一起退出 —— 否则底栏会一直摆着「分享 / 删除」，
     * 点了却没有任何东西可操作。
     */
    private fun pruneSelection() {
        if (!editing) return
        val alive = items.mapTo(HashSet()) { it.uri.toString() }
        selectedUris.retainAll { alive.contains(it) }
        if (selectedUris.isEmpty()) exitEdit()
    }

    /**
     * 给每张图补上展示用的游戏名。
     *
     * 放在 Default 线程：几千张图 × 一次 Map 查询，量不大，但没必要占着主线程。
     * 查不到（游戏表里没有、或者不是 Switch 命名）就留 null，UI 那边显示「未知」。
     */
    private suspend fun withNames(
        source: List<GalleryItem>,
        language: GameNameLanguage,
    ): List<GalleryItem> = withContext(Dispatchers.Default) {
        source.map { item ->
            item.copy(gameName = item.titleId?.let { catalog.displayName(it, language) })
        }
    }

    /**
     * 算出网格要渲染的扁平列表和分段信息。
     *
     * 先取当前游戏，再在可见范围内切时间段。这样展示架切换游戏后，段首下标和数量
     * 只包含当前游戏的图片。只有标准模式的「全部」按软件分组时才需要重排列表。
     */
    private fun buildLayout(source: List<GalleryItem>): GalleryLayout {
        val key = filterKey
        val visible = if (key == null) source else source.filter { groupKeyOf(it) == key }
        if (grouping == GalleryGrouping.Time) {
            val order = sortOrder
            val sections = timeGroups(visible.size, today, zone) { index ->
                // 必须与 sortItems 的排序键一致，尤其是新导入的旧截图和无法解析文件名的媒体。
                val item = visible[index]
                when (order) {
                    GallerySortOrder.Captured -> capturedMillis(item)
                    GallerySortOrder.Added -> item.dateAdded * 1000L
                }
            }
            return GalleryLayout(visible, sections)
        }
        if (grouping != GalleryGrouping.App || key != null) return GalleryLayout(visible, emptyList())

        val flat = ArrayList<GalleryItem>(source.size)
        val groups = ArrayList<GalleryGroup>()
        groupEntries(source).forEach { (filter, list) ->
            groups += GalleryGroup(
                appKey = filter.key,
                label = filter.label,
                start = flat.size,
                count = list.size,
            )
            flat += list
        }
        return GalleryLayout(flat, groups)
    }
}

/**
 * 每个有媒体的自然日占一段。列表已经按时间倒序，只需用每段第一项确定当天的起点，
 * 再向后找到第一张早于该起点的图片。跳过没有媒体的日期，保留原有的预览下标。
 * 按当地日历求零点，避免夏令时切换时用固定 24 小时切错日期。
 */
internal fun timeGroups(
    itemCount: Int,
    today: LocalDate,
    zone: ZoneId,
    millisAt: (Int) -> Long,
): List<GalleryGroup> = buildList {
    val yesterday = today.minusDays(1)
    var start = 0
    while (start < itemCount) {
        val date = Instant.ofEpochMilli(millisAt(start)).atZone(zone).toLocalDate()
        val midnight = date.atStartOfDay(zone).toInstant().toEpochMilli()
        var end = start + 1
        while (end < itemCount && millisAt(end) >= midnight) end++

        // 先判断相对日期，元旦看到上一年的 12 月 31 日也应该显示「昨天」。
        val label = when (date) {
            today -> "今天"
            yesterday -> "昨天"
            else -> date.galleryDateLabel(today.year)
        }
        add(GalleryGroup(null, label, start, end - start))
        start = end
    }
}

/** 时间分组和普通时间线共用日期格式。今年只写月日，跨年时补上年份。 */
internal fun LocalDate.galleryDateLabel(currentYear: Int): String {
    val monthDay = "${monthValue}月${dayOfMonth}日"
    return if (year == currentYear) monthDay else "${year}年$monthDay"
}

/**
 * 一张图属于哪个筛选分组。
 *
 * 三档，顺序有讲究：
 * 1. 文件名没解析出 title id（不是 Switch 的命名、或者解密校验没过）→ 其他
 * 2. title id 是系统 applet → 系统（整组归一项，不再按 HOME / 相册 / Mii 拆开）
 * 3. 游戏表里查得到名字 → 用它自己的 title id 单列一项
 * 4. 查不到名字的新游戏、小众游戏 → 其他
 *
 * 第 4 条是刻意的：查不到名字的游戏如果各列一项，菜单里会冒出一串一模一样的
 * 「未知游戏」，既认不出也点不准，合并到「其他」里反倒清楚。
 */
private fun groupKeyOf(item: GalleryItem): String {
    val titleId = item.titleId ?: return OTHER_KEY
    if (CaptureId.isApplet(titleId)) return SYSTEM_KEY
    return if (item.gameName != null) titleId else OTHER_KEY
}

/**
 * 排好序的分组：每一项是「菜单里那一行 + 这一组的图」。
 * 游戏按最近加入图库的时间倒序排列，「系统」「其他」始终在最后。展示架沿用相同顺序。
 *
 * 筛选菜单和网格分段共用这一份，顺序、名字、分组依据三者才不会各算各的
 * （否则会出现菜单里叫「惊奇」、网格标题却是另一个名字这种事）。
 */
internal fun groupEntries(source: List<GalleryItem>): List<Pair<GameFilter, List<GalleryItem>>> {
    val groups = source.groupBy(::groupKeyOf)
    // 组内可能按拍摄时间排列，新导入的旧截图不一定排第一。每组只扫描一次，
    // 取当前媒体类型里最晚的加入时间，避免在排序比较时反复遍历整组。
    val latestAdded = groups.mapValues { (_, items) -> items.maxOf { it.dateAdded } }
    val named = groups.keys
        .filter { it != SYSTEM_KEY && it != OTHER_KEY }
        .sortedWith(
            compareByDescending<String> { latestAdded.getValue(it) }
                // 媒体库的加入时间精确到秒，同秒导入按名称和软件 ID 保持稳定。
                .thenBy { groups.getValue(it).first().gameName }
                .thenBy { it },
        )
        .map { key ->
            val list = groups.getValue(key)
            GameFilter(
                key = key,
                // gameName 对同一 title id 是同一个值，取第一张的就行
                label = list.first().gameName ?: "未知游戏",
                count = list.size,
            ) to list
        }

    val system = groups[SYSTEM_KEY]?.let { GameFilter(SYSTEM_KEY, "系统", it.size) to it }
    val other = groups[OTHER_KEY]?.let { GameFilter(OTHER_KEY, "其他", it.size) to it }
    return buildList {
        addAll(named)
        if (system != null) add(system)
        if (other != null) add(other)
    }
}
