/**
 * 文件职责：协调 Room 消息数据与 DeepSeek 流式 API。
 *
 * 附件文件先由 AttachmentRepository 保存到应用私有目录，
 * 本仓库只提交附件元数据和消息关联，避免在 Room 事务里复制大文件。
 */

package com.dsh.deepseek.rebu.data.chat

import com.dsh.deepseek.rebu.data.local.AttachmentEntity
import com.dsh.deepseek.rebu.data.local.ChatDao
import com.dsh.deepseek.rebu.data.local.MessageAttachmentEntity
import com.dsh.deepseek.rebu.data.local.MessageEntity
import com.dsh.deepseek.rebu.data.network.ChatStreamUpdate
import com.dsh.deepseek.rebu.data.network.DeepSeekClient
import com.dsh.deepseek.rebu.data.network.DeepSeekMessage
import com.dsh.deepseek.rebu.data.network.RemoteAttachment
import com.dsh.deepseek.rebu.feature.chat.ChatMessage
import com.dsh.deepseek.rebu.feature.chat.LocalAttachment
import com.dsh.deepseek.rebu.feature.chat.MessageAuthor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/* ========================================================================== */
/* §1 仓库入口                                                                */
/* ========================================================================== */

class ChatRepository(
    private val chatDao: ChatDao,
    private val deepSeekClient: DeepSeekClient,
) {

    val messages: Flow<List<ChatMessage>> = chatDao
        .observeMessagesWithAttachments()
        .map { rows ->
            rows.map { row ->
                ChatMessage(
                    id = row.message.id,
                    author = row.message.author.toAuthor(),
                    text = row.message.text,
                    attachments = row.attachments.map { attachment ->
                        attachment.toModel()
                    },
                )
            }
        }

    /**
     * 先把用户消息图原子提交到 Room，再开始网络请求。
     * 网络中断不会回滚用户消息和附件关系。
     */
    suspend fun saveUserMessage(message: ChatMessage) {
        val row = MessageEntity(
            id = message.id,
            author = "USER",
            text = message.text,
            createdAt = System.currentTimeMillis(),
        )

        val attachments = message.attachments.map { attachment ->
            attachment.toEntity()
        }

        val links = message.attachments.map { attachment ->
            MessageAttachmentEntity(
                messageId = message.id,
                attachmentId = attachment.id,
            )
        }

        chatDao.saveMessageGraph(row, attachments, links)
    }

    /** 编辑提交单独写入，旧消息版本仍保存在数据库中供后续版本管理。 */
    suspend fun saveEditedMessage(message: ChatMessage) {
        chatDao.removeMessageAttachments(message.id)
        saveUserMessage(message)
    }

    /** Persist a streamed assistant reply so cold starts restore the complete turn. */
    suspend fun saveAssistantMessage(message: ChatMessage) {
        val row = MessageEntity(
            id = message.id,
            author = "ASSISTANT",
            text = message.text,
            createdAt = System.currentTimeMillis(),
        )
        chatDao.saveMessageGraph(row, emptyList(), emptyList())
    }

    /** 开始 SSE 流之前，缺少服务端 id 的附件逐个上传。 */
    suspend fun ensureRemoteFiles(
        attachments: List<LocalAttachment>,
    ): Result<List<LocalAttachment>> {
        return runCatching {
            attachments.map { attachment ->
                if (attachment.remoteFileId != null) {
                    attachment
                } else {
                    uploadAttachment(attachment)
                }
            }.also { uploaded ->
                uploaded.forEach { attachment ->
                    chatDao.saveAttachments(listOf(attachment.toEntity()))
                }
            }
        }
    }

    fun streamReply(messages: List<DeepSeekMessage>): Flow<ChatStreamUpdate> {
        return deepSeekClient.streamChat(messages)
    }

    fun toApiMessages(messages: List<ChatMessage>): List<DeepSeekMessage> {
        return messages.map { message ->
            DeepSeekMessage(
                role = if (message.author == MessageAuthor.USER) "user" else "assistant",
                text = message.text,
                attachments = message.attachments.mapNotNull { attachment ->
                    attachment.remoteFileId?.let { fileId ->
                        RemoteAttachment(fileId, attachment.mimeType)
                    }
                },
            )
        }
    }

    private suspend fun uploadAttachment(
        attachment: LocalAttachment,
    ): LocalAttachment {
        val response = deepSeekClient.uploadAttachment(File(attachment.localPath))
            .getOrThrow()

        return attachment.copy(remoteFileId = response.id)
    }

    private fun String.toAuthor() = when (this) {
        "ASSISTANT" -> MessageAuthor.ASSISTANT
        else -> MessageAuthor.USER
    }

    private fun AttachmentEntity.toModel() = LocalAttachment(
        id = id,
        localPath = localPath,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        remoteFileId = remoteFileId,
    )

    private fun LocalAttachment.toEntity() = AttachmentEntity(
        id = id,
        localPath = localPath,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        remoteFileId = remoteFileId,
        uploadState = if (remoteFileId == null) "LOCAL" else "UPLOADED",
    )
}
