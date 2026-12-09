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

    // ---------- 待办 ----------

    fun todos(): List<Todo> = runCatching {
        val raw = sp.getString(K_TODOS, null) ?: return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map { Todo.fromJson(arr.getJSONObject(it)) }
    }.getOrElse { emptyList() }

    fun saveTodos(list: List<Todo>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp.edit().putString(K_TODOS, arr.toString()).apply()
    }

    fun addTodo(title: String, category: String): Todo {
        val todo = Todo(id = newId(), title = title, category = category)
        saveTodos(listOf(todo) + todos())
        return todo
    }

    fun updateTodo(id: String, block: (Todo) -> Todo): Todo? {
        val list = todos().toMutableList()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        val updated = block(list[i])
        list[i] = updated
        saveTodos(list)
        return updated
    }

    fun deleteTodo(id: String) = saveTodos(todos().filterNot { it.id == id })

    fun toggleComplete(id: String) = updateTodo(id) { it.copy(completed = !it.completed) }

    fun togglePin(id: String) = updateTodo(id) {
        val pinned = !it.isPinned
        it.copy(isPinned = pinned, pinnedTime = if (pinned) System.currentTimeMillis() else 0L)
    }

    fun deleteCompleted() = saveTodos(todos().filterNot { it.completed })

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

    fun filterByCategory(category: String): List<Todo> {
        val all = todos()
        val filtered = if (category == Todo.ALL) all else all.filter { it.category == category }
        return sortTodos(filtered)
    }

    fun stats(): Stats {
        val all = todos()
        val done = all.count { it.completed }
        return Stats(total = all.size, completed = done, pending = all.size - done)
    }

    // ---------- 分类 ----------

    fun categories(): List<String> = runCatching {
        val raw = sp.getString(K_CATEGORIES, null) ?: return DEFAULT_CATEGORIES
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }.ifEmpty { DEFAULT_CATEGORIES }
    }.getOrElse { DEFAULT_CATEGORIES }

    fun setCategories(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp.edit().putString(K_CATEGORIES, arr.toString()).apply()
    }

    // ---------- 深色模式 ----------

    // 原小程序 app.js 用 'darkMode'、storage.js 用 'dark_mode'，两个键互不相通；
    // 这里统一成一个，旧数据不迁移（小程序与 APP 不共存）。
    fun darkMode(): Boolean = sp.getBoolean(K_DARK_MODE, false)

    fun setDarkMode(on: Boolean) = sp.edit().putBoolean(K_DARK_MODE, on).apply()

    // ---------- AI 历史 ----------

    fun history(): List<HistoryItem> = runCatching {
        val raw = sp.getString(K_HISTORY, null) ?: return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            HistoryItem(
                id = o.optLong("id"),
                title = o.optString("title"),
                category = o.optString("category"),
                time = o.optString("time"),
            )
        }
    }.getOrElse { emptyList() }

    fun saveHistory(list: List<HistoryItem>) {
        val arr = JSONArray()
        list.take(HISTORY_LIMIT).forEach {
            arr.put(
                JSONObject().apply {
                    put("id", it.id); put("title", it.title)
                    put("category", it.category); put("time", it.time)
                }
            )
        }
        sp.edit().putString(K_HISTORY, arr.toString()).apply()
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
        const val HISTORY_LIMIT = 20
        val DEFAULT_CATEGORIES = listOf(Todo.ALL, "工作", "生活", "学习")

        /** 原 ai-write/index.js formatTime：MM-dd HH:mm */
        fun formatHistoryTime(timestamp: Long): String =
            java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date(timestamp))
    }
}
