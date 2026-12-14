import SwiftUI
import UniformTypeIdentifiers
import UserNotifications

// MARK: Stats

struct StatsScreen: View {
    var back: () -> Void

    var body: some View {
        let f = Store.shared.f
        let days = (0...6).map { LDate.today().minus(6 - $0) }
        let labels = days.map { String(dayShort($0.dow).prefix(2)) }
        let weekStart = nowMs() - 7 * 86_400_000
        let doneWeek = f.todos.filter { $0.done && ($0.doneAt ?? 0) > weekStart }.count
            + f.homework.filter { $0.done && ($0.doneAt ?? 0) > weekStart }.count
        let focusPerDay = days.map { d in Double(f.focus.filter { dayOf($0.start) == d }.reduce(0) { $0 + $1.minutes }) }
        let habitScheduled = days.reduce(0) { n, d in n + f.habits.filter { Days.has($0.days, d.dow) }.count }
        let habitDone = f.habitLogs.filter { $0.date >= days[0].e && $0.date <= days[6].e }.count
        let habitRate: Int? = habitScheduled == 0 ? nil : min(100, 100 * habitDone / habitScheduled)
        let nights = f.sleep.filter { $0.end > weekStart }
        let avgSleep: Int? = nights.isEmpty ? nil : Int(nights.reduce(0) { $0 + ($1.end - $1.start) / 60_000 }) / nights.count
        let routineMin = f.routine.reduce(0) { $0 + max(0, $1.end - $1.start) }
        let habitsPerDay = days.map { d in Double(f.habitLogs.filter { $0.date == d.e }.count) }

        Page(L("stats"), accent: Hue.stats, sub: L("last_7_days"), onBack: back) {
            Card {
                HStack {
                    Stat("\(doneWeek)", L("tasks_done"))
                    Stat(fmtDuration(Int(focusPerDay.reduce(0, +))), L("focus_time"))
                }
                HStack {
                    Stat(habitRate.map { "\($0)%" } ?? "-", L("habit_rate"))
                    Stat(avgSleep.map { fmtDuration($0) } ?? "-", L("avg_sleep"))
                }
                .padding(.top, 18)
            }
            .padding(.bottom, 12)
            Card {
                Label(L("focus_per_day"))
                BarChart(values: focusPerDay, labels: labels).padding(.top, 12)
            }
            .padding(.bottom, 12)
            Card {
                Label(L("habits_per_day"))
                BarChart(values: habitsPerDay, labels: labels).padding(.top, 12)
            }
            .padding(.bottom, 12)
            Card {
                Label(L("your_week"))
                HStack {
                    Stat("\(f.lessons.count)", L("lessons_week"))
                    Stat(fmtDuration(routineMin), L("routine_planned"))
                }
                .padding(.top, 12)
                HStack {
                    Stat("\(f.todos.filter { !$0.done }.count)", L("open_todos"))
                    Stat("\(f.events.count)", L("events_total"))
                }
                .padding(.top, 18)
            }
        }
    }
}

// MARK: Search

private struct Hit: Identifiable {
    var id: String
    var title: String
    var sub: String
    var kind: String
    var color: Int
}

struct SearchScreen: View {
    var back: () -> Void
    var nav: Nav
    @State private var q = ""
    @FocusState private var focused: Bool

