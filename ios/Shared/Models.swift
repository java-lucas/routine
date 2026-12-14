import Foundation

// The same records as the Android app, with the same JSON field names, so a backup file from
// one phone restores on the other. Every field has a default so older or newer backups load.

extension KeyedDecodingContainer {
    /// Value for the key, or the default when it is missing or null.
    func v<T: Decodable>(_ key: Key, _ def: T) -> T {
        let found: T? = try? decodeIfPresent(T.self, forKey: key)
        return found ?? def
    }
    /// Optional value: nil when missing or null.
    func o<T: Decodable>(_ key: Key) -> T? {
        let found: T? = try? decodeIfPresent(T.self, forKey: key)
        return found
    }
}

func nowMs() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

/// Weekday bitmask: Monday = bit 0 ... Sunday = bit 6.
enum Days {
    static let all = 0b1111111
    static let weekdays = 0b0011111
    static let weekend = 0b1100000
    static func has(_ mask: Int, _ dow: Int) -> Bool { mask & (1 << (dow - 1)) != 0 }
    static func toggle(_ mask: Int, _ dow: Int) -> Int { mask ^ (1 << (dow - 1)) }
}

struct Alarm: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var hour = 7
    var minute = 0
    var label = ""
    var enabled = true
    var days = 0
    /// Epoch day for a one-off alarm on a set date. Nil = next occurrence.
    var date: Int64? = nil
    var snoozeMin = 5
    var maxSnoozes = 3
    var rampSec = 30
    var volume = 100
    var vibrate = true
    /// File name in Library/Sounds, or nil for the default sound.
    var sound: String? = nil
    /// 0 none, 1 math, 2 shake
    var challenge = 0
    /// 1 easy, 2 medium, 3 hard
    var difficulty = 1
    /// Occurrences at or before this epoch millis are skipped.
    var skipUntil: Int64 = 0
    var skipHolidays = false
    var created: Int64 = nowMs()
    var wakeCheck = false

    init(id: Int64 = 0, hour: Int = 7, minute: Int = 0, label: String = "", date: Int64? = nil, snoozeMin: Int = 5, rampSec: Int = 30) {
        self.id = id; self.hour = hour; self.minute = minute; self.label = label; self.date = date
        self.snoozeMin = snoozeMin; self.rampSec = rampSec
    }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); hour = c.v(.hour, 7); minute = c.v(.minute, 0); label = c.v(.label, "")
        enabled = c.v(.enabled, true); days = c.v(.days, 0); date = c.o(.date)
        snoozeMin = c.v(.snoozeMin, 5); maxSnoozes = c.v(.maxSnoozes, 3); rampSec = c.v(.rampSec, 30)
        volume = c.v(.volume, 100); vibrate = c.v(.vibrate, true); sound = c.o(.sound)
        challenge = c.v(.challenge, 0); difficulty = c.v(.difficulty, 1); skipUntil = c.v(.skipUntil, 0)
        skipHolidays = c.v(.skipHolidays, false); created = c.v(.created, nowMs()); wakeCheck = c.v(.wakeCheck, false)
    }
}

struct RoutineBlock: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    /// 1 = Monday ... 7 = Sunday
    var day = 1
    var start = 8 * 60
    var end = 9 * 60
    var title = ""
    var note = ""
    var color = 0
    var remind = false
    var icon = ""
    /// No set time: shows as a to-do for that day.
    var untimed = false
    /// You have to be at this place during the block.
    var placeId: Int64? = nil

    init(day: Int = 1, start: Int = 8 * 60, end: Int = 9 * 60) { self.day = day; self.start = start; self.end = end }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); day = c.v(.day, 1); start = c.v(.start, 480); end = c.v(.end, 540)
        title = c.v(.title, ""); note = c.v(.note, ""); color = c.v(.color, 0); remind = c.v(.remind, false)
        icon = c.v(.icon, ""); untimed = c.v(.untimed, false); placeId = c.o(.placeId)
    }
}

struct Event: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var title = ""
    var note = ""
    var location = ""
    var date: Int64 = 0
    /// Minutes of day; nil = all day
    var start: Int? = nil
    var end: Int? = nil
    var color = 0
    /// 0 none, 1 daily, 2 weekly, 3 monthly, 4 yearly
    var `repeat` = 0
    /// Minutes before; -1 = none
    var remindMin = -1
    var icon = ""

    init(date: Int64 = 0, start: Int? = nil, end: Int? = nil) { self.date = date; self.start = start; self.end = end }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); title = c.v(.title, ""); note = c.v(.note, ""); location = c.v(.location, "")
        date = c.v(.date, 0); start = c.o(.start); end = c.o(.end); color = c.v(.color, 0)
        `repeat` = c.v(.repeat, 0); remindMin = c.v(.remindMin, -1); icon = c.v(.icon, "")
    }
}

