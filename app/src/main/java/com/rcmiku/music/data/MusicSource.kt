package com.rcmiku.music.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rcmiku.music.constants.activeSourceIdKey
import com.rcmiku.music.constants.sourcePlaybackEnabledKey
import com.rcmiku.music.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

private val Context.sourceStore by preferencesDataStore("music_sources")
private val sourcesKey = stringPreferencesKey("sources")
// 内置音源是否已尝试注入（幂等标记，避免每次启动都重复拉 WebView）
private const val BUILTIN_TAG = "BuiltinSource"
private val builtinSeededKey = androidx.datastore.preferences.core.booleanPreferencesKey("builtinSourceSeeded")

/**
 * 一个已导入的洛雪 JS 音源。
 *
 * @param platforms 脚本在 inited 事件中声明的平台映射：平台 key -> 支持的 action 列表，
 *                  例如 {"qsvip": ["musicSearch","musicUrl","lyric"], "wy": ["musicUrl"]}
 */
data class MusicSource(
    val id: String,
    val name: String,
    val type: String,
    val platforms: Map<String, List<String>> = emptyMap(),
    val script: String,
    val enabled: Boolean = true,
    /** 脚本头部 @description：音源能力简介（如「全平台支持 flac…」） */
    val description: String = "",
    /** 脚本头部 @version */
    val version: String = "",
    /** 脚本头部 @author */
    val author: String = "",

    /**
     * 各平台**实际支持**的音质列表（来自脚本 inited 回调里的 `qualitys`）。
     *
     * ★ 这是音质解析的关键：不同脚本支持的音质完全不同 ——
     *   有的只到 flac、有的支持 24bit、有的还支持 jymaster/sky。
     *   之前我们只用写死的降级链，遇到脚本不支持的值就直接失败，
     *   用户看到的是「选了无损却播 MP3」。
     *
     *   key = 平台（wy/tx/kw...），value = 该平台支持的音质值（如 ["24bit","flac","320k","128k"]）
     *   为空时表示脚本没声明，回退到通用降级链。
     */
    val qualitys: Map<String, List<String>> = emptyMap(),
) {
    /**
     * 配置指纹：脚本内容 + 启用状态 + 平台 + 音质声明。
     *
     * 用于判断「同一个音源的配置有没有变过」—— 变了就必须重新加载运行时，
     * 否则用户的修改（改脚本、切平台、改音质支持）不会生效。
     */
    fun configFingerprint(): String {
        val sb = StringBuilder()
        sb.append(id).append('|')
        sb.append(enabled).append('|')
        sb.append(script.length).append(':').append(script.hashCode()).append('|')
        platforms.toSortedMap().forEach { (k, v) ->
            sb.append(k).append('=').append(v.joinToString(",")).append(';')
        }
        sb.append('|')
        qualitys.toSortedMap().forEach { (k, v) ->
            sb.append(k).append('=').append(v.joinToString(",")).append(';')
        }
        return sb.toString()
    }

    /** 支持搜索的平台 key（洛雪 action 名为 musicSearch 或 search）。 */
    fun searchSourceKey(): String? = platforms.entries
        .firstOrNull { it.value.contains("musicSearch") || it.value.contains("search") }?.key

    /** 支持取播放地址的平台 key。 */
    fun urlSourceKey(): String? = platforms.entries
        .firstOrNull { it.value.contains("musicUrl") }?.key
        ?: searchSourceKey()
        ?: platforms.keys.firstOrNull()

    val supportsSearch: Boolean get() = searchSourceKey() != null

    val allActions: List<String> get() = platforms.values.flatten().distinct()
}

object MusicSourceStore {
    suspend fun all(context: Context): List<MusicSource> = withContext(Dispatchers.IO) {
        decode(context.sourceStore.data.first()[sourcesKey].orEmpty())
    }

