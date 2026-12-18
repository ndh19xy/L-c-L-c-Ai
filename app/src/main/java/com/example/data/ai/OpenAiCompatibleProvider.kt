package com.example.data.ai

import com.example.domain.model.AiProviderType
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

class OpenAiCompatibleProvider(
    private val apiKeyProvider: suspend () -> String,
    private val providerTypeProvider: () -> AiProviderType,
    private val baseUrlProvider: () -> String,
    private val modelNameProvider: () -> String
) : AIProvider {

    override val providerId: String = "openai_compatible"
    override val displayName: String
        get() = providerTypeProvider().labelVi
    override val isOnline: Boolean = true

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override fun generateStreaming(request: AiRequest): Flow<AiStreamEvent> = flow {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            emit(AiStreamEvent.Error("Chưa cấu hình API key cho ${displayName}."))
            return@flow
        }

        val pType = providerTypeProvider()
        if (pType == AiProviderType.ANTHROPIC) {
            streamAnthropic(request, apiKey, ::emit)
            return@flow
        }

        val baseUrl = baseUrlProvider().trim().ifBlank { pType.defaultBaseUrl }.trimEnd('/')
        val endpoint = "$baseUrl/chat/completions"
        val model = modelNameProvider().ifBlank { pType.defaultModel }

        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", request.systemPrompt)
            })
            request.recentHistory.takeLast(10).forEach { msg ->
                if (msg.sender != MessageSender.SYSTEM) {
                    put(JSONObject().apply {
                        put("role", if (msg.sender == MessageSender.USER) "user" else "assistant")
                        put("content", msg.text)
                    })
                }
            }
            if (request.imageBase64Jpeg.isNullOrBlank()) {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", request.userText)
                })
            } else {
                val contentArr = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", request.userText))
                    put(JSONObject().apply {
                        put("type", "image_url")
                        put("image_url", JSONObject().put("url", "data:image/jpeg;base64,${request.imageBase64Jpeg}"))
                    })
                }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", contentArr)
                })
            }
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("stream", true)
            put("temperature", 0.72)
        }

        val startMs = System.currentTimeMillis()
        val httpReq = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .apply {
                if (pType == AiProviderType.OPENROUTER) {
                    addHeader("X-Title", "Lac Lac AI")
                }
            }
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        try {
            client.newCall(httpReq).execute().use { res ->
                if (!res.isSuccessful) {
                    val bodyErr = KeystoreVault.redactSecrets(res.body?.string().orEmpty())
                    emit(AiStreamEvent.Error("Lỗi API HTTP ${res.code}: ${bodyErr.take(120)}"))
                    return@flow
                }
                val body = res.body ?: run {
                    emit(AiStreamEvent.Error("Phản hồi API trống."))
                    return@flow
                }
                val full = StringBuilder()
                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { br ->
                    var line: String?
                    while (br.readLine().also { line = it } != null) {
                        val raw = line?.trim().orEmpty()
                        if (!raw.startsWith("data:")) continue
                        val data = raw.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val delta = parseOpenAiDelta(data)
                        if (delta.isNotEmpty()) {
                            full.append(delta)
                            emit(AiStreamEvent.Token(delta))
                        }
                    }
                }
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val finalOut = full.toString().trim()
                val tps = ((finalOut.length / 4f).coerceAtLeast(1f)) / (elapsed / 1000f)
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
            emit(AiStreamEvent.Error("Lỗi kết nối API: ${KeystoreVault.redactSecrets(e.message ?: "Lỗi mạng")}"))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun streamAnthropic(
        request: AiRequest,
        apiKey: String,
        emitEvent: suspend (AiStreamEvent) -> Unit
    ) {
        val baseUrl = baseUrlProvider().trim().ifBlank { AiProviderType.ANTHROPIC.defaultBaseUrl }.trimEnd('/')
        val model = modelNameProvider().ifBlank { AiProviderType.ANTHROPIC.defaultModel }
        val messages = JSONArray().apply {
            request.recentHistory.takeLast(8).forEach { msg ->
                if (msg.sender != MessageSender.SYSTEM) {
                    put(JSONObject().apply {
                        put("role", if (msg.sender == MessageSender.USER) "user" else "assistant")
                        put("content", msg.text)
                    })
                }
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", request.userText)
            })
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 1024)
            put("system", request.systemPrompt)
            put("messages", messages)
        }
        val startMs = System.currentTimeMillis()
        val req = Request.Builder()
            .url("$baseUrl/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        try {
            client.newCall(req).execute().use { res ->
                val rawBody = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    emitEvent(AiStreamEvent.Error("Anthropic HTTP ${res.code}: ${KeystoreVault.redactSecrets(rawBody.take(120))}"))
                    return
                }
                val root = JSONObject(rawBody)
                val contentArr = root.optJSONArray("content")
                val text = buildString {
                    if (contentArr != null) {
                        for (i in 0 until contentArr.length()) {
                            val item = contentArr.optJSONObject(i) ?: continue
                            if (item.optString("type") == "text") append(item.optString("text"))
                        }
                    }
                }.trim()
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (text.isNotEmpty()) emitEvent(AiStreamEvent.Token(text))
                emitToolCallsIfAny(text) { name, args -> emitEvent(AiStreamEvent.ToolCall(name, args)) }
                val tps = ((text.length / 4f).coerceAtLeast(1f)) / (elapsed / 1000f)
                emitEvent(AiStreamEvent.Completed(text, elapsed, tps, "Online • Anthropic $model"))
            }
        } catch (e: Exception) {
            emitEvent(AiStreamEvent.Error("Lỗi kết nối Anthropic: ${KeystoreVault.redactSecrets(e.message ?: "Lỗi mạng")}"))
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = apiKeyProvider().trim()
            require(apiKey.isNotBlank()) { "Chưa nhập API key." }
            val pType = providerTypeProvider()
            val baseUrl = baseUrlProvider().trim().ifBlank { pType.defaultBaseUrl }.trimEnd('/')
            val req = if (pType == AiProviderType.ANTHROPIC) {
                Request.Builder()
                    .url("$baseUrl/models")
                    .addHeader("x-api-key", apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .get()
                    .build()
            } else {
                Request.Builder()
                    .url("$baseUrl/models")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
            }
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                "Kết nối ${pType.labelVi} thành công."
            }
        }
    }

    private fun parseOpenAiDelta(jsonStr: String): String {
        return try {
            val obj = JSONObject(jsonStr)
            val choices = obj.optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            val delta = choices.getJSONObject(0).optJSONObject("delta") ?: return ""
            delta.optString("content", "")
        } catch (_: Exception) {
            ""
        }
    }
}
