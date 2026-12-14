import SwiftUI
import UniformTypeIdentifiers

func daysText(_ mask: Int) -> String {
    switch mask {
    case 0: return L("once")
    case Days.all: return L("every_day")
    case Days.weekdays: return L("weekdays")
    case Days.weekend: return L("weekend")
    default: return (1...7).filter { Days.has(mask, $0) }.map { dayShort($0) }.joined(separator: " ")
    }
}

struct AlarmsScreen: View {
    @State private var editing: Alarm?
    @State private var now = Date()
    @State private var healthy = true
    private var store: Store { .shared }

    var body: some View {
        let f = store.f
        let alarms = f.alarms.sorted { ($0.hour, $0.minute) < ($1.hour, $1.minute) }
        let next = nextAlarm(f)
        let sub: String = {
            guard let next else { return L("no_alarms_set") }
            return L("rings_in", fmtDuration(Int(next.1.timeIntervalSince(now) / 60) + 1))
        }()

        Page(L("tab_alarms"), accent: Hue.alarm, sub: sub, onAdd: { editing = Alarm(snoozeMin: Prefs.shared.defSnooze, rampSec: Prefs.shared.defRamp) }) {
            if !healthy {
                Card(onTap: { Task { _ = await AlarmEngine.requestAuth(); _ = await Notify.requestAuth(); healthy = await alarmsHealthy() } }) {
                    Text(L("ios_chk_alarms")).font(.tTitle).foregroundStyle(C.red)
                    Text(L("ios_chk_alarms_sub")).foregroundStyle(C.dim)
                }
                .padding(.bottom, 16)
            }
            Label(L("quick_nap")).padding(.bottom, 10)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach([10, 20, 30, 45, 90], id: \.self) { m in
                        Pill(L("n_min", m), false) {
                            let t = Date().addingTimeInterval(Double(m) * 60)
                            Nap.set(at: t)
                            toast(L("alarm_set_for", fmtTime(minOfDay(t))))
                        }
                    }
                }
            }
            .padding(.bottom, 20)

            if alarms.isEmpty { Empty(L("no_alarms_yet"), icon: "alarm", accent: Hue.alarm) }
            ForEach(alarms) { a in
                AlarmCard(a: a, holidays: f.holidays, now: now) { editing = a }.padding(.bottom, 10)
            }
            Text(L("ios_reliability_note")).font(.tBodySmall).foregroundStyle(C.faint).padding(.top, 10)
        }
        .onReceive(minuteTimer) { _ in now = Date() }
        .task { healthy = await alarmsHealthy() }
        .sheet(item: $editing) { AlarmEditor(initial: $0) }
    }
}

private struct AlarmCard: View {
    var a: Alarm
    var holidays: [Holiday]
    var now: Date
    var onTap: () -> Void

    var body: some View {
        let nt = nextTrigger(a, holidays, after: now)
        let parts = [
            a.label.isEmpty ? nil : a.label,
            a.days == 0 && a.date != nil ? fmtDate(LDate(a.date!)) : daysText(a.days),
            a.challenge == 1 ? L("math") : a.challenge == 2 ? L("shake") : nil
        ].compactMap { $0 }
        Card(accent: alarm.enabled ? Hue.alarm : nil, onTap: onTap) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(fmtTime(a.hour * 60 + a.minute)).font(.tDisplay).foregroundStyle(a.enabled ? C.text : C.faint)
                    Text(parts.joined(separator: "  /  ")).font(.tBody).foregroundStyle(C.dim)
                    if a.enabled && a.days != 0 && a.skipUntil > nowMs() - 86_400_000 {
                        Text(L("next_skipped")).font(.tBody).foregroundStyle(C.dim)
                    }
                }
                Spacer()
                Toggle2(on: Binding(get: { a.enabled }, set: { on in
                    Store.shared.save { var x = a; x.enabled = on; x.skipUntil = 0; $0.upsert(x) }
                }))
            }
            if a.enabled && a.days != 0, let nt {
                HStack(spacing: 8) {
                    Pill(L("skip_next"), false) {
                        Store.shared.save { var x = a; x.skipUntil = Int64(nt.timeIntervalSince1970 * 1000); $0.upsert(x) }
                    }
                    if a.skipUntil > 0 {
                        Pill(L("undo_skip"), false) { Store.shared.save { var x = a; x.skipUntil = 0; $0.upsert(x) } }
                    }
                }
                .padding(.top, 8)
            }
        }
    }
}

