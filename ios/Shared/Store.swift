import Foundation
import Observation

/// All of Takt's data in one JSON file in the app group, so widgets and intents can read it.
/// The file uses the Android backup format, which keeps backups working across both phones.
@Observable
final class Store {
    static let shared = Store()

    private(set) var data = AppData()
    var f: BackupFile { data.file }

    /// Called after every change, for re-scheduling alarms, reminders and widgets. Set by the app.
    @ObservationIgnored var onChange: (() -> Void)?

    @ObservationIgnored private let url = AppGroup.container.appendingPathComponent("takt.json")
    @ObservationIgnored private var stamp: Date?

    init() { load() }

    func load() {
        guard let raw = try? Data(contentsOf: url) else { return }
        if let d = try? JSONDecoder().decode(AppData.self, from: raw) { data = d }
        stamp = (try? FileManager.default.attributesOfItem(atPath: url.path))?[.modificationDate] as? Date
    }

    /// Re-reads the file if something else (an intent, a widget button) wrote it.
    func reloadIfChanged() {
        let m = (try? FileManager.default.attributesOfItem(atPath: url.path))?[.modificationDate] as? Date
        if m != stamp { load() }
    }

    private func persist() {
        let enc = JSONEncoder()
        enc.outputFormatting = [.sortedKeys]
        if let raw = try? enc.encode(data) {
            try? raw.write(to: url, options: .atomic)
            stamp = (try? FileManager.default.attributesOfItem(atPath: url.path))?[.modificationDate] as? Date
        }
    }

    /// Changes the data, saves it and lets alarms, reminders and widgets catch up.
    func save(_ change: (inout BackupFile) -> Void) {
        change(&data.file)
        persist()
        onChange?()
    }

    func saveTimers(_ change: (inout [ClockTimer]) -> Void) {
        change(&data.timers)
        persist()
        onChange?()
    }

    /// Replaces everything with a backup's contents.
    func replace(with file: BackupFile) {
        data.file = file
        persist()
        onChange?()
    }
}

// Upserts and deletes, the way the Room DAOs did it.
extension BackupFile {
    @discardableResult
    mutating func upsert(_ a: Alarm) -> Int64 {
        if a.id != 0, let i = alarms.firstIndex(where: { $0.id == a.id }) { alarms[i] = a; return a.id }
        var n = a; n.id = a.id != 0 ? a.id : nextId(alarms, \.id); alarms.append(n); alarms.sort { ($0.hour, $0.minute) < ($1.hour, $1.minute) }; return n.id
    }

    mutating func upsert(_ b: RoutineBlock) {
        if b.id != 0, let i = routine.firstIndex(where: { $0.id == b.id }) { routine[i] = b; return }
        var n = b; n.id = nextId(routine, \.id); routine.append(n)
    }

    mutating func upsert(_ e: Event) {
        if e.id != 0, let i = events.firstIndex(where: { $0.id == e.id }) { events[i] = e; return }
        var n = e; n.id = nextId(events, \.id); events.append(n)
    }

    mutating func upsert(_ s: Subject) {
        if s.id != 0, let i = subjects.firstIndex(where: { $0.id == s.id }) { subjects[i] = s; return }
        var n = s; n.id = nextId(subjects, \.id); subjects.append(n)
    }

    mutating func upsert(_ p: PeriodTime) {
        if let i = periods.firstIndex(where: { $0.number == p.number }) { periods[i] = p } else { periods.append(p) }
        periods.sort { $0.number < $1.number }
    }

    mutating func upsert(_ l: Lesson) {
        if l.id != 0, let i = lessons.firstIndex(where: { $0.id == l.id }) { lessons[i] = l; return }
        var n = l; n.id = nextId(lessons, \.id); lessons.append(n)
    }

    mutating func upsert(_ h: Holiday) {
        if h.id != 0, let i = holidays.firstIndex(where: { $0.id == h.id }) { holidays[i] = h; return }
        var n = h; n.id = nextId(holidays, \.id); holidays.append(n)
    }

    mutating func upsert(_ t: Todo) {
        if t.id != 0, let i = todos.firstIndex(where: { $0.id == t.id }) { todos[i] = t; return }
        var n = t; n.id = nextId(todos, \.id); todos.append(n)
    }

    mutating func upsert(_ h: Homework) {
        if h.id != 0, let i = homework.firstIndex(where: { $0.id == h.id }) { homework[i] = h; return }
        var n = h; n.id = nextId(homework, \.id); homework.append(n)
    }

    mutating func upsert(_ e: Exam) {
        if e.id != 0, let i = exams.firstIndex(where: { $0.id == e.id }) { exams[i] = e; return }
        var n = e; n.id = nextId(exams, \.id); exams.append(n)
    }

    mutating func upsert(_ g: Grade) {
        if g.id != 0, let i = grades.firstIndex(where: { $0.id == g.id }) { grades[i] = g; return }
        var n = g; n.id = nextId(grades, \.id); grades.append(n)
    }

    mutating func upsert(_ h: Habit) {
        if h.id != 0, let i = habits.firstIndex(where: { $0.id == h.id }) { habits[i] = h; return }
        var n = h; n.id = nextId(habits, \.id); habits.append(n)
    }

    mutating func upsert(_ s: SleepLog) {
        if s.id != 0, let i = sleep.firstIndex(where: { $0.id == s.id }) { sleep[i] = s; return }
        var n = s; n.id = nextId(sleep, \.id); sleep.append(n)
    }

    mutating func upsert(_ p: Place) {
        if p.id != 0, let i = places.firstIndex(where: { $0.id == p.id }) { places[i] = p; return }
        var n = p; n.id = nextId(places, \.id); places.append(n)
    }

    mutating func upsert(_ d: DayLog) {
        if let i = days.firstIndex(where: { $0.date == d.date }) { days[i] = d } else { days.append(d) }
    }

    mutating func insert(_ s: FocusSession) {
        var n = s; n.id = nextId(focus, \.id); focus.append(n)
    }

    mutating func toggleHabit(_ habitId: Int64, _ day: Int64) {
        let l = HabitLog(habitId: habitId, date: day)
        if let i = habitLogs.firstIndex(of: l) { habitLogs.remove(at: i) } else { habitLogs.append(l) }
    }

    mutating func markDone(_ d: BlockDone) {
        done.removeAll { $0.blockId == d.blockId && $0.date == d.date }
        done.append(d)
    }

    mutating func unmarkDone(_ blockId: Int64, _ day: Int64) {
        done.removeAll { $0.blockId == blockId && $0.date == day }
    }

    func dayLog(_ day: Int64) -> DayLog { days.first { $0.date == day } ?? DayLog(date: day) }

    func subject(_ id: Int64?) -> Subject? { id.flatMap { i in subjects.first { $0.id == i } } }
}
