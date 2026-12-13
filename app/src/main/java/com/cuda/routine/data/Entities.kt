package com.cuda.routine.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** Weekday bitmask: Monday = bit 0 ... Sunday = bit 6. */
object Days {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKEND = 0b1100000
    fun has(mask: Int, dayOfWeek: Int) = mask and (1 shl (dayOfWeek - 1)) != 0
    fun toggle(mask: Int, dayOfWeek: Int) = mask xor (1 shl (dayOfWeek - 1))
}

@Serializable
@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    val enabled: Boolean = true,
    val days: Int = 0,
    /** Epoch day for a one-off alarm on a set date. Null = next occurrence. */
    val date: Long? = null,
    val snoozeMin: Int = 5,
    val maxSnoozes: Int = 3,
    val rampSec: Int = 30,
    val volume: Int = 100,
    val vibrate: Boolean = true,
    val sound: String? = null,
    /** 0 none, 1 math, 2 shake */
    val challenge: Int = 0,
    /** 1 easy, 2 medium, 3 hard */
    val difficulty: Int = 1,
    /** Occurrences at or before this epoch millis are skipped. */
    val skipUntil: Long = 0,
    val skipHolidays: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    /** Asks "awake?" a few minutes after you stop it, rings again if nobody answers. */
    val wakeCheck: Boolean = false,
)

@Serializable
@Entity(tableName = "routine")
data class RoutineBlock(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 1 = Monday ... 7 = Sunday */
    val day: Int = 1,
    val start: Int = 8 * 60,
    val end: Int = 9 * 60,
    val title: String = "",
    val note: String = "",
    val color: Int = 0,
    val remind: Boolean = false,
    val icon: String = "",
    /** No set time: shows as a to-do for that day. */
    val untimed: Boolean = false,
    /** You have to be at this place during the block. */
    val placeId: Long? = null,
)

@Serializable
@Entity(tableName = "events")
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val note: String = "",
    val location: String = "",
    val date: Long = 0,
    /** Minutes of day; null = all day */
    val start: Int? = null,
    val end: Int? = null,
    val color: Int = 0,
    /** 0 none, 1 daily, 2 weekly, 3 monthly, 4 yearly */
    val repeat: Int = 0,
    /** Minutes before; -1 = none */
    val remindMin: Int = -1,
    val icon: String = "",
)

@Serializable
@Entity(tableName = "subjects")
data class Subject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val short: String = "",
    val color: Int = 0,
    val teacher: String = "",
    val room: String = "",
)

@Serializable
@Entity(tableName = "periods")
data class PeriodTime(
    @PrimaryKey val number: Int,
    val start: Int,
    val end: Int,
)

@Serializable
@Entity(tableName = "lessons")
data class Lesson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Int = 1,
    val period: Int = 1,
    val subjectId: Long = 0,
    val room: String = "",
    /** 0 every week, 1 A week, 2 B week */
    val week: Int = 0,
)

@Serializable
@Entity(tableName = "holidays")
data class Holiday(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val start: Long = 0,
    val end: Long = 0,
)

@Serializable
@Entity(tableName = "todos")
data class Todo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val note: String = "",
    val due: Long? = null,
    val dueTime: Int? = null,
    /** 0 low, 1 normal, 2 high */
    val priority: Int = 1,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val created: Long = System.currentTimeMillis(),
    val icon: String = "",
)

@Serializable
@Entity(tableName = "homework")
data class Homework(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long? = null,
    val title: String = "",
    val note: String = "",
    val due: Long = 0,
    val done: Boolean = false,
    val doneAt: Long? = null,
)

@Serializable
@Entity(tableName = "exams")
data class Exam(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long? = null,
    val title: String = "",
    val date: Long = 0,
    val time: Int? = null,
    val note: String = "",
)

@Serializable
@Entity(tableName = "grades")
data class Grade(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long = 0,
    val value: Double = 1.0,
    val weight: Double = 1.0,
    val label: String = "",
    val date: Long = 0,
)

@Serializable
@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val color: Int = 0,
    val days: Int = Days.ALL,
    val created: Long = System.currentTimeMillis(),
    val icon: String = "",
)

@Serializable
@Entity(tableName = "habit_logs", primaryKeys = ["habitId", "date"])
data class HabitLog(
    val habitId: Long,
    val date: Long,
)

@Serializable
@Entity(tableName = "sleep")
data class SleepLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val start: Long = 0,
    val end: Long = 0,
)

@Serializable
@Entity(tableName = "focus")
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val start: Long = 0,
    val minutes: Int = 0,
    val label: String = "",
)

@Serializable
@Entity(tableName = "timers")
data class ClockTimer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String = "",
    val durationSec: Int = 300,
    /** Epoch millis when it rings, if running */
    val endAt: Long? = null,
    /** Millis left while paused */
    val pausedLeft: Long? = null,
)
