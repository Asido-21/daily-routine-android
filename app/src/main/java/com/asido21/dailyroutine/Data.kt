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
    val originalPlannedAt: Long? = null,
    val zoneId: String? = null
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
    val note: String? = null,
    val proteinG: Int? = null,
    val carbsG: Int? = null,
    val fatG: Int? = null,
    val nutritionSource: String? = null,
    val estimateNote: String? = null
)

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_entries ORDER BY localDate, occurredAt")
    suspend fun all(): List<ActivityEntry>

    @Query("DELETE FROM activity_entries")
    suspend fun clear()

    @Insert
    suspend fun insertAll(entries: List<ActivityEntry>)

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

@Entity(tableName = "task_schedules", primaryKeys = ["taskId", "effectiveFrom"])
data class TaskSchedule(
    val taskId: Long,
    val effectiveFrom: String,
    val hour: Int,
    val minute: Int,
    val dayMask: Int = 127,
    val oneTimeDate: String? = null,
    val weekendHour: Int? = null,
    val weekendMinute: Int? = null,
    val category: String = "",
    val priority: Int = 1,
    val earlyMask: Int = 0
)

@Entity(tableName = "rest_days")
data class RestDay(@PrimaryKey val date: String, val note: String = "")

@Entity(tableName = "prayer_settings")
data class PrayerSettings(
    @PrimaryKey val id: Int = 1,
    val mode: String = "OFF",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val method: String = "KARACHI",
    val asr: String = "HANAFI",
    val highLatitude: String = "TWILIGHT_ANGLE",
    val manualFajr: Int = 330,
    val manualDhuhr: Int = 780,
    val manualAsr: Int = 960,
    val manualMaghrib: Int = 1080,
    val manualIsha: Int = 1200,
    val jummahMinute: Int? = null,
    val enabledMask: Int = 0,
    val fajrOffset: Int = 0,
    val dhuhrOffset: Int = 0,
    val asrOffset: Int = 0,
    val maghribOffset: Int = 0,
    val ishaOffset: Int = 0
)

@Entity(tableName = "prayer_receipts", primaryKeys = ["kind", "date", "plannedAt"])
data class PrayerReceipt(val kind: String, val date: String, val plannedAt: Long)

@Dao
interface RoutineDao {
    @Query("SELECT * FROM task_schedules ORDER BY effectiveFrom")
    fun observeSchedules(): Flow<List<TaskSchedule>>
    @Query("SELECT * FROM task_schedules ORDER BY effectiveFrom")
    suspend fun schedules(): List<TaskSchedule>
    @Query("SELECT * FROM task_schedules WHERE taskId = :id ORDER BY effectiveFrom")
    suspend fun schedulesFor(id: Long): List<TaskSchedule>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSchedule(schedule: TaskSchedule)
    @Query("DELETE FROM task_schedules WHERE taskId = :id AND effectiveFrom > :date")
    suspend fun clearFutureSchedules(id: Long, date: String)
    @Query("SELECT * FROM rest_days ORDER BY date")
    fun observeRestDays(): Flow<List<RestDay>>
    @Query("SELECT * FROM rest_days ORDER BY date")
    suspend fun restDays(): List<RestDay>
    @Query("SELECT EXISTS(SELECT 1 FROM rest_days WHERE date = :date)")
    suspend fun isRestDay(date: String): Boolean
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRestDays(days: List<RestDay>)
    @Query("DELETE FROM rest_days WHERE date >= :date")
    suspend fun clearRestDaysFrom(date: String)
    @Query("DELETE FROM rest_days WHERE date = :date")
    suspend fun deleteRestDay(date: String)

    @Query("SELECT * FROM prayer_settings WHERE id = 1")
    fun observePrayerSettings(): Flow<PrayerSettings?>
    @Query("SELECT * FROM prayer_settings WHERE id = 1")
    suspend fun prayerSettings(): PrayerSettings?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePrayerSettings(settings: PrayerSettings)
    @Query("SELECT EXISTS(SELECT 1 FROM prayer_receipts WHERE kind = :kind AND date = :date AND plannedAt = :planned)")
    suspend fun prayerNotified(kind: String, date: String, planned: Long): Boolean
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markPrayerNotified(receipt: PrayerReceipt)
    @Query("DELETE FROM prayer_receipts WHERE date < :before")
    suspend fun prunePrayerReceipts(before: String)

