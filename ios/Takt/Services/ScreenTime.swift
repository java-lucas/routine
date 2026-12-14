import DeviceActivity
import FamilyControls
import Foundation
import ManagedSettings

/// A per-day limit on a set of apps. The apps are opaque tokens from the Screen Time picker,
/// so these live in app prefs and are not part of the Android-compatible backup.
struct ScreenLimit: Codable, Identifiable {
    var id: Int64
    var name: String
    var minutes: Int
    var selection: FamilyActivitySelection
}

@MainActor
enum ScreenTime {
    static let limitsKey = "stLimits"
    /// Activity name -> label, read by the monitor extension for its notification.
    static let namesKey = "stNames"

    static var authorized: Bool { AuthorizationCenter.shared.authorizationStatus == .approved }

    static func requestAuth() async -> Bool {
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        } catch {
            return false
        }
        return authorized
    }

    static var limits: [ScreenLimit] { Prefs.shared.json(limitsKey, [ScreenLimit].self) ?? [] }

    static func save(_ list: [ScreenLimit]) {
        Prefs.shared.setJson(limitsKey, list)
        monitor(list)
    }

    static func upsert(_ l: ScreenLimit) {
        var list = limits
        var v = l
        if v.id == 0 { v.id = (list.map(\.id).max() ?? 0) + 1 }
        if let i = list.firstIndex(where: { $0.id == v.id }) { list[i] = v } else { list.append(v) }
        save(list)
    }

    static func remove(_ id: Int64) { save(limits.filter { $0.id != id }) }

    /// One all-day activity per limit, with a threshold event at the limit.
    static func monitor(_ list: [ScreenLimit]) {
        let center = DeviceActivityCenter()
        center.stopMonitoring()
        guard authorized else { return }
        var names: [String: String] = [:]
        let schedule = DeviceActivitySchedule(
            intervalStart: DateComponents(hour: 0, minute: 0),
            intervalEnd: DateComponents(hour: 23, minute: 59),
            repeats: true
        )
        for l in list where l.minutes > 0 {
            let name = "limit-\(l.id)"
            names[name] = l.name
            let event = DeviceActivityEvent(
                applications: l.selection.applicationTokens,
                categories: l.selection.categoryTokens,
                webDomains: l.selection.webDomainTokens,
                threshold: DateComponents(minute: l.minutes)
            )
            try? center.startMonitoring(DeviceActivityName(name), during: schedule,
                                        events: [DeviceActivityEvent.Name("limit"): event])
        }
        AppGroup.defaults.set(names, forKey: namesKey)
        AppGroup.defaults.set(Prefs.shared.lang, forKey: "stLang")
    }
}
