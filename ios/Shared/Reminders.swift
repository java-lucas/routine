import Foundation
import UserNotifications
import WidgetKit

/// Local notifications. Same reminders as Reminders.kt on Android.
enum Notify {
    static let bedtimeCategory = "BEDTIME"
    static let wakeCategory = "WAKE"
    static let sleepAction = "SLEEP"
    static let awakeAction = "AWAKE"

    static var center: UNUserNotificationCenter { .current() }

    static func registerCategories() {
        let sleep = UNNotificationAction(identifier: sleepAction, title: L("going_to_sleep"), options: [])
        let awake = UNNotificationAction(identifier: awakeAction, title: L("wake_check_yes"), options: [])
        center.setNotificationCategories([
            UNNotificationCategory(identifier: bedtimeCategory, actions: [sleep], intentIdentifiers: []),
            UNNotificationCategory(identifier: wakeCategory, actions: [awake], intentIdentifiers: []),
        ])
    }

    static func requestAuth() async -> Bool {
        (try? await center.requestAuthorization(options: [.alert, .sound, .badge, .timeSensitive])) ?? false
    }

    static func content(_ title: String, _ body: String, kind: String, key: String, category: String? = nil,
                        info: [String: String] = [:], timeSensitive: Bool = false) -> UNMutableNotificationContent {
        let c = UNMutableNotificationContent()
        c.title = title
        c.body = body
        c.sound = .default
        var ui: [String: String] = ["kind": kind, "key": key]
        info.forEach { ui[$0.key] = $0.value }
        c.userInfo = ui
        if let category { c.categoryIdentifier = category }
        if timeSensitive { c.interruptionLevel = .timeSensitive }
        return c
    }

    /// Shows a notification right away.
    static func now(id: String, title: String, body: String, kind: String, category: String? = nil,
                    info: [String: String] = [:], timeSensitive: Bool = false) {
        let req = UNNotificationRequest(identifier: id,
                                        content: content(title, body, kind: kind, key: id, category: category, info: info, timeSensitive: timeSensitive),
                                        trigger: nil)
        center.add(req)
    }

    static func remove(_ id: String) {
        center.removePendingNotificationRequests(withIdentifiers: [id])
        center.removeDeliveredNotifications(withIdentifiers: [id])
    }
}

/// Notifications for upcoming things: events, routine blocks, lessons, homework, to-dos, exams,
/// place nudges and the bedtime reminder. The next 48 hours are scheduled; iOS keeps at most 64.
enum Reminders {
    private static let prefix = "rem-"
    private static let max = 56

    private struct Rem { var key: String; var at: Int64; var title: String; var text: String; var kind: String }

