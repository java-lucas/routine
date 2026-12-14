import Foundation

// Same rules as data/Logic.kt on Android.

/// A calendar day, stored as days since 1970-01-01 like java.time's LocalDate.toEpochDay().
struct LDate: Hashable, Comparable, Codable {
    let e: Int64

    init(_ epochDay: Int64) { e = epochDay }

    private static let utc: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "UTC")!
        return c
    }()

    static var local: Calendar { var c = Calendar(identifier: .gregorian); c.timeZone = .current; return c }

    init(_ date: Date) {
        let c = LDate.local.dateComponents([.year, .month, .day], from: date)
        self.init(year: c.year!, month: c.month!, day: c.day!)
    }

    init(year: Int, month: Int, day: Int) {
        let d = LDate.utc.date(from: DateComponents(year: year, month: month, day: day))!
        e = Int64((d.timeIntervalSince1970 / 86_400).rounded(.down))
    }

    static func today() -> LDate { LDate(Date()) }
    static func < (a: LDate, b: LDate) -> Bool { a.e < b.e }

    private var comps: DateComponents {
        LDate.utc.dateComponents([.year, .month, .day, .weekday], from: Date(timeIntervalSince1970: Double(e) * 86_400))
    }
    var year: Int { comps.year! }
    var month: Int { comps.month! }
    var day: Int { comps.day! }
    /// 1 = Monday ... 7 = Sunday
    var dow: Int { (comps.weekday! + 5) % 7 + 1 }

    func plus(_ days: Int) -> LDate { LDate(e + Int64(days)) }
    func minus(_ days: Int) -> LDate { LDate(e - Int64(days)) }
    var monday: LDate { minus(dow - 1) }
    var iso: String { String(format: "%04d-%02d-%02d", year, month, day) }
    var lengthOfMonth: Int { LDate.utc.range(of: .day, in: .month, for: Date(timeIntervalSince1970: Double(e) * 86_400))!.count }
    var firstOfMonth: LDate { LDate(year: year, month: month, day: 1) }

    func plusMonths(_ n: Int) -> LDate {
        var y = year, m = month + n
        while m > 12 { m -= 12; y += 1 }
        while m < 1 { m += 12; y -= 1 }
        let first = LDate(year: y, month: m, day: 1)
        return LDate(year: y, month: m, day: min(day, first.lengthOfMonth))
    }

    /// This day at a minute of day, in the phone's time zone.
    func at(_ minutes: Int) -> Date {
        let start = LDate.local.date(from: DateComponents(year: year, month: month, day: day))!
        return start.addingTimeInterval(Double(minutes) * 60)
    }

    func atMs(_ minutes: Int) -> Int64 { Int64(at(minutes).timeIntervalSince1970 * 1000) }
}

func msDate(_ ms: Int64) -> Date { Date(timeIntervalSince1970: Double(ms) / 1000) }
func dayOf(_ ms: Int64) -> LDate { LDate(msDate(ms)) }
func nowMin() -> Int { let c = LDate.local.dateComponents([.hour, .minute], from: Date()); return c.hour! * 60 + c.minute! }
func minOfDay(_ d: Date) -> Int { let c = LDate.local.dateComponents([.hour, .minute], from: d); return c.hour! * 60 + c.minute! }
func daysUntil(_ d: LDate) -> Int { Int(d.e - LDate.today().e) }

func fmtTime(_ min: Int, use24h: Bool = Prefs.shared.use24h) -> String {
    let h = (min / 60) % 24, m = min % 60
    if use24h { return String(format: "%02d:%02d", h, m) }
    return String(format: "%d:%02d %@", h % 12 == 0 ? 12 : h % 12, m, h < 12 ? "AM" : "PM")
}

func fmtTimeMs(_ ms: Int64) -> String { fmtTime(minOfDay(msDate(ms))) }

func fmtDuration(_ min: Int) -> String { min >= 60 ? "\(min / 60)h \(String(format: "%02d", min % 60))m" : "\(min)m" }

private func symbols(_ f: (DateFormatter) -> [String]?) -> [String] {
    let df = DateFormatter()
    df.locale = L10n.locale
    return f(df) ?? []
}

