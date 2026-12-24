/**
 * 文件职责：聊天页面的稳定数据模型。
 *
 * 这些类型位于 UI 与数据层之间，避免 Compose 直接依赖 Room Entity，
 * 后续替换本地数据库或增加网络同步时只需要调整映射层。
 */

package com.dsh.deepseek.rebu.feature.chat

/* ========================================================================== */
/* §1 消息模型                                                                */
/* ========================================================================== */

/** 消息发送者。 */
enum class MessageAuthor {
    USER,
    ASSISTANT,
}

/**
 * 聊天消息。
 *
 * @property id 本地稳定标识
 * @property author 消息发送者
 * @property text 消息文本
 * @property attachments 消息引用的本地附件
 */
data class ChatMessage(
    val id: String,
    val author: MessageAuthor,
    val text: String,
    val attachments: List<LocalAttachment> = emptyList(),
)

/**
 * 本地附件。
 *
 * localPath 指向应用私有目录中的永久副本，不保存系统 Photo Picker 的
 * 临时 Uri。这是原项目 Issue #1 的核心修复方向。
 */
data class LocalAttachment(
    val id: String,
    val localPath: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val remoteFileId: String? = null,
)

/* ========================================================================== */
/* §2 Composer 状态                                                           */
/* ========================================================================== */

/** 输入框当前模式。 */
sealed interface ComposerMode {
    data object Normal : ComposerMode

    data class Editing(
        val messageId: String,
    ) : ComposerMode
}

/**
 * 底部输入框完整状态。
 *
 * pickerExpanded 只控制“拍照 / 相册 / 文件”面板，
 * 不与编辑模式混用，避免出现两个输入框或多个关闭按钮。
 */
data class ComposerState(
    val text: String = "",
    val attachments: List<LocalAttachment> = emptyList(),
    val pickerExpanded: Boolean = false,
    val mode: ComposerMode = ComposerMode.Normal,
)

/** 聊天页面状态。 */
data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val composer: ComposerState = ComposerState(),
    val isSending: Boolean = false,
    val errorMessage: String? = null,
)
