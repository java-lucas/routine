import ActivityKit
import AlarmKit
import AppIntents
import SwiftUI
import WidgetKit

@main
struct TaktWidgets: WidgetBundle {
    var body: some Widget {
        NextAlarmWidget()
        TodayWidget()
        StepsWidget()
        NowWidget()
        SleepWidget()
        SleepControl()
        NapControl()
        SleepLiveActivity()
        AlarmLiveActivity()
        FeatureBundleA().body
    }
}

// MARK: Shared timeline

struct TaktEntry: TimelineEntry {
    var date: Date
    var file: BackupFile
    var sleepStart: Int64 = 0
}

private func freshFile() -> BackupFile {
    Store.shared.reloadIfChanged()
    Prefs.shared.reload()
    return Store.shared.f
}

/// Refreshes at the next minute that matters, or in 30 minutes.
struct TaktProvider: TimelineProvider {
    func placeholder(in context: Context) -> TaktEntry { TaktEntry(date: Date(), file: BackupFile()) }

    func getSnapshot(in context: Context, completion: @escaping (TaktEntry) -> Void) {
        let f = freshFile()
        completion(TaktEntry(date: Date(), file: f, sleepStart: Prefs.shared.sleepStart))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<TaktEntry>) -> Void) {
        let f = freshFile()
        let now = Date()
        var dates = [now]
        // One entry at every agenda start and end today, so "now" moves along without the app.
        let today = LDate.today()
        for item in agendaFor(today, f) {
            for m in [item.start, item.end].compactMap({ $0 }) {
                let d = today.at(m)
                if d > now { dates.append(d) }
            }
        }
        dates.append(today.plus(1).at(0))
        let entries = Array(Set(dates)).sorted().prefix(40).map { TaktEntry(date: $0, file: f, sleepStart: Prefs.shared.sleepStart) }
        completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(30 * 60))))
    }
}

private extension View {
    func taktBackground() -> some View {
        containerBackground(for: .widget) { Color.black }
    }
}

// MARK: Next alarm

struct NextAlarmWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "next-alarm", provider: TaktProvider()) { e in
            NextAlarmView(entry: e).taktBackground().widgetURL(URL(string: "takt://alarms"))
        }
        .configurationDisplayName("Next alarm")
        .description(L("ios_widget_alarm_desc"))
        .supportedFamilies([.systemSmall, .accessoryRectangular, .accessoryInline])
    }
}

struct NextAlarmView: View {
    var entry: TaktEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let next = nextAlarm(entry.file)
        switch family {
        case .accessoryInline:
            if let next { Text("\(Image(systemName: "alarm")) \(fmtTime(minOfDay(next.1)))") } else { Text(L("no_alarms_set")) }
        case .accessoryRectangular:
            VStack(alignment: .leading) {
                Text(L("alarm")).font(.caption2).widgetAccentable()
                if let next {
                    Text(fmtTime(minOfDay(next.1))).font(.title2.weight(.semibold))
                    Text(next.0.label.isEmpty ? fmtDate(LDate(next.1)) : next.0.label).font(.caption).lineLimit(1)
                } else {
                    Text(L("no_alarms_set")).font(.caption)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        default:
            VStack(alignment: .leading, spacing: 8) {
                Text(L("alarm").uppercased()).font(.system(size: 10, weight: .medium, design: .monospaced)).foregroundStyle(C.dim)
                Spacer(minLength: 0)
                if let next {
                    DotText(text: fmtTime(minOfDay(next.1)), dot: 3.4, animate: false)
                    Text(next.0.label.isEmpty ? fmtDate(LDate(next.1)) : next.0.label)
                        .font(.system(size: 12)).foregroundStyle(C.dim).lineLimit(1)
                } else {
                    Text(L("no_alarms_set")).font(.system(size: 13)).foregroundStyle(C.dim)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        }
    }
}

// MARK: Today

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "today", provider: TaktProvider()) { e in
            TodayView(entry: e).taktBackground().widgetURL(URL(string: "takt://today"))
        }
        .configurationDisplayName(L("today"))
        .description(L("ios_widget_today_desc"))
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct TodayView: View {
    var entry: TaktEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let today = LDate(entry.date)
        let now = minOfDay(entry.date)
        let items = agendaFor(today, entry.file).filter { ($0.end ?? $0.start ?? 0) >= now || $0.start == nil }
        let limit = family == .systemLarge ? 9 : 4
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(fmtDate(today).uppercased()).font(.system(size: 10, weight: .medium, design: .monospaced)).foregroundStyle(C.dim)
                Spacer()
                Circle().fill(C.red).frame(width: 6, height: 6)
            }
            if items.isEmpty {
                Spacer()
                Text(L("nothing_planned")).font(.system(size: 14)).foregroundStyle(C.dim)
                Spacer()
            } else {
                ForEach(items.prefix(limit)) { item in
                    let running = (item.start ?? .max) <= now && now < (item.end ?? 0)
                    HStack(spacing: 8) {
                        RoundedRectangle(cornerRadius: 2).fill(tag(item.color)).frame(width: 3, height: 26)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(item.title).font(.system(size: 14, weight: running ? .semibold : .regular)).lineLimit(1)
                            Text(item.start.map { fmtTime($0) + (item.end.map { " - " + fmtTime($0) } ?? "") } ?? item.sub)
                                .font(.system(size: 11)).foregroundStyle(C.dim).lineLimit(1)
                        }
                        Spacer(minLength: 0)
                        if running { Circle().fill(C.red).frame(width: 6, height: 6) }
                    }
                }
                Spacer(minLength: 0)
            }
        }
        .foregroundStyle(C.text)
    }
}

