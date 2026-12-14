import SwiftUI
import Combine

private let fastTick = Timer.publish(every: 0.25, on: .main, in: .common).autoconnect()
private let swTick = Timer.publish(every: 0.04, on: .main, in: .common).autoconnect()

// MARK: To-dos

struct TodosScreen: View {
    var back: () -> Void
    @State private var editing: Todo?
    @State private var filter = 0
    @State private var quick = ""

    var body: some View {
        let todos = Store.shared.f.todos
        let t = LDate.today().e
        let shown: [Todo] = {
            switch filter {
            case 0: return todos.filter { !$0.done }
            case 1: return todos.filter { !$0.done && ($0.due ?? .max) <= t }
            case 2: return todos.filter { !$0.done && $0.due.map { $0 > t && $0 <= t + 7 } == true }
            default: return todos.filter(\.done)
            }
        }().sorted { ($0.due ?? .max, -$0.priority, $0.id) < ($1.due ?? .max, -$1.priority, $1.id) }

        Page(L("todos"), accent: Hue.todo, sub: L("n_open", todos.filter { !$0.done }.count), onBack: back, onAdd: { editing = Todo() }, actions: {
            if filter == 3 {
                IconBtn("trash", L("clear_done")) { Store.shared.save { $0.todos.removeAll(where: \.done) } }
            }
        }) {
            HStack(spacing: 8) {
                Field(L("quick_add"), $quick)
                IconBtn("arrow.up", filled: !quick.trimmingCharacters(in: .whitespaces).isEmpty, size: 52) { addQuick() }
            }
            .onSubmit(addQuick)
            PillRow([L("all"), L("today"), L("next_7_days"), L("done")], filter) { filter = $0 }.padding(.vertical, 12)
            if shown.isEmpty { Empty(L("nothing_here"), icon: "checklist", accent: Hue.todo) }
            ForEach(shown) { todo in
                let sub = [
                    todo.due.map { d in d < t && !todo.done ? L("overdue") : fmtDate(LDate(d)) + (todo.dueTime.map { " " + fmtTime($0) } ?? "") },
                    todo.priority == 2 ? L("high_priority") : nil,
                    todo.note.isEmpty ? nil : todo.note
                ].compactMap { $0 }.joined(separator: "  /  ")
                ListRow(todo.title, sub, strike: todo.done, onTap: { editing = todo }, lead: {
                    Check(checked: todo.done) { v in
                        Store.shared.save { var x = todo; x.done = v; x.doneAt = v ? nowMs() : nil; $0.upsert(x) }
                    }
                }, trail: {
                    if let icon = AppIcons.symbol(todo.icon) { Image(systemName: icon).foregroundStyle(C.dim) }
                    if todo.priority == 2 { Image(systemName: "flag.fill").foregroundStyle(C.red) }
                })
            }
        }
        .sheet(item: $editing) { TodoEditor(initial: $0) }
    }

    private func addQuick() {
        let title = quick.trimmingCharacters(in: .whitespaces)
        guard !title.isEmpty else { return }
        quick = ""
        Store.shared.save { $0.upsert(Todo(title: title)) }
    }
}

private struct TodoEditor: View {
    var initial: Todo
    @State private var e: Todo
    @Environment(\.dismiss) private var dismiss

