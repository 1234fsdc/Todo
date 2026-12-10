package com.wxtodo.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Todo(
    val id: String,
    val title: String,
    val completed: Boolean = false,
    val isPinned: Boolean = false,
    val pinnedTime: Long = 0L,
    val createTime: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val category: String = ALL,
    /** 最后修改时间。增量同步与冲突判定都靠它 */
    val updatedAt: Long = createTime,
    /** 软删除标记。非 null 即已删；保留墓碑，否则另一台设备分不清「被删」和「还没同步」 */
    val deletedAt: Long? = null,
) {
    fun toJson() = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("completed", completed)
        put("isPinned", isPinned)
        put("pinnedTime", pinnedTime)
        put("createTime", createTime)
        put("dueDate", dueDate ?: JSONObject.NULL)
        put("category", category)
        put("updatedAt", updatedAt)
        put("deletedAt", deletedAt ?: JSONObject.NULL)
    }

    companion object {
        // 原小程序里「全部」既作分类名又作「不过滤」的哨兵值，保持一致
        const val ALL = "全部"

        fun fromJson(o: JSONObject) = Todo(
            id = o.optString("id"),
            title = o.optString("title"),
            completed = o.optBoolean("completed"),
            isPinned = o.optBoolean("isPinned"),
            pinnedTime = o.optLong("pinnedTime"),
            createTime = o.optLong("createTime"),
            dueDate = if (o.isNull("dueDate")) null else o.optLong("dueDate"),
            category = o.optString("category", ALL),
            // 老数据没有这两个字段：updatedAt 退回 createTime，deletedAt 为空
            updatedAt = o.optLong("updatedAt", o.optLong("createTime")),
            deletedAt = if (o.isNull("deletedAt")) null else o.optLong("deletedAt"),
        )
    }
}

data class HistoryItem(val id: Long, val title: String, val category: String, val time: String)

data class Stats(val total: Int, val completed: Int, val pending: Int)

data class AnalysisCache(val sig: String, val text: String)

/**
 * 本地持久化。原小程序的 wx.setStorageSync 全量读写语义集中在这里，
 * 换到 SharedPreferences 后仍然整表读写 —— 待办量级在千条以内，够用。
 */
