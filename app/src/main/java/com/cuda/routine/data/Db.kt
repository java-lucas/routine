package com.cuda.routine.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute") fun flow(): Flow<List<Alarm>>
    @Query("SELECT * FROM alarms") suspend fun all(): List<Alarm>
    @Query("SELECT * FROM alarms WHERE id = :id") suspend fun get(id: Long): Alarm?
    @Upsert suspend fun upsert(a: Alarm): Long
    @Delete suspend fun delete(a: Alarm)
    @Query("DELETE FROM alarms") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Alarm>)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routine ORDER BY day, start") fun flow(): Flow<List<RoutineBlock>>
    @Query("SELECT * FROM routine") suspend fun all(): List<RoutineBlock>
    @Upsert suspend fun upsert(b: RoutineBlock): Long
    @Delete suspend fun delete(b: RoutineBlock)
    @Query("DELETE FROM routine WHERE day = :day") suspend fun clearDay(day: Int)
    @Query("DELETE FROM routine") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<RoutineBlock>)
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY date, start") fun flow(): Flow<List<Event>>
    @Query("SELECT * FROM events") suspend fun all(): List<Event>
    @Upsert suspend fun upsert(e: Event): Long
    @Delete suspend fun delete(e: Event)
    @Query("DELETE FROM events") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Event>)
}

@Dao
interface SchoolDao {
    @Query("SELECT * FROM subjects ORDER BY name") fun subjects(): Flow<List<Subject>>
    @Query("SELECT * FROM subjects") suspend fun allSubjects(): List<Subject>
    @Upsert suspend fun upsertSubject(s: Subject): Long
    @Delete suspend fun deleteSubject(s: Subject)

    @Query("SELECT * FROM periods ORDER BY number") fun periods(): Flow<List<PeriodTime>>
    @Query("SELECT * FROM periods ORDER BY number") suspend fun allPeriods(): List<PeriodTime>
    @Upsert suspend fun upsertPeriod(p: PeriodTime)
    @Delete suspend fun deletePeriod(p: PeriodTime)

    @Query("SELECT * FROM lessons") fun lessons(): Flow<List<Lesson>>
    @Query("SELECT * FROM lessons") suspend fun allLessons(): List<Lesson>
    @Upsert suspend fun upsertLesson(l: Lesson): Long
    @Delete suspend fun deleteLesson(l: Lesson)
    @Query("DELETE FROM lessons WHERE subjectId = :id") suspend fun deleteLessonsOf(id: Long)

    @Query("SELECT * FROM holidays ORDER BY start") fun holidays(): Flow<List<Holiday>>
    @Query("SELECT * FROM holidays") suspend fun allHolidays(): List<Holiday>
    @Upsert suspend fun upsertHoliday(h: Holiday): Long
    @Delete suspend fun deleteHoliday(h: Holiday)

    @Query("SELECT * FROM grades ORDER BY date DESC") fun grades(): Flow<List<Grade>>
    @Query("SELECT * FROM grades") suspend fun allGrades(): List<Grade>
    @Upsert suspend fun upsertGrade(g: Grade): Long
    @Delete suspend fun deleteGrade(g: Grade)

    @Query("SELECT * FROM homework ORDER BY done, due") fun homework(): Flow<List<Homework>>
    @Query("SELECT * FROM homework") suspend fun allHomework(): List<Homework>
    @Upsert suspend fun upsertHomework(h: Homework): Long
    @Delete suspend fun deleteHomework(h: Homework)

    @Query("SELECT * FROM exams ORDER BY date") fun exams(): Flow<List<Exam>>
    @Query("SELECT * FROM exams") suspend fun allExams(): List<Exam>
    @Upsert suspend fun upsertExam(e: Exam): Long
    @Delete suspend fun deleteExam(e: Exam)

