import DeviceActivity
import Foundation
import UserNotifications

/// Runs when a limit is reached and posts a heads up. It doesn't block the app, like on Android.
class TaktMonitor: DeviceActivityMonitor {
    private var defaults: UserDefaults {
        let group = Bundle.main.object(forInfoDictionaryKey: "AppGroup") as? String ?? "group.com.cuda.takt"
        return UserDefaults(suiteName: group) ?? .standard
    }

    override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        let names = defaults.dictionary(forKey: "stNames") as? [String: String] ?? [:]
        let german = (defaults.string(forKey: "stLang") ?? "").isEmpty
            ? Locale.preferredLanguages.first?.hasPrefix("de") == true
            : defaults.string(forKey: "stLang") == "de"
        let name = names[activity.rawValue].flatMap { $0.isEmpty ? nil : $0 } ?? (german ? "Bildschirmzeit" : "Screen time")

        let content = UNMutableNotificationContent()
        content.title = german ? "\(name): Limit erreicht" : "\(name): limit reached"
        content.body = german ? "Zeit für eine Pause." : "Time for a break."
        content.sound = .default
        content.interruptionLevel = .timeSensitive
        let day = Calendar.current.ordinality(of: .day, in: .era, for: Date()) ?? 0
        let req = UNNotificationRequest(identifier: "limit-\(activity.rawValue)-\(day)", content: content, trigger: nil)
        UNUserNotificationCenter.current().add(req)
    }
}
