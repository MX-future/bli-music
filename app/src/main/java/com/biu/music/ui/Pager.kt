package com.biu.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biu.music.data.Paged
import kotlinx.coroutines.CancellationException

/** 轻量分页加载器：refresh 重置到第一页，loadMore 追加下一页 */
class Pager<T>(private val fetch: suspend (page: Int) -> Paged<T>) {
    var items by mutableStateOf<List<T>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasMore by mutableStateOf(true)
        private set
    var total by mutableIntStateOf(0)
        private set

    private var page = 0
    private var generation = 0
    private var loadedOnce = false

    suspend fun refresh() {
        val gen = ++generation
        loading = true
        error = null
        try {
            val r = fetch(1)
            if (gen != generation) return
            items = r.items
            hasMore = r.hasMore
            total = r.total
            page = 1
            loadedOnce = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (gen == generation) error = e.message ?: "加载失败"
        } finally {
            if (gen == generation) loading = false
        }
    }

    fun update(transform: (List<T>) -> List<T>) {
        items = transform(items)
    }

    /** 清空并作废进行中的请求（非挂起，可在事件回调里调用） */
    fun reset() {
        generation++
        items = emptyList()
        loading = false
        loadingMore = false
        error = null
        hasMore = true
        page = 0
        total = 0
        loadedOnce = false
    }

    suspend fun loadMore() {
        if (loading || loadingMore || !hasMore || !loadedOnce) return
        val gen = generation
        loadingMore = true
        try {
            val r = fetch(page + 1)
            if (gen != generation) return
            items = items + r.items
            hasMore = r.hasMore
            page += 1
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (gen == generation) error = e.message ?: "加载失败"
        } finally {
            if (gen == generation) loadingMore = false
        }
    }
}
