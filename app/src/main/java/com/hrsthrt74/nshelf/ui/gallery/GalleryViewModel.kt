package com.hrsthrt74.nshelf.ui.gallery

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hrsthrt74.nshelf.data.DEFAULT_GALLERY_COLUMNS
import com.hrsthrt74.nshelf.data.GALLERY_COLUMN_RANGE
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.GalleryRepository
import com.hrsthrt74.nshelf.data.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GalleryRepository(application)
    private val settingsRepository = SettingsRepository(application)

    var items: List<GalleryItem> by mutableStateOf(emptyList())
        private set

    var loading: Boolean by mutableStateOf(true)
        private set

    /**
     * 网格列数：双指缩放切换，1 列（大图）~ 3 列（密集），默认 2 列。
     *
     * 启动时从设置里读一次，之后本地这份就是真相：切列数立即生效，再异步写回 DataStore。
     */
    var columns: Int by mutableIntStateOf(DEFAULT_GALLERY_COLUMNS)
        private set

    init {
        // 只取第一个值，不订阅整个 settings 流——主题、VPN 提示那些无关的写入
        // 没必要把列数也跟着重算一遍
        viewModelScope.launch {
            columns = settingsRepository.settings.first().galleryColumns
        }
    }

    /**
     * 双指缩放切一档：delta 为 -1（放大）或 +1（缩小），到两端就停住不再写盘。
     */
    fun stepColumns(delta: Int) {
        setColumnCount(columns + delta)
    }

    /**
     * 直接设成某一档列数（顶栏菜单选的就是绝对值，可能一次跨两档）。
     * 越界或者没变化就直接返回，不写盘。
     */
    fun setColumnCount(count: Int) {
        val next = count.coerceIn(GALLERY_COLUMN_RANGE)
        if (next == columns) return
        // 先改本地再写盘：等 DataStore 落完再动 UI，双指切换会顿一下
        columns = next
        viewModelScope.launch { settingsRepository.setGalleryColumns(next) }
    }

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
            items = repository.load()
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
            repository.rescanFolders()
            items = repository.load()
            loading = false
        }
    }
}