// MARK: Steps

struct StepsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "steps", provider: TaktProvider()) { e in
            StepsView(entry: e).taktBackground().widgetURL(URL(string: "takt://steps"))
        }
        .configurationDisplayName(L("steps"))
        .description(L("ios_widget_steps_desc"))
        .supportedFamilies([.systemSmall, .accessoryCircular])
    }
}

struct StepsView: View {
    var entry: TaktEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let steps = entry.file.dayLog(LDate(entry.date).e).steps
        let goal = max(Prefs.shared.stepGoal, 1)
        let progress = min(Double(steps) / Double(goal), 1)
        if family == .accessoryCircular {
            Gauge(value: progress) {
                Image(systemName: "figure.walk")
            } currentValueLabel: {
                Text(steps >= 10_000 ? "\(steps / 1000)k" : "\(steps)").font(.system(size: 12, weight: .semibold))
            }
            .gaugeStyle(.accessoryCircularCapacity)
        } else {
            ZStack {
                DotRing(progress: progress, size: 120, dots: 36, accentEnd: true, animate: false)
                VStack(spacing: 2) {
                    Text("\(steps)").font(.system(size: 20, weight: .semibold)).monospacedDigit()
                    Text("/ \(goal)").font(.system(size: 10, design: .monospaced)).foregroundStyle(C.dim)
                }
            }
            .foregroundStyle(C.text)
        }
    }
}

// MARK: Now (lock screen)

/// The lock-screen card: what's on now and what's next. iOS can't add a custom card to the
/// lock screen itself, so this is a widget you add there.
struct NowWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "now", provider: TaktProvider()) { e in
            NowView(entry: e).taktBackground().widgetURL(URL(string: "takt://today"))
        }
        .configurationDisplayName(L("ios_widget_now"))
        .description(L("ios_widget_now_desc"))
        .supportedFamilies([.accessoryRectangular])
    }
}

struct NowView: View {
    var entry: TaktEntry

    var body: some View {
        let now = minOfDay(entry.date)
        let items = agendaFor(LDate(entry.date), entry.file).filter { $0.start != nil }
        let current = items.first { ($0.start ?? .max) <= now && now < ($0.end ?? 0) }
        let next = items.first { ($0.start ?? 0) > now }
        VStack(alignment: .leading, spacing: 1) {
            if let current {
                Text(L("ios_now").uppercased()).font(.caption2).widgetAccentable()
                Text(current.title).font(.headline).lineLimit(1)
                if let end = current.end { Text(L("ios_until", fmtTime(end))).font(.caption).lineLimit(1) }
            } else if let next {
                Text(L("ios_next").uppercased()).font(.caption2).widgetAccentable()
                Text(next.title).font(.headline).lineLimit(1)
                Text(fmtTime(next.start ?? 0)).font(.caption)
            } else if let alarm = nextAlarm(entry.file) {
                Text(L("alarm").uppercased()).font(.caption2).widgetAccentable()
                Text(fmtTime(minOfDay(alarm.1))).font(.headline)
            } else {
                Text(L("nothing_planned")).font(.caption)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: Sleep button (lock screen)

/// A tap target for the lock screen: start sleep before bed, tap again when you wake up.
struct SleepWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "sleep", provider: TaktProvider()) { e in
            SleepButtonView(entry: e).taktBackground()
        }
        .configurationDisplayName(L("sleep"))
        .description(L("ios_widget_sleep_desc"))
        .supportedFamilies([.accessoryCircular, .accessoryRectangular, .systemSmall])
    }
}

struct SleepButtonView: View {
    var entry: TaktEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        let sleeping = entry.sleepStart > 0
        let since = fmtTime(minOfDay(msDate(entry.sleepStart)))
        Button(intent: SleepToggleIntent(value: !sleeping)) {
            switch family {
            case .accessoryCircular:
                ZStack {
                    AccessoryWidgetBackground()
                    Image(systemName: sleeping ? "sun.max.fill" : "moon.zzz.fill").font(.title2).widgetAccentable()
                }
            case .accessoryRectangular:
                HStack(spacing: 8) {
                    Image(systemName: sleeping ? "sun.max.fill" : "moon.zzz.fill").font(.title2).widgetAccentable()
                    VStack(alignment: .leading, spacing: 1) {
                        Text(sleeping ? L("im_awake") : L("going_to_sleep")).font(.headline).lineLimit(1)
                        if sleeping { Text(L("sleeping_since", since)).font(.caption).lineLimit(1) }
                    }
                    Spacer(minLength: 0)
                }
            default:
                VStack(alignment: .leading, spacing: 6) {
                    Image(systemName: sleeping ? "sun.max.fill" : "moon.zzz.fill").font(.title).foregroundStyle(sleeping ? C.text : C.red)
                    Spacer(minLength: 0)
                    Text(sleeping ? L("im_awake") : L("going_to_sleep")).font(.system(size: 15, weight: .semibold)).foregroundStyle(C.text)
                    if sleeping { Text(L("sleeping_since", since)).font(.system(size: 11)).foregroundStyle(C.dim) }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: Controls

struct SleepControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.cuda.takt.sleep", provider: SleepValue()) { sleeping in
            ControlWidgetToggle(L("sleep"), isOn: sleeping, action: SleepToggleIntent()) { on in
                Label(on ? L("im_awake") : L("going_to_sleep"), systemImage: on ? "bed.double.fill" : "moon.zzz")
            }
        }
        .displayName("Sleep")
    }
}

struct SleepValue: ControlValueProvider {
    var previewValue: Bool { false }
    func currentValue() async throws -> Bool {
        Prefs.shared.reload()
        return Prefs.shared.sleepStart > 0
    }
}

struct NapControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "com.cuda.takt.nap") {
            ControlWidgetButton(action: NapIntent(minutes: 20)) {
                Label(L("nap") + " 20", systemImage: "zzz")
            }
        }
        .displayName("Nap 20")
    }
}

