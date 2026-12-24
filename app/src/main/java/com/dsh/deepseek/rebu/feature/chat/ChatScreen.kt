/**
 * 文件职责：绘制原生聊天页面，包括消息列表和底部 Composer。
 *
 * 依赖：
 * - ChatViewModel → 单向状态与用户事件
 * - Photo Picker → 多选图片并返回 Uri
 *
 * 入口：
 * - MainActivity.setContent() → ChatScreen()
 */

package com.dsh.deepseek.rebu.feature.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import java.io.File

/* ========================================================================== */
/* §1 页面入口                                                                */
/* ========================================================================== */

/** 绘制会话页面，并把所有用户事件交给 ViewModel。 */
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    val albumLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        viewModel.importAttachments(uris)
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        viewModel.importAttachments(uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        viewModel.importCameraBitmap(bitmap)
    }

    Scaffold(
        topBar = {
            ChatTopBar(onSettingsClick = { showSettings = true })
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            MessageList(
                messages = state.messages,
                onEditMessage = viewModel::beginEditing,
                modifier = Modifier.weight(1f),
            )

            Composer(
                state = state.composer,
                onTextChange = viewModel::updateText,
                onTogglePicker = viewModel::togglePicker,
                onCancelEditing = viewModel::cancelEditing,
                onRemoveAttachment = viewModel::removeAttachment,
                onAlbumClick = {
                    albumLauncher.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                onFileClick = {
                    fileLauncher.launch("*/*")
                },
                onCameraClick = {
                    cameraLauncher.launch(null)
                },
                onSend = viewModel::sendMessage,
            )
        }
    }

    if (showSettings) {
        ApiKeyDialog(
            onDismiss = { showSettings = false },
            onSave = { value ->
                viewModel.saveApiKey(value)
                showSettings = false
            },
        )
    }
}

/* ========================================================================== */
/* §2 顶部栏                                                                  */
/* ========================================================================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    onSettingsClick: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = "新对话",
                fontWeight = FontWeight.Medium,
            )
        },
        navigationIcon = {
            IconButton(onClick = {}) {
                Text(text = "☰")
            }
        },
        actions = {
            IconButton(onClick = onSettingsClick) {
                Text(text = "+")
            }
        },
    )
}

/** 首次使用时录入 API Key，输入内容只在弹窗内短暂存在。 */
@Composable
private fun ApiKeyDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("DeepSeek API Key") },
        text = {
            TextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = { Text("sk-...") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

/* ========================================================================== */
/* §3 消息列表                                                                */
/* ========================================================================== */

@Composable
private fun MessageList(
    messages: List<ChatMessage>,
    onEditMessage: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (messages.isEmpty()) {
            EmptyConversation()
        }

        messages.forEach { message ->
            MessageBubble(
                message = message,
                onEditMessage = onEditMessage,
            )
        }
    }
}

@Composable
private fun EmptyConversation() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "今天有什么可以帮到你？",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    onEditMessage: (ChatMessage) -> Unit,
) {
    var previewAttachment by remember { mutableStateOf<LocalAttachment?>(null) }
    val isUser = message.author == MessageAuthor.USER
    val alignment = if (isUser) Alignment.End else Alignment.Start
    val bubbleColor = if (isUser) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        Color.Transparent
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(bubbleColor)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        if (isUser) {
                            onEditMessage(message)
                        }
                    },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AttachmentStrip(
                attachments = message.attachments,
                onPreview = { previewAttachment = it },
            )

            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }

    previewAttachment?.let { attachment ->
        FullscreenImageDialog(
            attachment = attachment,
            onDismiss = { previewAttachment = null },
        )
    }
}