    static func reschedule(_ f: BackupFile, prefs p: Prefs = .shared) async {
        let center = Notify.center
        let pending = await center.pendingNotificationRequests()
        center.removePendingNotificationRequests(withIdentifiers: pending.map(\.identifier).filter { $0.hasPrefix(prefix) })

        let list = compute(f, p).sorted { $0.at < $1.at }.prefix(max)
        for r in list {
            let date = msDate(r.at)
            let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute, .second], from: date)
            let content = Notify.content(r.title, r.text, kind: r.kind, key: r.key,
                                         category: r.kind == "bedtime" ? Notify.bedtimeCategory : nil)
            let req = UNNotificationRequest(identifier: prefix + r.key, content: content,
                                            trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false))
            try? await center.add(req)
        }
    }

    private static func compute(_ f: BackupFile, _ p: Prefs) -> [Rem] {
        let now = nowMs()
        let horizon = now + 48 * 3_600_000
        var out: [Rem] = []
        func add(_ key: String, _ t: Int64, _ title: String, _ text: String, _ kind: String) {
            if t >= now + 1000 && t <= horizon { out.append(Rem(key: key, at: t, title: title, text: text, kind: kind)) }
        }
        let today = LDate.today()
        let days = [today, today.plus(1), today.plus(2)]

        for d in days {
            for e in Events.on(d, f.events) where e.remindMin >= 0 {
                let start = e.start ?? 8 * 60
                let text = e.start != nil ? fmtTime(start) + (e.location.isEmpty ? "" : " - \(e.location)") : L("all_day")
                add("e\(e.id)-\(d.e)", d.atMs(start - e.remindMin), e.title, text, "event")
            }
            for b in f.routine where b.remind && !b.untimed && b.day == d.dow {
                add("r\(b.id)-\(d.e)", d.atMs(b.start), b.title, "\(fmtTime(b.start)) - \(fmtTime(b.end))", "routine")
            }
            // Place blocks: a nudge if you are not there a few minutes after the start.
            if p.placeNudgeMin > 0 {
                for b in f.routine where b.placeId != nil && !b.untimed && b.day == d.dow {
                    guard let pl = f.places.first(where: { $0.id == b.placeId }) else { continue }
                    if f.done.contains(where: { $0.blockId == b.id && $0.date == d.e }) { continue }
                    add("p\(b.id)-\(d.e)", d.atMs(b.start + p.placeNudgeMin), L("place_nudge", pl.name), b.title, "routine")
                }
            }
            if p.lessonRemind {
                for l in School.lessonsOn(d, f.lessons, f.holidays) {
                    guard let sub = f.subject(l.subjectId), let per = f.periods.first(where: { $0.number == l.period }) else { continue }
                    let room = l.room.isEmpty ? sub.room : l.room
                    add("l\(l.id)-\(d.e)", d.atMs(per.start - p.lessonRemindMin), sub.name,
                        L("lesson_starts", fmtTime(per.start)) + (room.isEmpty ? "" : " - \(room)"), "lesson")
                }
            }
            if p.bedtime {
                add("b\(d.e)", d.atMs(p.bedtimeAt - p.bedtimeBefore), L("bedtime_soon"), L("bedtime_text", fmtTime(p.bedtimeAt)), "bedtime")
            }
        }
        if p.homeworkRemind {
            for h in f.homework where !h.done {
                let name = [f.subject(h.subjectId)?.name, h.title].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: ": ")
                add("h\(h.id)", LDate(h.due).minus(1).atMs(p.homeworkRemindAt), L("homework_due_tomorrow"), name, "homework")
            }
        }
        for t in f.todos where !t.done {
            guard let due = t.due else { continue }
            add("t\(t.id)", LDate(due).atMs(t.dueTime ?? 9 * 60), t.title, L("todo_due"), "todo")
        }
        if p.examRemind {
            for e in f.exams {
                let d = LDate(e.date)
                let name = [f.subject(e.subjectId)?.name, e.title.isEmpty ? nil : e.title].compactMap { $0 }.joined(separator: ": ")
                add("x\(e.id)-7", d.minus(7).atMs(18 * 60), L("exam_in_days", 7), name, "exam")
                add("x\(e.id)-1", d.minus(1).atMs(18 * 60), L("exam_tomorrow"), name, "exam")
            }
        }
        return out
    }
}

/// Sleep log: "going to sleep" and waking up.
enum Sleep {
    static func start() {
        if Prefs.shared.sleepStart == 0 { Prefs.shared.sleepStart = nowMs() }
        Notify.remove("rem-b\(LDate.today().e)")
    }

    static func cancel() { Prefs.shared.sleepStart = 0 }

    /// "Woke up": logs the night from sleepStart until now.
    static func wake() {
        let p = Prefs.shared
        let start = p.sleepStart
        p.sleepStart = 0
        guard start > 0 else { return }
        let now = nowMs()
        if now - start >= 60_000 { Store.shared.save { $0.upsert(SleepLog(start: start, end: now)) } }
    }

    /// The morning alarm was stopped. Logs the night if sleep was started (by hand or the tile),
    /// or, with "start sleep at bedtime" on, counts from last night's bedtime.
    static func wakeFromAlarm() {
        let p = Prefs.shared
        let now = nowMs()
        var start = p.sleepStart
        if start == 0 && p.autoSleep && p.bedtime {
            let today = LDate.today()
            let candidates = [today.atMs(p.bedtimeAt), today.minus(1).atMs(p.bedtimeAt)].filter { $0 < now }
            start = candidates.max() ?? 0
        }
        p.sleepStart = 0
        let length = now - start
        if start > 0 && length >= 3_600_000 && length <= 16 * 3_600_000 {
            Store.shared.save { $0.upsert(SleepLog(start: start, end: now)) }
        }
    }
}

/// Keeps alarms, reminders and widgets in step with the data.
enum Sync {
    /// Set by the app for the parts only the app can do (places, live activities).
    nonisolated(unsafe) static var appHook: (() async -> Void)?

    /// Alarms, reminders and widgets. Works from intents too.
    static func light() async {
        let store = Store.shared
        disableMissedOneOffs(store)
        await AlarmEngine.sync(store)
        await Reminders.reschedule(store.f)
        WidgetCenter.shared.reloadAllTimelines()
        ControlCenter.shared.reloadAllControls()
    }

    static func all() async {
        await light()
        await appHook?()
    }

    /// One-off alarms whose time passed while the phone was off get turned off.
    private static func disableMissedOneOffs(_ store: Store) {
        let missed = store.f.alarms.filter { $0.enabled && $0.days == 0 && nextTrigger($0, store.f.holidays) == nil }
        guard !missed.isEmpty else { return }
        let keep = Store.shared.onChange
        store.onChange = nil
        store.save { f in for a in missed { var n = a; n.enabled = false; f.upsert(n) } }
        store.onChange = keep
    }
}
