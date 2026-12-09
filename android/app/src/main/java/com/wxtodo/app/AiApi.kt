package com.wxtodo.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AiException(message: String) : Exception(message)

/**
 * OpenAI 兼容 Chat Completions 客户端，对应原 utils/ai-api.js。
 *
 * 密钥按用户决定硬编码在 APK 内 —— 反编译即可取出，等同公开密钥。
 * 要真正保护，只有一个办法：把调用挪到自己的服务端，APK 里不放密钥。
 */
object AiApi {
    private const val API_KEY = "sk-mnMCYWw3fgTxLcjJguExAFOWz1QwoChSYv5cPsJrYk2LpdyX"
    private const val BASE_URL = "https://apihub.agnes-ai.cn/v1"
    private const val MODEL = "agnes-2.5-flash"

    suspend fun chat(prompt: String, systemPrompt: String = "", maxTokens: Int = 8000): String =
        withContext(Dispatchers.IO) {
            val messages = JSONArray()
            if (systemPrompt.isNotEmpty()) {
                messages.put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
            }
            messages.put(JSONObject().apply { put("role", "user"); put("content", prompt) })

            val body = JSONObject().apply {
                put("model", MODEL)
                put("messages", messages)
                put("max_tokens", maxTokens)
                put("temperature", 0.7)
                put("top_p", 0.9)
            }.toString()

            val conn = (URL("$BASE_URL/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30_000
                readTimeout = 180_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $API_KEY")
            }

            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""

                if (code !in 200..299) {
                    throw AiException(
                        when {
                            code == 403 -> "请求被拦截（403）"
                            code == 404 -> "API 地址不存在"
                            code >= 500 -> "AI 服务器错误，请稍后重试"
                            else -> "API 调用失败（$code）"
                        }
                    )
                }

                val content = runCatching {
                    JSONObject(text).getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").getString("content")
                }.getOrElse { throw AiException("返回格式异常") }

                if (content.isBlank()) throw AiException("AI 未返回内容（思考耗尽额度被截断），请重试")
                content
            } catch (e: AiException) {
                throw e
            } catch (e: Exception) {
                throw AiException("网络请求失败：${e.message ?: "未知错误"}")
            } finally {
                conn.disconnect()
            }
        }

    /** 轻重缓急建议。只分析置顶+最新 30 条，防输出 token 爆炸（与原实现一致）。 */
    suspend fun todoRecommendation(todos: List<Todo>): String {
        val pending = todos.filter { !it.completed }
        if (pending.isEmpty()) return "暂无待办事项，享受当下吧！"

        val ranked = pending.sortedWith(
            compareByDescending<Todo> { if (it.isPinned) 1 else 0 }
                .thenByDescending { it.createTime }
        )
        val shown = ranked.take(30)
        val skipped = pending.size - shown.size

        val listText = shown.mapIndexed { i, t ->
            val pin = if (t.isPinned) " (已置顶)" else ""
            val cat = if (t.category.isNotEmpty() && t.category != Todo.ALL) " [${t.category}]" else ""
            "${i + 1}. ${t.title}$pin$cat"
        }.joinToString("\n")

        val prompt = """
            你是一个任务优先级管理专家。请根据以下待办列表，直接给出轻重缓急建议。

            待办列表：
            $listText

            输出格式（严格按此格式，不要输出JSON，不要用代码块包裹，不要理由不要解释）：
            【{级别}】{任务标题}

            级别只能从这几个词里选：紧急 / 重要 / 一般 / 可延后

            最后给一句简短的整体执行建议（不超过40字）。
        """.trimIndent()

        val maxTokens = minOf(2000, 400 + shown.size * 40)
        val raw = chat(
            prompt,
            "你是一个任务优先级管理专家，擅长帮人合理安排任务顺序和轻重缓急。直接输出文字，不要输出JSON或用代码块包裹。",
            maxTokens
        )
        val cleaned = raw.replace(Regex("```[a-zA-Z]*\\n?"), "").trim()
        val note = if (skipped > 0) {
            "（共 ${pending.size} 条待办，已优先分析置顶和最新的 ${shown.size} 条，其余 $skipped 条多为较早事项）\n\n"
        } else ""
        return note + cleaned.ifEmpty { "(AI 未返回内容，请点重新分析重试)" }
    }

    /** 描述 → 一条待办。对应原 ai-write/index.js generateTodo()。 */
    suspend fun generateTodo(userInput: String): Pair<String, String> {
        val prompt = "根据描述生成待办JSON。描述：$userInput\n\n返回：{\"title\":\"标题\",\"category\":\"工作/生活/学习\"}"
        val response = chat(prompt, "你是待办生成助手。只返回JSON，不要解释。", 300)

        val match = Regex("\\{[\\s\\S]*\\}").find(response)
            ?: throw AiException("解析失败")
        val data = runCatching { JSONObject(match.value) }.getOrElse { throw AiException("解析失败") }

        val title = data.optString("title").ifBlank { "未命名待办" }
        val cat = data.optString("category")
        return title to if (cat in listOf("工作", "生活", "学习")) cat else Todo.ALL
    }

    /** 待办集合指纹，用来判断"待办没变就复用上次分析" */
    fun analysisSig(todos: List<Todo>): String =
        todos.filter { !it.completed }
            .map { it.id + ":" + it.title + if (it.isPinned) "*" else "" }
            .sorted()
            .joinToString("|")
}
