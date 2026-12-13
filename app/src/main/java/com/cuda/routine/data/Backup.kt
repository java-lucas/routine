package com.cuda.routine.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Serializable
data class BackupFile(
    val version: Int = 1,
    val created: Long = System.currentTimeMillis(),
    val alarms: List<Alarm> = emptyList(),
    val routine: List<RoutineBlock> = emptyList(),
    val events: List<Event> = emptyList(),
    val subjects: List<Subject> = emptyList(),
    val periods: List<PeriodTime> = emptyList(),
    val lessons: List<Lesson> = emptyList(),
    val holidays: List<Holiday> = emptyList(),
    val todos: List<Todo> = emptyList(),
    val homework: List<Homework> = emptyList(),
    val exams: List<Exam> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val habitLogs: List<HabitLog> = emptyList(),
    val sleep: List<SleepLog> = emptyList(),
    val focus: List<FocusSession> = emptyList(),
    val places: List<Place> = emptyList(),
    val done: List<BlockDone> = emptyList(),
    val days: List<DayLog> = emptyList(),
    val limits: List<AppLimit> = emptyList(),
)

object Backup {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    suspend fun export(ctx: Context, uri: Uri) {
        val db = AppDb.get(ctx)
        val s = db.school()
        val file = BackupFile(
            alarms = db.alarms().all(),
            routine = db.routine().all(),
            events = db.events().all(),
            subjects = s.allSubjects(),
            periods = s.allPeriods(),
            lessons = s.allLessons(),
            holidays = s.allHolidays(),
            todos = db.todos().all(),
            homework = s.allHomework(),
            exams = s.allExams(),
            grades = s.allGrades(),
            habits = db.habits().allHabits(),
            habitLogs = db.habits().allLogs(),
            sleep = db.misc().allSleep(),
            focus = db.misc().allFocus(),
            places = db.track().allPlaces(),
            done = db.track().allDone(),
            days = db.track().allDays(),
            limits = db.track().allLimits(),
        )
        ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.encodeToString(BackupFile.serializer(), file).toByteArray()) }
    }

    /** Replaces everything with the backup's contents. */
    suspend fun restore(ctx: Context, uri: Uri): Int {
        val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val f = json.decodeFromString(BackupFile.serializer(), text)
        val db = AppDb.get(ctx)
        val s = db.school()
        db.withTransaction {
            db.alarms().clear(); db.alarms().insertAll(f.alarms)
            db.routine().clear(); db.routine().insertAll(f.routine)
            db.events().clear(); db.events().insertAll(f.events)
            s.clearSubjects(); s.insertSubjects(f.subjects)
            s.clearPeriods(); s.insertPeriods(f.periods)
            s.clearLessons(); s.insertLessons(f.lessons)
            s.clearHolidays(); s.insertHolidays(f.holidays)
            s.clearHomework(); s.insertHomework(f.homework)
            s.clearExams(); s.insertExams(f.exams)
            s.clearGrades(); s.insertGrades(f.grades)
            db.todos().clear(); db.todos().insertAll(f.todos)
            db.habits().clearHabits(); db.habits().insertHabits(f.habits)
            db.habits().clearLogs(); db.habits().insertLogs(f.habitLogs)
            db.misc().clearSleep(); db.misc().insertSleep(f.sleep)
            db.misc().clearFocus(); db.misc().insertFocusAll(f.focus)
            val t = db.track()
            t.clearPlaces(); t.insertPlaces(f.places)
            t.clearDone(); t.insertDone(f.done)
            t.clearDays(); t.insertDays(f.days)
            t.clearLimits(); t.insertLimits(f.limits)
        }
        return f.alarms.size + f.events.size + f.todos.size + f.lessons.size + f.routine.size
    }
}