    /**
     * 首次启动时把内置音源（`assets/builtin_music_source.js`）装进 DataStore。
     *
     * 为什么不能「只塞进去」：`MusicSource.platforms` 不是从脚本静态解析出来的 ——
     * 洛雪音源是在**运行时** `send(EVENT_NAMES.inited, { sources })` 里动态构建的
     * （见内置脚本末尾）。platforms 为空 Map 的音源搜不到任何东西
     * （`searchSourceKey()` 会返回 null）。所以这里必须真的跑一遍 WebView 拿到 inited。
     *
     * 幂等：用一个 DataStore 标记位记录「已尝试过内置注入」。即使某次初始化失败，
     * 也不会每次启动都重试（避免反复拉 WebView 拖慢启动）。用户仍可在界面手动导入。
     */
    suspend fun seedBuiltin(context: Context) = withContext(Dispatchers.IO) {
        // 已经注入过就跳过
        val seeded = context.sourceStore.data.first()[builtinSeededKey] == true
        android.util.Log.i(BUILTIN_TAG, "seedBuiltin 进入，已标记=$seeded")
        if (seeded) {
            android.util.Log.i(BUILTIN_TAG, "已被幂等标记跳过（如需重装请用设置里的重新载入）")
            return@withContext
        }

        val script = runCatching {
            context.assets.open("builtin_music_source.js").bufferedReader().use { it.readText() }
        }.getOrNull()

        if (script.isNullOrBlank()) {
            // 包里没有内置音源（例如精简构建），标记为已尝试，避免每次启动都读 assets
            android.util.Log.w(BUILTIN_TAG, "assets 里没有内置音源，跳过")
            context.sourceStore.edit { it[builtinSeededKey] = true }
            return@withContext
        }

        val existing = all(context)
        // 已经有同名音源就不重复注入（用户可能自己导入过同一份）
        val builtinName = Regex("@name\\s+([^\\r\\n*]+)").find(script)?.groupValues?.get(1)?.trim()
        if (!builtinName.isNullOrBlank() && existing.any { it.name == builtinName }) {
            android.util.Log.i(BUILTIN_TAG, "已存在同名音源「$builtinName」，跳过")
            context.sourceStore.edit { it[builtinSeededKey] = true }
            return@withContext
        }

        // ★ 只有「真正成功」才写幂等标记。
        //   原先无论成败都在末尾写 true —— 只要首启失败一次（比如 WebView 还没就绪、
        //   电视盒子首次启动慢），后面就永远不再尝试，用户会以为「内置音源被删了」。
        var succeeded = false
        android.util.Log.i(BUILTIN_TAG, "开始注入：脚本 ${script.length} 字符")
        runCatching {
            val initial = importedSource(script)
            android.util.Log.i(BUILTIN_TAG, "① 解析脚本完成，name=${initial.name}")
            val info = MusicSourceResolver.initialize(context, initial)
            android.util.Log.i(BUILTIN_TAG, "② WebView 初始化返回：${info.toString().take(300)}")
            val declared = info.optJSONObject("sources")
            val platforms = declared.toPlatformMap()
            android.util.Log.i(
                BUILTIN_TAG,
                "inited 声明平台=${info.declaredPlatformKeys()}，解析到 ${platforms.size} 个"
            )
            if (platforms.isEmpty()) {
                // 拿不到 platforms 就退化为「已保存但需用户手动启用」，
                // 总比完全不出现好 —— 至少用户能在列表里看到并自己点开关。
                save(
                    context,
                    initial.copy(enabled = false)
                )
                // 视为未成功：下次启动再试一次（可能只是这次 WebView 没就绪）
                return@runCatching
            }
            val resolvedName = declared?.keys()?.asSequence()
                ?.mapNotNull { declared.optJSONObject(it)?.optString("name") }
                ?.firstOrNull { it.isNotBlank() } ?: initial.name
            val source = initial.copy(
                name = resolvedName,
                platforms = platforms,
                enabled = true
            )
            save(context, source)
            // 内置音源「开箱即用」：设为当前解析音源并打开音源播放开关
            context.dataStore.edit { prefs ->
                prefs[activeSourceIdKey] = source.id
                prefs[sourcePlaybackEnabledKey] = true
            }
            succeeded = true
            android.util.Log.i(
                BUILTIN_TAG,
                "内置音源已装入并启用：$resolvedName 平台=${platforms.keys.joinToString()}"
            )
        }.onFailure {
            android.util.Log.e(BUILTIN_TAG, "内置音源初始化失败（下次启动会重试）", it)
        }
        // 失败不写标记 → 下次启动重新尝试
        if (succeeded) {
            context.sourceStore.edit { it[builtinSeededKey] = true }
        }
    }

