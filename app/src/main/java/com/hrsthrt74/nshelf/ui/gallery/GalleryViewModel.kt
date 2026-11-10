package com.hrsthrt74.nshelf.ui.gallery

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hrsthrt74.nshelf.data.GalleryItem
import com.hrsthrt74.nshelf.data.GalleryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = GalleryRepository(application)

    var items: List<GalleryItem> by mutableStateOf(emptyList())
        private set

    var loading: Boolean by mutableStateOf(true)
        private set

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
}
