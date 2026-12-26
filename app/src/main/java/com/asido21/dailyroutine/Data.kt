package com.asido21.dailyroutine

import android.app.Application
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class DailyTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val hour: Int,
    val minute: Int,
    val active: Boolean = true
)

@Entity(tableName = "completions", primaryKeys = ["taskId", "date"])
data class Completion(
    val taskId: Long,
    val date: String,
    val taskName: String,
    val plannedAt: Long,
    val actualAt: Long,
    val status: String
)

@Entity(tableName = "reminders", primaryKeys = ["taskId", "plannedAt"])
data class ReminderReceipt(val taskId: Long, val plannedAt: Long)

@Dao
interface RoutineDao {
    @Query("SELECT * FROM tasks WHERE active = 1 ORDER BY hour, minute, id")
    fun observeTasks(): Flow<List<DailyTask>>

    @Query("SELECT * FROM tasks WHERE active = 1")
    suspend fun activeTasks(): List<DailyTask>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: Long): DailyTask?

    @Insert
    suspend fun add(task: DailyTask): Long

    @Update
    suspend fun update(task: DailyTask)

    @Query("UPDATE tasks SET active = 0 WHERE id = :id")
    suspend fun archive(id: Long)

    @Query("SELECT * FROM completions WHERE date = :date")
    fun observeCompletions(date: String): Flow<List<Completion>>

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
}

@Database(entities = [DailyTask::class, Completion::class, ReminderReceipt::class], version = 1)
abstract class RoutineDatabase : RoomDatabase() {
    abstract fun dao(): RoutineDao
}

class RoutineApp : Application() {
    val database by lazy {
        Room.databaseBuilder(this, RoutineDatabase::class.java, "routine.db").build()
    }
    val dao get() = database.dao()
    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)
    }
}
