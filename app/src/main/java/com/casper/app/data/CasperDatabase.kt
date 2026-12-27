package com.casper.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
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

@Entity(tableName = "saved_memories")
data class SavedMemoryEntity(
    @PrimaryKey val fact: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface CasperDao {
    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY id")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY id DESC LIMIT :limit")
    suspend fun getRecentMessages(conversationId: String, limit: Int): List<ChatMessageEntity>

    @Insert
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId")
    suspend fun clearConversation(conversationId: String)

    @Query("SELECT imagePath FROM chat_messages WHERE conversationId = :conversationId AND imagePath IS NOT NULL")
    suspend fun getConversationImages(conversationId: String): List<String>

    @Query("SELECT * FROM saved_memories ORDER BY createdAt, fact")
    suspend fun getMemories(): List<SavedMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemories(memories: List<SavedMemoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMemory(memory: SavedMemoryEntity)

    @Query("DELETE FROM saved_memories WHERE fact = :fact")
    suspend fun deleteMemory(fact: String)
}

@Database(
    entities = [ChatMessageEntity::class, SavedMemoryEntity::class],
    version = 2,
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

        fun create(context: Context): CasperDatabase =
            Room.databaseBuilder(context, CasperDatabase::class.java, "casper.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
