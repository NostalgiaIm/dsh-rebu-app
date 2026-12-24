/**
 * 文件职责：聊天页面状态与用户操作的协调层。
 *
 * 依赖：
 * - AttachmentRepository → 选择文件后复制到应用私有目录
 * - ChatUiState → Compose 页面观察的单向状态
 *
 * 入口：
 * - ChatScreen() 通过事件调用本类的公开方法
 */

package com.dsh.deepseek.rebu.feature.chat

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.deepseek.rebu.data.chat.ChatRepository
import com.dsh.deepseek.rebu.data.local.ChatDatabase
import com.dsh.deepseek.rebu.data.network.DeepSeekClient
import com.dsh.deepseek.rebu.data.settings.ApiKeyStore
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/* ========================================================================== */
/* §1 ViewModel                                                               */
/* ========================================================================== */

class ChatViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val attachmentRepository = AttachmentRepository(application)
    private val apiKeyStore = ApiKeyStore(application)
    private val chatRepository = ChatRepository(
        chatDao = ChatDatabase.getInstance(application).chatDao(),
        deepSeekClient = DeepSeekClient { apiKeyStore.apiKey.value },
    )

    private val mutableState = MutableStateFlow(ChatUiState())

    /** Compose 页面观察的只读状态。 */
    val state: StateFlow<ChatUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            chatRepository.messages.collect { messages ->
                mutableState.update { current -> current.copy(messages = messages) }
            }
        }
    }

    /* ---------------------------------------------------------------------- */
    /* §1.1 输入框                                                             */
    /* ---------------------------------------------------------------------- */

    /** 更新输入文本。 */
    fun updateText(text: String) {
        updateComposer { composer ->
            composer.copy(text = text)
        }
    }

    /** 保存设置页提交的密钥，实际值由 ApiKeyStore 加密落盘。 */
    fun saveApiKey(value: String) {
        viewModelScope.launch {
            apiKeyStore.save(value)
        }
    }

    /** 切换附件面板，展开时显示“×”，收起时显示“+”。 */
    fun togglePicker() {
        updateComposer { composer ->
            composer.copy(pickerExpanded = !composer.pickerExpanded)
        }
    }

    /** 取消编辑并恢复普通输入模式。 */
    fun cancelEditing() {
        updateComposer {
            ComposerState()
        }
    }

    /* ---------------------------------------------------------------------- */
    /* §1.2 附件                                                               */
    /* ---------------------------------------------------------------------- */

    /**
     * 复制 Photo Picker 返回的 Uri。
     *
     * 每个 Uri 会先落到应用私有目录，再进入状态。即使用户连续打开选择器，
     * 后一次选择也不会删除前一次文件。
     */
    fun importAttachments(uris: List<Uri>) {
        if (uris.isEmpty()) {
            return
        }

        viewModelScope.launch {
            val copied = mutableListOf<LocalAttachment>()

            uris.forEach { uri ->
                val attachment = attachmentRepository.copyToPrivateStorage(uri)
                if (attachment != null) {
                    copied += attachment
                }
            }

            updateComposer { composer ->
                composer.copy(
                    attachments = composer.attachments + copied,
                    pickerExpanded = false,
                )
            }
        }
    }

    /** 保存系统相机返回的预览图，并追加到当前输入框。 */
    fun importCameraBitmap(bitmap: Bitmap?) {
        if (bitmap == null) return

        viewModelScope.launch {
            val attachment = attachmentRepository.copyBitmapToPrivateStorage(bitmap)
            if (attachment == null) return@launch

            updateComposer { composer ->
                composer.copy(attachments = composer.attachments + attachment)
            }
        }
    }

    /** 删除输入框中的一个附件。 */
    fun removeAttachment(attachmentId: String) {
        updateComposer { composer ->
            composer.copy(
                attachments = composer.attachments.filterNot { attachment ->
                    attachment.id == attachmentId
                },
            )
        }
    }

    /* ---------------------------------------------------------------------- */
    /* §1.3 消息                                                               */
    /* ---------------------------------------------------------------------- */

    /** 提交新消息或替换正在编辑的消息，然后请求 DeepSeek 流式回复。 */
    fun sendMessage() {
        val current = mutableState.value
        val composer = current.composer

        if (current.isSending) return
        if (composer.text.isBlank() && composer.attachments.isEmpty()) {
            return
        }

        viewModelScope.launch {
            val editedId = (composer.mode as? ComposerMode.Editing)?.messageId
            val message = ChatMessage(
                id = editedId ?: UUID.randomUUID().toString(),
                author = MessageAuthor.USER,
                text = composer.text.trim(),
                attachments = composer.attachments,
            )
            mutableState.update { it.copy(composer = ComposerState(), isSending = true) }

            runCatching {
                if (editedId == null) {
                    chatRepository.saveUserMessage(message)
                } else {
                    chatRepository.saveEditedMessage(message)
                }
                val uploaded = chatRepository.ensureRemoteFiles(message.attachments).getOrThrow()
                val readyMessage = message.copy(attachments = uploaded)
                val history = mutableState.value.messages.map { existing ->
                    if (existing.id == readyMessage.id) readyMessage else existing
                }
                streamAssistantReply(history)
            }.onFailure { error ->
                mutableState.update { it.copy(errorMessage = error.message) }
            }.also {
                mutableState.update { state -> state.copy(isSending = false) }
            }
        }
    }

    private suspend fun streamAssistantReply(history: List<ChatMessage>) {
        val assistantId = UUID.randomUUID().toString()
        var assistantText = ""
        chatRepository.saveAssistantMessage(
            ChatMessage(assistantId, MessageAuthor.ASSISTANT, assistantText),
        )

        chatRepository.streamReply(chatRepository.toApiMessages(history)).collect { update ->
            if (update.textDelta.isNotEmpty()) {
                assistantText += update.textDelta
                chatRepository.saveAssistantMessage(
                    ChatMessage(assistantId, MessageAuthor.ASSISTANT, assistantText),
                )
            }
        }
    }

    /** 进入指定用户消息的编辑状态，并复用底部输入框。 */
    fun beginEditing(message: ChatMessage) {
        if (message.author != MessageAuthor.USER) {
            return
        }

        updateComposer {
            ComposerState(
                text = message.text,
                attachments = message.attachments,
                mode = ComposerMode.Editing(message.id),
            )
        }
    }

    /* ====================================================================== */
    /* §2 私有状态工具                                                         */
    /* ====================================================================== */

    private fun updateComposer(transform: (ComposerState) -> ComposerState) {
        mutableState.value = mutableState.value.copy(
            composer = transform(mutableState.value.composer),
        )
    }
}
