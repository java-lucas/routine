import Foundation
import AlarmKit
import ActivityKit
import AppIntents
import SwiftUI

/// What AlarmKit carries along with each alarm. Only the key matters: it says which Takt alarm,
/// timer or extra ring this is ("a3", "a3@1734...", "t2", "f", "w3", "c3", "x3").
struct TaktAlarmMeta: AlarmMetadata {
    var key: String = ""
    var label: String = ""
}

/// Rings Takt's alarms through AlarmKit, the system alarm service the Clock app uses. They ring
/// through silent mode and Focus and show full screen on the lock screen.
///
/// Repeating alarms without holiday skipping use a weekly AlarmKit schedule, so they keep ringing
/// even if Takt isn't opened for weeks. Everything else is scheduled as fixed dates a few rings
/// ahead and topped up whenever Takt runs.
enum AlarmEngine {
    private struct Want {
        var key: String
        var title: String
        var schedule: AlarmKit.Alarm.Schedule
        var sig: String
        var snoozeMin: Int?
        var sound: String?
        var challenge: Bool
    }

    struct Scheduled: Codable { var id: UUID; var sig: String }

    /// Extra one-off rings: wake checks, challenge re-rings and test alarms.
    struct Extra: Codable { var alarmId: Int64; var at: Int64 }

    private static let mapKey = "alarmkit"
    private static let extraKey = "alarmExtras"

    static var manager: AlarmManager { AlarmManager.shared }
    static var authorized: Bool { manager.authorizationState == .authorized }

    @discardableResult
    static func requestAuth() async -> Bool {
        if manager.authorizationState == .authorized { return true }
        let state = try? await manager.requestAuthorization()
        return state == .authorized
    }

    // MARK: Extras

    static func extras(_ p: Prefs = .shared) -> [String: Extra] { p.json(extraKey, [String: Extra].self) ?? [:] }

    static func setExtra(_ key: String, _ e: Extra?) {
        var all = extras()
        all[key] = e
        let now = nowMs()
        all = all.filter { $0.value.at > now - 60_000 }
        Prefs.shared.setJson(extraKey, all)
    }

    // MARK: Sync

    /// Makes AlarmKit's alarms match Takt's data. Safe to call any time.
    static func sync(_ store: Store = .shared) async {
        guard authorized else { return }
        let f = store.f
        let now = Date()
        var want: [String: Want] = [:]
        let soundsDir = soundsFolder()

        func soundName(_ s: String?) -> String? {
            guard let s, !s.isEmpty, !s.contains("/") else { return nil }
            return FileManager.default.fileExists(atPath: soundsDir.appendingPathComponent(s).path) ? s : nil
        }

        for a in f.alarms where a.enabled {
            let title = a.label.isEmpty ? L("alarm") : a.label
            let base = "\(a.hour):\(a.minute)|\(title)|\(a.snoozeMin)|\(a.sound ?? "")|\(a.challenge)"
            let repeating = a.days != 0 && !a.skipHolidays && a.skipUntil < nowMs()
            if repeating {
                let days = (1...7).filter { Days.has(a.days, $0) }.map(weekday)
                let rel = AlarmKit.Alarm.Schedule.Relative(
                    time: .init(hour: a.hour, minute: a.minute),
                    repeats: .weekly(days)
                )
                want["a\(a.id)"] = Want(key: "a\(a.id)", title: title, schedule: .relative(rel), sig: "w\(a.days)|" + base,
                                        snoozeMin: a.snoozeMin, sound: soundName(a.sound), challenge: a.challenge != 0)
            } else {
                var after = now
                for _ in 0..<5 {
                    guard let t = nextTrigger(a, f.holidays, after: after) else { break }
                    let ms = Int64(t.timeIntervalSince1970 * 1000)
                    let key = "a\(a.id)@\(ms)"
                    want[key] = Want(key: key, title: title, schedule: .fixed(t), sig: "f|" + base, snoozeMin: a.snoozeMin,
                                     sound: soundName(a.sound), challenge: a.challenge != 0)
                    after = t.addingTimeInterval(60)
                    if a.days == 0 { break }
                }
            }
        }

        for (key, e) in extras() where e.at > nowMs() {
            let a = f.alarms.first { $0.id == e.alarmId }
            let title: String
            switch key.first {
            case "w": title = L("wake_check_q")
            case "c": title = L("ios_solve_now")
            default: title = a.map { $0.label.isEmpty ? L("alarm") : $0.label } ?? L("alarm")
            }
            want[key] = Want(key: key, title: title, schedule: .fixed(msDate(e.at)), sig: "e\(e.at)|\(title)",
                             snoozeMin: key.first == "x" ? a?.snoozeMin : nil, sound: soundName(a?.sound),
                             challenge: key.first == "c" || (key.first == "x" && (a?.challenge ?? 0) != 0))
        }

        for t in store.data.timers {
            guard let end = t.endAt, end > nowMs() else { continue }
            let title = t.id == FocusTimer.id ? L("focus_done") : (t.label.isEmpty ? L("timer_done") : t.label)
            want["t\(t.id)"] = Want(key: "t\(t.id)", title: title, schedule: .fixed(msDate(end)), sig: "t\(end)|\(title)",
                                   snoozeMin: nil, sound: nil, challenge: false)
        }

        var map = Prefs.shared.json(mapKey, [String: Scheduled].self) ?? [:]
        let live = ((try? manager.alarms) ?? []).reduce(into: [UUID: AlarmKit.Alarm.State]()) { $0[$1.id] = $1.state }
        // Forget alarms AlarmKit already finished with.
        for (key, s) in map where live[s.id] == nil { map[key] = nil }
        // Cancel what is no longer wanted or changed. Never one that is ringing or snoozed right now.
        for (key, s) in map where want[key]?.sig != s.sig {
            guard live[s.id] == .scheduled else { continue }
            try? manager.cancel(id: s.id)
            map[key] = nil
        }

        for (key, w) in want where map[key] == nil {
            let id = UUID()
            do {
                _ = try await manager.schedule(id: id, configuration: configuration(w))
                map[key] = Scheduled(id: id, sig: w.sig)
            } catch {
                print("AlarmKit schedule failed for \(key): \(error)")
            }
        }
        Prefs.shared.setJson(mapKey, map)
    }