/// Short weekday name, 1 = Monday.
func dayShort(_ dow: Int) -> String {
    let s = symbols { $0.shortStandaloneWeekdaySymbols }
    return s.isEmpty ? "\(dow)" : s[dow % 7].trimmingCharacters(in: CharacterSet(charactersIn: "."))
}

func dayLong(_ dow: Int) -> String {
    let s = symbols { $0.standaloneWeekdaySymbols }
    return s.isEmpty ? "\(dow)" : s[dow % 7]
}

func monthLong(_ m: Int) -> String {
    let s = symbols { $0.standaloneMonthSymbols }
    return s.isEmpty ? "\(m)" : s[m - 1]
}

func monthShort(_ m: Int) -> String {
    let s = symbols { $0.shortStandaloneMonthSymbols }
    return s.isEmpty ? "\(m)" : s[m - 1].trimmingCharacters(in: CharacterSet(charactersIn: "."))
}

func fmtDate(_ d: LDate) -> String { "\(dayShort(d.dow)), \(d.day). \(monthShort(d.month))" }

func fmtClock(_ ms: Int64, showMs: Bool = false) -> String {
    let total = max(ms / 1000, 0)
    let h = total / 3600, m = (total % 3600) / 60, s = total % 60
    let base = h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%02d:%02d", m, s)
    return showMs ? base + String(format: ".%02d", (max(ms, 0) % 1000) / 10) : base
}

func fmtGrade(_ v: Double) -> String {
    if v.truncatingRemainder(dividingBy: 1) == 0 { return "\(Int(v))" }
    var s = String(format: "%.2f", v)
    while s.hasSuffix("0") { s.removeLast() }
    if s.hasSuffix(".") { s.removeLast() }
    return s
}

func fmtScreen(_ ms: Int64) -> String { let m = ms / 60_000; return m >= 60 ? "\(m / 60)h \(m % 60)m" : "\(m)m" }

enum School {
    /// 1 = A, 2 = B, 0 if A/B weeks are off.
    static func weekType(_ d: LDate, prefs: Prefs = .shared) -> Int {
        if !prefs.abWeeks { return 0 }
        let ref = LDate(prefs.abRef).monday
        let weeks = (d.monday.e - ref.e) / 7
        return ((weeks % 2) + 2) % 2 == 0 ? 1 : 2
    }

    static func holidayOn(_ d: LDate, _ holidays: [Holiday]) -> Holiday? {
        holidays.first { d.e >= $0.start && d.e <= $0.end }
    }

    static func lessonsOn(_ d: LDate, _ lessons: [Lesson], _ holidays: [Holiday]) -> [Lesson] {
        if holidayOn(d, holidays) != nil { return [] }
        let wt = weekType(d)
        return lessons.filter { $0.day == d.dow && ($0.week == 0 || wt == 0 || $0.week == wt) }.sorted { $0.period < $1.period }
    }

    static func average(_ grades: [Grade]) -> Double? {
        let w = grades.reduce(0) { $0 + $1.weight }
        return w <= 0 ? nil : grades.reduce(0) { $0 + $1.value * $1.weight } / w
    }
}

enum Events {
    static func occursOn(_ e: Event, _ d: LDate) -> Bool {
        let start = LDate(e.date)
        if d < start { return false }
        switch e.repeat {
        case 0: return d == start
        case 1: return true
        case 2: return d.dow == start.dow
        case 3: return d.day == start.day
        case 4: return d.day == start.day && d.month == start.month
        default: return false
        }
    }

    static func on(_ d: LDate, _ events: [Event]) -> [Event] {
        events.filter { occursOn($0, d) }.sorted { ($0.start ?? -1, $0.title) < ($1.start ?? -1, $1.title) }
    }
}

/// One thing happening on a given day, used by agenda views.
struct AgendaItem: Identifiable, Hashable {
    enum Kind: String { case event, routine, lesson }
    var kind: Kind
    var title: String
    var sub: String
    var start: Int?
    var end: Int?
    var color: Int
    var itemId: Int64
    var icon: String = ""
    var placeId: Int64? = nil
    var id: String { "\(kind.rawValue)\(itemId)" }
}