    private func hits() -> [Hit] {
        let t = q.trimmingCharacters(in: .whitespaces).lowercased()
        guard t.count >= 2 else { return [] }
        let f = Store.shared.f
        func m(_ s: String?...) -> Bool { s.contains { $0?.lowercased().contains(t) == true } }
        var out: [Hit] = []
        for e in f.events where m(e.title, e.note, e.location) {
            out.append(Hit(id: "e\(e.id)", title: e.title, sub: "\(L("kind_event"))  /  \(fmtDate(LDate(e.date)))", kind: "calendar", color: e.color))
        }
        for x in f.todos where m(x.title, x.note) {
            out.append(Hit(id: "t\(x.id)", title: x.title, sub: L("todos"), kind: "todos", color: 0))
        }
        for h in f.homework where m(h.title, h.note, f.subject(h.subjectId)?.name) {
            let title = [f.subject(h.subjectId)?.name, h.title].compactMap { $0 }.joined(separator: ": ")
            out.append(Hit(id: "h\(h.id)", title: title, sub: "\(L("homework"))  /  \(fmtDate(LDate(h.due)))", kind: "homework", color: 0))
        }
        for e in f.exams where m(e.title, e.note, f.subject(e.subjectId)?.name) {
            let title = [f.subject(e.subjectId)?.name, e.title.isEmpty ? nil : e.title].compactMap { $0 }.joined(separator: ": ")
            out.append(Hit(id: "x\(e.id)", title: title, sub: "\(L("exam"))  /  \(fmtDate(LDate(e.date)))", kind: "exams", color: 0))
        }
        for s in f.subjects where m(s.name, s.teacher, s.room, s.short) {
            out.append(Hit(id: "s\(s.id)", title: s.name, sub: "\(L("subject"))  /  \(s.teacher)", kind: "subjects", color: s.color))
        }
        for b in f.routine where m(b.title, b.note) {
            out.append(Hit(id: "r\(b.id)", title: b.title, sub: "\(L("kind_routine"))  /  \(dayShort(b.day)) \(fmtTime(b.start))", kind: "week", color: b.color))
        }
        for a in f.alarms where m(a.label) {
            out.append(Hit(id: "a\(a.id)", title: a.label, sub: "\(L("alarm"))  /  \(fmtTime(a.hour * 60 + a.minute))", kind: "alarms", color: 0))
        }
        for h in f.habits where m(h.name) {
            out.append(Hit(id: "b\(h.id)", title: h.name, sub: L("habits"), kind: "habits", color: h.color))
        }
        return out
    }

    var body: some View {
        let list = hits()
        Page(L("search"), onBack: back) {
            Field(L("search_hint"), $q).focused($focused).padding(.bottom, 12)
            if q.trimmingCharacters(in: .whitespaces).count >= 2 && list.isEmpty { Empty(L("no_results"), icon: "magnifyingglass") }
            ForEach(list) { h in
                ListRow(h.title, h.sub, color: tag(h.color), onTap: {
                    switch h.kind {
                    case "calendar", "week", "alarms": nav.setTab(h.kind)
                    case "homework", "exams", "subjects": nav.setTab("school"); nav.go(h.kind)
                    default: nav.setTab("today"); nav.go(h.kind)
                    }
                })
            }
        }
        .onAppear { focused = true }
    }
}

// MARK: Calendar files