    private static func configuration(_ w: Want) -> AlarmManager.AlarmConfiguration<TaktAlarmMeta> {
        let stop = AlarmButton(text: LocalizedStringResource(stringLiteral: w.challenge ? L("solve_to_stop") : L("dismiss")),
                               textColor: .black, systemImageName: w.challenge ? "function" : "stop.fill")
        let alert: AlarmPresentation.Alert
        if w.snoozeMin != nil {
            let snooze = AlarmButton(text: LocalizedStringResource(stringLiteral: L("snooze")), textColor: .white, systemImageName: "zzz")
            alert = AlarmPresentation.Alert(title: LocalizedStringResource(stringLiteral: w.title), stopButton: stop,
                                            secondaryButton: snooze, secondaryButtonBehavior: .countdown)
        } else {
            alert = AlarmPresentation.Alert(title: LocalizedStringResource(stringLiteral: w.title), stopButton: stop)
        }
        let countdown = AlarmPresentation.Countdown(title: LocalizedStringResource(stringLiteral: L("snooze")))
        let presentation = AlarmPresentation(alert: alert, countdown: countdown)
        let attributes = AlarmAttributes(presentation: presentation, metadata: TaktAlarmMeta(key: w.key, label: w.title),
                                         tintColor: C.red)
        let duration = w.snoozeMin.map { AlarmKit.Alarm.CountdownDuration(preAlert: nil, postAlert: TimeInterval($0 * 60)) }
        let sound: AlertConfiguration.AlertSound = w.sound.map { .named($0) } ?? .default
        let stopIntent: any LiveActivityIntent = w.challenge ? StopChallengeIntent(key: w.key) : StopAlarmIntent(key: w.key)
        return AlarmManager.AlarmConfiguration(
            countdownDuration: duration,
            schedule: w.schedule,
            attributes: attributes,
            stopIntent: stopIntent,
            secondaryIntent: nil,
            sound: sound
        )
    }

    private static func weekday(_ dow: Int) -> Locale.Weekday {
        switch dow {
        case 1: return .monday
        case 2: return .tuesday
        case 3: return .wednesday
        case 4: return .thursday
        case 5: return .friday
        case 6: return .saturday
        default: return .sunday
        }
    }

    /// Where custom alarm sounds go. AlarmKit plays files from here by name.
    static func soundsFolder() -> URL {
        let lib = FileManager.default.urls(for: .libraryDirectory, in: .userDomainMask)[0].appendingPathComponent("Sounds")
        try? FileManager.default.createDirectory(at: lib, withIntermediateDirectories: true)
        return lib
    }

    // MARK: Stopping

