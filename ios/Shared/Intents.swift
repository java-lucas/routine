import Foundation
import AppIntents
import ActivityKit
import WidgetKit

// Actions shared by the app, the Control Center controls and the sleep Live Activity. They are
// LiveActivityIntents so iOS runs them inside the Takt app, where AlarmKit and the data live.

/// Shown on the lock screen while you sleep: since when, and the next alarm.
struct SleepAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var since: Date
        var alarm: Date?
    }
}

enum SleepActivity {
    static func update() async {
        let start = Prefs.shared.sleepStart
        let running = Activity<SleepAttributes>.activities
        if start == 0 {
            for a in running { await a.end(nil, dismissalPolicy: .immediate) }
            return
        }
        let state = SleepAttributes.ContentState(since: msDate(start), alarm: nextAlarm(Store.shared.f)?.1)
        if let a = running.first {
            await a.update(ActivityContent(state: state, staleDate: nil))
        } else if Prefs.shared.nowCard, ActivityAuthorizationInfo().areActivitiesEnabled {
            _ = try? Activity.request(attributes: SleepAttributes(), content: ActivityContent(state: state, staleDate: nil))
        }
    }
}

/// Going to sleep / woke up, as a Control Center toggle.
struct SleepToggleIntent: SetValueIntent, LiveActivityIntent {
    static var title: LocalizedStringResource = "Sleep"
    static var description = IntentDescription("Starts or ends the sleep log.")

    @Parameter(title: "Sleeping") var value: Bool

    init() {}
    init(value: Bool) { self.value = value }

    func perform() async throws -> some IntentResult {
        Store.shared.reloadIfChanged()
        Prefs.shared.reload()
        if value { Sleep.start() } else { Sleep.wake() }
        await SleepActivity.update()
        ControlCenter.shared.reloadAllControls()
        WidgetCenter.shared.reloadAllTimelines()
        return .result()
    }
}

/// "+1 water" on the water widget.
struct AddWaterIntent: AppIntent {
    static var title: LocalizedStringResource = "Add water"
    static var description = IntentDescription("Logs one more glass of water for today.")

    func perform() async throws -> some IntentResult {
        Store.shared.reloadIfChanged()
        let day = LDate.today().e
        Store.shared.save { f in
            var l = f.dayLog(day)
            l.water += 1
            f.upsert(l)
        }
        WidgetCenter.shared.reloadAllTimelines()
        return .result()
    }
}

/// "Woke up" on the sleep Live Activity.
struct WokeUpIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Woke up"
    static var isDiscoverable = false

    init() {}

    func perform() async throws -> some IntentResult {
        Store.shared.reloadIfChanged()
        Prefs.shared.reload()
        Sleep.wake()
        await SleepActivity.update()
        ControlCenter.shared.reloadAllControls()
        return .result()
    }
}

/// "Cancel" on the sleep Live Activity: drops the night without logging it.
struct CancelSleepIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Cancel sleep"
    static var isDiscoverable = false

    init() {}

    func perform() async throws -> some IntentResult {
        Prefs.shared.reload()
        Sleep.cancel()
        await SleepActivity.update()
        ControlCenter.shared.reloadAllControls()
        return .result()
    }
}

/// A one-off alarm in 20 minutes, like the Nap 20 tile.
struct NapIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Nap 20"
    static var description = IntentDescription("Sets an alarm 20 minutes from now.")

    @Parameter(title: "Minutes", default: 20) var minutes: Int

    init() {}
    init(minutes: Int) { self.minutes = minutes }

    func perform() async throws -> some IntentResult & ProvidesDialog {
        let t = Date().addingTimeInterval(Double(minutes) * 60)
        Nap.set(at: t)
        await Sync.light()
        return .result(dialog: IntentDialog(stringLiteral: L("alarm_set_for", fmtTime(minOfDay(t)))))
    }
}

enum Nap {
    static func set(at t: Date) {
        let store = Store.shared
        store.reloadIfChanged()
        let m = minOfDay(t)
        var a = Alarm(hour: m / 60, minute: m % 60, label: L("nap"), date: LDate(t).e, rampSec: 10)
        a.snoozeMin = Prefs.shared.defSnooze
        store.save { $0.upsert(a) }
    }
}

/// Opens a part of the app, for widgets and controls.
struct OpenTaktIntent: AppIntent {
    static var title: LocalizedStringResource = "Open Takt"
    static var openAppWhenRun = true
    static var isDiscoverable = false

    @Parameter(title: "Screen") var route: String

    init() {}
    init(route: String) { self.route = route }

    func perform() async throws -> some IntentResult {
        AppGroup.defaults.set(route, forKey: "openRoute")
        return .result()
    }
}