class Store(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("todo_store", Context.MODE_PRIVATE)

    // ---------- 整表 JSON 读写 ----------
    // 原本六处读/写各写一遍，收成这四个函数；解析失败一律退回默认值，不抛给 UI。

    private inline fun <T> readArray(key: String, parse: (JSONObject) -> T): List<T> =
        runCatching {
            val raw = sp.getString(key, null) ?: return emptyList()
            val arr = JSONArray(raw)
            // 单条坏数据只跳过它自己，不让整表读失败 —— 否则下一次写会把整表覆盖成空
            (0 until arr.length()).mapNotNull { i ->
                runCatching { parse(arr.getJSONObject(i)) }.getOrNull()
            }
        }.getOrElse { emptyList() }

    private inline fun <T> writeArray(key: String, list: List<T>, toJson: (T) -> JSONObject) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    private fun readStrings(key: String, default: List<String>): List<String> = runCatching {
        val raw = sp.getString(key, null) ?: return default
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }.ifEmpty { default }
    }.getOrElse { default }

    // ---------- 待办 ----------
    // 读改写一律走 allTodos()，只有对外展示用 todos()。
    // 用 todos() 去读写会把墓碑行丢掉，服务端就永远收不到删除。

    /** 全量，含已软删的墓碑行 —— 同步推送和所有读改写都用它 */
    fun allTodos(): List<Todo> = readArray(K_TODOS) { Todo.fromJson(it) }

    /** 界面上能看到的 */
    fun todos(): List<Todo> = allTodos().filter { it.deletedAt == null }

    fun saveTodos(list: List<Todo>) = writeArray(K_TODOS, list) { it.toJson() }

    fun addTodo(title: String, category: String): Todo {
        val now = System.currentTimeMillis()
        val todo = Todo(
            id = newId(), title = title, category = category,
            createTime = now, updatedAt = now,
        )
        saveTodos(listOf(todo) + allTodos())
        return todo
    }

    fun updateTodo(id: String, block: (Todo) -> Todo): Todo? {
        val list = allTodos().toMutableList()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        val updated = block(list[i]).copy(updatedAt = System.currentTimeMillis())
        list[i] = updated
        saveTodos(list)
        return updated
    }

    fun toggleComplete(id: String) = updateTodo(id) { it.copy(completed = !it.completed) }

    fun togglePin(id: String) = updateTodo(id) {
        val pinned = !it.isPinned
        it.copy(isPinned = pinned, pinnedTime = if (pinned) System.currentTimeMillis() else 0L)
    }

    /** 软删除：只打墓碑，行留着，好让服务端和别的设备知道它被删了 */
    fun deleteTodo(id: String) = updateTodo(id) { it.copy(deletedAt = System.currentTimeMillis()) }

    fun deleteCompleted() {
        val now = System.currentTimeMillis()
        saveTodos(
            allTodos().map {
                if (it.completed && it.deletedAt == null) it.copy(deletedAt = now, updatedAt = now) else it
            }
        )
    }

    /** 服务端来的数据按 updatedAt 覆盖本地；整条覆盖，不做字段级合并 */
    fun merge(remote: List<Todo>): List<Todo> {
        val byId = allTodos().associateBy { it.id }.toMutableMap()
        for (r in remote) {
            val local = byId[r.id]
            if (local == null || r.updatedAt > local.updatedAt) byId[r.id] = r
        }
        val merged = byId.values.toList()
        saveTodos(merged)
        return merged
    }

    // ---------- 同步元数据 ----------

    fun deviceId(): String = sp.getString(K_DEVICE, null)
        ?: ("dev_" + java.util.UUID.randomUUID().toString().take(8))
            .also { sp.edit().putString(K_DEVICE, it).apply() }

    fun lastSync(): Long = sp.getLong(K_LAST_SYNC, 0L)

    fun setLastSync(ts: Long) = sp.edit().putLong(K_LAST_SYNC, ts).apply()

    // ---------- 分类 ----------

    fun categories(): List<String> = readStrings(K_CATEGORIES, DEFAULT_CATEGORIES)

    // ---------- 深色模式 ----------

    // 原小程序 app.js 用 'darkMode'、storage.js 用 'dark_mode'，两个键互不相通；
    // 这里统一成一个，旧数据不迁移（小程序与 APP 不共存）。
    fun darkMode(): Boolean = sp.getBoolean(K_DARK_MODE, false)

    fun setDarkMode(on: Boolean) = sp.edit().putBoolean(K_DARK_MODE, on).apply()

    // ---------- AI 历史 ----------

    fun history(): List<HistoryItem> = readArray(K_HISTORY) {
        HistoryItem(
            id = it.optLong("id"),
            title = it.optString("title"),
            category = it.optString("category"),
            time = it.optString("time"),
        )
    }

    fun saveHistory(list: List<HistoryItem>) =
        writeArray(K_HISTORY, list.take(HISTORY_LIMIT)) {
            JSONObject().apply {
                put("id", it.id); put("title", it.title)
                put("category", it.category); put("time", it.time)
            }
        }

    // ---------- 分析缓存 ----------

    fun analysisCache(): AnalysisCache? = runCatching {
        val raw = sp.getString(K_ANALYSIS, null) ?: return null
        val o = JSONObject(raw)
        AnalysisCache(o.optString("sig"), o.optString("text"))
    }.getOrNull()

    fun saveAnalysisCache(c: AnalysisCache) {
        sp.edit().putString(K_ANALYSIS, JSONObject().apply { put("sig", c.sig); put("text", c.text) }.toString())
            .apply()
    }

    private fun newId() = "id_${System.currentTimeMillis()}_${(0..999999).random()}"

    companion object {
        private const val K_TODOS = "todos_data"
        private const val K_CATEGORIES = "note_categories"
        private const val K_DARK_MODE = "dark_mode"
        private const val K_HISTORY = "ai_write_history"
        private const val K_ANALYSIS = "ai_analysis_cache"
        private const val K_DEVICE = "sync_device_id"
        private const val K_LAST_SYNC = "sync_last_at"
        const val HISTORY_LIMIT = 20

        /** 列表展示上限（原版只显示最新 10 条，但存 20） */
        const val HISTORY_VISIBLE = 10

        val DEFAULT_CATEGORIES = listOf(Todo.ALL, "工作", "生活", "学习")

        /** 可选分类，不含「全部」哨兵。AI 生成结果只能落到这几个。 */
        val SELECTABLE_CATEGORIES = DEFAULT_CATEGORIES.filter { it != Todo.ALL }

        /** 置顶未完成 > 未完成 > 已完成，同级按创建时间倒序（与原 storage.js 一致） */
        fun sortTodos(list: List<Todo>): List<Todo> = list.sortedWith(
            compareByDescending<Todo> {
                when {
                    it.isPinned && !it.completed -> 2
                    !it.completed -> 1
                    else -> 0
                }
            }.thenByDescending { it.createTime }
        )

        /** 原 ai-write/index.js formatTime：MM-dd HH:mm */
        fun formatHistoryTime(timestamp: Long): String =
            java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date(timestamp))
    }
}