    /**
     * 强制重新装入内置音源（忽略幂等标记）。
     *
     * 用途：设备上曾经注入失败过（标记已被写成 true），或者用户手动删掉后想恢复。
     * 设置页的「重新载入内置音源」按钮就调它。
     */
    suspend fun reseedBuiltin(context: Context): String = withContext(Dispatchers.IO) {
        // 清掉标记，让 seedBuiltin 认为还没装过
        context.sourceStore.edit { it[builtinSeededKey] = false }
        val before = all(context).size
        seedBuiltin(context)
        val after = all(context)
        val builtin = after.firstOrNull { it.platforms.isNotEmpty() }
            ?: after.firstOrNull { it.name.contains("星海") }
        when {
            builtin != null && builtin.platforms.isNotEmpty() ->
                "✓ 已装入：${builtin.name}（平台 ${builtin.platforms.keys.joinToString()}）"
            builtin != null ->
                "⚠ 音源已存在但平台为空（可能脚本未正确执行）。请重启应用后重试"
            after.size > before -> "已装入 ${after.size - before} 个音源"
            else -> "未能装入（WebView 可能未就绪）。请确认设备联网后重试"
        }
    }

    /** 内置音源当前是否已在列表里。 */
    /**
     * 内置音源是否已在列表里。
     *
     * 不能靠名字判断 —— 脚本导入后 name 取的是 platforms 里第一个平台名
     * （实际是「网易云音乐」），并不是脚本头部的 @name「星海音乐源」。
     * 改用「脚本开头指纹」比对，最可靠。
     */
    suspend fun hasBuiltin(context: Context): Boolean = withContext(Dispatchers.IO) {
        val script = runCatching {
            context.assets.open("builtin_music_source.js").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return@withContext false
        val marker = script.take(1500)
        all(context).any { it.script.take(1500) == marker }
    }

    suspend fun save(context: Context, source: MusicSource) {
        context.sourceStore.edit { prefs ->
            val sources = decode(prefs[sourcesKey].orEmpty()).toMutableList()
            val index = sources.indexOfFirst { it.id == source.id }
            if (index < 0) sources.add(source) else sources[index] = source
            prefs[sourcesKey] = encode(sources)
        }
    }

    suspend fun remove(context: Context, id: String) {
        context.sourceStore.edit { prefs ->
            prefs[sourcesKey] = encode(decode(prefs[sourcesKey].orEmpty()).filterNot { it.id == id })
        }
    }

    private fun decode(value: String): List<MusicSource> = runCatching {
        val array = JSONArray(value)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            MusicSource(
                id = item.getString("id"),
                name = item.getString("name"),
                type = item.optString("type", "music"),
                platforms = item.optJSONObject("platforms").toPlatformMap(),
                script = item.getString("script"),
                enabled = item.optBoolean("enabled", true),
                description = item.optString("description", ""),
                version = item.optString("version", ""),
                author = item.optString("author", ""),
                qualitys = item.optJSONObject("qualitys")?.let { q ->
                    buildMap {
                        q.keys().forEach { k ->
                            val arr = q.optJSONArray(k) ?: return@forEach
                            put(k, (0 until arr.length()).map { arr.optString(it) })
                        }
                    }
                }.orEmpty()
            )
        }
    }.getOrDefault(emptyList())

    private fun encode(sources: List<MusicSource>) = JSONArray().apply {
        sources.forEach { source ->
            put(JSONObject().apply {
                put("id", source.id); put("name", source.name); put("type", source.type)
                put("platforms", source.platforms.toJson())
                put("script", source.script); put("enabled", source.enabled)
                put("description", source.description)
                put("version", source.version)
                put("author", source.author)
                put("qualitys", JSONObject().apply {
                    source.qualitys.forEach { (k, v) ->
                        put(k, org.json.JSONArray(v))
                    }
                })
            })
        }
    }.toString()

    private fun Map<String, List<String>>.toJson() = JSONObject().apply {
        forEach { (key, actions) -> put(key, JSONArray(actions)) }
    }
}

/**
 * 把洛雪 `sources` 对象转成 平台 key -> action 列表。
 *
 * 洛雪标准结构是每个平台一个对象：
 * `{ "wy": { name, type, actions: ["musicUrl","lyric"], qualitys: [...] }, ... }`
 * 这里同时兼容 `{ "wy": ["musicUrl"] }` 这种简写。
 */