enum Ics {
    private static func fmt(_ pattern: String, utc: Bool = false) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.calendar = Calendar(identifier: .gregorian)
        f.timeZone = utc ? TimeZone(identifier: "UTC") : .current
        f.dateFormat = pattern
        return f
    }

    private static func esc(_ s: String) -> String {
        s.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: ";", with: "\\;")
            .replacingOccurrences(of: ",", with: "\\,").replacingOccurrences(of: "\n", with: "\\n")
    }

    private static func unesc(_ s: String) -> String {
        s.replacingOccurrences(of: "\\n", with: "\n").replacingOccurrences(of: "\\N", with: "\n")
            .replacingOccurrences(of: "\\,", with: ",").replacingOccurrences(of: "\\;", with: ";")
            .replacingOccurrences(of: "\\\\", with: "\\")
    }

    static func export(_ events: [Event]) -> String {
        let dt = fmt("yyyyMMdd'T'HHmmss")
        let d = fmt("yyyyMMdd")
        let stamp = fmt("yyyyMMdd'T'HHmmss", utc: true).string(from: Date()) + "Z"
        var s = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Routine//EN\r\nCALSCALE:GREGORIAN\r\n"
        for e in events {
            let date = LDate(e.date)
            s += "BEGIN:VEVENT\r\nUID:routine-\(e.id)@local\r\nDTSTAMP:\(stamp)\r\n"
            if let start = e.start {
                s += "DTSTART:\(dt.string(from: date.at(start)))\r\n"
                s += "DTEND:\(dt.string(from: date.at(e.end ?? start + 60)))\r\n"
            } else {
                s += "DTSTART;VALUE=DATE:\(d.string(from: date.at(0)))\r\n"
                s += "DTEND;VALUE=DATE:\(d.string(from: date.plus(1).at(0)))\r\n"
            }
            s += "SUMMARY:\(esc(e.title))\r\n"
            if !e.location.isEmpty { s += "LOCATION:\(esc(e.location))\r\n" }
            if !e.note.isEmpty { s += "DESCRIPTION:\(esc(e.note))\r\n" }
            let freq = [1: "DAILY", 2: "WEEKLY", 3: "MONTHLY", 4: "YEARLY"][e.repeat]
            if let freq { s += "RRULE:FREQ=\(freq)\r\n" }
            if e.remindMin >= 0 {
                s += "BEGIN:VALARM\r\nACTION:DISPLAY\r\nDESCRIPTION:\(esc(e.title))\r\nTRIGGER:-PT\(e.remindMin)M\r\nEND:VALARM\r\n"
            }
            s += "END:VEVENT\r\n"
        }
        return s + "END:VCALENDAR\r\n"
    }

    /// Day and minute of day (nil for all-day).
    private static func parseDate(_ value: String, _ params: String) -> (LDate, Int?)? {
        let v = value.trimmingCharacters(in: .whitespaces)
        if params.contains("VALUE=DATE") || v.count == 8 {
            guard let date = fmt("yyyyMMdd").date(from: String(v.prefix(8))) else { return nil }
            return (LDate(date), nil)
        }
        guard let date = fmt("yyyyMMdd'T'HHmmss", utc: v.hasSuffix("Z")).date(from: String(v.prefix(15))) else { return nil }
        return (LDate(date), minOfDay(date))
    }

    static func parse(_ raw: String) -> [Event] {
        let lines = raw.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\n ", with: "")
            .replacingOccurrences(of: "\n\t", with: "").components(separatedBy: "\n")
        var out: [Event] = []
        var cur: [String: (String, String)]?
        var inAlarm = false
        var trigger: String?
        for line in lines {
            if line == "BEGIN:VEVENT" { cur = [:]; trigger = nil; continue }
            if line == "BEGIN:VALARM" { inAlarm = true; continue }
            if line == "END:VALARM" { inAlarm = false; continue }
            if line == "END:VEVENT" {
                guard let m = cur, let start = m["DTSTART"], let parsed = parseDate(start.1, start.0) else { cur = nil; continue }
                cur = nil
                let endMin = m["DTEND"].flatMap { parseDate($0.1, $0.0) }?.1
                var e = Event(date: parsed.0.e, start: parsed.1, end: parsed.1 == nil ? nil : endMin)
                e.title = unesc(m["SUMMARY"]?.1 ?? "?")
                e.note = unesc(m["DESCRIPTION"]?.1 ?? "")
                e.location = unesc(m["LOCATION"]?.1 ?? "")
                let rr = m["RRULE"]?.1 ?? ""
                e.repeat = rr.contains("FREQ=DAILY") ? 1 : rr.contains("FREQ=WEEKLY") ? 2 : rr.contains("FREQ=MONTHLY") ? 3 : rr.contains("FREQ=YEARLY") ? 4 : 0
                if let t = trigger, let r = t.range(of: #"(\d+)([MHD])"#, options: .regularExpression) {
                    let part = t[r]
                    let n = Int(part.dropLast()) ?? 0
                    e.remindMin = part.last == "H" ? n * 60 : part.last == "D" ? n * 1440 : n
                }
                out.append(e)
                continue
            }
            guard cur != nil, let idx = line.firstIndex(of: ":"), idx != line.startIndex else { continue }
            let head = String(line[..<idx])
            let value = String(line[line.index(after: idx)...])
            let parts = head.split(separator: ";", maxSplits: 1).map(String.init)
            let name = parts[0]
            let params = parts.count > 1 ? parts[1] : ""
            if inAlarm {
                if name == "TRIGGER" { trigger = value }
            } else {
                cur?[name] = (params, value)
            }
        }
        return out
    }
}

