import AppIntents
import SwiftUI
import WidgetKit

// One widget per feature, the same set as FeatureWidgets.kt on Android. They share one card:
// a label in the feature's hue over a halftone corner, a dot-matrix value, a short line, an
// optional list and an optional button. Bundles nest because one builder holds at most ten.

struct FeatureBundleA: WidgetBundle {
    var body: some Widget {
        RoutineWidget()
        CalendarWidget()
        TimetableWidget()
        HomeworkWidget()
        ExamsWidget()
        GradesWidget()
        TodosWidget()
        FeatureBundleB().body
    }
}

struct FeatureBundleB: WidgetBundle {
    var body: some Widget {
        HabitsWidget()
        FocusWidget()
        TimersWidget()
        WaterWidget()
        BlockerWidget()
        ScoreWidget()
    }
}

/// What a feature widget shows.
struct FeatureData {
    var label: String
    var route: String
    var value: String
    var valueHue: Color = C.text
    var sub: String = ""
    var rows: [String] = []
    var live = false
    var water = false
}

private func clock(_ m: Int) -> String { "\(m / 60):" + String(format: "%02d", m % 60) }

struct FeatureCard: View {
    var d: FeatureData
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let hue = Hue.of(d.route)
        Group {
            switch family {
            case .accessoryRectangular:
                VStack(alignment: .leading, spacing: 1) {
                    Text(d.label.uppercased()).font(.system(size: 11, design: .monospaced)).widgetAccentable()
                    Text(d.value).font(.system(size: 22, weight: .bold)).monospacedDigit().lineLimit(1)
                    if !d.sub.isEmpty { Text(d.sub).font(.caption).lineLimit(1) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            case .accessoryInline:
                Text("\(d.label) \(d.value)")
            default:
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Text(d.label.uppercased()).font(.system(size: 11, design: .monospaced)).tracking(1.1)
                            .foregroundStyle(hue).lineLimit(1)
                        Spacer(minLength: 0)
                        if d.live { Circle().fill(C.red).frame(width: 8, height: 8) }
                    }
                    DotText(text: d.value, dot: 4.2, color: d.valueHue, faint: false, animate: false)
                        .padding(.top, 12)
                    if !d.sub.isEmpty {
                        Text(d.sub).font(.system(size: 13)).foregroundStyle(C.dim).lineLimit(1).padding(.top, 8)
                    }
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(Array(d.rows.prefix(family == .systemSmall ? 2 : 4).enumerated()), id: \.offset) { _, r in
                            Text(r).font(.system(size: 13)).foregroundStyle(C.text).lineLimit(1)
                        }
                    }
                    .padding(.top, 8)
                    Spacer(minLength: 0)
                    if d.water {
                        Button(intent: AddWaterIntent()) {
                            Text(L("ios_w_add_water")).font(.system(size: 14, weight: .bold)).foregroundStyle(C.bg)
                                .frame(maxWidth: .infinity, minHeight: 36)
                                .background(hue, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            }
        }
        .widgetURL(URL(string: "takt://\(d.route)"))
        .containerBackground(for: .widget) {
            ZStack(alignment: .topTrailing) {
                Color.black
                if family == .systemSmall || family == .systemMedium || family == .systemLarge {
                    Halftone(step: 9)
                        .fill(RadialGradient(colors: [hue.opacity(0.5), hue.opacity(0.05)], center: .topTrailing, startRadius: 0, endRadius: 150))
                        .frame(width: 130, height: 96)
                }
            }
        }
    }
}

/// Builds a widget of one feature from the shared timeline.
private func feature(_ kind: String, _ name: String, build: @escaping (BackupFile, Date) -> FeatureData) -> some WidgetConfiguration {
    StaticConfiguration(kind: kind, provider: TaktProvider()) { e in
        FeatureCard(d: build(e.file, e.date))
    }
    .configurationDisplayName(name)
    .description(L("ios_w_desc"))
    .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryInline])
}

struct RoutineWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-routine", L("week_title")) { f, date in
            let now = minOfDay(date)
            let d = LDate(date)
            let blocks = f.routine.filter { $0.day == d.dow }.sorted { $0.start < $1.start }
            let cur = blocks.first { !$0.untimed && now >= $0.start && now < $0.end }
            let next = blocks.first { !$0.untimed && $0.start > now }
            var data = FeatureData(label: L("week_title"), route: "week", value: "--:--", sub: L("nothing_today"))
            if let cur { data.value = clock(cur.end - now); data.sub = cur.title; data.live = true }
            else if let next { data.value = fmtTime(next.start); data.sub = next.title }
            data.rows = blocks.filter { ($0.untimed || $0.end > now) && $0.id != cur?.id && $0.id != next?.id }
                .map { $0.untimed ? $0.title : "\(fmtTime($0.start))  \($0.title)" }
            return data
        }
    }
}