fun JSONObject?.toPlatformMap(): Map<String, List<String>> = this?.let { obj ->
    buildMap {
        obj.keys().forEach { key ->
            val platform = obj.optJSONObject(key)
            val actions = platform?.optJSONArray("actions")
                ?: platform?.optJSONArray("action")
                ?: obj.optJSONArray(key)
                ?: return@forEach
            put(key, (0 until actions.length()).map { actions.optString(it) })
        }
    }
}.orEmpty()

/**
 * 从 inited 载荷解析各平台支持的音质。
 *
 * 载荷形如：
 * ```json
 * { "sources": { "wy": { "name": "...", "actions": [...],
 *                        "qualitys": ["24bit","flac","320k","128k"] } } }
 * ```
 */
fun JSONObject?.toQualityMap(): Map<String, List<String>> = this?.let { obj ->
    buildMap {
        obj.keys().forEach { key ->
            val platform = obj.optJSONObject(key) ?: return@forEach
            val arr = platform.optJSONArray("qualitys") ?: return@forEach
            val list = (0 until arr.length()).map { arr.optString(it) }
                .filter { it.isNotBlank() }
            if (list.isNotEmpty()) put(key, list)
        }
    }
}.orEmpty()

/** 已声明的平台 key 列表（用于日志）。 */
fun JSONObject?.declaredPlatformKeys(): String =
    toPlatformMap().keys.joinToString(",").ifBlank { "无" }

/** 该 inited 载荷是否真的声明了音源。 */
fun JSONObject?.declaresSources(): Boolean = toPlatformMap().isNotEmpty()