// MARK: Live Activities

struct SleepLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: SleepAttributes.self) { ctx in
            HStack(spacing: 14) {
                Image(systemName: "moon.zzz.fill").font(.title2).foregroundStyle(C.text)
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("sleeping_since", fmtTime(minOfDay(ctx.state.since)))).font(.headline)
                    if let a = ctx.state.alarm {
                        Text("\(Image(systemName: "alarm")) \(fmtTime(minOfDay(a)))").font(.subheadline).foregroundStyle(C.dim)
                    }
                }
                Spacer()
                VStack(spacing: 6) {
                    Button(intent: WokeUpIntent()) { Text(L("im_awake")).font(.caption.weight(.semibold)) }
                        .tint(.white)
                    Button(intent: CancelSleepIntent()) { Text(L("cancel")).font(.caption) }
                        .tint(.gray)
                }
            }
            .padding(16)
            .activityBackgroundTint(.black)
            .activitySystemActionForegroundColor(.white)
        } dynamicIsland: { ctx in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label(fmtTime(minOfDay(ctx.state.since)), systemImage: "moon.zzz.fill")
                }
                DynamicIslandExpandedRegion(.trailing) {
                    if let a = ctx.state.alarm { Label(fmtTime(minOfDay(a)), systemImage: "alarm") }
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Button(intent: WokeUpIntent()) { Text(L("im_awake")) }.tint(.white)
                }
            } compactLeading: {
                Image(systemName: "moon.zzz.fill")
            } compactTrailing: {
                Text(ctx.state.since, style: .timer).monospacedDigit().frame(maxWidth: 52)
            } minimal: {
                Image(systemName: "moon.zzz.fill")
            }
        }
    }
}

/// How a Takt alarm, timer or snooze looks on the lock screen and Dynamic Island while it counts down.
struct AlarmLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: AlarmAttributes<TaktAlarmMeta>.self) { ctx in
            HStack(spacing: 14) {
                Image(systemName: "alarm.fill").font(.title2).foregroundStyle(C.red)
                VStack(alignment: .leading, spacing: 2) {
                    Text(ctx.attributes.metadata?.label ?? "Takt").font(.headline)
                    AlarmCountdown(state: ctx.state).font(.title.monospacedDigit())
                }
                Spacer()
            }
            .padding(16)
            .activityBackgroundTint(.black)
            .activitySystemActionForegroundColor(.white)
        } dynamicIsland: { ctx in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label(ctx.attributes.metadata?.label ?? "Takt", systemImage: "alarm.fill").foregroundStyle(C.red)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    AlarmCountdown(state: ctx.state).monospacedDigit()
                }
            } compactLeading: {
                Image(systemName: "alarm.fill").foregroundStyle(C.red)
            } compactTrailing: {
                AlarmCountdown(state: ctx.state).monospacedDigit().frame(maxWidth: 52)
            } minimal: {
                Image(systemName: "alarm.fill").foregroundStyle(C.red)
            }
        }
    }
}

private struct AlarmCountdown: View {
    var state: AlarmPresentationState

    var body: some View {
        switch state.mode {
        case .countdown(let c):
            Text(timerInterval: Date.now...c.fireDate, countsDown: true)
        case .paused(let p):
            let left = p.totalCountdownDuration - p.previouslyElapsedDuration
            Text(Duration.seconds(left).formatted(.time(pattern: .minuteSecond)))
        default:
            Text(L("alarm"))
        }
    }
}
