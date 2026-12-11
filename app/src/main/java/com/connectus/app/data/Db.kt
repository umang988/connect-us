package com.connectus.app.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

object Kind {
    const val TEXT = "text"
    const val IMAGE = "image"
    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val FILE = "file"
    const val CALL = "call"
}

object Status {
    // Outgoing
    const val PENDING = 0   // waiting for the partner to come online (clock icon)
    const val SENT = 1      // written to the direct link (single tick)
    const val DELIVERED = 2 // partner's phone has it (double tick)
    const val READ = 3      // partner opened the chat (blue double tick)
    // Incoming: UNSEEN = 0, SEEN = 3
    const val UNSEEN = 0
    const val SEEN = 3
}

@Entity(tableName = "messages", indices = [Index("sortTs")])
data class MessageEntity(
    @PrimaryKey val id: String,
    val fromMe: Boolean,
    val kind: String,
    val text: String? = null,
    /** Sender's clock (used for read receipts and the time shown on the bubble). */
    val ts: Long,
    /** This phone's clock when the message was created/received (list order). */
    val sortTs: Long = System.currentTimeMillis(),
    val status: Int = Status.PENDING,
    val filePath: String? = null,
    val fileName: String? = null,
    val mime: String? = null,
    val size: Long = 0,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val thumbPath: String? = null,
    /** File transfer progress 0..100 (100 = complete). */
    val progress: Int = 100,
    val replyToId: String? = null,
    val deleted: Boolean = false,
    /** The text (or caption) was changed after sending. Shown as "edited" on both phones. */
    @ColumnInfo(defaultValue = "0") val edited: Boolean = false,
    val myReaction: String? = null,
    val theirReaction: String? = null,
    val callVideo: Boolean = false,
    /** answered | missed | declined | no_answer | cancelled | busy | failed */
    val callStatus: String? = null,
) {
    val isMedia get() = kind == Kind.IMAGE || kind == Kind.VIDEO || kind == Kind.AUDIO || kind == Kind.FILE
}

/** Control actions (delete-for-everyone, reactions, edits) waiting for the direct link. */
@Entity(tableName = "pending_ops")
data class PendingOp(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val json: String,
)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY sortTs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun get(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE id = :id")
    fun observe(id: String): Flow<MessageEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(m: MessageEntity)

    @Query("UPDATE messages SET status = :status WHERE id = :id AND status < :status")
    suspend fun raiseStatus(id: String, status: Int)

    @Query("UPDATE messages SET status = 3 WHERE fromMe = 1 AND status IN (1, 2) AND ts <= :upTo")
    suspend fun markReadUpTo(upTo: Long)

    @Query("SELECT * FROM messages WHERE fromMe = 1 AND status IN (0, 1) AND kind != 'call' AND deleted = 0 ORDER BY sortTs ASC")
    suspend fun outbox(): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE fromMe = 1 AND status IN (0, 1) AND kind != 'call' AND deleted = 0")
    suspend fun outboxCount(): Int

    @Query("UPDATE messages SET progress = :progress WHERE id = :id")
    suspend fun setProgress(id: String, progress: Int)

    @Query("SELECT * FROM messages WHERE fromMe = 0 AND status = 0 AND deleted = 0 ORDER BY sortTs ASC")
    suspend fun unseenIncoming(): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE fromMe = 0 AND status = 0")
    fun observeUnseenCount(): Flow<Int>

    @Query("UPDATE messages SET status = 3 WHERE fromMe = 0 AND status = 0")
    suspend fun markAllSeen(): Int

    @Query("SELECT MAX(ts) FROM messages WHERE fromMe = 0 AND kind != 'call'")
    suspend fun maxIncomingTs(): Long?

    @Query("UPDATE messages SET deleted = 1, edited = 0, text = NULL, filePath = NULL, thumbPath = NULL, replyToId = NULL, myReaction = NULL, theirReaction = NULL, progress = 100 WHERE id = :id")
    suspend fun markDeleted(id: String)

    @Query("UPDATE messages SET text = :text, edited = 1 WHERE id = :id AND deleted = 0")
    suspend fun setEditedText(id: String, text: String)

    @Query("UPDATE messages SET myReaction = :emoji WHERE id = :id")
    suspend fun setMyReaction(id: String, emoji: String?)

    @Query("UPDATE messages SET theirReaction = :emoji WHERE id = :id")
    suspend fun setTheirReaction(id: String, emoji: String?)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT filePath FROM messages WHERE filePath IS NOT NULL UNION SELECT thumbPath FROM messages WHERE thumbPath IS NOT NULL")
    suspend fun allFilePaths(): List<String>

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface PendingOpDao {
    @Insert
    suspend fun add(op: PendingOp)

    @Query("SELECT * FROM pending_ops ORDER BY id ASC")
    suspend fun all(): List<PendingOp>

    @Query("DELETE FROM pending_ops WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("DELETE FROM pending_ops")
    suspend fun clear()
}

@Database(entities = [MessageEntity::class, PendingOp::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messages(): MessageDao
    abstract fun ops(): PendingOpDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "connectus.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** 2: messages can be edited after sending. Every chat already on the phone is kept. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN edited INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
