/**
 * 文件职责：访问 DeepSeek Anthropic 兼容 Files 与 Messages API。
 *
 * 依赖：
 * - ApiKeyStore → 加密保存的用户密钥
 * - OkHttp → multipart 上传与 SSE 流读取
 *
 * 入口：
 * - ChatRepository 调用 uploadAttachment() 和 streamChat()
 */

package com.dsh.deepseek.rebu.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/* ========================================================================== */
/* §1 API 数据模型                                                            */
/* ========================================================================== */

data class DeepSeekMessage(
    val role: String,
    val text: String,
    val attachments: List<RemoteAttachment> = emptyList(),
)

data class RemoteAttachment(
    val fileId: String,
    val mimeType: String,
)

data class UploadedFile(
    val id: String,
)

data class ChatStreamUpdate(
    val textDelta: String = "",
    val finished: Boolean = false,
)

/* ========================================================================== */
/* §2 HTTP 客户端                                                             */
/* ========================================================================== */

class DeepSeekClient(
    private val apiKeyProvider: suspend () -> String?,
) {

    private val httpClient = OkHttpClient.Builder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    /** 把附件上传到 Files API，图片不传 purpose，文档按类型选择解析策略。 */
    suspend fun uploadAttachment(file: File): Result<UploadedFile> {
        return runCatching {
            withContext(Dispatchers.IO) {
                val apiKey = requireApiKey()
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .apply {
                        val layoutExtensions = setOf("pdf", "doc", "docx", "ppt", "pptx")
                        if (!file.extension.equals("png", true)
                            && !file.extension.equals("jpg", true)
                            && !file.extension.equals("jpeg", true)
                        ) {
                            val purpose = if (file.extension.lowercase() in layoutExtensions) {
                                "rich_layout_recognition"
                            } else {
                                "user_data"
                            }
                            addFormDataPart("purpose", purpose)
                        }
                    }
                    .addFormDataPart("file", file.name, file.asRequestBody())
                    .build()
                val request = Request.Builder()
                    .url("https://api.deepseek.com/anthropic/v1/files")
                    .header("x-api-key", apiKey)
                    .header("anthropic-beta", "files-api-2025-04-14")
                    .post(requestBody)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    check(response.isSuccessful) { readApiError(body, response.code) }
                    UploadedFile(JSONObject(body).getString("id"))
                }
            }
        }
    }

    /** 发送 Anthropic 格式消息并逐帧读取 text_delta，message_stop 后结束。 */
    fun streamChat(messages: List<DeepSeekMessage>): Flow<ChatStreamUpdate> = flow {
        val apiKey = requireApiKey()
        val requestBody = createMessageBody(messages)
        val request = Request.Builder()
            .url("https://api.deepseek.com/anthropic/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-beta", "files-api-2025-04-14")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val source = response.body?.source()
                ?: error("DeepSeek 返回了空响应")
            check(response.isSuccessful) {
                readApiError(source.readUtf8(), response.code)
            }

            var eventName = ""
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.startsWith("event:")) {
                    eventName = line.removePrefix("event:").trim()
                }
                if (!line.startsWith("data:")) continue

                val data = line.removePrefix("data:").trim()
                val event = runCatching { JSONObject(data) }.getOrNull()
                if (event == null) continue

                when (event.optString("type", eventName)) {
                    "content_block_delta" -> {
                        val delta = event.optJSONObject("delta")
                        if (delta?.optString("type") == "text_delta") {
                            emit(ChatStreamUpdate(textDelta = delta.optString("text")))
                        }
                    }
                    "message_stop" -> {
                        emit(ChatStreamUpdate(finished = true))
                        return@flow
                    }
                    "error" -> error(readApiError(data, response.code))
                }
            }
            error("DeepSeek 流在 message_stop 之前中断")
        }
    }.flowOn(Dispatchers.IO)

    /* ---------------------------------------------------------------------- */
    /* §2.1 请求构造                                                           */
    /* ---------------------------------------------------------------------- */

    private suspend fun requireApiKey(): String {
        return apiKeyProvider()?.takeIf(String::isNotBlank)
            ?: error("请先在设置中保存 DeepSeek API Key")
    }

    private fun createMessageBody(messages: List<DeepSeekMessage>): JSONObject {
        val serializedMessages = JSONArray()
        messages.forEach { message ->
            serializedMessages.put(createMessage(message))
        }

        return JSONObject()
            .put("model", "deepseek-flash")
            .put("max_tokens", 8192)
            .put("system", "You are DeepSeek, a helpful AI assistant.")
            .put("messages", serializedMessages)
            .put("thinking", JSONObject().put("type", "enabled"))
            .put("tools", JSONArray())
            .put("safety_check", JSONObject().put("level", "high"))
            .put("stream", true)
    }

    private fun createMessage(message: DeepSeekMessage): JSONObject {
        val content = JSONArray()
        if (message.text.isNotBlank()) {
            content.put(JSONObject().put("type", "text").put("text", message.text))
        }
        message.attachments.forEach { attachment ->
            val blockType = if (attachment.mimeType.startsWith("image/")) {
                "image"
            } else {
                "document"
            }
            val source = JSONObject()
                .put("type", "file")
                .put("file_id", attachment.fileId)
            content.put(JSONObject().put("type", blockType).put("source", source))
        }
        return JSONObject()
            .put("role", message.role)
            .put("content", content)
    }

    private fun readApiError(body: String, status: Int): String {
        val message = runCatching {
            JSONObject(body).getJSONObject("error").getString("message")
        }.getOrNull()
        return message ?: "DeepSeek 请求失败（HTTP $status）"
    }
}
