package com.asido21.dailyroutine

import android.app.Application
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class DailyTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val hour: Int,
    val minute: Int,
    val active: Boolean = true,
    @ColumnInfo(defaultValue = "''") val createdDate: String = LocalDate.now().toString(),
    val archivedDate: String? = null
)

@Entity(tableName = "completions", primaryKeys = ["taskId", "date"])
data class Completion(
    val taskId: Long,
    val date: String,
    val taskName: String,
    val plannedAt: Long,
    val actualAt: Long,
    val status: String,
    val reason: String? = null,
    val note: String? = null,
    @ColumnInfo(defaultValue = "0") val reasonPending: Boolean = false
)

@Entity(tableName = "reminders", primaryKeys = ["taskId", "plannedAt"])
data class ReminderReceipt(val taskId: Long, val plannedAt: Long)

@Entity(tableName = "grace_receipts", primaryKeys = ["taskId", "plannedAt"])
data class GraceReceipt(val taskId: Long, val plannedAt: Long)

@Dao
interface RoutineDao {
    @Query("SELECT * FROM tasks WHERE active = 1 ORDER BY hour, minute, id")
    fun observeTasks(): Flow<List<DailyTask>>

    @Query("SELECT * FROM tasks ORDER BY hour, minute, id")
    fun observeAllTasks(): Flow<List<DailyTask>>

    @Query("SELECT * FROM tasks WHERE active = 1")
    suspend fun activeTasks(): List<DailyTask>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: Long): DailyTask?

    @Insert
    suspend fun add(task: DailyTask): Long

    @Update
    suspend fun update(task: DailyTask)

    @Query("UPDATE tasks SET active = 0, archivedDate = :date WHERE id = :id")
    suspend fun archive(id: Long, date: String)

    @Query("SELECT * FROM completions WHERE date = :date")
    fun observeCompletions(date: String): Flow<List<Completion>>

    @Query("SELECT * FROM completions ORDER BY date DESC, actualAt DESC")
    fun observeHistory(): Flow<List<Completion>>

    @Query("UPDATE completions SET reason = :reason, note = :note, reasonPending = 0 WHERE taskId = :id AND date = :date AND status IN ('LATE', 'SKIPPED')")
    suspend fun saveReason(id: Long, date: String, reason: String, note: String?)

    @Query("SELECT * FROM completions WHERE taskId = :id AND date = :date")
    suspend fun completion(id: Long, date: String): Completion?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun record(completion: Completion): Long

    @Query("SELECT EXISTS(SELECT 1 FROM reminders WHERE taskId = :id AND plannedAt = :plannedAt)")
    suspend fun notified(id: Long, plannedAt: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markNotified(receipt: ReminderReceipt): Long

    @Query("DELETE FROM reminders WHERE plannedAt < :before")
    suspend fun pruneReceipts(before: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM grace_receipts WHERE taskId = :id AND plannedAt = :plannedAt)")
    suspend fun warned(id: Long, plannedAt: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markWarned(receipt: GraceReceipt): Long

    @Query("DELETE FROM grace_receipts WHERE plannedAt < :before")
    suspend fun pruneGraceReceipts(before: Long)
}

@Database(entities = [DailyTask::class, Completion::class, ReminderReceipt::class, GraceReceipt::class], version = 2)
abstract class RoutineDatabase : RoomDatabase() {
    abstract fun dao(): RoutineDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN createdDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN archivedDate TEXT")
                db.execSQL("ALTER TABLE completions ADD COLUMN reason TEXT")
                db.execSQL("ALTER TABLE completions ADD COLUMN note TEXT")
                db.execSQL("ALTER TABLE completions ADD COLUMN reasonPending INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS grace_receipts (taskId INTEGER NOT NULL, plannedAt INTEGER NOT NULL, PRIMARY KEY(taskId, plannedAt))")
                // Older builds did not track when recurring tasks were created or archived.
                // Preserve their logs, but begin accurate streak tracking on upgrade day.
                val today = LocalDate.now().toString()
                db.execSQL("UPDATE tasks SET createdDate = ?", arrayOf(today))
                db.execSQL("UPDATE tasks SET archivedDate = ? WHERE active = 0", arrayOf(today))
            }
        }
    }
}

class RoutineApp : Application() {
    val database by lazy {
        Room.databaseBuilder(this, RoutineDatabase::class.java, "routine.db")
            .addMigrations(RoutineDatabase.MIGRATION_1_2).build()
    }
    val dao get() = database.dao()
    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)
    }
}
