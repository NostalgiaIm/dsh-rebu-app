/**
 * 文件职责：把系统文件 Uri 复制成应用私有目录中的永久附件。
 *
 * 入口：
 * - ChatViewModel.importAttachments()
 */

package com.dsh.deepseek.rebu.feature.chat

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

/* ========================================================================== */
/* §1 附件仓库                                                                */
/* ========================================================================== */

class AttachmentRepository(
    private val context: Context,
) {

    /**
     * 复制单个 Uri。
     *
     * 目标文件使用随机 id，避免同名文件覆盖，也不依赖 Uri 的生命周期。
     */
    fun copyToPrivateStorage(uri: Uri): LocalAttachment? {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(uri)
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val fileId = UUID.randomUUID().toString()
        val safeName = displayName ?: "attachment-$fileId"
        val target = File(attachmentDirectory(), "$fileId-$safeName")

        return try {
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            LocalAttachment(
                id = fileId,
                localPath = target.absolutePath,
                displayName = safeName,
                mimeType = mimeType,
                sizeBytes = target.length(),
            )
        } catch (_: Exception) {
            target.delete()
            null
        }
    }

    /** 将相机预览保存为 PNG，统一复用附件的私有文件生命周期。 */
    fun copyBitmapToPrivateStorage(bitmap: Bitmap): LocalAttachment? {
        val fileId = UUID.randomUUID().toString()
        val target = File(attachmentDirectory(), "$fileId-camera.png")

        return try {
            target.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            LocalAttachment(
                id = fileId,
                localPath = target.absolutePath,
                displayName = "camera-$fileId.png",
                mimeType = "image/png",
                sizeBytes = target.length(),
            )
        } catch (_: Exception) {
            target.delete()
            null
        }
    }

    private fun attachmentDirectory(): File {
        val directory = File(context.filesDir, "attachments")
        directory.mkdirs()
        return directory
    }

    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)

        return context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                return@use null
            }

            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index < 0) {
                null
            } else {
                cursor.getString(index)
            }
        }
    }
}