struct Subject: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var name = ""
    var short = ""
    var color = 0
    var teacher = ""
    var room = ""

    init(name: String = "", short: String = "", color: Int = 0) { self.name = name; self.short = short; self.color = color }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); name = c.v(.name, ""); short = c.v(.short, ""); color = c.v(.color, 0)
        teacher = c.v(.teacher, ""); room = c.v(.room, "")
    }
}

struct PeriodTime: Codable, Hashable, Identifiable {
    var number: Int
    var start: Int
    var end: Int
    var id: Int { number }

    init(_ number: Int, _ start: Int, _ end: Int) { self.number = number; self.start = start; self.end = end }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        number = c.v(.number, 1); start = c.v(.start, 480); end = c.v(.end, 525)
    }
    enum CodingKeys: String, CodingKey { case number, start, end }
}

struct Lesson: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var day = 1
    var period = 1
    var subjectId: Int64 = 0
    var room = ""
    /// 0 every week, 1 A week, 2 B week
    var week = 0

    init(day: Int = 1, period: Int = 1, subjectId: Int64 = 0) { self.day = day; self.period = period; self.subjectId = subjectId }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); day = c.v(.day, 1); period = c.v(.period, 1); subjectId = c.v(.subjectId, 0)
        room = c.v(.room, ""); week = c.v(.week, 0)
    }
}

struct Holiday: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var name = ""
    var start: Int64 = 0
    var end: Int64 = 0

    init(start: Int64 = 0, end: Int64 = 0) { self.start = start; self.end = end }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); name = c.v(.name, ""); start = c.v(.start, 0); end = c.v(.end, 0)
    }
}

struct Todo: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var title = ""
    var note = ""
    var due: Int64? = nil
    var dueTime: Int? = nil
    /// 0 low, 1 normal, 2 high
    var priority = 1
    var done = false
    var doneAt: Int64? = nil
    var created: Int64 = nowMs()
    var icon = ""

    init(title: String = "") { self.title = title }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); title = c.v(.title, ""); note = c.v(.note, ""); due = c.o(.due); dueTime = c.o(.dueTime)
        priority = c.v(.priority, 1); done = c.v(.done, false); doneAt = c.o(.doneAt); created = c.v(.created, nowMs())
        icon = c.v(.icon, "")
    }
}

struct Homework: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var subjectId: Int64? = nil
    var title = ""
    var note = ""
    var due: Int64 = 0
    var done = false
    var doneAt: Int64? = nil

    init(due: Int64 = 0) { self.due = due }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); subjectId = c.o(.subjectId); title = c.v(.title, ""); note = c.v(.note, "")
        due = c.v(.due, 0); done = c.v(.done, false); doneAt = c.o(.doneAt)
    }
}

struct Exam: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var subjectId: Int64? = nil
    var title = ""
    var date: Int64 = 0
    var time: Int? = nil
    var note = ""

    init(date: Int64 = 0) { self.date = date }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); subjectId = c.o(.subjectId); title = c.v(.title, ""); date = c.v(.date, 0)
        time = c.o(.time); note = c.v(.note, "")
    }
}

struct Grade: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var subjectId: Int64 = 0
    var value = 1.0
    var weight = 1.0
    var label = ""
    var date: Int64 = 0

    init(subjectId: Int64 = 0, value: Double = 1.0, date: Int64 = 0) { self.subjectId = subjectId; self.value = value; self.date = date }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); subjectId = c.v(.subjectId, 0); value = c.v(.value, 1.0); weight = c.v(.weight, 1.0)
        label = c.v(.label, ""); date = c.v(.date, 0)
    }
}

struct Habit: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var name = ""
    var color = 0
    var days = Days.all
    var created: Int64 = nowMs()
    var icon = ""

    init(color: Int = 0) { self.color = color }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); name = c.v(.name, ""); color = c.v(.color, 0); days = c.v(.days, Days.all)
        created = c.v(.created, nowMs()); icon = c.v(.icon, "")
    }
}

struct HabitLog: Codable, Hashable {
    var habitId: Int64
    var date: Int64
}

