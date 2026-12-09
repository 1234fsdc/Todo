package com.wxtodo.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

/** 对应原小程序 textarea 的 maxlength="2000" */
private const val PROMPT_MAX = 2000

/** AI 生成页的一组状态：这几个字段总是一起变，捆成一个类型，避免漏改其中一个 */
data class GenerationState(
    val prompt: String = "",
    val isGenerating: Boolean = false,
    val title: String = "",
    val category: String = Todo.ALL,
    val showResult: Boolean = false,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    // ---------- 共享状态 ----------
    var todos by mutableStateOf<List<Todo>>(emptyList())
        private set
    var categories by mutableStateOf(Store.DEFAULT_CATEGORIES)
        private set
    var darkMode by mutableStateOf(false)
        private set

    /** 由 todos 推导，不另存一份 —— 否则 refresh 要读两遍磁盘，两份状态还可能对不上 */
    val stats: Stats
        get() {
            val done = todos.count { it.completed }
            return Stats(total = todos.size, completed = done, pending = todos.size - done)
        }

    // 待办页
    var currentCategory by mutableStateOf(Todo.ALL)
        private set

    // AI 页
    var history by mutableStateOf<List<HistoryItem>>(emptyList())
        private set
    var analysisText by mutableStateOf("")
        private set
    var analysisLoading by mutableStateOf(false)
        private set

    /** 上一次分析结果对应的待办指纹，用于判断是否需要重新请求 */
    private var loadedSig: String? = null

    var gen by mutableStateOf(GenerationState())
        private set
    var showHistory by mutableStateOf(false)
        private set

    /** 一次性提示，UI 消费后调用 clearMessage() */
    var message by mutableStateOf<String?>(null)
        private set

    init {
        refresh()
        darkMode = store.darkMode()
        categories = store.categories()
        history = store.history()
    }

    fun clearMessage() {
        message = null
    }

    private fun snack(text: String) {
        message = text
    }

    fun refresh() {
        todos = store.todos()
    }

    fun visibleTodos(): List<Todo> {
        val filtered = if (currentCategory == Todo.ALL) todos
        else todos.filter { it.category == currentCategory }
        return Store.sortTodos(filtered)
    }

    // ---------- 待办操作 ----------

    fun selectCategory(category: String) {
        currentCategory = category
    }

    fun addTodo(title: String, category: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            snack("请输入待办内容")
            return
        }
        store.addTodo(trimmed, category)
        refresh()
        snack("添加成功")
    }

    fun toggleComplete(id: String) {
        store.toggleComplete(id)
        refresh()
    }

    fun togglePin(id: String) {
        store.togglePin(id)
        refresh()
    }

    fun deleteTodo(id: String) {
        store.deleteTodo(id)
        refresh()
        snack("删除成功")
    }

    fun deleteCompleted() {
        val done = todos.count { it.completed }
        if (done == 0) {
            snack("暂无已完成的待办")
            return
        }
        store.deleteCompleted()
        refresh()
        snack("已清除")
    }

    fun toggleDarkMode() {
        darkMode = !darkMode
        store.setDarkMode(darkMode)
    }

    // ---------- AI 生成 ----------

    fun onPromptChange(value: String) {
        gen = gen.copy(prompt = value.take(PROMPT_MAX))
    }

    /** 复制成功提示（原小程序 copyResult 的 wx.showToast） */
    fun copied() {
        snack("已复制到剪贴板")
    }

    fun generate() {
        if (gen.isGenerating) return
        val current = gen
        if (current.prompt.isBlank()) {
            snack("请先描述你的需求")
            return
        }
        gen = current.copy(isGenerating = true)
        viewModelScope.launch {
            try {
                val (title, category) = AiApi.generateTodo(current.prompt)
                gen = gen.copy(
                    title = title,
                    category = category,
                    showResult = true,
                    isGenerating = false,
                )
                addToHistory(title, category)
            } catch (e: Exception) {
                gen = gen.copy(isGenerating = false)
                snack(e.message ?: "生成失败，请重试")
            }
        }
    }

    fun onGeneratedTitleChange(value: String) {
        gen = gen.copy(title = value)
    }

    fun selectGeneratedCategory(category: String) {
        gen = gen.copy(category = category)
    }

    /** @return 是否保存成功，调用方据此决定要不要跳回待办页 */
    fun saveResult(): Boolean {
        val current = gen
        if (current.title.isBlank()) {
            snack("标题不能为空")
            return false
        }
        store.addTodo(current.title.trim(), current.category)
        refresh()
        snack("待办保存成功")
        gen = GenerationState()
        return true
    }

    private fun addToHistory(title: String, category: String) {
        val item = HistoryItem(
            id = System.currentTimeMillis(),
            title = title,
            category = category,
            time = Store.formatHistoryTime(System.currentTimeMillis()),
        )
        history = (listOf(item) + history).take(Store.HISTORY_LIMIT)
        store.saveHistory(history)
    }

    fun openHistory() {
        showHistory = true
    }

    fun closeHistory() {
        showHistory = false
    }

    fun useHistory(item: HistoryItem) {
        gen = gen.copy(prompt = "基于历史：${item.title}", showResult = false)
        showHistory = false
    }

    fun clearHistory() {
        history = emptyList()
        store.saveHistory(emptyList())
        snack("已清空")
    }

    // ---------- 轻重缓急分析 ----------

    /** 待办没变就复用上次分析结果，秒开；变了才请求 */
    fun loadAnalysis(force: Boolean = false) {
        if (analysisLoading) return

        val pending = todos.count { !it.completed }
        if (pending == 0) return

        val sig = AiApi.analysisSig(todos)
        if (!force) {
            // 同一批待办已有结果就不再打接口，避免每次切页重试
            if (loadedSig == sig && analysisText.isNotEmpty()) return
            val cached = store.analysisCache()
            if (cached != null && cached.sig == sig && cached.text.isNotEmpty()) {
                analysisText = cached.text
                loadedSig = sig
                return
            }
        }

        analysisLoading = true
        viewModelScope.launch {
            try {
                val text = AiApi.todoRecommendation(todos)
                store.saveAnalysisCache(AnalysisCache(sig, text))
                analysisText = text
                // 只有成功才记指纹，失败后仍能回退到磁盘缓存或重试
                loadedSig = sig
            } catch (e: Exception) {
                analysisText = "分析失败：" + (e.message ?: "网络异常")
                loadedSig = null
            } finally {
                analysisLoading = false
                // 分析期间待办变了，补一次
                if (AiApi.analysisSig(todos) != sig) loadAnalysis()
            }
        }
    }

    fun reanalyze() {
        if (todos.none { !it.completed }) {
            snack("暂无待办事项")
            return
        }
        loadAnalysis(force = true)
    }
}
