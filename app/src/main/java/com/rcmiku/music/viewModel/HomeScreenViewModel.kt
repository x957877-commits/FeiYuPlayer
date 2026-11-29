package com.rcmiku.music.viewModel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.music.constants.userIdKye
import com.rcmiku.music.utils.FavoriteSongIdsUtil
import com.rcmiku.music.utils.dataStore
import com.rcmiku.music.utils.get
import com.rcmiku.ncmapi.api.account.AccountApi
import com.rcmiku.ncmapi.api.home.HomeBlock
import com.rcmiku.ncmapi.api.home.HomePageApi
import com.rcmiku.ncmapi.api.home.HomePlaylist
import com.rcmiku.ncmapi.api.playlist.PlaylistApi
import com.rcmiku.ncmapi.api.recommend.RecommendApi
import com.rcmiku.ncmapi.model.DailySongsResponse
import com.rcmiku.ncmapi.model.PersonalizedPlaylistResponse
import com.rcmiku.ncmapi.model.RecommendPlaylistResponse
import com.rcmiku.ncmapi.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeScreenViewModel @Inject constructor(@ApplicationContext private val context: Context) :
    ViewModel() {

    private val _recommendSongs =
        MutableStateFlow<Result<DailySongsResponse>?>(null)
    val recommendSongs: StateFlow<Result<DailySongsResponse>?> =
        _recommendSongs.asStateFlow()
    private val _personalizedPlaylist =
        MutableStateFlow<Result<PersonalizedPlaylistResponse>?>(null)
    val personalizedPlaylist: StateFlow<Result<PersonalizedPlaylistResponse>?> =
        _personalizedPlaylist.asStateFlow()
    /** 「我喜欢的音乐」歌单 id（用于「心动模式」卡片） */
    private val _favoritePlaylistId = MutableStateFlow<Long?>(null)
    val favoritePlaylistId: StateFlow<Long?> = _favoritePlaylistId.asStateFlow()
    /** 我的红心歌曲（心动模式：红心歌曲 + 相似推荐 交替播放） */
    private val _favoriteSongs = MutableStateFlow<List<Song>>(emptyList())
    val favoriteSongs: StateFlow<List<Song>> = _favoriteSongs.asStateFlow()

    /**
     * 「专属精选」横向列表的歌曲。
     *
     * 数据来源：推荐新音乐（/weapi/personalized/newsong，实测无需登录）+ 轮换的推荐歌单；
     * 滑到末尾继续追加 → 可以一直左右滑（对应 Kanade 的「宝藏佳作」那种循环不止的列表）。
     * 每次下拉/点刷新会换一批新内容。
     */
    private val _relaxSongs = MutableStateFlow<List<Song>>(emptyList())
    val relaxSongs: StateFlow<List<Song>> = _relaxSongs.asStateFlow()
    private var relaxCursor = 0
    private var relaxLoading = false
    private var lastRelaxLoadAt = 0L
    private val relaxCooldownMs = 1500L
    private val relaxMaxCount = 300

    /** 首次 / 刷新：换一批新的 */
    private fun loadRelaxSongs() {
        viewModelScope.launch { appendRelaxSongs(reset = true) }
    }

    /** 滑到末尾：继续追加（带冷却与数量上限，避免疯狂请求拖慢界面） */
    fun loadMoreRelaxSongs() {
        val now = System.currentTimeMillis()
        if (now - lastRelaxLoadAt < relaxCooldownMs) return
        if (_relaxSongs.value.size >= relaxMaxCount) return
        viewModelScope.launch { appendRelaxSongs(reset = false) }
    }

    private suspend fun appendRelaxSongs(reset: Boolean) {
        if (relaxLoading) return
        relaxLoading = true
        lastRelaxLoadAt = System.currentTimeMillis()
        try {
            val fetched = mutableListOf<Song>()
            // 1) 推荐新音乐（每次调用内容会有变化）
            fetched += RecommendApi.personalizedNewsong(limit = 20).getOrNull().orEmpty()
            // 2) 歌单只在「滑到底继续加载」时取，启动时不请求，减少开销
            if (reset) {
                _relaxSongs.value = (if (reset) emptyList() else _relaxSongs.value) + fetched
                return
            }
            val playlists = (
                _personalizedPlaylist.value?.getOrNull()?.result.orEmpty() +
                    _recommendPlaylist.value?.getOrNull()?.recommend.orEmpty()
                ).distinctBy { it.id }
            if (playlists.isNotEmpty()) {
                val playlist = playlists[relaxCursor % playlists.size]
                relaxCursor++
                fetched += PlaylistApi.playlistDetail(id = playlist.id, limit = 30)
                    .getOrNull()?.playlist?.tracks.orEmpty()
            }

            val base = if (reset) emptyList() else _relaxSongs.value
            val seen = base.map { it.id }.toHashSet()
            val merged = base + fetched.filter { seen.add(it.id) }
            _relaxSongs.value = merged.ifEmpty {
                _recommendSongs.value?.getOrNull()?.data?.dailySongs.orEmpty()
            }
        } finally {
            relaxLoading = false
        }
    }

    /** 相似推荐歌曲（心动模式的「相似推荐」来源） */
    private val _similarSongs = MutableStateFlow<List<Song>>(emptyList())
    val similarSongs: StateFlow<List<Song>> = _similarSongs.asStateFlow()

    /**
     * 首页板块（/weapi/homepage/block/page）提供的数据：
     * - 风格推荐板块的**动态标题**（如「猜你喜欢的「欧美」好歌」「专属你的「放松」精选」）
     * - 雷达歌单（私人雷达 / 乐迷雷达 / 新歌雷达…）
     */
    private val _styleTitle = MutableStateFlow<String?>(null)
    val styleTitle: StateFlow<String?> = _styleTitle.asStateFlow()
    private val _styleSongs = MutableStateFlow<List<Song>>(emptyList())
    val styleSongs: StateFlow<List<Song>> = _styleSongs.asStateFlow()
    private val _radarTitle = MutableStateFlow<String?>(null)
    val radarTitle: StateFlow<String?> = _radarTitle.asStateFlow()
    private val _radarPlaylists = MutableStateFlow<List<HomePlaylist>>(emptyList())
    val radarPlaylists: StateFlow<List<HomePlaylist>> = _radarPlaylists.asStateFlow()

    /** 首页全部板块：标题与内容都由服务端下发，按板块顺序渲染 */
    private val _blocks = MutableStateFlow<List<HomeBlock>>(emptyList())
    val blocks: StateFlow<List<HomeBlock>> = _blocks.asStateFlow()

    private val _recommendPlaylist =
        MutableStateFlow<Result<RecommendPlaylistResponse>?>(null)
    val recommendPlaylist: StateFlow<Result<RecommendPlaylistResponse>?> =
        _recommendPlaylist.asStateFlow()

    private fun fetchRecommendSongs() {
        viewModelScope.launch {
            _recommendSongs.value = RecommendApi.recommendSongs()
        }
    }

    /** 以第一首红心歌曲（没有则用每日推荐第一首）为种子，拉取相似歌曲 */
    private fun fetchSimilarSongs(seedSong: Song? = null) {
        viewModelScope.launch {
            val seed = seedSong ?: _favoriteSongs.value.firstOrNull()
            val seedId = seed?.id ?: return@launch
            _similarSongs.value = RecommendApi.simiSong(seedId, limit = 30)
                .getOrNull()?.songs.orEmpty()
        }
    }

    private fun fetchFavoriteSongIds() {
        viewModelScope.launch {
            AccountApi.favoriteSongIds().getOrNull()?.ids?.let {
                FavoriteSongIdsUtil.updateSongIds(context, it)
            }
        }
    }

    private fun fetchRecommendPlaylist() {
        viewModelScope.launch {
            _recommendPlaylist.value = RecommendApi.recommendPlaylist()
        }
    }

    private fun fetchPersonalizedPlaylist() {
        viewModelScope.launch {
            _personalizedPlaylist.value = RecommendApi.personalizedPlaylist()
            loadRelaxSongs()
        }
    }

    private fun fetchHomeBlocks() {
        viewModelScope.launch {
            val blocks = HomePageApi.blocks().getOrNull().orEmpty()
            _blocks.value = blocks
            blocks.firstOrNull { it.code == "HOMEPAGE_BLOCK_STYLE_RCMD" }?.let { block ->
                block.title.takeIf { it.isNotBlank() }?.let { _styleTitle.value = it }
                if (block.songs.isNotEmpty()) _styleSongs.value = block.songs
            }
            blocks.firstOrNull { it.code == "HOMEPAGE_BLOCK_MGC_PLAYLIST" }?.let { block ->
                block.title.takeIf { it.isNotBlank() }?.let { _radarTitle.value = it }
                if (block.playlists.isNotEmpty()) _radarPlaylists.value = block.playlists
            }
        }
    }

    /**
     * 按需加载红心歌曲（供「心动模式」使用）。
     * 之前是启动时就拉 100 首，属于典型的无谓开销；现在只在用户点「心动模式」时加载。
     */
    suspend fun ensureFavoriteSongs(): List<Song> {
        if (_favoriteSongs.value.isNotEmpty()) return _favoriteSongs.value
        val uid = context.dataStore.get(userIdKye, 0L)
        if (uid <= 0L) return emptyList()
        val playlistId = AccountApi.favoriteSong(uid).getOrNull()?.data?.id ?: return emptyList()
        _favoritePlaylistId.value = playlistId
        val songs = PlaylistApi.playlistDetail(id = playlistId, limit = 100)
            .getOrNull()?.playlist?.tracks.orEmpty()
        _favoriteSongs.value = songs
        fetchSimilarSongs(songs.firstOrNull())
        return songs
    }

    /** 刷新时，如果之前加载过红心歌曲，才重新拉一次 */
    private fun refreshFavoriteSongsIfLoaded() {
        if (_favoriteSongs.value.isEmpty()) return
        viewModelScope.launch {
            val uid = context.dataStore.get(userIdKye, 0L)
            if (uid <= 0L) return@launch
            val playlistId = _favoritePlaylistId.value
                ?: AccountApi.favoriteSong(uid).getOrNull()?.data?.id ?: return@launch
            _favoritePlaylistId.value = playlistId
            val songs = PlaylistApi.playlistDetail(id = playlistId, limit = 100)
                .getOrNull()?.playlist?.tracks.orEmpty()
            _favoriteSongs.value = songs
            fetchSimilarSongs(songs.firstOrNull())
        }
    }

    init {
        fetchRecommendSongs()
        fetchRecommendPlaylist()
        fetchPersonalizedPlaylist()
        fetchFavoriteSongIds()
        fetchHomeBlocks()
    }

    fun refresh() {
        fetchRecommendSongs()
        fetchRecommendPlaylist()
        fetchPersonalizedPlaylist()
        fetchFavoriteSongIds()
        fetchHomeBlocks()
        refreshFavoriteSongsIfLoaded()
    }

}