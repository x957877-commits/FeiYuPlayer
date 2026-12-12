package com.rcmiku.music.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.rcmiku.ncmapi.api.radio.RadioApi
import com.rcmiku.ncmapi.model.Radio

class RadioPagingSource(private val radioId: Long) : PagingSource<Int, Radio>() {
    override fun getRefreshKey(state: PagingState<Int, Radio>): Int? {
        return state.anchorPosition?.let { anchorPosition ->
            state.closestPageToPosition(anchorPosition)?.let { page ->
                page.prevKey?.plus(page.data.size)
                    ?: page.nextKey?.minus(page.data.size)
            }
        }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Radio> {
        return try {
            val offset = params.key ?: 0
            val limit = params.loadSize
            val response = RadioApi.programRadio(radioId = radioId, limit = limit, offset = offset)
            if (response.isSuccess) {
                val radio = response.getOrThrow()
                val data = radio.data.programs
                val nextOffset = offset + data.size
                val nextKey = if (radio.data.more && data.isNotEmpty()) nextOffset else null
                LoadResult.Page(
                    data = data,
                    prevKey = if (offset == 0) null else (offset - limit).coerceAtLeast(0),
                    nextKey = nextKey
                )
            } else {
                LoadResult.Error(Exception("Load data filed"))
            }
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}