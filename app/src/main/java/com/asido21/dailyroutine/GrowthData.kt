package com.asido21.dailyroutine

import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "focus_timer")
data class FocusTimer(
    @PrimaryKey val id: Int = 1, val subject: String = "", val mode: String = "FOCUS",
    val phase: String = "IDLE", val focusMinutes: Int = 25, val shortMinutes: Int = 5,
    val longMinutes: Int = 15, val longEvery: Int = 4, val cycles: Int = 0,
    val token: String = "", val durationMs: Long = 0, val remainingMs: Long = 0,
    val startedAt: Long = 0, val deadlineWall: Long = 0, val deadlineElapsed: Long = 0,
    val bootCount: Int = -1
)
@Entity(tableName = "study_sessions")
data class StudySession(
    @PrimaryKey val id: String, val subject: String, val startedAt: Long,
    val endedAt: Long, val focusedMs: Long, val status: String, val localDate: String, val zoneId: String
)
@Entity(tableName = "habits")
data class Habit(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String,
    val createdDate: String, val archivedDate: String? = null)
@Entity(tableName = "habit_versions", primaryKeys = ["habitId", "effectiveFrom"])
data class HabitVersion(val habitId: Long, val effectiveFrom: String, val target: Int, val unit: String, val dayMask: Int = 127)
@Entity(tableName = "habit_logs", primaryKeys = ["habitId", "date"])
data class HabitLog(val habitId: Long, val date: String, val value: Int, val updatedAt: Long)
@Entity(tableName = "growth_goals")
data class GrowthGoal(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String,
    val period: String, val kind: String, val target: Int, val unit: String,
    val createdDate: String, val archivedDate: String? = null)
@Entity(tableName = "goal_logs", primaryKeys = ["goalId", "date"])
data class GoalLog(val goalId: Long, val date: String, val value: Int)
@Entity(tableName = "journal")
data class JournalEntry(@PrimaryKey val date: String, val note: String, val win: String, val tomorrow: String, val editedAt: Long)
@Entity(tableName = "motivation_settings")
data class MotivationSettings(@PrimaryKey val id: Int = 1, val enabled: Boolean = true, val nudgeEnabled: Boolean = false, val nudgeMinute: Int = 1200)
@Entity(tableName = "recovery_days")
data class RecoveryDay(@PrimaryKey val date: String, val usedAt: Long)
@Entity(tableName = "nudge_receipts")
data class NudgeReceipt(@PrimaryKey val date: String)

data class GrowthBackup(
    val timer: FocusTimer = FocusTimer(), val sessions: List<StudySession> = emptyList(),
    val habits: List<Habit> = emptyList(), val versions: List<HabitVersion> = emptyList(),
    val habitLogs: List<HabitLog> = emptyList(), val goals: List<GrowthGoal> = emptyList(),
    val goalLogs: List<GoalLog> = emptyList(), val journal: List<JournalEntry> = emptyList(),
    val motivation: MotivationSettings = MotivationSettings(), val recovery: List<RecoveryDay> = emptyList()
)

@Dao
interface GrowthDao {
    @Query("SELECT * FROM focus_timer WHERE id = 1") fun observeTimer(): Flow<FocusTimer?>
    @Query("SELECT * FROM focus_timer WHERE id = 1") suspend fun timer(): FocusTimer?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveTimer(value: FocusTimer)
    @Query("SELECT * FROM study_sessions ORDER BY endedAt DESC") fun observeSessions(): Flow<List<StudySession>>
    @Query("SELECT * FROM study_sessions ORDER BY endedAt DESC") suspend fun sessions(): List<StudySession>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun saveSession(value: StudySession)
    @Query("DELETE FROM study_sessions WHERE id = :id") suspend fun deleteSession(id: String)
    @Query("SELECT * FROM habits ORDER BY id") fun observeHabits(): Flow<List<Habit>>
    @Query("SELECT * FROM habits ORDER BY id") suspend fun habits(): List<Habit>
    @Insert suspend fun addHabit(value: Habit): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveHabit(value: Habit)
    @Query("SELECT * FROM habit_versions ORDER BY effectiveFrom") fun observeVersions(): Flow<List<HabitVersion>>
    @Query("SELECT * FROM habit_versions ORDER BY effectiveFrom") suspend fun versions(): List<HabitVersion>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveVersion(value: HabitVersion)
    @Query("SELECT * FROM habit_logs") fun observeHabitLogs(): Flow<List<HabitLog>>
    @Query("SELECT * FROM habit_logs") suspend fun habitLogs(): List<HabitLog>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveHabitLog(value: HabitLog)
    @Query("DELETE FROM habit_logs WHERE habitId = :id AND date = :date") suspend fun deleteHabitLog(id: Long, date: String)
    @Query("SELECT * FROM growth_goals ORDER BY id") fun observeGoals(): Flow<List<GrowthGoal>>
    @Query("SELECT * FROM growth_goals ORDER BY id") suspend fun goals(): List<GrowthGoal>
    @Insert suspend fun addGoal(value: GrowthGoal): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveGoal(value: GrowthGoal)
    @Query("SELECT * FROM goal_logs") fun observeGoalLogs(): Flow<List<GoalLog>>
    @Query("SELECT * FROM goal_logs") suspend fun goalLogs(): List<GoalLog>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveGoalLog(value: GoalLog)
    @Query("DELETE FROM goal_logs WHERE goalId = :id AND date = :date") suspend fun deleteGoalLog(id: Long, date: String)
    @Query("SELECT * FROM journal ORDER BY date DESC") fun observeJournal(): Flow<List<JournalEntry>>
    @Query("SELECT * FROM journal ORDER BY date DESC") suspend fun journal(): List<JournalEntry>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveJournal(value: JournalEntry)
    @Query("DELETE FROM journal WHERE date = :date") suspend fun deleteJournal(date: String)
    @Query("SELECT * FROM motivation_settings WHERE id = 1") fun observeMotivation(): Flow<MotivationSettings?>
    @Query("SELECT * FROM motivation_settings WHERE id = 1") suspend fun motivation(): MotivationSettings?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveMotivation(value: MotivationSettings)
    @Query("SELECT * FROM recovery_days") fun observeRecovery(): Flow<List<RecoveryDay>>
    @Query("SELECT * FROM recovery_days") suspend fun recovery(): List<RecoveryDay>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun saveRecovery(value: RecoveryDay)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun markNudge(value: NudgeReceipt): Long
    @Query("DELETE FROM nudge_receipts WHERE date < :date") suspend fun pruneNudges(date: String)
    @Query("DELETE FROM focus_timer") suspend fun clearTimer()
    @Query("DELETE FROM study_sessions") suspend fun clearSessions()
    @Query("DELETE FROM habits") suspend fun clearHabits()
    @Query("DELETE FROM habit_versions") suspend fun clearVersions()
    @Query("DELETE FROM habit_logs") suspend fun clearHabitLogs()
    @Query("DELETE FROM growth_goals") suspend fun clearGoals()
    @Query("DELETE FROM goal_logs") suspend fun clearGoalLogs()
    @Query("DELETE FROM journal") suspend fun clearJournal()
    @Query("DELETE FROM motivation_settings") suspend fun clearMotivation()
    @Query("DELETE FROM recovery_days") suspend fun clearRecovery()
    @Query("DELETE FROM nudge_receipts") suspend fun clearNudges()
}