    /// Someone tapped Stop on an alarm, timer or extra ring.
    static func stopped(key: String) async {
        let store = Store.shared
        let prefs = Prefs.shared
        store.reloadIfChanged()
        prefs.reload()
        let kind = key.first
        let idPart = key.dropFirst().split(separator: "@").first.map(String.init) ?? ""
        let id = Int64(idPart) ?? 0

        switch kind {
        case "t":
            store.saveTimers { list in
                if id == FocusTimer.id { list.removeAll { $0.id == id } }
                else if let i = list.firstIndex(where: { $0.id == id }) { list[i].endAt = nil; list[i].pausedLeft = nil }
            }
            if id == FocusTimer.id { prefs.focusEndAt = 0; prefs.focusPausedLeft = 0 }
        case "w":
            // Rang again because the wake check wasn't answered: done now.
            setExtra(key, nil)
            WakeCheck.answered(id)
        case "c":
            setExtra(key, nil)
            challengePending(id)
        case "x":
            setExtra(key, nil)
            if let a = store.f.alarms.first(where: { $0.id == id }), a.challenge != 0 { challengePending(id) }
        default:
            guard let a = store.f.alarms.first(where: { $0.id == id }) else { break }
            // One-off alarms turn off after ringing; a skipped one gets its skip cleared.
            if a.days == 0 {
                store.save { $0.upsert({ var n = a; n.enabled = false; n.skipUntil = 0; return n }()) }
            } else if a.skipUntil > 0 {
                store.save { $0.upsert({ var n = a; n.skipUntil = 0; return n }()) }
            }
            if a.challenge != 0 { challengePending(id); break }
            finishMorning(a)
        }
        await Sync.light()
    }

    /// The alarm has really been stopped (no challenge left): sleep log, wake check, briefing.
    static func finishMorning(_ a: Alarm) {
        let prefs = Prefs.shared
        Sleep.wakeFromAlarm()
        if a.wakeCheck { WakeCheck.arm(a) }
        prefs.briefingUntil = nowMs() + 3 * 3_600_000
    }

    /// Stop was tapped on an alarm with a challenge. It rings again in a minute unless solved.
    static func challengePending(_ id: Int64) {
        Prefs.shared.challengeAlarm = id
        setExtra("c\(id)", Extra(alarmId: id, at: nowMs() + 60_000))
        Notify.now(id: "challenge", title: L("ios_solve_now"), body: L("ios_solve_text"), kind: "challenge", timeSensitive: true)
    }

    /// The challenge was solved in the app.
    static func challengeSolved() async {
        let id = Prefs.shared.challengeAlarm
        Prefs.shared.challengeAlarm = 0
        setExtra("c\(id)", nil)
        Notify.remove("challenge")
        if let a = Store.shared.f.alarms.first(where: { $0.id == id }) { finishMorning(a) }
        await Sync.light()
    }

    /// Rings this alarm in a few seconds, to try out sound and challenge.
    static func test(_ a: Alarm) async {
        setExtra("x\(a.id)", Extra(alarmId: a.id, at: nowMs() + 10_000))
        await sync()
    }
}

/// "You up?" a few minutes after the alarm. No answer = it rings again.
enum WakeCheck {
    static let minutes = 4

    static func arm(_ a: Alarm) {
        AlarmEngine.setExtra("w\(a.id)", .init(alarmId: a.id, at: nowMs() + Int64(minutes) * 60_000))
        Notify.now(id: "wake\(a.id)", title: L("wake_check_q"), body: L("wake_check_text", minutes), kind: "wake",
                   category: Notify.wakeCategory, info: ["alarm": "\(a.id)"], timeSensitive: true)
    }

    static func answered(_ id: Int64) {
        AlarmEngine.setExtra("w\(id)", nil)
        Notify.remove("wake\(id)")
    }
}

/// The focus timer rides on the timer list so its end rings like a timer, even with Takt closed.
enum FocusTimer {
    static let id: Int64 = 999_000

    static func schedule(at: Int64) {
        Store.shared.saveTimers { list in
            list.removeAll { $0.id == id }
            list.append(ClockTimer(id: id, label: L("focus_done"), durationSec: 0, endAt: at, pausedLeft: nil))
        }
    }

    static func cancel() {
        Store.shared.saveTimers { $0.removeAll { $0.id == id } }
    }
}

// MARK: Intents AlarmKit runs when Stop is tapped. They run inside the Takt app process.

struct StopAlarmIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Stop alarm"
    static var isDiscoverable = false

    @Parameter(title: "Key") var key: String

    init() {}
    init(key: String) { self.key = key }

    func perform() async throws -> some IntentResult {
        await AlarmEngine.stopped(key: key)
        return .result()
    }
}

/// Same as StopAlarmIntent, but brings Takt up so the challenge can be solved.
struct StopChallengeIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Solve alarm"
    static var isDiscoverable = false
    static var openAppWhenRun = true

    @Parameter(title: "Key") var key: String

    init() {}
    init(key: String) { self.key = key }

    func perform() async throws -> some IntentResult {
        await AlarmEngine.stopped(key: key)
        return .result()
    }
}