    @Query("SELECT * FROM tasks ORDER BY id")
    suspend fun allTasks(): List<DailyTask>
    @Query("SELECT * FROM completions ORDER BY date, taskId")
    suspend fun allCompletions(): List<Completion>
    @Query("SELECT * FROM postponements")
    suspend fun allPostponements(): List<TaskPostponement>
    @Insert suspend fun insertTasks(tasks: List<DailyTask>)
    @Insert suspend fun insertCompletions(history: List<Completion>)
    @Insert suspend fun insertSchedules(schedules: List<TaskSchedule>)
    @Insert suspend fun insertPostponements(postponements: List<TaskPostponement>)
    @Query("DELETE FROM tasks") suspend fun clearTasks()
    @Query("DELETE FROM completions") suspend fun clearCompletions()
    @Query("DELETE FROM task_schedules") suspend fun clearSchedules()
    @Query("DELETE FROM postponements") suspend fun clearPostponements()
    @Query("DELETE FROM rest_days") suspend fun clearRestDays()
    @Query("DELETE FROM reminders") suspend fun clearReminders()
    @Query("DELETE FROM grace_receipts") suspend fun clearGraceReceipts()
    @Query("DELETE FROM prayer_receipts") suspend fun clearPrayerReceipts()
    @Query("DELETE FROM prayer_settings") suspend fun clearPrayerSettings()
    @Update suspend fun updateCompletion(completion: Completion): Int
    @Query("DELETE FROM completions WHERE taskId = :id AND date = :date")
    suspend fun deleteCompletion(id: Long, date: String): Int
    @Query("DELETE FROM reminders WHERE taskId = :id AND plannedAt = :planned")
    suspend fun clearReminder(id: Long, planned: Long)
    @Query("DELETE FROM grace_receipts WHERE taskId = :id AND plannedAt = :planned")
    suspend fun clearGraceReminder(id: Long, planned: Long)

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

@Database(entities = [DailyTask::class, Completion::class, ReminderReceipt::class, GraceReceipt::class, ActivityEntry::class, TaskPostponement::class, TaskSchedule::class, RestDay::class, PrayerSettings::class, PrayerReceipt::class, FocusTimer::class, StudySession::class, Habit::class, HabitVersion::class, HabitLog::class, GrowthGoal::class, GoalLog::class, JournalEntry::class, MotivationSettings::class, RecoveryDay::class, NudgeReceipt::class], version = 7)
abstract class RoutineDatabase : RoomDatabase() {
    abstract fun dao(): RoutineDao
    abstract fun activityDao(): ActivityDao
    abstract fun growthDao(): GrowthDao

    companion object {
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE activity_entries ADD COLUMN proteinG INTEGER")
                db.execSQL("ALTER TABLE activity_entries ADD COLUMN carbsG INTEGER")
                db.execSQL("ALTER TABLE activity_entries ADD COLUMN fatG INTEGER")
                db.execSQL("ALTER TABLE activity_entries ADD COLUMN nutritionSource TEXT")
                db.execSQL("ALTER TABLE activity_entries ADD COLUMN estimateNote TEXT")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) = migrateGrowth(db)
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE completions ADD COLUMN zoneId TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS task_schedules (taskId INTEGER NOT NULL, effectiveFrom TEXT NOT NULL, hour INTEGER NOT NULL, minute INTEGER NOT NULL, dayMask INTEGER NOT NULL, oneTimeDate TEXT, weekendHour INTEGER, weekendMinute INTEGER, category TEXT NOT NULL, priority INTEGER NOT NULL, earlyMask INTEGER NOT NULL, PRIMARY KEY(taskId, effectiveFrom))")
                db.execSQL("INSERT INTO task_schedules SELECT id, createdDate, hour, minute, 127, NULL, NULL, NULL, '', 1, 0 FROM tasks")
                db.execSQL("CREATE TABLE IF NOT EXISTS rest_days (date TEXT NOT NULL PRIMARY KEY, note TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS prayer_settings (id INTEGER NOT NULL PRIMARY KEY, mode TEXT NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL, method TEXT NOT NULL, asr TEXT NOT NULL, highLatitude TEXT NOT NULL, manualFajr INTEGER NOT NULL, manualDhuhr INTEGER NOT NULL, manualAsr INTEGER NOT NULL, manualMaghrib INTEGER NOT NULL, manualIsha INTEGER NOT NULL, jummahMinute INTEGER, enabledMask INTEGER NOT NULL, fajrOffset INTEGER NOT NULL, dhuhrOffset INTEGER NOT NULL, asrOffset INTEGER NOT NULL, maghribOffset INTEGER NOT NULL, ishaOffset INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS prayer_receipts (kind TEXT NOT NULL, date TEXT NOT NULL, plannedAt INTEGER NOT NULL, PRIMARY KEY(kind, date, plannedAt))")
            }
        }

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
            .addMigrations(RoutineDatabase.MIGRATION_1_2, RoutineDatabase.MIGRATION_2_3, RoutineDatabase.MIGRATION_3_4, RoutineDatabase.MIGRATION_4_5, RoutineDatabase.MIGRATION_5_6, RoutineDatabase.MIGRATION_6_7).build()
    }
    val dao get() = database.dao()
    val activityDao get() = database.activityDao()
    val growthDao get() = database.growthDao()
    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)
        PrayerAlarmScheduler.createChannel(this)
        GrowthAlarms.createChannels(this)
    }
}
