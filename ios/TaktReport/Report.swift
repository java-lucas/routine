import DeviceActivity
import FamilyControls
import ManagedSettings
import SwiftUI

/// Draws today's screen time inside the Takt app. iOS keeps the numbers in this extension;
/// the app only shows the view.
@main
struct TaktReport: DeviceActivityReportExtension {
    var body: some DeviceActivityReportScene {
        TodayReport { TodayReportView(usage: $0) }
    }
}

struct Usage {
    struct App: Identifiable {
        var id: String
        var name: String
        var token: ApplicationToken?
        var seconds: TimeInterval
    }
    var total: TimeInterval = 0
    var pickups = 0
    var apps: [App] = []
}

struct TodayReport: DeviceActivityReportScene {
    let context = DeviceActivityReport.Context("today")
    let content: (Usage) -> TodayReportView

    func makeConfiguration(representing data: DeviceActivityResults<DeviceActivityData>) async -> Usage {
        var u = Usage()
        var apps: [String: Usage.App] = [:]
        for await d in data {
            for await segment in d.activitySegments {
                u.total += segment.totalActivityDuration
                for await category in segment.categories {
                    for await app in category.applications {
                        let id = app.application.bundleIdentifier ?? app.application.localizedDisplayName ?? UUID().uuidString
                        var a = apps[id] ?? Usage.App(id: id, name: app.application.localizedDisplayName ?? id,
                                                      token: app.application.token, seconds: 0)
                        a.seconds += app.totalActivityDuration
                        apps[id] = a
                        u.pickups += app.numberOfPickups
                    }
                }
            }
        }
        u.apps = apps.values.sorted { $0.seconds > $1.seconds }.prefix(30).map { $0 }
        return u
    }
}

private func fmt(_ s: TimeInterval) -> String {
    let m = Int(s / 60)
    return m >= 60 ? "\(m / 60)h \(String(format: "%02d", m % 60))m" : "\(m)m"
}

struct TodayReportView: View {
    var usage: Usage

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(fmt(usage.total)).font(.system(size: 44, weight: .semibold)).monospacedDigit()
            Text("\(usage.pickups)  \(Image(systemName: "iphone.radiowaves.left.and.right"))")
                .font(.system(size: 12, design: .monospaced)).foregroundStyle(.secondary).padding(.top, 4)
            let top = usage.apps.first?.seconds ?? 1
            ForEach(usage.apps) { a in
                HStack(spacing: 12) {
                    if let t = a.token {
                        Label(t).labelStyle(.iconOnly).frame(width: 32, height: 32)
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text(a.name).font(.system(size: 15)).lineLimit(1)
                        GeometryReader { g in
                            Capsule().fill(Color.white.opacity(0.85))
                                .frame(width: max(4, g.size.width * a.seconds / max(top, 1)), height: 3)
                        }
                        .frame(height: 3)
                    }
                    Text(fmt(a.seconds)).font(.system(size: 12, design: .monospaced)).foregroundStyle(.secondary)
                }
                .padding(.vertical, 10)
            }
        }
        .foregroundStyle(.white)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.black)
    }
}