struct SleepLog: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var start: Int64 = 0
    var end: Int64 = 0

    init(start: Int64, end: Int64) { self.start = start; self.end = end }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); start = c.v(.start, 0); end = c.v(.end, 0)
    }
}

struct FocusSession: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var start: Int64 = 0
    var minutes = 0
    var label = ""

    init(start: Int64, minutes: Int) { self.start = start; self.minutes = minutes }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); start = c.v(.start, 0); minutes = c.v(.minutes, 0); label = c.v(.label, "")
    }
}

/// Clock timers. Not part of the backup, same as on Android.
struct ClockTimer: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var label = ""
    var durationSec = 300
    /// Epoch millis when it rings, if running
    var endAt: Int64? = nil
    /// Millis left while paused
    var pausedLeft: Int64? = nil
}

/// A real place picked on the map, e.g. the gym.
struct Place: Codable, Identifiable, Hashable {
    var id: Int64 = 0
    var name = ""
    var address = ""
    var lat = 0.0
    var lon = 0.0
    /// Metres
    var radius = 150

    init() {}

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        id = c.v(.id, 0); name = c.v(.name, ""); address = c.v(.address, ""); lat = c.v(.lat, 0.0)
        lon = c.v(.lon, 0.0); radius = c.v(.radius, 150)
    }
}

/// A routine block ticked off on a day. verified = you were at its place.
struct BlockDone: Codable, Hashable {
    var blockId: Int64
    var date: Int64
    var at: Int64 = nowMs()
    var verified = false

    init(blockId: Int64, date: Int64, verified: Bool = false) { self.blockId = blockId; self.date = date; self.verified = verified }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        blockId = c.v(.blockId, 0); date = c.v(.date, 0); at = c.v(.at, 0); verified = c.v(.verified, false)
    }
}

/// One row per day for the small trackers.
struct DayLog: Codable, Hashable {
    var date: Int64
    var steps = 0
    var water = 0
    /// -1 none, 0..4 bad..great
    var mood = -1
    var note = ""

    init(date: Int64) { self.date = date }

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        date = c.v(.date, 0); steps = c.v(.steps, 0); water = c.v(.water, 0); mood = c.v(.mood, -1); note = c.v(.note, "")
    }
}

/// Android app limits, kept so they survive a round trip through an iPhone. iOS limits live in
/// ScreenLimit because iOS only hands out opaque app tokens.
struct AppLimit: Codable, Hashable {
    var pkg: String
    var minutes = 60
}

struct BackupFile: Codable {
    var version = 1
    var created: Int64 = nowMs()
    var alarms: [Alarm] = []
    var routine: [RoutineBlock] = []
    var events: [Event] = []
    var subjects: [Subject] = []
    var periods: [PeriodTime] = []
    var lessons: [Lesson] = []
    var holidays: [Holiday] = []
    var todos: [Todo] = []
    var homework: [Homework] = []
    var exams: [Exam] = []
    var grades: [Grade] = []
    var habits: [Habit] = []
    var habitLogs: [HabitLog] = []
    var sleep: [SleepLog] = []
    var focus: [FocusSession] = []
    var places: [Place] = []
    var done: [BlockDone] = []
    var days: [DayLog] = []
    var limits: [AppLimit] = []

    init() {}

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        version = c.v(.version, 1); created = c.v(.created, nowMs())
        alarms = c.v(.alarms, []); routine = c.v(.routine, []); events = c.v(.events, [])
        subjects = c.v(.subjects, []); periods = c.v(.periods, []); lessons = c.v(.lessons, [])
        holidays = c.v(.holidays, []); todos = c.v(.todos, []); homework = c.v(.homework, [])
        exams = c.v(.exams, []); grades = c.v(.grades, []); habits = c.v(.habits, [])
        habitLogs = c.v(.habitLogs, []); sleep = c.v(.sleep, []); focus = c.v(.focus, [])
        places = c.v(.places, []); done = c.v(.done, []); days = c.v(.days, []); limits = c.v(.limits, [])
    }
}

/// Everything the app keeps: the backup data plus device-only bits like running timers.
struct AppData: Codable {
    var file = BackupFile()
    var timers: [ClockTimer] = []

    init() {}

    init(from d: Decoder) throws {
        let c = try d.container(keyedBy: CodingKeys.self)
        file = c.v(.file, BackupFile()); timers = c.v(.timers, [])
    }
}

/// Next free id for a list, like an autoincrement column.
func nextId<T>(_ list: [T], _ key: KeyPath<T, Int64>) -> Int64 {
    (list.map { $0[keyPath: key] }.max() ?? 0) + 1
}
