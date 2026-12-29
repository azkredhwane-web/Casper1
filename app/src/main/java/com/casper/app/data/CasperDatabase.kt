package com.casper.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Index
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import kotlinx.coroutines.flow.Flow
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val text: String,
    val fromUser: Boolean,
    val source: String = "",
    val imagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_attachments", indices = [Index(value = ["conversationId"])])
data class ChatAttachmentEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val messageId: Long? = null,
    val displayName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long,
    val kind: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_memories")
data class SavedMemoryEntity(
    @PrimaryKey val fact: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mini_apps")
data class MiniAppEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val config: String = "{}",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface CasperDao {
    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY id")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY id DESC LIMIT :limit")
    suspend fun getRecentMessages(conversationId: String, limit: Int): List<ChatMessageEntity>

    @Insert
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId")
    suspend fun clearConversation(conversationId: String)

    @Query("SELECT imagePath FROM chat_messages WHERE conversationId = :conversationId AND imagePath IS NOT NULL")
    suspend fun getConversationImages(conversationId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: ChatAttachmentEntity)

    @Query("UPDATE chat_attachments SET messageId = :messageId WHERE conversationId = :conversationId AND id IN (:attachmentIds)")
    suspend fun attachToMessage(conversationId: String, attachmentIds: List<String>, messageId: Long)

    @Query("SELECT * FROM chat_attachments WHERE conversationId = :conversationId ORDER BY createdAt, id")
    fun observeAttachments(conversationId: String): Flow<List<ChatAttachmentEntity>>

    @Query("SELECT * FROM chat_attachments WHERE conversationId = :conversationId ORDER BY createdAt, id")
    suspend fun getAttachments(conversationId: String): List<ChatAttachmentEntity>

    @Query("DELETE FROM chat_attachments WHERE id = :id")
    suspend fun deleteAttachment(id: String)

    @Query("SELECT * FROM saved_memories ORDER BY createdAt, fact")
    suspend fun getMemories(): List<SavedMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemories(memories: List<SavedMemoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemory(memory: SavedMemoryEntity)

    @Query("DELETE FROM saved_memories WHERE fact = :fact")
    suspend fun deleteMemory(fact: String)

    @Query("SELECT * FROM mini_apps ORDER BY createdAt DESC")
    suspend fun getMiniApps(): List<MiniAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMiniApp(app: MiniAppEntity)

    @Query("DELETE FROM mini_apps WHERE id = :id")
    suspend fun deleteMiniApp(id: String)
}

@Database(
    entities = [ChatMessageEntity::class, ChatAttachmentEntity::class, SavedMemoryEntity::class, MiniAppEntity::class],
    version = 4,
    exportSchema = false
)
abstract class CasperDatabase : RoomDatabase() {
    abstract fun casperDao(): CasperDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN imagePath TEXT")
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS mini_apps (" +
                        "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, kind TEXT NOT NULL, " +
                        "config TEXT NOT NULL, createdAt INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS chat_attachments (" +
                        "id TEXT NOT NULL PRIMARY KEY, conversationId TEXT NOT NULL, " +
                        "messageId INTEGER, displayName TEXT NOT NULL, mimeType TEXT NOT NULL, " +
                        "localPath TEXT NOT NULL, sizeBytes INTEGER NOT NULL, kind TEXT NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_chat_attachments_conversationId " +
                        "ON chat_attachments(conversationId)"
                )
            }
        }

        fun create(context: Context): CasperDatabase =
            Room.databaseBuilder(context, CasperDatabase::class.java, "casper.db")
                .addMigrations(MIGRATION_1_2)
                .addMigrations(MIGRATION_2_3)
                .addMigrations(MIGRATION_3_4)
                .build()
    }
}