func agendaFor(_ d: LDate, _ f: BackupFile) -> [AgendaItem] {
    var out: [AgendaItem] = []
    for e in Events.on(d, f.events) {
        out.append(AgendaItem(kind: .event, title: e.title, sub: e.location, start: e.start, end: e.end, color: e.color, itemId: e.id, icon: e.icon))
    }
    for b in f.routine where b.day == d.dow {
        out.append(AgendaItem(kind: .routine, title: b.title, sub: b.note, start: b.untimed ? nil : b.start, end: b.untimed ? nil : b.end,
                              color: b.color, itemId: b.id, icon: b.icon, placeId: b.placeId))
    }
    let subj = Dictionary(f.subjects.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
    let per = Dictionary(f.periods.map { ($0.number, $0) }, uniquingKeysWith: { a, _ in a })
    for l in School.lessonsOn(d, f.lessons, f.holidays) {
        guard let s = subj[l.subjectId] else { continue }
        let p = per[l.period]
        let sub = [l.room.isEmpty ? s.room : l.room, s.teacher].filter { !$0.isEmpty }.joined(separator: " / ")
        out.append(AgendaItem(kind: .lesson, title: s.name, sub: sub, start: p?.start, end: p?.end, color: s.color, itemId: l.id))
    }
    return out.sorted { ($0.start ?? -1, $0.title) < ($1.start ?? -1, $1.title) }
}

/// Streak of consecutive scheduled days (ending today or yesterday) that were logged.
func habitStreak(_ h: Habit, _ logs: Set<Int64>) -> Int {
    var d = LDate.today()
    if !logs.contains(d.e) { d = d.minus(1) }
    var n = 0
    var guardN = 0
    while guardN < 2000 {
        guardN += 1
        if Days.has(h.days, d.dow) {
            if logs.contains(d.e) { n += 1 } else { break }
        }
        d = d.minus(1)
        if d.e < h.created / 86_400_000 - 1 { break }
    }
    return n
}

func bestStreak(_ h: Habit, _ logs: Set<Int64>) -> Int {
    guard let first = logs.min() else { return 0 }
    var best = 0, cur = 0
    var d = LDate(first)
    let end = LDate.today()
    while d <= end {
        if Days.has(h.days, d.dow) {
            if logs.contains(d.e) { cur += 1; best = max(best, cur) } else if d != end { cur = 0 }
        }
        d = d.plus(1)
    }
    return best
}

/// Muted colour palette used for tags. Index 0 is white.
let TagColors: [UInt32] = [0xFFFFFF, 0xFF6B6B, 0xFFA94D, 0xFFD43B, 0x69DB7C, 0x4DABF7, 0x9775FA, 0xF783AC, 0x868E96]

/// The day's "Takt" score, 0..100. Parts you don't use are left out.
struct Score { var total: Int; var parts: [(String, Double)] }

func taktScore(routineDone: Int, routineAll: Int, habitsDone: Int, habitsAll: Int,
               steps: Int, stepGoal: Int, sleepMin: Int?, sleepGoal: Int, screenMs: Int64?, screenGoalMin: Int) -> Score {
    var parts: [(String, Double)] = []
    if routineAll > 0 { parts.append(("routine", Double(routineDone) / Double(routineAll))) }
    if habitsAll > 0 { parts.append(("habits", Double(habitsDone) / Double(habitsAll))) }
    if steps > 0 { parts.append(("steps", min(Double(steps) / Double(max(stepGoal, 1)), 1))) }
    if let s = sleepMin { parts.append(("sleep", min(Double(s) / Double(max(sleepGoal, 1)), 1))) }
    if let ms = screenMs {
        let over = max(Double(ms) / 60_000 - Double(screenGoalMin), 0)
        parts.append(("screen", min(max(1 - over / Double(max(screenGoalMin, 1)), 0), 1)))
    }
    let total = parts.isEmpty ? 0 : Int(parts.reduce(0) { $0 + $1.1 } / Double(parts.count) * 100)
    return Score(total: total, parts: parts)
}

/// When an alarm rings next, honouring skip-next, repeat days and holidays.
func nextTrigger(_ a: Alarm, _ holidays: [Holiday], after now: Date = Date()) -> Date? {
    if a.days == 0, let date = a.date {
        let t = LDate(date).at(a.hour * 60 + a.minute)
        return t > now ? t : nil
    }
    let base = LDate(now)
    for i in 0...400 {
        let day = base.plus(i)
        let t = day.at(a.hour * 60 + a.minute)
        if t <= now { continue }
        if Int64(t.timeIntervalSince1970 * 1000) <= a.skipUntil { continue }
        if a.days != 0 && !Days.has(a.days, day.dow) { continue }
        if a.skipHolidays && holidays.contains(where: { day.e >= $0.start && day.e <= $0.end }) { continue }
        return t
    }
    return nil
}

func nextAlarm(_ f: BackupFile) -> (Alarm, Date)? {
    f.alarms.filter(\.enabled).compactMap { a in nextTrigger(a, f.holidays).map { (a, $0) } }.min { $0.1 < $1.1 }
}

/// Default class 10 Stundenplan, put in once on first start. Same as Timetable.kt.
enum Timetable {
    private static func t(_ h: Int, _ m: Int) -> Int { h * 60 + m }

    static let periods = [
        PeriodTime(1, t(8, 0), t(8, 45)), PeriodTime(2, t(8, 45), t(9, 30)), PeriodTime(3, t(9, 30), t(10, 15)),
        PeriodTime(4, t(10, 40), t(11, 25)), PeriodTime(5, t(11, 25), t(12, 10)), PeriodTime(6, t(12, 10), t(12, 55)),
        PeriodTime(7, t(13, 0), t(13, 45)), PeriodTime(8, t(14, 0), t(14, 45)), PeriodTime(9, t(14, 45), t(15, 30)),
    ]

    private static let subjects: [(String, String, Int)] = [
        ("Mathe", "M", 5), ("Deutsch", "D", 1), ("Englisch", "E", 2), ("NT", "NT", 4), ("Sport", "Sp", 3),
        ("Studien", "St", 8), ("Informatik", "Inf", 6), ("Mittagsangebot", "MA", 0), ("GPG", "GPG", 7),
        ("WiB", "WiB", 2), ("Ethik", "Eth", 6), ("Werken / Technik / Soziales", "WTS", 3), ("Studien / Kreis", "Kr", 8),
    ]

    private static let w = "Werken / Technik / Soziales"

    // Mon..Fri, period 1..9, nil = Mittagspause
    private static let week: [[String?]] = [
        ["Sport", "Sport", "NT", "NT", "NT", nil, "Deutsch", "Informatik", "Informatik"],
        ["Englisch", "Englisch", "Mathe", "Studien", "Studien", nil, "Mittagsangebot", "WiB", "Ethik"],
        ["Mathe", "Mathe", "Englisch", "Studien", "Studien", nil, "Mittagsangebot", "GPG", "GPG"],
        ["Mathe", "Mathe", "Englisch", "Studien", "Studien", nil, w, w, w],
        ["Mathe", "Studien", "Englisch", "Deutsch", "Deutsch", "Studien / Kreis"],
    ]

    static func seed(_ f: inout BackupFile) {
        if !f.lessons.isEmpty || !f.subjects.isEmpty { return }
        f.periods = periods
        var ids: [String: Int64] = [:]
        for (i, s) in subjects.enumerated() {
            var sub = Subject(name: s.0, short: s.1, color: s.2)
            sub.id = Int64(i + 1)
            f.subjects.append(sub)
            ids[s.0] = sub.id
        }
        var id: Int64 = 1
        for (d, day) in week.enumerated() {
            for (p, name) in day.enumerated() {
                guard let name, let sid = ids[name] else { continue }
                var l = Lesson(day: d + 1, period: p + 1, subjectId: sid)
                l.id = id
                id += 1
                f.lessons.append(l)
            }
        }
    }
}