    @Query("DELETE FROM subjects") suspend fun clearSubjects()
    @Query("DELETE FROM periods") suspend fun clearPeriods()
    @Query("DELETE FROM lessons") suspend fun clearLessons()
    @Query("DELETE FROM holidays") suspend fun clearHolidays()
    @Query("DELETE FROM grades") suspend fun clearGrades()
    @Query("DELETE FROM homework") suspend fun clearHomework()
    @Query("DELETE FROM exams") suspend fun clearExams()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSubjects(l: List<Subject>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPeriods(l: List<PeriodTime>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertLessons(l: List<Lesson>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHolidays(l: List<Holiday>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertGrades(l: List<Grade>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHomework(l: List<Homework>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertExams(l: List<Exam>)
}

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos ORDER BY done, CASE WHEN due IS NULL THEN 1 ELSE 0 END, due, priority DESC, created")
    fun flow(): Flow<List<Todo>>
    @Query("SELECT * FROM todos") suspend fun all(): List<Todo>
    @Upsert suspend fun upsert(t: Todo): Long
    @Delete suspend fun delete(t: Todo)
    @Query("DELETE FROM todos WHERE done = 1") suspend fun clearDone()
    @Query("DELETE FROM todos") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Todo>)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY created") fun habits(): Flow<List<Habit>>
    @Query("SELECT * FROM habits") suspend fun allHabits(): List<Habit>
    @Query("SELECT * FROM habit_logs") fun logs(): Flow<List<HabitLog>>
    @Query("SELECT * FROM habit_logs") suspend fun allLogs(): List<HabitLog>
    @Upsert suspend fun upsert(h: Habit): Long
    @Delete suspend fun delete(h: Habit)
    @Query("DELETE FROM habit_logs WHERE habitId = :id") suspend fun deleteLogsOf(id: Long)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun log(l: HabitLog)
    @Delete suspend fun unlog(l: HabitLog)
    @Query("DELETE FROM habits") suspend fun clearHabits()
    @Query("DELETE FROM habit_logs") suspend fun clearLogs()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertHabits(l: List<Habit>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertLogs(l: List<HabitLog>)
}

@Dao
interface MiscDao {
    @Query("SELECT * FROM sleep ORDER BY start DESC") fun sleep(): Flow<List<SleepLog>>
    @Query("SELECT * FROM sleep") suspend fun allSleep(): List<SleepLog>
    @Upsert suspend fun upsertSleep(s: SleepLog): Long
    @Delete suspend fun deleteSleep(s: SleepLog)

    @Query("SELECT * FROM focus ORDER BY start DESC") fun focus(): Flow<List<FocusSession>>
    @Query("SELECT * FROM focus") suspend fun allFocus(): List<FocusSession>
    @Insert suspend fun insertFocus(f: FocusSession): Long

    @Query("SELECT * FROM timers ORDER BY id") fun timers(): Flow<List<ClockTimer>>
    @Query("SELECT * FROM timers") suspend fun allTimers(): List<ClockTimer>
    @Query("SELECT * FROM timers WHERE id = :id") suspend fun timer(id: Long): ClockTimer?
    @Upsert suspend fun upsertTimer(t: ClockTimer): Long
    @Delete suspend fun deleteTimer(t: ClockTimer)

    @Query("DELETE FROM sleep") suspend fun clearSleep()
    @Query("DELETE FROM focus") suspend fun clearFocus()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSleep(l: List<SleepLog>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertFocusAll(l: List<FocusSession>)
}

@Database(
    entities = [
        Alarm::class, RoutineBlock::class, Event::class, Subject::class, PeriodTime::class,
        Lesson::class, Holiday::class, Todo::class, Homework::class, Exam::class, Grade::class,
        Habit::class, HabitLog::class, SleepLog::class, FocusSession::class, ClockTimer::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun alarms(): AlarmDao
    abstract fun routine(): RoutineDao
    abstract fun events(): EventDao
    abstract fun school(): SchoolDao
    abstract fun todos(): TodoDao
    abstract fun habits(): HabitDao
    abstract fun misc(): MiscDao

    companion object {
        @Volatile private var instance: AppDb? = null
        fun get(ctx: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "routine.db")
                .fallbackToDestructiveMigration(true)
                .build().also { instance = it }
        }
    }
}
