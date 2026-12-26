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
    @ColumnInfo(defaultValue = "0") val reasonPending: Boolean = false,
    val originalPlannedAt: Long? = null
)

@Entity(tableName = "reminders", primaryKeys = ["taskId", "plannedAt"])
data class ReminderReceipt(val taskId: Long, val plannedAt: Long)

@Entity(tableName = "grace_receipts", primaryKeys = ["taskId", "plannedAt"])
data class GraceReceipt(val taskId: Long, val plannedAt: Long)

@Entity(
    tableName = "activity_entries",
    indices = [Index(value = ["localDate", "occurredAt"])]
)
data class ActivityEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val occurredAt: Long,
    val capturedAt: Long = occurredAt,
    val localDate: String,
    val zoneId: String,
    val caloriesKcal: Int? = null,
    val note: String? = null
)

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_entries WHERE localDate = :date ORDER BY occurredAt DESC, id DESC")
    fun observeDate(date: String): Flow<List<ActivityEntry>>

    @Query("SELECT * FROM activity_entries WHERE kind IN (:kinds) ORDER BY localDate, occurredAt")
    fun observeKinds(kinds: List<String>): Flow<List<ActivityEntry>>

    @Query("SELECT * FROM activity_entries WHERE localDate = :date AND kind IN (:kinds)")
    suspend fun entriesOfKinds(date: String, kinds: List<String>): List<ActivityEntry>

    @Insert
    suspend fun insert(entry: ActivityEntry): Long

    @Update
    suspend fun update(entry: ActivityEntry): Int

    @Query("DELETE FROM activity_entries WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT * FROM activity_entries WHERE id = :id")
    suspend fun find(id: Long): ActivityEntry?
}

@Entity(tableName = "postponements", primaryKeys = ["taskId", "date"])
data class TaskPostponement(
    val taskId: Long,
    val date: String,
    val originalPlannedAt: Long,
    val hour: Int,
    val minute: Int
)

@Dao
interface RoutineDao {
    @Query("SELECT * FROM postponements")
    fun observePostponements(): Flow<List<TaskPostponement>>

    @Query("SELECT * FROM postponements WHERE taskId = :id AND date = :date")
    suspend fun postponement(id: Long, date: String): TaskPostponement?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPostponement(postponement: TaskPostponement)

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

@Database(entities = [DailyTask::class, Completion::class, ReminderReceipt::class, GraceReceipt::class, ActivityEntry::class, TaskPostponement::class], version = 4)
abstract class RoutineDatabase : RoomDatabase() {
    abstract fun dao(): RoutineDao
    abstract fun activityDao(): ActivityDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE completions ADD COLUMN originalPlannedAt INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS postponements (taskId INTEGER NOT NULL, date TEXT NOT NULL, originalPlannedAt INTEGER NOT NULL, hour INTEGER NOT NULL, minute INTEGER NOT NULL, PRIMARY KEY(taskId, date))")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS activity_entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, kind TEXT NOT NULL, occurredAt INTEGER NOT NULL, capturedAt INTEGER NOT NULL, localDate TEXT NOT NULL, zoneId TEXT NOT NULL, caloriesKcal INTEGER, note TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_activity_entries_localDate_occurredAt ON activity_entries (localDate, occurredAt)")
            }
        }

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
            .addMigrations(RoutineDatabase.MIGRATION_1_2, RoutineDatabase.MIGRATION_2_3, RoutineDatabase.MIGRATION_3_4).build()
    }
    val dao get() = database.dao()
    val activityDao get() = database.activityDao()
    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)
    }
}