    init(initial: Todo) { self.initial = initial; _e = State(initialValue: initial) }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_todo" : "edit_todo")) {
            Field(L("title"), $e.title)
            Field(L("note"), $e.note, multiline: true)
            DateField(L("due_date"), e.due, clearable: true) { e.due = $0 }
            if e.due != nil { TimeField(L("time"), e.dueTime, clearable: true) { e.dueTime = $0 } }
            Label(L("priority"))
            PillRow([L("low"), L("normal"), L("high")], e.priority) { e.priority = $0 }
            Label(L("icon"))
            IconPicker(selected: e.icon) { e.icon = $0 }
            SheetActions(
                saveEnabled: !e.title.trimmingCharacters(in: .whitespaces).isEmpty,
                onSave: { let v = e; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { $0.todos.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}

// MARK: Habits

struct HabitsScreen: View {
    var back: () -> Void
    @State private var editing: Habit?

    var body: some View {
        let f = Store.shared.f
        let habits = f.habits
        let byHabit = Dictionary(grouping: f.habitLogs, by: \.habitId).mapValues { Set($0.map(\.date)) }
        let days = (0...6).map { LDate.today().minus(6 - $0) }

        Page(L("habits"), accent: Hue.habit, sub: L("habits_sub"), onBack: back, onAdd: { editing = Habit(color: habits.count % 8 + 1) }) {
            if habits.isEmpty { Empty(L("no_habits"), icon: "target", accent: Hue.habit) }
            ForEach(habits) { h in
                let set = byHabit[h.id] ?? []
                let streak = habitStreak(h, set)
                Card(onTap: { editing = h }) {
                    HStack(spacing: 12) {
                        if !h.icon.isEmpty { IconChip(name: h.icon, color: tag(h.color)) }
                        VStack(alignment: .leading, spacing: 2) {
                            Text(h.name).font(.tTitle)
                            Text(L("streak_best", streak, bestStreak(h, set))).font(.tBody).foregroundStyle(C.dim)
                        }
                        Spacer()
                        DotText(text: "\(streak)", dot: 4, color: streak >= 7 ? C.red : C.text)
                    }
                    HStack {
                        ForEach(days, id: \.e) { d in
                            let done = set.contains(d.e)
                            let scheduled = Days.has(h.days, d.dow)
                            VStack(spacing: 4) {
                                Text(String(dayShort(d.dow).prefix(2))).font(.system(size: 11)).foregroundStyle(C.faint)
                                Text("\(d.day)").font(.system(size: 12)).foregroundStyle(done ? C.bg : C.dim)
                                    .frame(width: 34, height: 34)
                                    .background(done ? tag(h.color) : scheduled ? C.surface2 : C.bg, in: RoundedRectangle(cornerRadius: 10))
                                    .press(.confirm) { Store.shared.save { $0.toggleHabit(h.id, d.e) } }
                            }
                            if d.e != days.last?.e { Spacer(minLength: 0) }
                        }
                    }
                    .padding(.top, 12)
                }
                .padding(.bottom, 10)
            }
        }
        .sheet(item: $editing) { HabitEditor(initial: $0) }
    }
}

private struct HabitEditor: View {
    var initial: Habit
    @State private var h: Habit
    @Environment(\.dismiss) private var dismiss

    init(initial: Habit) { self.initial = initial; _h = State(initialValue: initial) }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_habit" : "edit_habit")) {
            Field(L("name"), $h.name)
            Label(L("days"))
            DayPicker(mask: h.days) { h.days = $0 }
            Label(L("color"))
            ColorPicker2(selected: h.color) { h.color = $0 }
            Label(L("icon"))
            IconPicker(selected: h.icon) { h.icon = $0 }
            SheetActions(
                saveEnabled: !h.name.trimmingCharacters(in: .whitespaces).isEmpty && h.days != 0,
                onSave: { let v = h; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { f in f.habitLogs.removeAll { $0.habitId == id }; f.habits.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}

// MARK: Focus

private struct Ring<Content: View>: View {
    var progress: Double
    @ViewBuilder var content: Content

    var body: some View {
        ZStack {
            Circle().stroke(C.line, lineWidth: 6)
            Circle().trim(from: 0, to: max(0, min(1, progress)))
                .stroke(C.text, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(.easeOut(duration: 0.6), value: progress)
            content
        }
        .frame(width: 260, height: 260)
        .frame(maxWidth: .infinity)
    }
}

struct FocusScreen: View {
    var back: () -> Void
    @State private var now = nowMs()
    private var p: Prefs { .shared }

    private var phaseMin: Int { p.focusPhase == 0 ? p.focusMin : p.focusPhase == 1 ? p.shortBreakMin : p.longBreakMin }
    private var running: Bool { p.focusEndAt > 0 }
    private var left: Int64 { running ? p.focusEndAt - now : p.focusPausedLeft > 0 ? p.focusPausedLeft : Int64(phaseMin) * 60_000 }

    private func advance(completed: Bool) {
        if completed && p.focusPhase == 0 {
            let mins = p.focusMin
            Store.shared.save { $0.insert(FocusSession(start: nowMs() - Int64(mins) * 60_000, minutes: mins)) }
            p.focusRound += 1
        }
        p.focusPhase = p.focusPhase == 0 ? (p.focusRound % 4 == 0 && p.focusRound > 0 ? 2 : 1) : 0
        p.focusEndAt = 0
        p.focusPausedLeft = 0
        FocusTimer.cancel()
    }

    var body: some View {
        let today = LDate.today()
        let todayMin = Store.shared.f.focus.filter { dayOf($0.start) == today }.reduce(0) { $0 + $1.minutes }

        Page(L("focus"), accent: Hue.focus, sub: L("focus_today", fmtDuration(todayMin)), onBack: back) {
            PillRow([L("focus"), L("short_break"), L("long_break")], p.focusPhase) {
                if !running { p.focusPhase = $0; p.focusPausedLeft = 0 }
            }
            .padding(.bottom, 24)
            Ring(progress: 1 - Double(left) / Double(phaseMin * 60_000)) {
                VStack {
                    Text(fmtClock(left)).font(.tDisplayLarge).monospacedDigit()
                    Text(L("round_n", p.focusRound % 4 + 1)).foregroundStyle(C.dim)
                }
            }
            HStack(spacing: 12) {
                IconBtn("arrow.counterclockwise", L("reset"), size: 56) {
                    p.focusEndAt = 0; p.focusPausedLeft = 0; FocusTimer.cancel()
                }
                IconBtn(running ? "pause.fill" : "play.fill", filled: true, size: 80) {
                    if running {
                        p.focusPausedLeft = p.focusEndAt - nowMs(); p.focusEndAt = 0; FocusTimer.cancel()
                    } else {
                        p.focusEndAt = nowMs() + left; p.focusPausedLeft = 0; FocusTimer.schedule(at: p.focusEndAt)
                    }
                }
                IconBtn("forward.end.fill", L("skip"), size: 56) { advance(completed: false) }
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 28)
            Card {
                Stepper2(L("focus"), p.focusMin, 5...120, step: 5, format: { "\($0)m" }) { p.focusMin = $0 }
                Stepper2(L("short_break"), p.shortBreakMin, 1...30, format: { "\($0)m" }) { p.shortBreakMin = $0 }
                Stepper2(L("long_break"), p.longBreakMin, 5...60, step: 5, format: { "\($0)m" }) { p.longBreakMin = $0 }
            }
        }
        .onReceive(fastTick) { _ in
            now = nowMs()
            if running && left <= 0 { Hx.play(.long); advance(completed: true) }
        }
    }
}

// MARK: Clock

struct ClockScreen: View {
    var back: () -> Void
    @State private var tab = 0
    @State private var now = nowMs()
    @State private var newMin = 5
    private var p: Prefs { .shared }

    var body: some View {
        Page(L("clock"), accent: Hue.clock, onBack: back) {
            PillRow([L("stopwatch"), L("timers")], tab) { tab = $0 }.padding(.bottom, 24)
            if tab == 0 { stopwatch } else { timers }
        }
        .onReceive(swTick) { _ in now = nowMs() }
    }

    @ViewBuilder private var stopwatch: some View {
        let running = p.swStart > 0
        let elapsed = p.swAccum + (running ? now - p.swStart : 0)
        let laps = p.swLaps.split(separator: ",").compactMap { Int64($0) }
        Text(fmtClock(elapsed, showMs: true)).font(.tDisplayLarge).monospacedDigit()
            .frame(maxWidth: .infinity).padding(.vertical, 30)
        HStack(spacing: 12) {
            if running {
                GhostBtn(L("lap")) { p.swLaps = ([elapsed] + laps).map(String.init).joined(separator: ",") }
            } else {
                GhostBtn(L("reset")) { p.swAccum = 0; p.swStart = 0; p.swLaps = "" }
            }
            Btn(L(running ? "pause" : "start")) {
                if running { p.swAccum = elapsed; p.swStart = 0 } else { p.swStart = nowMs() }
            }
        }
        .padding(.bottom, 16)
        ForEach(Array(laps.enumerated()), id: \.offset) { i, total in
            let lap = total - (i + 1 < laps.count ? laps[i + 1] : 0)
            ListRow(L("lap_n", laps.count - i), fmtClock(lap, showMs: true), trail: {
                Text(fmtClock(total, showMs: true)).foregroundStyle(C.dim).monospacedDigit()
            })
        }
    }

    @ViewBuilder private var timers: some View {
        let list = Store.shared.data.timers.filter { $0.id != FocusTimer.id }
        Card {
            Stepper2(L("new_timer"), newMin, 1...240, format: { "\($0)m" }) { newMin = $0 }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach([1, 3, 5, 10, 15, 25], id: \.self) { m in Pill("\(m)m", newMin == m) { newMin = m } }
                }
            }
            .padding(.vertical, 8)
            Btn(L("start")) {
                let m = newMin
                Store.shared.saveTimers { list in
                    let id = (list.map(\.id).filter { $0 != FocusTimer.id }.max() ?? 0) + 1
                    list.append(ClockTimer(id: id, label: "\(m) min", durationSec: m * 60, endAt: nowMs() + Int64(m) * 60_000, pausedLeft: nil))
                }
            }
        }
        .padding(.bottom, 16)
        if list.isEmpty { Empty(L("no_timers"), icon: "timer", accent: Hue.clock) }
        ForEach(list) { t in
            let left = t.endAt.map { $0 - now } ?? t.pausedLeft ?? Int64(t.durationSec) * 1000
            Card {
                HStack {
                    VStack(alignment: .leading) {
                        Text(fmtClock(max(0, left))).font(.tDisplay).monospacedDigit().foregroundStyle(t.endAt != nil ? C.text : C.dim)
                        Text(t.label).foregroundStyle(C.dim)
                    }
                    Spacer()
                    IconBtn(t.endAt != nil ? "pause.fill" : "play.fill", filled: true) {
                        Store.shared.saveTimers { list in
                            guard let i = list.firstIndex(where: { $0.id == t.id }) else { return }
                            if let end = list[i].endAt {
                                list[i].endAt = nil; list[i].pausedLeft = max(0, end - nowMs())
                            } else {
                                list[i].endAt = nowMs() + max(left, 1000); list[i].pausedLeft = nil
                            }
                        }
                    }
                    IconBtn("stop.fill") { Store.shared.saveTimers { $0.removeAll { $0.id == t.id } } }
                }
                SegBar(progress: 1 - Double(left) / Double(max(t.durationSec * 1000, 1)))
                    .padding(.top, 12)
            }
            .padding(.bottom, 10)
        }
    }
}

// MARK: Sleep

struct SleepScreen: View {
    var back: () -> Void
    @State private var adding = false
    private var p: Prefs { .shared }

    var body: some View {
        let sleep = Store.shared.f.sleep.sorted { $0.end > $1.end }
        let days = (0...6).map { LDate.today().minus(6 - $0) }
        let perDay = days.map { d in Double(sleep.filter { dayOf($0.end) == d }.reduce(0) { $0 + ($1.end - $1.start) / 60_000 }) / 60 }
        let recorded = perDay.filter { $0 > 0 }
        let avg = recorded.isEmpty ? 0 : recorded.reduce(0, +) / Double(recorded.count)
        let goal = Double(p.sleepGoalMin) / 60

        Page(L("sleep"), accent: Hue.sleep, onBack: back, onAdd: { adding = true }) {
            Card {
                HStack {
                    Stat(avg > 0 ? String(format: "%.1fh", avg) : "-", L("avg_7_days"))
                    Stat("\(recorded.filter { $0 >= goal }.count)/7", L("goal_reached"))
                }
                BarChart(values: perDay, labels: days.map { String(dayShort($0.dow).prefix(2)) }, goal: goal).padding(.top, 18)
            }
            .padding(.bottom, 14)
            if p.sleepStart > 0 {
                Card {
                    Text(L("sleeping_since", fmtTimeMs(p.sleepStart))).font(.tTitle)
                    HStack(spacing: 10) {
                        Btn(L("im_awake")) { Sleep.wake(); Task { await Sync.all() } }
                        GhostBtn(L("cancel")) { Sleep.cancel(); Task { await Sync.all() } }
                    }
                    .padding(.top, 10)
                }
                .padding(.bottom, 14)
            } else {
                Btn(L("going_to_sleep"), color: Hue.sleep) { Sleep.start(); Task { await Sync.all() } }.padding(.bottom, 14)
            }
            Card {
                Stepper2(L("sleep_goal"), p.sleepGoalMin, 300...720, step: 30, format: { fmtDuration($0) }) { p.sleepGoalMin = $0 }
                SettingRow(L("bedtime_reminder"), L("bedtime_reminder_sub"), p.bedtime) { p.bedtime = $0; SyncQueue.kick() }
                if p.bedtime {
                    TimeField(L("bedtime"), p.bedtimeAt) { if let v = $0 { p.bedtimeAt = v; SyncQueue.kick() } }
                    Stepper2(L("remind_before"), p.bedtimeBefore, 0...120, step: 15, format: { L("n_min", $0) }) { p.bedtimeBefore = $0; SyncQueue.kick() }
                }
            }
            .padding(.bottom, 14)
            Label(L("history")).padding(.top, 8)
            if sleep.isEmpty { Empty(L("no_sleep"), icon: "moon", accent: Hue.sleep) }
            ForEach(sleep.prefix(30)) { s in
                ListRow(fmtDuration(Int((s.end - s.start) / 60_000)), "\(fmtDate(dayOf(s.end)))  /  \(fmtTimeMs(s.start)) - \(fmtTimeMs(s.end))", trail: {
                    IconBtn("trash", size: 36) { Store.shared.save { $0.sleep.removeAll { $0.id == s.id } } }
                })
            }
        }
        .sheet(isPresented: $adding) { AddSleep() }
    }
}

private struct AddSleep: View {
    @State private var date = LDate.today().e
    @State private var bed = 23 * 60
    @State private var wake = 7 * 60
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: L("add_sleep")) {
            DateField(L("woke_up_on"), date) { if let v = $0 { date = v } }
            TimeField(L("went_to_bed"), bed) { if let v = $0 { bed = v } }
            TimeField(L("woke_up"), wake) { if let v = $0 { wake = v } }
            SheetActions(onSave: {
                let wakeDay = LDate(date)
                let bedDay = bed > wake ? wakeDay.minus(1) : wakeDay
                let log = SleepLog(start: bedDay.atMs(bed), end: wakeDay.atMs(wake))
                Store.shared.save { $0.upsert(log) }
                dismiss()
            })
        }
    }
}