suspend fun GrowthDao.snapshot() = GrowthBackup(timer() ?: FocusTimer(), sessions(), habits(), versions(), habitLogs(),
    goals(), goalLogs(), journal(), motivation() ?: MotivationSettings(), recovery())
suspend fun GrowthDao.replace(data: GrowthBackup) {
    clearTimer(); clearSessions(); clearHabits(); clearVersions(); clearHabitLogs(); clearGoals(); clearGoalLogs()
    clearJournal(); clearMotivation(); clearRecovery(); clearNudges()
    saveTimer(GrowthRules.idle(data.timer)); data.sessions.forEach { saveSession(it) }
    data.habits.forEach { saveHabit(it) }; data.versions.forEach { saveVersion(it) }
    data.habitLogs.forEach { saveHabitLog(it) }; data.goals.forEach { saveGoal(it) }
    data.goalLogs.forEach { saveGoalLog(it) }; data.journal.forEach { saveJournal(it) }
    saveMotivation(data.motivation); data.recovery.forEach { saveRecovery(it) }
}

fun migrateGrowth(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE TABLE IF NOT EXISTS focus_timer (id INTEGER NOT NULL PRIMARY KEY, subject TEXT NOT NULL, mode TEXT NOT NULL, phase TEXT NOT NULL, focusMinutes INTEGER NOT NULL, shortMinutes INTEGER NOT NULL, longMinutes INTEGER NOT NULL, longEvery INTEGER NOT NULL, cycles INTEGER NOT NULL, token TEXT NOT NULL, durationMs INTEGER NOT NULL, remainingMs INTEGER NOT NULL, startedAt INTEGER NOT NULL, deadlineWall INTEGER NOT NULL, deadlineElapsed INTEGER NOT NULL, bootCount INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS study_sessions (id TEXT NOT NULL PRIMARY KEY, subject TEXT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, focusedMs INTEGER NOT NULL, status TEXT NOT NULL, localDate TEXT NOT NULL, zoneId TEXT NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS habits (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, createdDate TEXT NOT NULL, archivedDate TEXT)")
    db.execSQL("CREATE TABLE IF NOT EXISTS habit_versions (habitId INTEGER NOT NULL, effectiveFrom TEXT NOT NULL, target INTEGER NOT NULL, unit TEXT NOT NULL, dayMask INTEGER NOT NULL, PRIMARY KEY(habitId, effectiveFrom))")
    db.execSQL("CREATE TABLE IF NOT EXISTS habit_logs (habitId INTEGER NOT NULL, date TEXT NOT NULL, value INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(habitId, date))")
    db.execSQL("CREATE TABLE IF NOT EXISTS growth_goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, period TEXT NOT NULL, kind TEXT NOT NULL, target INTEGER NOT NULL, unit TEXT NOT NULL, createdDate TEXT NOT NULL, archivedDate TEXT)")
    db.execSQL("CREATE TABLE IF NOT EXISTS goal_logs (goalId INTEGER NOT NULL, date TEXT NOT NULL, value INTEGER NOT NULL, PRIMARY KEY(goalId, date))")
    db.execSQL("CREATE TABLE IF NOT EXISTS journal (date TEXT NOT NULL PRIMARY KEY, note TEXT NOT NULL, win TEXT NOT NULL, tomorrow TEXT NOT NULL, editedAt INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS motivation_settings (id INTEGER NOT NULL PRIMARY KEY, enabled INTEGER NOT NULL, nudgeEnabled INTEGER NOT NULL, nudgeMinute INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS recovery_days (date TEXT NOT NULL PRIMARY KEY, usedAt INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS nudge_receipts (date TEXT NOT NULL PRIMARY KEY)")
}
