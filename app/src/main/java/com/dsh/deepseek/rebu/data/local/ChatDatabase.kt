/**
 * 文件职责：定义 Room 消息、附件表及其读写入口。
 *
 * 依赖：
 * - MessageEntity / AttachmentEntity → SQLite 表结构
 * - ChatDao → 按消息事务写入和读取
 *
 * 设计说明：消息引用附件表的稳定 id。二进制文件保存在应用私有目录，
 * 避免把大图片塞进 SQLite，也避免单个附件写入失败回滚整段会话。
 */

package com.dsh.deepseek.rebu.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/* ========================================================================== */
/* §1 表结构                                                                  */
/* ========================================================================== */

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val author: String,
    val text: String,
    val createdAt: Long,
)

@Entity(tableName = "attachments")
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val localPath: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val remoteFileId: String?,
    val uploadState: String,
)

@Entity(
    tableName = "message_attachments",
    primaryKeys = ["messageId", "attachmentId"],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = AttachmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["attachmentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("attachmentId")],
)
data class MessageAttachmentEntity(
    val messageId: String,
    val attachmentId: String,
)

data class MessageWithAttachments(
    @androidx.room.Embedded val message: MessageEntity,
    @androidx.room.Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = androidx.room.Junction(
            value = MessageAttachmentEntity::class,
            parentColumn = "messageId",
            entityColumn = "attachmentId",
        ),
    )
    val attachments: List<AttachmentEntity>,
)

/* ========================================================================== */
/* §2 DAO                                                                     */
/* ========================================================================== */

@Dao
interface ChatDao {

    @Transaction
    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    suspend fun loadMessages(): List<MessageWithAttachments>

    @Transaction
    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    fun observeMessagesWithAttachments(): Flow<List<MessageWithAttachments>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAttachments(attachments: List<AttachmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessageAttachments(links: List<MessageAttachmentEntity>)

    @Query("DELETE FROM message_attachments WHERE messageId = :messageId")
    suspend fun removeMessageAttachments(messageId: String)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    /** 保证一条消息及其关系要么同时写入，要么同时回滚。 */
    @Transaction
    suspend fun saveMessageGraph(
        message: MessageEntity,
        attachments: List<AttachmentEntity>,
        links: List<MessageAttachmentEntity>,
    ) {
        saveMessage(message)
        saveAttachments(attachments)
        saveMessageAttachments(links)
    }
}

/* ========================================================================== */
/* §3 数据库                                                                  */
/* ========================================================================== */

@Database(
    entities = [
        MessageEntity::class,
        AttachmentEntity::class,
        MessageAttachmentEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ChatDatabase : RoomDatabase() {

    abstract fun chatDao(): ChatDao

    companion object {

        @Volatile
        private var instance: ChatDatabase? = null

        /** 数据库构建只发生一次，避免不同页面打开独立连接和事务队列。 */
        fun getInstance(context: Context): ChatDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChatDatabase::class.java,
                    "deepseek-rebu.db",
                )
                    .build()
                    .also { database ->
                        instance = database
                    }
            }
        }
    }
}
