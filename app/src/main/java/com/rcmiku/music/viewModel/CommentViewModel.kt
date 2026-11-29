package com.rcmiku.music.viewModel

import com.rcmiku.music.data.SourceDiagnostics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rcmiku.ncmapi.api.comment.CommentApi
import com.rcmiku.ncmapi.model.Comment
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CommentViewModel @Inject constructor(savedStateHandle: SavedStateHandle) : ViewModel() {

    val songId: Long = savedStateHandle.get<Long>("songId") ?: 0L
    val songName: String = savedStateHandle.get<String>("songName").orEmpty()
    val artist: String = savedStateHandle.get<String>("artist").orEmpty()
    val coverUrl: String? = savedStateHandle.get<String>("coverUrl")

    private val _hot = MutableStateFlow<List<Comment>>(emptyList())
    val hot: StateFlow<List<Comment>> = _hot.asStateFlow()

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()

    private val _total = MutableStateFlow(0)
    val total: StateFlow<Int> = _total.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** 每条评论的回复（按 parentCommentId 缓存） */
    private val _replies = MutableStateFlow<Map<Long, List<Comment>>>(emptyMap())
    val replies: StateFlow<Map<Long, List<Comment>>> = _replies.asStateFlow()

    private val _replyLoading = MutableStateFlow<Set<Long>>(emptySet())
    val replyLoading: StateFlow<Set<Long>> = _replyLoading.asStateFlow()

    /** 每条评论的楼层分页状态：cid -> (下一页游标 time, 是否还有更多)。
     *  实测该 time 游标可靠（逐页 20 条、页间 0 重叠），用于「加载更多回复」。 */
    private val _replyMore = MutableStateFlow<Map<Long, Pair<Long, Boolean>>>(emptyMap())
    val replyMore: StateFlow<Map<Long, Pair<Long, Boolean>>> = _replyMore.asStateFlow()

    /** 提示信息（发评论成功 / 需要登录 / 失败等） */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    /** 当前回复对象；为 null 表示「发表评论」 */
    var replyTarget by mutableStateOf<Comment?>(null)
        private set

    private var offset = 0
    private var ended = false

    init {
        loadMore()
    }

    fun consumeMessage() {
        _message.value = null
    }

    fun updateReplyTarget(comment: Comment?) {
        replyTarget = comment
    }

    fun loadMore() {
        if (_loading.value || ended || songId <= 0L) return
        _loading.value = true
        viewModelScope.launch {
            CommentApi.songComments(songId = songId, offset = offset, limit = 20)
                .onSuccess { response ->
                    _total.value = response.total
                    if (offset == 0) _hot.value = response.hotComments
                    val existing = _comments.value.map { it.commentId }.toHashSet()
                    _comments.value = _comments.value + response.comments.filter { existing.add(it.commentId) }
                    offset += response.comments.size
                    ended = !response.more
                    _error.value = null
                }
                .onFailure { _error.value = it.message ?: "评论加载失败" }
            _loading.value = false
        }
    }

    private var lastFloorRequestAt = 0L

    /** 展开 / 收起 / 加载更多某条评论的回复 */
    fun loadReplies(comment: Comment, loadMore: Boolean = false) {
        val cid = comment.commentId
        if (cid <= 0L) return
        if (_replyLoading.value.contains(cid)) return

        if (loadMore) {
            // 没有更多了就直接返回
            if (_replyMore.value[cid]?.second != true) return
        } else if (_replies.value.containsKey(cid)) {
            // 已加载过：再点一次收起
            _replies.value = _replies.value - cid
            _replyMore.value = _replyMore.value - cid
            return
        }

        // 节流：短时间内频繁请求楼层容易被风控。
        // 注意：这里只是「跳过本次」，不写缓存 —— 否则这条评论会永久卡在
        // "已加载但为空" 的状态，再点只会收起。
        val now = System.currentTimeMillis()
        if (now - lastFloorRequestAt < 400L) return
        lastFloorRequestAt = now

        // 首页用 -1（社区通用首页值）；加载更多用上一页返回的 time 游标
        val cursorTime = if (loadMore) (_replyMore.value[cid]?.first ?: -1L) else -1L

        _replyLoading.value = _replyLoading.value + cid
        viewModelScope.launch {
            CommentApi.commentReplies(
                songId = songId,
                parentCommentId = cid,
                limit = 20,
                cursor = 0,
                time = cursorTime
            )
                .onSuccess { response ->
                    when (response.code) {
                        200 -> {
                            val list = response.data?.comments.orEmpty()
                            if (list.isNotEmpty()) {
                                val old = _replies.value[cid].orEmpty()
                                val ids = old.map { it.commentId }.toHashSet()
                                _replies.value = _replies.value +
                                    (cid to (old + list.filter { ids.add(it.commentId) }))
                                response.data?.let { d ->
                                    _replyMore.value =
                                        _replyMore.value + (cid to (d.time to d.hasMore))
                                }
                            } else {
                                // ★ 空结果不要写进缓存（否则再点只会收起，永远无法重试）
                                //
                                // 只给用户看一句人话，不暴露 code/cid/replyCount 这些调试信息
                                // （技术细节走 SourceDiagnostics 日志即可）。
                                val hasFloorCount = (comment.showFloorComment?.replyCount ?: 0) > 0
                                _message.value = when {
                                    hasFloorCount ->
                                        "接口显示有 ${comment.showFloorComment?.replyCount} 条回复，但这次没取到，可再点一次重试"
                                    comment.beReplied.isNotEmpty() ->
                                        "这条评论没有回复，下方显示的是它引用的内容"
                                    else -> "这条评论还没有回复"
                                }
                                SourceDiagnostics.log(
                                    "楼层回复为空：cid=$cid songId=$songId code=${response.code} " +
                                        "replyCount=${comment.showFloorComment?.replyCount} " +
                                        "beReplied=${comment.beReplied.size} " +
                                        "返回=${response.data?.comments?.size}"
                                )
                            }
                        }
                        -462 -> _message.value = "评论被风控限制，请稍后重试，或登录网易云账号后查看"
                        301 -> _message.value = "请先登录网易云账号后再查看回复"
                        else -> _message.value = "回复加载失败（code=${response.code}）"
                    }
                }
                .onFailure { _message.value = "回复加载失败：${it.message ?: "网络异常"}" }
            _replyLoading.value = _replyLoading.value - cid
        }
    }

    /** 给评论点赞 / 取消（先本地更新，失败再回滚） */
    fun toggleLike(comment: Comment) {
        if (comment.commentId <= 0L) return
        val target = !comment.liked
        applyLike(comment.commentId, target)
        viewModelScope.launch {
            CommentApi.likeComment(songId = songId, commentId = comment.commentId, like = target)
                .onSuccess { code ->
                    if (code == CommentApi.CODE_NEED_LOGIN) {
                        applyLike(comment.commentId, !target) // 回滚
                        _message.value = "请先登录网易云账号后再点赞"
                    } else if (code != CommentApi.CODE_OK) {
                        applyLike(comment.commentId, !target)
                        _message.value = "点赞失败（code=$code）"
                    }
                }
                .onFailure {
                    applyLike(comment.commentId, !target)
                    _message.value = it.message ?: "点赞失败"
                }
        }
    }

    private fun applyLike(commentId: Long, liked: Boolean) {
        fun List<Comment>.mapIt() = map { c ->
            if (c.commentId != commentId) c
            else c.copy(
                liked = liked,
                likedCount = (c.likedCount + if (liked) 1 else -1).coerceAtLeast(0)
            )
        }
        _hot.value = _hot.value.mapIt()
        _comments.value = _comments.value.mapIt()
        _replies.value = _replies.value.mapValues { it.value.mapIt() }
    }

    /** 发送：有回复对象则回复，否则发表评论 */
    fun send(content: String) {
        val text = content.trim()
        if (text.isEmpty() || _sending.value) return
        val target = replyTarget
        _sending.value = true
        viewModelScope.launch {
            val result = if (target != null) {
                CommentApi.replyComment(songId, target.commentId, text)
            } else {
                CommentApi.addComment(songId, text)
            }
            result.onSuccess { code ->
                when (code) {
                    CommentApi.CODE_OK -> {
                        _message.value = if (target != null) "回复成功" else "评论成功"
                        replyTarget = null
                        // 重新拉第一页，让新评论出现
                        offset = 0
                        ended = false
                        _comments.value = emptyList()
                        _replies.value = emptyMap()
                        _hot.value = emptyList()
                        loadMore()
                    }
                    CommentApi.CODE_NEED_LOGIN -> _message.value = "请先登录网易云账号后再发言"
                    else -> _message.value = "发送失败（code=$code）"
                }
            }.onFailure { _message.value = it.message ?: "发送失败" }
            _sending.value = false
        }
    }
}
