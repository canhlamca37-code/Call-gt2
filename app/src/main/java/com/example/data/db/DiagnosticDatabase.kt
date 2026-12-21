package com.example.data.db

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "diagnostic_logs")
data class DiagnosticLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val testCode: String,
  val title: String,
  val status: String,
  val details: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "captured_messages")
data class CapturedMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val notificationKey: String,
  val platform: String,
  val senderName: String,
  val messageText: String,
  val actionLabels: String,
  val supportsRemoteInput: Boolean,
  val isCallEvent: Boolean = false,
  val timestampMs: Long = System.currentTimeMillis(),
)

@Dao
interface DiagnosticLogDao {
  @Query("SELECT * FROM diagnostic_logs ORDER BY timestampMs DESC LIMIT 100")
  fun observeLogs(): Flow<List<DiagnosticLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLog(log: DiagnosticLogEntity)

  @Query("DELETE FROM diagnostic_logs")
  suspend fun clearAll()
}

@Dao
interface CapturedMessageDao {
  @Query("SELECT * FROM captured_messages ORDER BY timestampMs DESC LIMIT 80")
  fun observeMessages(): Flow<List<CapturedMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMessage(msg: CapturedMessageEntity)

  @Query("DELETE FROM captured_messages")
  suspend fun clearAll()
}

@Database(
  entities = [DiagnosticLogEntity::class, CapturedMessageEntity::class],
  version = 2,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun diagnosticLogDao(): DiagnosticLogDao
  abstract fun capturedMessageDao(): CapturedMessageDao

  companion object {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "beoi_watch_diagnostics.db",
        ).fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}

class DiagnosticRepository(
  private val dao: DiagnosticLogDao,
  private val messageDao: CapturedMessageDao,
) {
  val logs: Flow<List<DiagnosticLogEntity>> = dao.observeLogs()
  val messages: Flow<List<CapturedMessageEntity>> = messageDao.observeMessages()

  suspend fun record(code: String, title: String, status: String, details: String) {
    dao.insertLog(
      DiagnosticLogEntity(
        testCode = code,
        title = title,
        status = status,
        details = details,
      )
    )
  }

  suspend fun recordMessage(
    notificationKey: String,
    platform: String,
    senderName: String,
    messageText: String,
    actionLabels: String,
    supportsRemoteInput: Boolean,
    isCallEvent: Boolean = false,
  ) {
    messageDao.insertMessage(
      CapturedMessageEntity(
        notificationKey = notificationKey,
        platform = platform,
        senderName = senderName,
        messageText = messageText,
        actionLabels = actionLabels,
        supportsRemoteInput = supportsRemoteInput,
        isCallEvent = isCallEvent,
      )
    )
  }

  suspend fun clearAll() {
    dao.clearAll()
  }

  suspend fun clearMessages() {
    messageDao.clearAll()
  }
}
