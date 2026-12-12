package com.cuda.routine.data

/** Default class 10 Stundenplan, put in once on first install. Edit it in the School tab. */
object Timetable {
    private fun t(h: Int, m: Int) = h * 60 + m

    val periods = listOf(
        PeriodTime(1, t(8, 0), t(8, 45)),
        PeriodTime(2, t(8, 45), t(9, 30)),
        PeriodTime(3, t(9, 30), t(10, 15)),
        PeriodTime(4, t(10, 40), t(11, 25)),
        PeriodTime(5, t(11, 25), t(12, 10)),
        PeriodTime(6, t(12, 10), t(12, 55)),
        PeriodTime(7, t(13, 0), t(13, 45)),
        PeriodTime(8, t(14, 0), t(14, 45)),
        PeriodTime(9, t(14, 45), t(15, 30)),
    )

    // name, short, colour index (TagColors)
    private val subjects = listOf(
        Triple("Mathe", "M", 5),
        Triple("Deutsch", "D", 1),
        Triple("Englisch", "E", 2),
        Triple("NT", "NT", 4),
        Triple("Sport", "Sp", 3),
        Triple("Studien", "St", 8),
        Triple("Informatik", "Inf", 6),
        Triple("Mittagsangebot", "MA", 0),
        Triple("GPG", "GPG", 7),
        Triple("WiB", "WiB", 2),
        Triple("Ethik", "Eth", 6),
        Triple("Werken / Technik / Soziales", "WTS", 3),
        Triple("Studien / Kreis", "Kr", 8),
    )

    private const val W = "Werken / Technik / Soziales"

    // Mon..Fri, period 1..9, null = Mittagspause
    private val week = listOf(
        listOf("Sport", "Sport", "NT", "NT", "NT", null, "Deutsch", "Informatik", "Informatik"),
        listOf("Englisch", "Englisch", "Mathe", "Studien", "Studien", null, "Mittagsangebot", "WiB", "Ethik"),
        listOf("Mathe", "Mathe", "Englisch", "Studien", "Studien", null, "Mittagsangebot", "GPG", "GPG"),
        listOf("Mathe", "Mathe", "Englisch", "Studien", "Studien", null, W, W, W),
        listOf("Mathe", "Studien", "Englisch", "Deutsch", "Deutsch", "Studien / Kreis"),
    )

    suspend fun seed(db: AppDb) {
        val s = db.school()
        if (s.allLessons().isNotEmpty() || s.allSubjects().isNotEmpty()) return
        s.clearPeriods()
        s.insertPeriods(periods)
        val ids = subjects.associate { (name, short, color) ->
            name to s.upsertSubject(Subject(name = name, short = short, color = color))
        }
        val lessons = week.flatMapIndexed { d, day ->
            day.mapIndexedNotNull { p, name ->
                name?.let { Lesson(day = d + 1, period = p + 1, subjectId = ids.getValue(it)) }
            }
        }
        s.insertLessons(lessons)
    }
}