@Composable
private fun AttachmentStrip(
    attachments: List<LocalAttachment>,
    onPreview: (LocalAttachment) -> Unit,
) {
    if (attachments.isEmpty()) {
        return
    }

    val compact = attachments.size > 1
    val size = if (compact) 78.dp else 260.dp

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.forEach { attachment ->
            AsyncImage(
                model = File(attachment.localPath),
                contentDescription = attachment.displayName,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(if (compact) 14.dp else 22.dp))
                    .clickable { onPreview(attachment) },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/* ========================================================================== */
/* §4 底部 Composer                                                           */
/* ========================================================================== */

@Composable
private fun Composer(
    state: ComposerState,
    onTextChange: (String) -> Unit,
    onTogglePicker: () -> Unit,
    onCancelEditing: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onAlbumClick: () -> Unit,
    onFileClick: () -> Unit,
    onCameraClick: () -> Unit,
    onSend: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .animateContentSize(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (state.mode is ComposerMode.Editing) {
                EditHeader(onCancelEditing = onCancelEditing)
            }

            AttachmentEditor(
                attachments = state.attachments,
                onRemoveAttachment = onRemoveAttachment,
            )

            TextField(
                value = state.text,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("发消息或按住说话")
                },
                minLines = 1,
                maxLines = 5,
            )

            ComposerActions(
                pickerExpanded = state.pickerExpanded,
                onTogglePicker = onTogglePicker,
                onSend = onSend,
            )

            AnimatedVisibility(
                visible = state.pickerExpanded,
                enter = fadeIn() + slideInVertically { height -> -height / 3 },
                exit = fadeOut() + slideOutVertically { height -> -height / 3 },
            ) {
                PickerActions(
                    onCameraClick = onCameraClick,
                    onAlbumClick = onAlbumClick,
                    onFileClick = onFileClick,
                )
            }
        }
    }
}

@Composable
private fun EditHeader(
    onCancelEditing: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "修改输入",
            style = MaterialTheme.typography.titleMedium,
        )

        IconButton(onClick = onCancelEditing) {
            Text(text = "×")
        }
    }
}

@Composable
private fun AttachmentEditor(
    attachments: List<LocalAttachment>,
    onRemoveAttachment: (String) -> Unit,
) {
    var previewAttachment by remember { mutableStateOf<LocalAttachment?>(null) }
    if (attachments.isEmpty()) {
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.forEach { attachment ->
            Box {
                AsyncImage(
                    model = File(attachment.localPath),
                    contentDescription = attachment.displayName,
                    modifier = Modifier
                        .size(78.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { previewAttachment = attachment },
                    contentScale = ContentScale.Crop,
                )

                IconButton(
                    onClick = {
                        onRemoveAttachment(attachment.id)
                    },
                    modifier = Modifier
                        .size(28.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape,
                        ),
                ) {
                    Text(text = "×")
                }
            }
        }
    }

    previewAttachment?.let { attachment ->
        FullscreenImageDialog(
            attachment = attachment,
            onDismiss = { previewAttachment = null },
        )
    }
}

/** 展示原图，不显示文件名，点击黑色背景即可关闭。 */
@Composable
private fun FullscreenImageDialog(
    attachment: LocalAttachment,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = File(attachment.localPath),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
private fun ComposerActions(
    pickerExpanded: Boolean,
    onTogglePicker: () -> Unit,
    onSend: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SuggestionButton(text = "深度思考")
        Spacer(modifier = Modifier.width(8.dp))
        SuggestionButton(text = "智能搜索")
        Spacer(modifier = Modifier.weight(1f))

        IconButton(onClick = {}) {
            Text(text = "🎙")
        }

        IconButton(onClick = onTogglePicker) {
            if (pickerExpanded) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.headlineSmall,
                )
            } else {
                Text(text = "+")
            }
        }

        IconButton(
            onClick = onSend,
            enabled = true,
        ) {
            Text(
                text = "↑",
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SuggestionButton(
    text: String,
) {
    OutlinedButton(
        onClick = {},
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 10.dp,
            vertical = 0.dp,
        ),
    ) {
        Text(text = text)
    }
}

@Composable
private fun PickerActions(
    onCameraClick: () -> Unit,
    onAlbumClick: () -> Unit,
    onFileClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PickerButton(
            text = "拍照",
            onClick = onCameraClick,
        )
        PickerButton(
            text = "相册",
            onClick = onAlbumClick,
        )
        PickerButton(
            text = "上传文件",
            onClick = onFileClick,
        )
    }
}

@Composable
private fun RowScope.PickerButton(
    text: String,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 4.dp,
            vertical = 8.dp,
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = text)
        }
    }
}
