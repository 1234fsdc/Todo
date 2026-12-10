package com.wxtodo.app

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 云端同步。地址和设备 token 来自 local.properties → BuildConfig，不进公开仓库。
 *
 * 推送是全量的：待办就几百条，按 id upsert 幂等，省掉上传队列和它的失序问题。
 * shortcut: 全量推送在待办上千条时才成为负担，到那时改成按 updatedAt 增量。
 */
object SyncApi {
    private const val TAG = "TodoSync"
    private const val UA = "Hermes-Todos-Android/1.0"

    /** 没配置就不同步。local.properties 里缺两项时 App 照常离线可用。 */
    val configured: Boolean
        get() = BuildConfig.TODOS_BASE.isNotBlank() && BuildConfig.TODOS_TOKEN.isNotBlank()

    /** @return 成功推上去的条数，失败返回 null */
    suspend fun push(deviceId: String, items: List<Todo>): Int? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        runCatching {
            val body = JSONObject().apply {
                put("deviceId", deviceId)
                put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
            }.toString()

            val res = request("POST", "/todos", body) ?: return@runCatching null
            res.optInt("accepted")
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "push 失败: ${it.message}")
        }.getOrNull()
    }

    /** @return 拉到的待办和服务器时间；失败返回 null */
    suspend fun pull(since: Long): Pair<List<Todo>, Long>? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        runCatching {
            val res = request("GET", "/todos?since=$since", null) ?: return@runCatching null
            val arr = res.optJSONArray("items") ?: JSONArray()
            val items = (0 until arr.length()).mapNotNull { i ->
                runCatching { Todo.fromJson(arr.getJSONObject(i)) }.getOrNull()
            }
            items to res.optLong("serverTime", System.currentTimeMillis())
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "pull 失败: ${it.message}")
        }.getOrNull()
    }

    private fun request(method: String, path: String, body: String?): JSONObject? {
        val conn = (URL(BuildConfig.TODOS_BASE.trimEnd('/') + path).openConnection() as HttpURLConnection)
            .apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("Authorization", "Bearer ${BuildConfig.TODOS_TOKEN}")
                setRequestProperty("User-Agent", UA)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                Log.w(TAG, "$method $path → HTTP $code $text")
                return null
            }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }
}
