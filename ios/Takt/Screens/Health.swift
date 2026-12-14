import DeviceActivity
import FamilyControls
import SwiftUI

// MARK: Steps

struct StepsScreen: View {
    var back: () -> Void
    @State private var live = -1
    private var p: Prefs { .shared }

    var body: some View {
        let days = Store.shared.f.days
        let today = LDate.today()
        let steps = live >= 0 ? live : Store.shared.f.dayLog(today.e).steps
        let week = (0...6).map { today.minus(6 - $0) }
        let byDay = Dictionary(days.map { ($0.date, $0.steps) }, uniquingKeysWith: { a, _ in a })
        let goal = max(p.stepGoal, 1)

        Page(L("steps"), accent: Hue.steps, onBack: back) {
            if !Steps.available {
                Empty(L("no_step_sensor"), icon: "figure.walk", accent: Hue.steps)
            } else if Steps.denied {
                Card {
                    Text(L("ios_steps_perm")).font(.tTitle)
                    Btn(L("open_settings")) {
                        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    }
                    .padding(.top, 12)
                }
                .padding(.bottom, 16)
            }
            ZStack {
                DotRing(progress: Double(steps) / Double(goal), size: 260, dots: 48, accentEnd: true)
                VStack(spacing: 8) {
                    DotText(text: steps >= 100_000 ? "\(steps / 1000)K" : "\(steps)", dot: 5)
                    Label("/ \(p.stepGoal)")
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 12)
            .appear()
            HStack {
                Stat(String(format: "%.1f", Steps.km(steps)), "km")
                Stat("\(Steps.kcal(steps))", "kcal")
                Stat("\(steps * 100 / goal)%", L("of_goal"))
            }
            .padding(.vertical, 12)
            .appear(1)
            Stepper2(L("daily_goal"), p.stepGoal, 1000...40000, step: 500) { p.stepGoal = $0 }
            Label(L("last_7_days")).padding(.top, 20).padding(.bottom, 10)
            BarChart(values: week.map { Double(byDay[$0.e] ?? 0) }, labels: week.map { String(dayShort($0.dow).prefix(2)) }, goal: Double(p.stepGoal))
            Text(L("goal_days", days.filter { $0.steps >= p.stepGoal }.count)).foregroundStyle(C.dim).padding(.top, 16)
        }
        .onAppear { Steps.shared.startLive { live = $0 } }
        .onDisappear { Steps.shared.stopLive() }
    }
}

// MARK: Journal

struct JournalScreen: View {
    var back: () -> Void
    @State private var note = ""
    private var p: Prefs { .shared }

    private func save(_ change: (inout DayLog) -> Void) {
        var d = Store.shared.f.dayLog(LDate.today().e)
        change(&d)
        let v = d
        Store.shared.save { $0.upsert(v) }
    }

    var body: some View {
        let key = LDate.today().e
        let d = Store.shared.f.dayLog(key)
        let moods = (0...4).map { L("mood_\($0)") }
        let past = Store.shared.f.days.filter { $0.date != key && (!$0.note.isEmpty || $0.mood >= 0) }
            .sorted { $0.date > $1.date }.prefix(30)

        Page(L("journal"), accent: Hue.water, onBack: back) {
            Label(L("water")).padding(.bottom, 12)
            HStack(spacing: 10) {
                DotText(text: "\(d.water)/\(p.waterGoal)", dot: 5)
                Spacer()
                IconBtn("minus") { save { $0.water = max(0, $0.water - 1) } }
                IconBtn("plus", filled: true) { save { $0.water += 1 } }
            }
            .appear()
            HStack(spacing: 6) {
                ForEach(0..<min(p.waterGoal, 12), id: \.self) { i in
                    Image(systemName: i < d.water ? "drop.fill" : "drop").foregroundStyle(i < d.water ? C.text : C.line2)
                        .font(.system(size: 20))
                }
            }
            .padding(.top, 14)
            Stepper2(L("glasses_goal"), p.waterGoal, 1...16) { p.waterGoal = $0 }

            Label(L("mood")).padding(.top, 24).padding(.bottom, 12)
            HStack {
                ForEach(0..<5, id: \.self) { i in
                    let on = d.mood == i
                    VStack(spacing: 6) {
                        DotText(text: "\(i + 1)", dot: 3, color: on ? C.bg : C.text, faint: false, animate: false)
                            .frame(width: 48, height: 48)
                            .background(on ? C.text : C.bg, in: Circle())
                            .overlay(Circle().stroke(on ? C.text : C.line2, lineWidth: 1))
                        Text(moods[i]).font(.system(size: 11)).foregroundStyle(on ? C.text : C.dim)
                    }
                    .press(.tick) { save { $0.mood = on ? -1 : i } }
                    if i < 4 { Spacer(minLength: 0) }
                }
            }
            Field(L("one_line"), Binding(get: { note }, set: { v in note = v; save { $0.note = v } }), multiline: true)
                .padding(.top, 20)
            if !past.isEmpty { Label(L("earlier")).padding(.top, 24).padding(.bottom, 4) }
            ForEach(Array(past), id: \.date) { x in
                ListRow(fmtDate(LDate(x.date)), [x.mood >= 0 ? moods[x.mood] : nil, x.note.isEmpty ? nil : x.note].compactMap { $0 }.joined(separator: "  /  "))
            }
        }
        .onAppear { note = d.note }
    }
}

// MARK: Screen time

struct ScreenTimeScreen: View {
    var back: () -> Void
    @State private var authorized = ScreenTime.authorized
    @State private var limits = ScreenTime.limits
    @State private var editing: ScreenLimit?

