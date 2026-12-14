import SwiftUI
import UserNotifications
import BackgroundTasks
import AppIntents

@main
struct TaktApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            Root()
                .onOpenURL { url in
                    // takt://alarms, takt://steps ... from widgets
                    if let host = url.host() { Nav.shared.open(host) }
                }
                .onChange(of: phase) { _, p in if p == .active { AppDelegate.becameActive() } }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    static let refreshTask = "com.cuda.takt.refresh"

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        Notify.registerCategories()
        Store.shared.onChange = { SyncQueue.kick() }
        Sync.appHook = {
            await PlacesService.shared.sync()
            await SleepActivity.update()
        }
        seed()
        BGTaskScheduler.shared.register(forTaskWithIdentifier: Self.refreshTask, using: nil) { task in
            Self.handleRefresh(task as! BGAppRefreshTask)
        }
        Self.scheduleRefresh()
        PlacesService.shared.start()
        TaktShortcuts.updateAppShortcutParameters()
        return true
    }

    /// First start: the class 10 timetable, once.
    private func seed() {
        let p = Prefs.shared
        if !p.timetableSeeded {
            Store.shared.save { Timetable.seed(&$0) }
            p.timetableSeeded = true
        }
        if p.abRef == 0 { p.abRef = LDate.today().monday.e }
    }

    @MainActor static func becameActive() {
        Store.shared.reloadIfChanged()
        Prefs.shared.reload()
        if let r = AppGroup.defaults.string(forKey: "openRoute") {
            AppGroup.defaults.removeObject(forKey: "openRoute")
            Nav.shared.open(r)
        }
        if Prefs.shared.briefingUntil > nowMs() && Prefs.shared.challengeAlarm == 0 {
            Prefs.shared.briefingUntil = 0
            Nav.shared.open("briefing")
        }
        Task {
            await Steps.shared.sample()
            await PlacesService.shared.checkNow()
            await Sync.all()
        }
    }

    // MARK: Background refresh: steps, reminders, widgets, every few hours when iOS allows it.

    static func scheduleRefresh() {
        let req = BGAppRefreshTaskRequest(identifier: refreshTask)
        req.earliestBeginDate = Date().addingTimeInterval(2 * 3600)
        try? BGTaskScheduler.shared.submit(req)
    }

    static func handleRefresh(_ task: BGAppRefreshTask) {
        scheduleRefresh()
        let work = Task {
            Store.shared.reloadIfChanged()
            await Steps.shared.sample()
            await Sync.all()
            task.setTaskCompleted(success: true)
        }
        task.expirationHandler = { work.cancel() }
    }

    // MARK: Notifications

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound, .list]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        let kind = info["kind"] as? String ?? ""
        let alarm = Int64(info["alarm"] as? String ?? "") ?? 0
        switch response.actionIdentifier {
        case Notify.sleepAction:
            Sleep.start()
            await SleepActivity.update()
        case Notify.awakeAction:
            WakeCheck.answered(alarm)
            await Sync.light()
        default:
            await MainActor.run {
                switch kind {
                case "wake": WakeCheck.answered(alarm)
                case "challenge": break // the challenge screen shows on its own
                case "autosleep": break
                default: Nav.shared.open(kind)
                }
            }
            if kind == "wake" { await Sync.light() }
        }
    }
}

/// Saves come in bursts (typing, toggles). Wait a moment, then sync once.
enum SyncQueue {
    nonisolated(unsafe) private static var task: Task<Void, Never>?

    static func kick() {
        task?.cancel()
        task = Task {
            try? await Task.sleep(for: .milliseconds(400))
            if Task.isCancelled { return }
            await Sync.all()
        }
    }
}

struct TaktShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: NapIntent(), phrases: ["Nap with \(.applicationName)", "Start a nap in \(.applicationName)"],
                    shortTitle: "Nap 20", systemImageName: "powersleep")
    }
}
