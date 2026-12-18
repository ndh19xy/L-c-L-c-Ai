package com.example.data.ai

import com.example.domain.model.MessageSender
import com.example.security.KeystoreVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class GeminiApiProvider(
    private val apiKeyProvider: suspend () -> String,
    private val modelNameProvider: () -> String
) : AIProvider {

    override val providerId: String = "gemini"
    override val displayName: String = "Google Gemini API"
    override val isOnline: Boolean = true

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override fun generateStreaming(request: AiRequest): Flow<AiStreamEvent> = flow {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            emit(AiStreamEvent.Error("Chưa cấu hình Gemini API key. Vui lòng nhập khóa trong mục Bộ não AI."))
            return@flow
        }
        val model = modelNameProvider().ifBlank { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"

        val startMs = System.currentTimeMillis()
        val payload = buildRequestBody(request)
        val httpReq = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        try {
            client.newCall(httpReq).execute().use { response ->
                if (!response.isSuccessful) {
                    val errText = KeystoreVault.redactSecrets(response.body?.string().orEmpty())
                    val msg = when (response.code) {
                        400 -> "Yêu cầu Gemini không hợp lệ (400)."
                        401, 403 -> "Gemini API key không hợp lệ hoặc chưa được cấp quyền (${response.code})."
                        429 -> "Gemini API đang bị giới hạn tần suất (429). Vui lòng thử lại sau."
                        else -> "Lỗi Gemini HTTP ${response.code}: ${errText.take(120)}"
                    }
                    emit(AiStreamEvent.Error(msg))
                    return@flow
                }

                val body = response.body ?: run {
                    emit(AiStreamEvent.Error("Phản hồi Gemini trống."))
                    return@flow
                }

                val full = StringBuilder()
                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                reader.use { br ->
                    var line: String?
                    while (br.readLine().also { line = it } != null) {
                        val raw = line?.trim().orEmpty()
                        if (!raw.startsWith("data:")) continue
                        val jsonStr = raw.removePrefix("data:").trim()
                        if (jsonStr.isBlank() || jsonStr == "[DONE]") continue
                        val chunkText = parseGeminiChunk(jsonStr)
                        if (chunkText.isNotEmpty()) {
                            full.append(chunkText)
                            emit(AiStreamEvent.Token(chunkText))
                        }
                    }
                }

                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val finalOut = full.toString().trim()
                val approxTokens = (finalOut.length / 4f).coerceAtLeast(1f)
                val tps = approxTokens / (elapsed / 1000f)

                emitToolCallsIfAny(finalOut) { name, args ->
                    emit(AiStreamEvent.ToolCall(name, args))
                }
                emit(
                    AiStreamEvent.Completed(
                        fullText = finalOut,
                        latencyMs = elapsed,
                        tokensPerSec = tps,
                        engineLabel = "Online • $model"
                    )
                )
            }
        } catch (e: Exception) {
            emit(AiStreamEvent.Error("Không thể kết nối Gemini: ${KeystoreVault.redactSecrets(e.message ?: "Lỗi mạng")}"))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = apiKeyProvider().trim()
            require(apiKey.isNotBlank()) { "Chưa có Gemini API key." }
            val model = modelNameProvider().ifBlank { "gemini-2.5-flash" }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model"
            val req = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code} khi kiểm tra mô hình $model")
                "Kết nối Gemini thành công ($model)."
            }
        }
    }

    private fun buildRequestBody(req: AiRequest): JSONObject {
        val contents = JSONArray()
        req.recentHistory.takeLast(10).forEach { msg ->
            if (msg.sender == MessageSender.SYSTEM) return@forEach
            val role = if (msg.sender == MessageSender.USER) "user" else "model"
            contents.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                }
            )
        }

        val currentParts = JSONArray().put(JSONObject().put("text", req.userText))
        if (!req.imageBase64Jpeg.isNullOrBlank()) {
            currentParts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", req.imageBase64Jpeg)
                    }
                )
            )
        }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", currentParts)
            }
        )

        return JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", req.systemPrompt)))
            )
            put("contents", contents)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.75)
                    put("maxOutputTokens", 1024)
                }
            )
        }
    }

    private fun parseGeminiChunk(jsonStr: String): String {
        return try {
            val root = JSONObject(jsonStr)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val t = parts.getJSONObject(i).optString("text", "")
                sb.append(t)
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }
}

internal suspend fun emitToolCallsIfAny(text: String, onFound: suspend (String, String) -> Unit) {
    val regex = Regex("\\[\\[TOOL:([a-zA-Z0-9_]+)\\|(\\{.*?\\})\\]\\]")
    regex.findAll(text).forEach { match ->
        onFound(match.groupValues[1], match.groupValues[2])
    }
}