struct CalendarWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-calendar", L("tab_calendar")) { f, date in
            let d = LDate(date)
            let up = (0..<14).flatMap { i -> [(LDate, Event)] in
                let day = d.plus(i)
                return Events.on(day, f.events).sorted { ($0.start ?? -1) < ($1.start ?? -1) }.map { (day, $0) }
            }
            guard let first = up.first else {
                return FeatureData(label: L("tab_calendar"), route: "calendar", value: "--", sub: L("nothing_planned"))
            }
            let (day, e) = first
            let value = day == d ? (e.start.map(fmtTime) ?? dayShort(day.dow).uppercased()) : "\(day.day).\(day.month)."
            return FeatureData(label: L("tab_calendar"), route: "calendar", value: value, sub: e.title,
                               rows: up.dropFirst().map { "\(dayShort($0.0.dow)) \($0.0.day).  \($0.1.start.map { fmtTime($0) + "  " } ?? "")\($0.1.title)" })
        }
    }
}

struct TimetableWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-timetable", L("timetable")) { f, date in
            let now = minOfDay(date)
            let today = LDate(date)
            let periods = Dictionary(f.periods.map { ($0.number, $0) }, uniquingKeysWith: { a, _ in a })
            var d = today
            var on = School.lessonsOn(d, f.lessons, f.holidays).sorted { $0.period < $1.period }
            if on.isEmpty || on.allSatisfy({ (periods[$0.period]?.end ?? 0) <= now }) {
                for i in 1...7 {
                    let n = today.plus(i)
                    let l = School.lessonsOn(n, f.lessons, f.holidays)
                    if !l.isEmpty { d = n; on = l.sorted { $0.period < $1.period }; break }
                }
            }
            let isToday = d == today
            let left = isToday ? on.filter { (periods[$0.period]?.end ?? 0) > now } : on
            guard let first = left.first else {
                return FeatureData(label: L("timetable"), route: "school", value: "--", sub: L("nothing_today"))
            }
            let s = f.subject(first.subjectId)
            let short = (s?.short.isEmpty == false ? s!.short : String((s?.name ?? "?").prefix(3))).uppercased()
            let live = isToday && (periods[first.period].map { now >= $0.start } ?? false)
            let sub = [isToday ? nil : dayShort(d.dow), periods[first.period].map { fmtTime($0.start) }, s?.name, first.room.isEmpty ? nil : first.room]
                .compactMap { $0 }.joined(separator: "  ")
            return FeatureData(label: L("timetable"), route: "school", value: short, sub: sub,
                               rows: left.dropFirst().map { "\($0.period)  \(f.subject($0.subjectId)?.name ?? "?")\($0.room.isEmpty ? "" : "  \($0.room)")" },
                               live: live)
        }
    }
}

struct HomeworkWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-homework", L("homework")) { f, date in
            let open = f.homework.filter { !$0.done }.sorted { $0.due < $1.due }
            let d = LDate(date).e
            return FeatureData(label: L("homework"), route: "homework", value: "\(open.count)",
                               sub: open.isEmpty ? L("no_homework") : L("n_open", open.count),
                               rows: open.map { h in
                                   let what = [f.subject(h.subjectId)?.name, h.title.isEmpty ? nil : h.title].compactMap { $0 }.joined(separator: ": ")
                                   return "\(dayShort(LDate(h.due).dow))  \(what)\(h.due < d ? "  !" : "")"
                               })
        }
    }
}

struct ExamsWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-exams", L("exams")) { f, date in
            let d = LDate(date).e
            let up = f.exams.filter { $0.date >= d }.sorted { $0.date < $1.date }
            guard let first = up.first else {
                return FeatureData(label: L("exams"), route: "exams", value: "--", sub: L("no_exams"))
            }
            let n = Int(first.date - d)
            return FeatureData(label: L("exams"), route: "exams", value: "\(n)", valueHue: Hue.exam,
                               sub: (f.subject(first.subjectId)?.name ?? first.title) + "  " + LP("in_days", n),
                               rows: up.dropFirst().map { "\($0.date - d)d  \(f.subject($0.subjectId)?.name ?? $0.title)" })
        }
    }
}

struct GradesWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-grades", L("grades")) { f, _ in
            let per = f.subjects.compactMap { s in School.average(f.grades.filter { $0.subjectId == s.id }).map { (s, $0) } }
            let overall = per.isEmpty ? nil : per.map(\.1).reduce(0, +) / Double(per.count)
            return FeatureData(label: L("grades"), route: "grades", value: overall.map { String(format: "%.1f", $0) } ?? "-.-",
                               sub: L("average"), rows: per.sorted { $0.0.name < $1.0.name }.map { "\(fmtGrade($0.1))  \($0.0.name)" })
        }
    }
}