/** 无界面 WebView 中的洛雪兼容运行时。 */
class LxWebRuntime(
    val webView: WebView,
    private val onInitialized: (JSONObject) -> Unit,
    private val onResult: (JSONObject) -> Unit,
    private val onError: (String) -> Unit
) {
    @Volatile
    var loadedSourceId: String? = null
        private set

    private val diagnostics = java.util.Collections.synchronizedList(mutableListOf<String>())

    // 注意：不能使用 webView.post()。未挂载到窗口的 View 会把 post 的任务缓存起来，
    // 直到 attach 才执行，导致 JS 回调永远到不了原生侧。
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * 空闲 30 秒后暂停 WebView 的 JS 定时器。
     *
     * 音源脚本里普遍有 setInterval（心跳/缓存清理/更新检查），只要 WebView 活着就会
     * 周期性唤醒 CPU —— 这是常驻的耗电源。WebView.onPause() 会暂停 JS 定时器与渲染，
     * onResume() 再恢复，请求前恢复、空闲后暂停，既不影响解析又能把功耗压下去。
     */
    private val idlePauseRunnable = Runnable {
        runCatching { webView.onPause() }
    }

    @Volatile
    private var pageReady = false

    private var pendingSource: MusicSource? = null

    init {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = false
        webView.settings.allowFileAccess = false

        // ★ 把 WebView 里的 JS 日志/报错转发到 logcat。
        //   没有这一步，脚本语法错误（例如老 WebView 不支持可选链）会完全静默：
        //   原生侧只看到「等 inited 超时」，永远不知道脚本死在哪一行。
        webView.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onConsoleMessage(msg: android.webkit.ConsoleMessage): Boolean {
                val text = "[JS] ${msg.message()} @${msg.sourceId()}:${msg.lineNumber()}"
                android.util.Log.i("LxWebJs", text)
                note(text)
                return true
            }

            override fun onJsTimeout(): Boolean {
                android.util.Log.w("LxWebJs", "onJsTimeout")
                return false
            }
        }
        webView.webViewClient = object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                pageReady = true
                note("page-finished")
                pendingSource?.let { runSource(it) }
            }

            override fun onReceivedError(
                view: WebView,
                request: android.webkit.WebResourceRequest,
                error: android.webkit.WebResourceError
            ) {
                // WebResourceError.getDescription() 是 API 23 才有的方法。
                // 低版本直接调用会抛 NoSuchMethodError，导致 WebView 出错时反而崩掉。
                note(
                    "page-error: " + if (android.os.Build.VERSION.SDK_INT >=
                        android.os.Build.VERSION_CODES.M
                    ) error.description else "(低版本无描述)"
                )
            }
        }
        webView.addJavascriptInterface(Bridge(), "AndroidBridge")
        webView.loadDataWithBaseURL(
            "https://music-source.local/",
            "<html><meta name='viewport' content='width=device-width'><body><script>$bootstrap</script></body></html>",
            "text/html", "UTF-8", null
        )
    }

    fun load(source: MusicSource) {
        loadedSourceId = source.id
        pendingSource = source
        if (pageReady) runSource(source)
    }

    fun request(action: String, source: String, info: JSONObject) {
        // 请求前恢复 JS 定时器，并取消待执行的暂停
        mainHandler.removeCallbacks(idlePauseRunnable)
        runCatching { webView.onResume() }
        webView.evaluateJavascript(
            "window.__lxRequest(${JSONObject.quote(action)},${JSONObject.quote(source)},$info)", null
        )
    }

    fun diagnosticsSummary(): String = synchronized(diagnostics) {
        if (diagnostics.isEmpty()) "无诊断信息（注入脚本可能未执行）" else diagnostics.joinToString(" > ")
    }

    private fun note(message: String) {
        synchronized(diagnostics) {
            if (diagnostics.size < 30) diagnostics.add(message)
        }
    }

    /** 解析结束后若无新请求，30 秒后暂停 JS 定时器 */
    private fun scheduleIdlePause() {
        mainHandler.removeCallbacks(idlePauseRunnable)
        mainHandler.postDelayed(idlePauseRunnable, 30_000L)
    }

    /** 彻底释放（删除音源/退出时调用），停止一切后台唤醒 */
    fun release() {
        mainHandler.removeCallbacks(idlePauseRunnable)
        runCatching { webView.stopLoading() }
        runCatching { webView.onPause() }
    }

    private fun runSource(source: MusicSource) {
        note("run-script:${source.name}")
        val wrapped = "window.__lxReset();\n${source.script}\n//# sourceURL=${source.id}.js"
        webView.evaluateJavascript("window.__lxRun(${JSONObject.quote(wrapped)})", null)
    }

    private inner class Bridge {
        @JavascriptInterface fun initialized(value: String) {
            // 打印原始载荷：电视上出现「平台=无」时，靠它能直接看出
            // 是脚本没声明 sources，还是 JSON 序列化在老 WebView 上出了问题。
            android.util.Log.i("LxWebJs", "inited 原文: ${value.take(500)}")
            note("inited")
            mainHandler.post { runCatching { onInitialized(JSONObject(value)) } }
        }

        @JavascriptInterface fun result(value: String) {
            mainHandler.post { runCatching { onResult(JSONObject(value)) } }
            scheduleIdlePause()
        }

        @JavascriptInterface fun failed(value: String) {
            note("js-error: $value".take(160))
            mainHandler.post { onError(value) }
            scheduleIdlePause()
        }

        @JavascriptInterface fun diag(value: String) {
            note(value.take(160))
            if (value == "bootstrap-ok") pageReady = true
        }

        @JavascriptInterface fun http(id: String, request: String) {
            val payload = JSONObject(request)
            networkExecutor.execute {
                runCatching { performHttp(payload) }
                    .onSuccess { response -> mainHandler.post {
                        webView.evaluateJavascript("window.__lxHttpDone(${JSONObject.quote(id)},${JSONObject.quote(response)})", null)
                    } }
                    .onFailure { error -> mainHandler.post {
                        webView.evaluateJavascript("window.__lxHttpFail(${JSONObject.quote(id)},${JSONObject.quote(error.message ?: "Request failed")})", null)
                    } }
            }
        }
    }

    private fun performHttp(request: JSONObject): String {
        val url = URL(request.getString("url"))
        require(url.protocol == "https" || url.protocol == "http") { "仅允许 HTTP/HTTPS 请求" }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = request.optString("method", "GET").uppercase()
            connectTimeout = request.optInt("timeout", 15000).coerceIn(1000, 60000)
            readTimeout = connectTimeout
            request.optJSONObject("headers")?.let { headers ->
                headers.keys().forEach { key -> setRequestProperty(key, headers.optString(key)) }
            }
        }
        if (request.has("body") && request.optString("method", "GET").uppercase() != "GET") {
            connection.doOutput = true
            if (request.opt("body") is JSONObject) connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(request.get("body").toString().toByteArray()) }
        }
        val status = connection.responseCode
        val body = (if (status >= 400) connection.errorStream else connection.inputStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        return JSONObject().put("statusCode", status).put("headers", JSONObject()).put("body", body).toString()
    }

    companion object {
        private val networkExecutor = Executors.newCachedThreadPool()
        private val bootstrap = """
            // ★ globalThis 是 Chrome 71+ 才有的全局对象。
            //   电视盒子的 WebView 往往只有 Chrome 66，直接引用会抛
            //   "globalThis is not defined"，导致 __lxRun 里那句
            //   Object.assign(globalThis,{lx}) 崩掉、脚本永远不执行
            //   （表现就是「音源列表一直是 0，且没有任何报错」）。
            //   这里补一个 window 兜底，老 WebView 也能跑。
            if (typeof globalThis === 'undefined') { window.globalThis = window; }
            const __handlers=[]; let __pending={}; let __counter=0;
            window.onerror=(m,s,l,c)=>{try{AndroidBridge.diag('jserror: '+m+' @'+l+':'+c);}catch(e){}};
            window.addEventListener('unhandledrejection',(e)=>{try{AndroidBridge.diag('unhandled: '+((e.reason&&e.reason.message)||e.reason));}catch(x){}});
            window.__lxReset=()=>{__handlers.length=0;__pending={};__counter=0;};
            window.__lxHttpDone=(id,v)=>{const p=__pending[id];if(!p)return;delete __pending[id];p(null,JSON.parse(v));};
            window.__lxHttpFail=(id,e)=>{const p=__pending[id];if(!p)return;delete __pending[id];p(new Error(e));};
            const names={request:'request',inited:'inited',updateAlert:'updateAlert'};
            const utils={buffer:{
                from:(v,enc)=>{if(enc==='base64'){const bin=atob(String(v));const a=new Uint8Array(bin.length);for(let i=0;i<bin.length;i++)a[i]=bin.charCodeAt(i);return a;}return new TextEncoder().encode(String(v));},
                bufToString:(buf,enc)=>{const u=new Uint8Array(buf);if(enc==='base64'){let s='';for(let i=0;i<u.length;i++)s+=String.fromCharCode(u[i]);return btoa(s);}return new TextDecoder('utf-8').decode(u);}
            }};
            const lx={EVENT_NAMES:names,env:{},utils:utils,on:(e,fn)=>__handlers.push([e,fn]),send:(e,v)=>{if(e===names.inited)AndroidBridge.initialized(JSON.stringify(v));else if(e===names.updateAlert)AndroidBridge.diag('update-alert');},request:(url,opt,cb)=>{if(typeof opt==='function'){cb=opt;opt={};}const id=String(++__counter);__pending[id]=cb||(()=>{});AndroidBridge.http(id,JSON.stringify({url,...(opt||{})}));}};
            window.__lxRun=(code)=>{try{(new Function('globalThis',code))(Object.assign(globalThis,{lx}));AndroidBridge.diag('script-ran');}catch(e){AndroidBridge.failed(String(e.stack||e));}};
            window.__lxRequest=(action,source,info)=>{let h=__handlers.find(x=>x[0]===names.request);if(!h){AndroidBridge.failed('音源未注册 request handler');return;}Promise.resolve().then(()=>h[1]({action,source,info})).then(v=>AndroidBridge.result(JSON.stringify({action,source,value:v}))).catch(e=>AndroidBridge.failed(String(e.message||e)));};
            try{AndroidBridge.diag('bootstrap-ok');}catch(e){}
        """.trimIndent()
    }
}

/** 从脚本内容推断一个初始音源（名称取自文件头 @name）。 */
fun importedSource(script: String): MusicSource {
    fun meta(key: String): String =
        Regex("@$key\\s+([^\\r\\n*]+)").find(script)?.groupValues?.get(1)?.trim().orEmpty()

    val name = meta("name").ifBlank {
        Regex("name\\s*:\\s*['\"]([^'\"]+)").find(script)?.groupValues?.get(1) ?: "自定义音源"
    }
    return MusicSource(
        id = UUID.randomUUID().toString(),
        name = name,
        type = "music",
        platforms = emptyMap(),
        script = script,
        // 头部元信息：列表里展示简介 / 版本 / 作者
        description = meta("description"),
        version = meta("version"),
        author = meta("author"),
    )
}