    private var filter: DeviceActivityFilter {
        DeviceActivityFilter(segment: .daily(during: DateInterval(start: LDate.today().at(0), end: Date())),
                             users: .all, devices: .init([.iPhone]))
    }

    var body: some View {
        Page(L("screen_time"), accent: Hue.screen, onBack: back, onAdd: authorized ? { editing = ScreenLimit(id: 0, name: "", minutes: 60, selection: FamilyActivitySelection()) } : nil) {
            if !authorized {
                Card {
                    Text(L("ios_st_perm")).font(.tTitle)
                    Text(L("ios_st_perm_text")).foregroundStyle(C.dim).padding(.top, 6)
                    Btn(L("allow")) {
                        Task {
                            authorized = await ScreenTime.requestAuth()
                            if authorized { ScreenTime.monitor(limits) }
                        }
                    }
                    .padding(.top, 12)
                }
            } else {
                DeviceActivityReport(DeviceActivityReport.Context("today"), filter: filter)
                    .frame(minHeight: 420)
                Text(L("ios_st_report_hint")).font(.tBodySmall).foregroundStyle(C.faint).padding(.top, 8)

                Label(L("ios_st_limits")).padding(.top, 24).padding(.bottom, 4)
                if limits.isEmpty { Empty(L("ios_st_no_limits"), icon: "hourglass", accent: Hue.screen) }
                ForEach(limits) { l in
                    ListRow(l.name.isEmpty ? L("ios_st_picked", l.selection.applicationTokens.count, l.selection.categoryTokens.count) : l.name,
                            L("limit_x", fmtDuration(l.minutes)), onTap: { editing = l })
                }
                Text(L("limit_explain")).font(.tBodySmall).foregroundStyle(C.faint).padding(.top, 8)
            }
        }
        .sheet(item: $editing, onDismiss: { limits = ScreenTime.limits }) { LimitEditor(initial: $0) }
    }
}

private struct LimitEditor: View {
    var initial: ScreenLimit
    @State private var l: ScreenLimit
    @State private var picking = false
    @Environment(\.dismiss) private var dismiss

    init(initial: ScreenLimit) { self.initial = initial; _l = State(initialValue: initial) }

    var body: some View {
        let picked = l.selection.applicationTokens.count + l.selection.categoryTokens.count + l.selection.webDomainTokens.count
        SheetBody(title: initial.id == 0 ? L("ios_st_new_limit") : L("ios_st_limits")) {
            Field(L("name"), $l.name)
            ListRow(L("ios_st_pick"), L("ios_st_picked", l.selection.applicationTokens.count, l.selection.categoryTokens.count),
                    onTap: { picking = true }, lead: { Image(systemName: "apps.iphone") })
            Stepper2(L("per_day"), l.minutes, 5...600, step: 5, format: { fmtDuration($0) }) { l.minutes = $0 }
            Text(L("limit_explain")).font(.tBodySmall).foregroundStyle(C.dim)
            SheetActions(
                saveEnabled: picked > 0,
                onSave: { ScreenTime.upsert(l); dismiss() },
                onDelete: initial.id == 0 ? nil : { ScreenTime.remove(initial.id); dismiss() }
            )
        }
        .familyActivityPicker(isPresented: $picking, selection: $l.selection)
    }
}