/** Minimal iCalendar (RFC 5545) import/export for events. */
object Ics {
    private val dt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val d = DateTimeFormatter.ofPattern("yyyyMMdd")

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")
    private fun unesc(s: String) = s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    suspend fun export(ctx: Context, uri: Uri): Int {
        val events = AppDb.get(ctx).events().all()
        val sb = StringBuilder()
        sb.append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Routine//EN\r\nCALSCALE:GREGORIAN\r\n")
        val stamp = LocalDateTime.now(ZoneOffset.UTC).format(dt) + "Z"
        for (e in events) {
            val date = e.date.date()
            sb.append("BEGIN:VEVENT\r\n")
            sb.append("UID:routine-${e.id}@local\r\n")
            sb.append("DTSTAMP:$stamp\r\n")
            if (e.start == null) {
                sb.append("DTSTART;VALUE=DATE:${date.format(d)}\r\n")
                sb.append("DTEND;VALUE=DATE:${date.plusDays(1).format(d)}\r\n")
            } else {
                sb.append("DTSTART:${date.atTime(e.start / 60, e.start % 60).format(dt)}\r\n")
                val end = e.end ?: (e.start + 60)
                sb.append("DTEND:${date.atStartOfDay().plusMinutes(end.toLong()).format(dt)}\r\n")
            }
            sb.append("SUMMARY:${esc(e.title)}\r\n")
            if (e.location.isNotBlank()) sb.append("LOCATION:${esc(e.location)}\r\n")
            if (e.note.isNotBlank()) sb.append("DESCRIPTION:${esc(e.note)}\r\n")
            when (e.repeat) {
                1 -> "DAILY"; 2 -> "WEEKLY"; 3 -> "MONTHLY"; 4 -> "YEARLY"; else -> null
            }?.let { sb.append("RRULE:FREQ=$it\r\n") }
            if (e.remindMin >= 0) {
                sb.append("BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:${esc(e.title)}\r\nTRIGGER:-PT${e.remindMin}M\r\nEND:VALARM\r\n")
            }
            sb.append("END:VEVENT\r\n")
        }
        sb.append("END:VCALENDAR\r\n")
        ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(sb.toString().toByteArray()) }
        return events.size
    }

    private fun parseDate(value: String, params: String): Pair<LocalDate, Int?> {
        val v = value.trim()
        if (params.contains("VALUE=DATE") || v.length == 8) return LocalDate.parse(v.take(8), d) to null
        var ldt = LocalDateTime.parse(v.take(15), dt)
        if (v.endsWith("Z")) ldt = ldt.atZone(ZoneOffset.UTC).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
        return ldt.toLocalDate() to (ldt.hour * 60 + ldt.minute)
    }

    suspend fun import(ctx: Context, uri: Uri): Int {
        val raw = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        // Unfold folded lines
        val lines = raw.replace("\r\n", "\n").replace("\n ", "").replace("\n\t", "").split("\n")
        val dao = AppDb.get(ctx).events()
        var count = 0
        var cur: MutableMap<String, Pair<String, String>>? = null
        var inAlarm = false
        var trigger: String? = null
        for (line in lines) {
            when {
                line == "BEGIN:VEVENT" -> { cur = mutableMapOf(); trigger = null }
                line == "BEGIN:VALARM" -> inAlarm = true
                line == "END:VALARM" -> inAlarm = false
                line == "END:VEVENT" -> {
                    val m = cur ?: continue
                    cur = null
                    val start = m["DTSTART"] ?: continue
                    runCatching {
                        val (date, sMin) = parseDate(start.second, start.first)
                        val eMin = m["DTEND"]?.let { e -> parseDate(e.second, e.first).second }
                        val rr = m["RRULE"]?.second ?: ""
                        val repeat = when {
                            rr.contains("FREQ=DAILY") -> 1
                            rr.contains("FREQ=WEEKLY") -> 2
                            rr.contains("FREQ=MONTHLY") -> 3
                            rr.contains("FREQ=YEARLY") -> 4
                            else -> 0
                        }
                        val remind = trigger?.let { Regex("PT?(\\d+)([MHD])").find(it) }?.let { r ->
                            val n = r.groupValues[1].toInt()
                            when (r.groupValues[2]) { "H" -> n * 60; "D" -> n * 1440; else -> n }
                        } ?: -1
                        dao.upsert(
                            Event(
                                title = unesc(m["SUMMARY"]?.second ?: "?"),
                                note = unesc(m["DESCRIPTION"]?.second ?: ""),
                                location = unesc(m["LOCATION"]?.second ?: ""),
                                date = date.toEpochDay(),
                                start = sMin,
                                end = if (sMin != null) eMin else null,
                                repeat = repeat,
                                remindMin = remind,
                            ),
                        )
                        count++
                    }
                }
                cur != null -> {
                    val idx = line.indexOf(':')
                    if (idx <= 0) continue
                    val head = line.substring(0, idx)
                    val name = head.substringBefore(';')
                    val params = head.substringAfter(';', "")
                    val value = line.substring(idx + 1)
                    if (inAlarm) { if (name == "TRIGGER") trigger = value }
                    else cur!![name] = params to value
                }
            }
        }
        return count
    }
}