private struct AlarmEditor: View {
    var initial: Alarm
    @State private var a: Alarm
    @State private var importing = false
    @State private var sounds: [String] = []
    @Environment(\.dismiss) private var dismiss

    init(initial: Alarm) { self.initial = initial; _a = State(initialValue: initial) }

    private func loadSounds() {
        let urls = (try? FileManager.default.contentsOfDirectory(at: AlarmEngine.soundsFolder(), includingPropertiesForKeys: nil)) ?? []
        sounds = urls.map(\.lastPathComponent).sorted()
    }

    private func importSound(_ url: URL) {
        let ok = url.startAccessingSecurityScopedResource()
        defer { if ok { url.stopAccessingSecurityScopedResource() } }
        let dest = AlarmEngine.soundsFolder().appendingPathComponent(url.lastPathComponent)
        try? FileManager.default.removeItem(at: dest)
        do {
            try FileManager.default.copyItem(at: url, to: dest)
            a.sound = dest.lastPathComponent
            loadSounds()
        } catch {
            toast(error.localizedDescription)
        }
    }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_alarm" : "edit_alarm")) {
            DatePicker("", selection: minutesBinding({ a.hour * 60 + a.minute }, { a.hour = $0 / 60; a.minute = $0 % 60 }),
                       displayedComponents: .hourAndMinute)
                .datePickerStyle(.wheel)
                .labelsHidden()
                .environment(\.locale, Prefs.shared.use24h ? Locale(identifier: "de_DE") : Locale(identifier: "en_US"))
                .frame(maxWidth: .infinity)
            Field(L("label"), $a.label)

            Label(L("repeat"))
            let presets = [0, Days.weekdays, Days.weekend, Days.all]
            PillRow([L("once"), L("weekdays"), L("weekend"), L("every_day")], presets.firstIndex(of: a.days) ?? -1) { a.days = presets[$0] }
            DayPicker(mask: a.days) { a.days = $0 }
            if a.days == 0 {
                DateField(L("on_date"), a.date, clearable: true) { a.date = $0 }
            } else {
                SettingRow(L("skip_holidays"), L("skip_holidays_sub"), a.skipHolidays) { a.skipHolidays = $0 }
            }

            Label(L("sound"))
            Flow(spacing: 8) {
                Pill(L("default_sound"), a.sound == nil) { a.sound = nil }
                ForEach(sounds, id: \.self) { s in Pill((s as NSString).deletingPathExtension, a.sound == s) { a.sound = s } }
                Pill(L("own_file"), false) { importing = true }
            }
            Text(L("ios_sound_note")).font(.tBodySmall).foregroundStyle(C.faint)
            SettingRow(L("wake_check"), L("wake_check_sub"), a.wakeCheck) { a.wakeCheck = $0 }

            Label(L("snooze"))
            Stepper2(L("snooze_length"), a.snoozeMin, 0...30, format: { $0 == 0 ? L("off") : L("n_min", $0) }) { a.snoozeMin = $0 }
            Text(L("ios_snooze_note")).font(.tBodySmall).foregroundStyle(C.faint)

            Label(L("challenge"))
            PillRow([L("none"), L("math"), L("shake")], a.challenge) { a.challenge = $0 }
            if a.challenge != 0 {
                PillRow([L("easy"), L("medium"), L("hard")], a.difficulty - 1) { a.difficulty = $0 + 1 }
                Text(L("ios_challenge_note")).font(.tBodySmall).foregroundStyle(C.faint)
            }

            GhostBtn(L("test_alarm"), icon: "play.fill") {
                var v = a
                Store.shared.save { f in v.id = f.upsert(v) }
                a = v
                Task { await AlarmEngine.test(v) }
                toast(L("ios_test_in"))
            }

            SheetActions(
                onSave: {
                    var v = a; v.enabled = true; v.skipUntil = 0
                    let val = v
                    Store.shared.save { $0.upsert(val) }
                    dismiss()
                },
                onDelete: a.id == 0 ? nil : {
                    let id = a.id
                    Store.shared.save { $0.alarms.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
        .onAppear(perform: loadSounds)
        .fileImporter(isPresented: $importing, allowedContentTypes: [.audio]) { r in
            if case .success(let url) = r { importSound(url) }
        }
    }
}
