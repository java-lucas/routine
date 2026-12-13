package com.cuda.routine.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Settings backed by SharedPreferences and readable from Compose. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (!::sp.isInitialized) sp = ctx.getSharedPreferences("routine", Context.MODE_PRIVATE)
    }

    private class IntPref(val key: String, val def: Int) : ReadWriteProperty<Any, Int> {
        private var state by mutableStateOf<Int?>(null)
        override fun getValue(thisRef: Any, property: KProperty<*>): Int =
            state ?: sp.getInt(key, def).also { state = it }
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Int) {
            state = value; sp.edit().putInt(key, value).apply()
        }
    }

    private class LongPref(val key: String, val def: Long) : ReadWriteProperty<Any, Long> {
        private var state by mutableStateOf<Long?>(null)
        override fun getValue(thisRef: Any, property: KProperty<*>): Long =
            state ?: sp.getLong(key, def).also { state = it }
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Long) {
            state = value; sp.edit().putLong(key, value).apply()
        }
    }

    private class BoolPref(val key: String, val def: Boolean) : ReadWriteProperty<Any, Boolean> {
        private var state by mutableStateOf<Boolean?>(null)
        override fun getValue(thisRef: Any, property: KProperty<*>): Boolean =
            state ?: sp.getBoolean(key, def).also { state = it }
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Boolean) {
            state = value; sp.edit().putBoolean(key, value).apply()
        }
    }

    private class StrPref(val key: String, val def: String) : ReadWriteProperty<Any, String> {
        private var state by mutableStateOf<String?>(null)
        override fun getValue(thisRef: Any, property: KProperty<*>): String =
            state ?: (sp.getString(key, def) ?: def).also { state = it }
        override fun setValue(thisRef: Any, property: KProperty<*>, value: String) {
            state = value; sp.edit().putString(key, value).apply()
        }
    }

    var name by StrPref("name", "")
    var use24h by BoolPref("use24h", true)
    var haptics by BoolPref("haptics", true)
    var onboarded by BoolPref("onboarded", false)
    var timetableSeeded by BoolPref("timetableSeeded", false)

    // Trackers
    var stepGoal by IntPref("stepGoal", 8000)
    /** Sensor total at the start of stepDay, and the last total we saw. */
    var stepBase by LongPref("stepBase", -1L)
    var stepDay by LongPref("stepDay", -1L)
    var stepLast by LongPref("stepLast", -1L)
    var waterGoal by IntPref("waterGoal", 8)
    var screenGoalMin by IntPref("screenGoal", 180)
    var limitsWarned by StrPref("limitsWarned", "")

    // Sleep and lock screen
    var autoSleep by BoolPref("autoSleep", true)
    var nowCard by BoolPref("nowCard", true)

    // Places
    var placeNudgeMin by IntPref("placeNudge", 10)

    // Site blocker
    var blocker by BoolPref("blocker", false)
    /** Turning the blocker off waits this long, so it isn't a one-tap thing. */
    var blockerDelaySec by IntPref("blockerDelay", 60)

    // School
    var abWeeks by BoolPref("abWeeks", false)
    /** Epoch day of a Monday that is in an A week. */
    var abRef by LongPref("abRef", 0L)
    var lessonRemind by BoolPref("lessonRemind", false)
    var lessonRemindMin by IntPref("lessonRemindMin", 5)
    var homeworkRemind by BoolPref("homeworkRemind", true)
    var homeworkRemindAt by IntPref("homeworkRemindAt", 17 * 60)
    var examRemind by BoolPref("examRemind", true)
    var gradeSystem by IntPref("gradeSystem", 0) // 0 = 1..6, 1 = 15 points

    // Sleep
    var bedtime by BoolPref("bedtime", false)
    var bedtimeAt by IntPref("bedtimeAt", 22 * 60 + 30)
    var bedtimeBefore by IntPref("bedtimeBefore", 30)
    var sleepGoalMin by IntPref("sleepGoal", 8 * 60)
    var sleepStart by LongPref("sleepStart", 0L)

    // Alarm defaults
    var defSnooze by IntPref("defSnooze", 5)
    var defRamp by IntPref("defRamp", 30)
    var autoSilenceMin by IntPref("autoSilence", 10)

    // Focus
    var focusMin by IntPref("focusMin", 25)
    var shortBreakMin by IntPref("shortBreak", 5)
    var longBreakMin by IntPref("longBreak", 15)
    var focusEndAt by LongPref("focusEndAt", 0L)
    var focusPhase by IntPref("focusPhase", 0) // 0 focus, 1 short, 2 long
    var focusRound by IntPref("focusRound", 0)
    var focusPausedLeft by LongPref("focusPausedLeft", 0L)

    // Stopwatch
    var swStart by LongPref("swStart", 0L)
    var swAccum by LongPref("swAccum", 0L)
    var swLaps by StrPref("swLaps", "")

    // Internal
    var scheduledReminders by StrPref("scheduledReminders", "")
    var firedReminders by StrPref("firedReminders", "")
}