/// A file for the share/export sheet.
struct DataDoc: FileDocument {
    static var readableContentTypes: [UTType] { [.json, .calendarEvent, .data] }
    var data: Data

    init(_ data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

// MARK: Settings

private enum FileJob { case restore, icsIn }

struct SettingsScreen: View {
    var back: () -> Void
    @State private var alarmsOk = true
    @State private var notifOk = true
    @State private var bgOk = true
    @State private var exportDoc: DataDoc?
    @State private var exportType: UTType = .json
    @State private var exportName = ""
    @State private var exporting = false
    @State private var importJob: FileJob?
    @State private var importing = false
    @Environment(\.scenePhase) private var phase
    private var p: Prefs { .shared }

    private func refreshChecks() async {
        alarmsOk = AlarmEngine.authorized
        notifOk = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus == .authorized
        bgOk = UIApplication.shared.backgroundRefreshStatus == .available
    }

    private func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
    }

    private func export(_ data: Data, _ type: UTType, _ name: String) {
        exportDoc = DataDoc(data); exportType = type; exportName = name; exporting = true
    }

    private func handleImport(_ url: URL) {
        let ok = url.startAccessingSecurityScopedResource()
        defer { if ok { url.stopAccessingSecurityScopedResource() } }
        do {
            let data = try Data(contentsOf: url)
            switch importJob {
            case .restore:
                let file = try JSONDecoder().decode(BackupFile.self, from: data)
                Store.shared.replace(with: file)
                toast(L("restored"))
            case .icsIn:
                let events = Ics.parse(String(decoding: data, as: UTF8.self))
                Store.shared.save { f in for e in events { f.upsert(e) } }
                toast(L("ics_imported"))
            case nil: break
            }
            Task { await Sync.all() }
        } catch {
            toast(L("failed", error.localizedDescription))
        }
    }

    var body: some View {
        let langIdx = p.lang == "de" ? 2 : p.lang == "en" ? 1 : 0
        let today = LDate.today()
        Page(L("settings"), onBack: back) {
            Label(L("language")).padding(.bottom, 10)
            PillRow([L("system"), "English", "Deutsch"], langIdx) { i in
                p.lang = ["", "en", "de"][i]
                SyncQueue.kick()
            }
            .padding(.bottom, 16)
            Field(L("your_name"), Binding(get: { p.name }, set: { p.name = $0.trimmingCharacters(in: .whitespaces) }))
            SettingRow(L("use_24h"), nil, p.use24h) { p.use24h = $0; SyncQueue.kick() }
            SettingRow(L("haptics"), nil, p.haptics) { p.haptics = $0 }

            Label(L("alarm_reliability")).padding(.top, 20).padding(.bottom, 6)
            Card {
                CheckRow(ok: alarmsOk, title: L("ios_chk_alarms"), sub: L("ios_chk_alarms_sub")) {
                    Task { if !(await AlarmEngine.requestAuth()) { openSettings() }; await refreshChecks() }
                }
                CheckRow(ok: notifOk, title: L("chk_notifications"), sub: L("chk_notifications_sub")) {
                    Task { if !(await Notify.requestAuth()) { openSettings() }; await refreshChecks() }
                }
                CheckRow(ok: bgOk, title: L("ios_chk_bg"), sub: L("ios_chk_bg_sub")) { openSettings() }
                Text(L("ios_reliability_note")).font(.tBody).foregroundStyle(C.dim).padding(.top, 6)
            }

            Label(L("alarm_defaults")).padding(.top, 20).padding(.bottom, 6)
            Stepper2(L("snooze_length"), p.defSnooze, 0...30, format: { $0 == 0 ? L("off") : L("n_min", $0) }) { p.defSnooze = $0 }

            Label(L("tab_school")).padding(.top, 20).padding(.bottom, 6)
            SettingRow(L("ab_weeks"), L("ab_weeks_sub"), p.abWeeks) { p.abWeeks = $0; SyncQueue.kick() }
            if p.abWeeks {
                HStack {
                    Text(L("this_week")).font(.tTitle)
                    Spacer()
                    PillRow(["A", "B"], School.weekType(today) - 1) { i in
                        p.abRef = (i == 0 ? today.monday : today.monday.minus(7)).e
                        SyncQueue.kick()
                    }
                    .fixedSize()
                }
                .padding(.vertical, 8)
            }
            SettingRow(L("lesson_reminders"), nil, p.lessonRemind) { p.lessonRemind = $0; SyncQueue.kick() }
            if p.lessonRemind {
                Stepper2(L("minutes_before"), p.lessonRemindMin, 0...30, format: { L("n_min", $0) }) { p.lessonRemindMin = $0; SyncQueue.kick() }
            }
            SettingRow(L("homework_reminders"), L("homework_reminders_sub"), p.homeworkRemind) { p.homeworkRemind = $0; SyncQueue.kick() }
            if p.homeworkRemind {
                TimeField(L("remind_at"), p.homeworkRemindAt) { if let v = $0 { p.homeworkRemindAt = v; SyncQueue.kick() } }
            }
            SettingRow(L("exam_reminders"), L("exam_reminders_sub"), p.examRemind) { p.examRemind = $0; SyncQueue.kick() }

            Label(L("lock_and_sleep")).padding(.top, 20).padding(.bottom, 6)
            SettingRow(L("now_card"), L("ios_now_card_sub"), p.nowCard) { p.nowCard = $0; SyncQueue.kick() }
            SettingRow(L("auto_sleep"), L("ios_auto_sleep_sub"), p.autoSleep) { p.autoSleep = $0 }
            Stepper2(L("place_nudge_after"), p.placeNudgeMin, 0...60, step: 5, format: { $0 == 0 ? L("off") : "\($0) min" }) {
                p.placeNudgeMin = $0; SyncQueue.kick()
            }
            Text(L("ios_tiles_hint")).font(.tBody).foregroundStyle(C.dim).padding(.top, 8)

            Label(L("data")).padding(.top, 20).padding(.bottom, 6)
            Text(L("data_sub")).font(.tBody).foregroundStyle(C.dim).padding(.bottom, 12)
            HStack(spacing: 10) {
                GhostBtn(L("backup")) {
                    let enc = JSONEncoder(); enc.outputFormatting = [.prettyPrinted, .sortedKeys]
                    var file = Store.shared.f; file.created = nowMs()
                    if let data = try? enc.encode(file) { export(data, .json, "routine-backup-\(today.iso).json") }
                }
                GhostBtn(L("restore")) { importJob = .restore; importing = true }
            }
            HStack(spacing: 10) {
                GhostBtn(L("export_ics")) { export(Data(Ics.export(Store.shared.f.events).utf8), .calendarEvent, "routine-\(today.iso).ics") }
                GhostBtn(L("import_ics")) { importJob = .icsIn; importing = true }
            }
            .padding(.top, 10)

            let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
            Text("Takt \(v)").font(.tBody).foregroundStyle(C.faint).padding(.top, 28)
        }
        .task { await refreshChecks() }
        .onChange(of: phase) { _, ph in if ph == .active { Task { await refreshChecks() } } }
        .fileExporter(isPresented: $exporting, document: exportDoc, contentType: exportType, defaultFilename: exportName) { r in
            if case .success = r { toast(L(exportType == .json ? "backup_saved" : "ics_exported")) }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: importJob == .icsIn ? [.calendarEvent, .data] : [.json, .data]) { r in
            if case .success(let url) = r { handleImport(url) }
        }
    }
}

private struct CheckRow: View {
    var ok: Bool
    var title: String
    var sub: String
    var fix: () -> Void

    var body: some View {
        ListRow(title, sub, lead: {
            Image(systemName: ok ? "checkmark.circle.fill" : "exclamationmark.circle").foregroundStyle(ok ? C.text : C.danger)
        }, trail: {
            if !ok { GhostBtn(L("fix"), action: fix) }
        })
    }
}