struct TodosWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-todos", L("todos")) { f, date in
            let d = LDate(date).e
            let open = f.todos.filter { !$0.done }.sorted { ($0.due ?? .max, -$0.priority) < ($1.due ?? .max, -$1.priority) }
            return FeatureData(label: L("todos"), route: "todos", value: "\(open.count)",
                               sub: open.isEmpty ? L("nothing_here") : L("n_open", open.count),
                               rows: open.map { (($0.due.map { $0 < d } ?? false) ? "!  " : "\u{25CB}  ") + $0.title })
        }
    }
}

struct HabitsWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-habits", L("habits")) { f, date in
            let d = LDate(date)
            let due = f.habits.filter { Days.has($0.days, d.dow) }
            let done = Set(f.habitLogs.filter { $0.date == d.e }.map(\.habitId))
            let n = due.filter { done.contains($0.id) }.count
            return FeatureData(label: L("habits"), route: "habits", value: "\(n)/\(due.count)",
                               sub: due.isEmpty ? L("no_habits") : L("habits_today"),
                               rows: due.sorted { !done.contains($0.id) && done.contains($1.id) }
                                   .map { (done.contains($0.id) ? "\u{25CF}  " : "\u{25CB}  ") + $0.name })
        }
    }
}

struct FocusWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-focus", L("focus")) { f, date in
            let start = Int64(Calendar.current.startOfDay(for: date).timeIntervalSince1970 * 1000)
            let mins = f.focus.filter { $0.start >= start }.reduce(0) { $0 + $1.minutes }
            let week = (1...6).compactMap { i -> String? in
                let s = start - Int64(i) * 86_400_000
                let m = f.focus.filter { $0.start >= s && $0.start < s + 86_400_000 }.reduce(0) { $0 + $1.minutes }
                return m > 0 ? "\(dayShort(LDate(date).plus(-i).dow))  \(fmtDuration(m))" : nil
            }
            return FeatureData(label: L("focus"), route: "focus", value: clock(mins), sub: L("focus_today", fmtDuration(mins)), rows: week)
        }
    }
}

struct TimersWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-timers", L("ios_w_timers")) { _, date in
            let now = Int64(date.timeIntervalSince1970 * 1000)
            let running = Store.shared.data.timers.filter { ($0.endAt ?? 0) > now }.sorted { $0.endAt! < $1.endAt! }
            guard let first = running.first else {
                return FeatureData(label: L("ios_w_timers"), route: "clock", value: "--:--", sub: L("no_timers"))
            }
            let left = Int((first.endAt! - now) / 60_000) + 1
            return FeatureData(label: L("ios_w_timers"), route: "clock", value: clock(left),
                               sub: first.label.isEmpty ? fmtTime(minOfDay(msDate(first.endAt!))) : first.label,
                               rows: running.dropFirst().map { "\(fmtDuration(Int(($0.endAt! - now) / 60_000) + 1))  \($0.label)" },
                               live: true)
        }
    }
}

struct WaterWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-water", L("water")) { f, date in
            let n = f.dayLog(LDate(date).e).water
            let goal = Prefs.shared.waterGoal
            return FeatureData(label: L("water"), route: "journal", value: "\(n)/\(goal)",
                               sub: String(repeating: "\u{25CF}", count: min(n, goal)) + String(repeating: "\u{25CB}", count: max(goal - n, 0)),
                               water: true)
        }
    }
}

struct BlockerWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-blocker", L("blocker_title")) { _, _ in
            let on = Prefs.shared.blocker
            return FeatureData(label: L("blocker_title"), route: "blocker", value: L(on ? "ios_w_on" : "ios_w_off").uppercased(),
                               valueHue: on ? C.text : C.faint, sub: L("blocker_sub"))
        }
    }
}

struct ScoreWidget: Widget {
    var body: some WidgetConfiguration {
        feature("f-score", L("ios_w_score")) { f, date in
            let d = LDate(date)
            let blocks = f.routine.filter { $0.day == d.dow }
            let done = Set(f.done.filter { $0.date == d.e }.map(\.blockId))
            let due = f.habits.filter { Days.has($0.days, d.dow) }
            let logs = Set(f.habitLogs.filter { $0.date == d.e }.map(\.habitId))
            let sleep = f.sleep.filter { $0.end > Int64(date.timeIntervalSince1970 * 1000) - 20 * 3_600_000 }.max { $0.end < $1.end }
            let s = taktScore(routineDone: blocks.filter { done.contains($0.id) }.count, routineAll: blocks.count,
                              habitsDone: due.filter { logs.contains($0.id) }.count, habitsAll: due.count,
                              steps: f.dayLog(d.e).steps, stepGoal: Prefs.shared.stepGoal,
                              sleepMin: sleep.map { Int(($0.end - $0.start) / 60_000) }, sleepGoal: Prefs.shared.sleepGoalMin,
                              screenMs: nil, screenGoalMin: Prefs.shared.screenGoalMin)
            return FeatureData(label: L("ios_w_score"), route: "stats", value: "\(s.total)", valueHue: Hue.stats, sub: L("ios_w_score"))
        }
    }
}
