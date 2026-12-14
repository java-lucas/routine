import SwiftUI
import UserNotifications
import Combine

/// Ticks every 15 seconds so time-based UI stays current.
let minuteTimer = Timer.publish(every: 15, on: .main, in: .common).autoconnect()

/// Alarms can ring and reminders can show.
func alarmsHealthy() async -> Bool {
    let n = await UNUserNotificationCenter.current().notificationSettings()
    return AlarmEngine.authorized && n.authorizationStatus == .authorized
}

struct TodayScreen: View {
    var nav: Nav
    @State private var now = nowMin()
    @State private var healthy = true
    private var store: Store { .shared }
    private var prefs: Prefs { .shared }

    var body: some View {
        let f = store.f
        let d = LDate.today()
        let agenda = agendaFor(d, f)
        let done = Dictionary(f.done.filter { $0.date == d.e }.map { ($0.blockId, $0) }, uniquingKeysWith: { a, _ in a })
        let greet: String = {
            switch now / 60 {
            case 5...10: return L("good_morning")
            case 11...17: return L("good_afternoon")
            case 18...22: return L("good_evening")
            default: return L("good_night")
            }
        }()
        let title = greet + (prefs.name.isEmpty ? "" : ", \(prefs.name)")

        Page(title, sub: fmtDate(d), actions: {
            IconBtn("magnifyingglass", L("search")) { nav.go("search") }
            IconBtn("square.grid.2x2", L("more")) { nav.go("more") }
        }) {
            scoreRow(f, d, done: done)

            if !healthy {
                Card(accent: C.red, onTap: { nav.go("settings") }) {
                    HStack(spacing: 12) {
                        Image(systemName: "exclamationmark.triangle").foregroundStyle(C.red)
                        VStack(alignment: .leading) {
                            Text(L("fix_alarms_title")).font(.tTitle)
                            Text(L("fix_alarms_text")).font(.tBodySmall).foregroundStyle(C.dim)
                        }
                    }
                }
                .padding(.bottom, 12)
            }

            nextAlarmCard(f)

            holidayCard(f, d)

            nowNext(agenda)

            Label(L("today_agenda")).padding(.top, 12).padding(.bottom, 4)
            if agenda.isEmpty {
                Empty(L("nothing_today"), icon: "calendar", accent: Hue.week, actionText: L("add")) { nav.setTab("week") }
            }
            ForEach(Array(agenda.enumerated()), id: \.element.id) { i, item in
                let isBlock = item.kind == .routine
                let dn = isBlock ? done[item.itemId] : nil
                AgendaRow(item: item, now: now, done: isBlock ? dn != nil : nil,
                          place: item.placeId.flatMap { pid in f.places.first { $0.id == pid }?.name },
                          verified: dn?.verified == true) {
                    let id = item.itemId
                    store.save { if dn != nil { $0.unmarkDone(id, d.e) } else { $0.markDone(BlockDone(blockId: id, date: d.e)) } }
                }
                .appear(i)
            }

            habitsSection(f, d)
            dueSection(f, d)
            examsSection(f, d)
            sleepSection()
        }
        .onReceive(minuteTimer) { _ in now = nowMin() }
        .task { healthy = await alarmsHealthy() }
    }

    @ViewBuilder
    private func scoreRow(_ f: BackupFile, _ d: LDate, done: [Int64: BlockDone]) -> some View {
        let todayBlocks = f.routine.filter { $0.day == d.dow }
        let dueHabits = f.habits.filter { Days.has($0.days, d.dow) }
        let habitDone = f.habitLogs.filter { l in l.date == d.e && dueHabits.contains { $0.id == l.habitId } }.count
        let lastSleep = f.sleep.filter { $0.end > nowMs() - 20 * 3_600_000 }.max { $0.end < $1.end }
        let sleptMin = lastSleep.map { Int(($0.end - $0.start) / 60_000) }
        let log = f.dayLog(d.e)
        let steps = log.steps
        let dayStart = Int64(Calendar.current.startOfDay(for: Date()).timeIntervalSince1970 * 1000)
        let focusMin = f.focus.filter { $0.start >= dayStart }.reduce(0) { $0 + $1.minutes }
        let score = taktScore(routineDone: todayBlocks.filter { done[$0.id] != nil }.count, routineAll: todayBlocks.count,
                              habitsDone: habitDone, habitsAll: dueHabits.count, steps: steps, stepGoal: prefs.stepGoal,
                              sleepMin: sleptMin, sleepGoal: prefs.sleepGoalMin,
                              screenMs: nil, screenGoalMin: prefs.screenGoalMin)
        let clock: (Int) -> String = { "\($0 / 60):" + String(format: "%02d", $0 % 60) }
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                DotText(text: fmtTime(now), dot: 7)
                Spacer()
                ZStack {
                    DotRing(progress: Double(score.total) / 100, size: 88, dots: 30, color: Hue.stats, accentEnd: true)
                    VStack(spacing: 4) {
                        DotText(text: "\(score.total)", dot: 2.2, faint: false)
                        Text("TAKT").font(.tMono).foregroundStyle(Hue.stats)
                    }
                }
                .press { nav.go("stats") }
            }
            DayStrip(agenda: agendaFor(d, f), now: now).padding(.top, 18)
            Grid(horizontalSpacing: 10, verticalSpacing: 10) {
                GridRow {
                    Tile(label: L("steps"), value: "\(steps)", hue: Hue.steps, icon: "figure.walk", caption: "/ \(prefs.stepGoal)",
                         progress: Double(steps) / Double(max(prefs.stepGoal, 1))) { nav.go("steps") }
                    Tile(label: L("sleep"), value: sleptMin.map(clock) ?? "-:--", hue: Hue.sleep, icon: "moon.fill",
                         caption: prefs.sleepStart > 0 ? L("sleeping_since", fmtTime(prefs.sleepStart)) : fmtDuration(prefs.sleepGoalMin),
                         progress: sleptMin.map { Double($0) / Double(max(prefs.sleepGoalMin, 1)) }) { nav.go("sleep") }
                }
                GridRow {
                    Tile(label: L("habits"), value: "\(habitDone)/\(dueHabits.count)", hue: Hue.habit, icon: "target",
                         progress: dueHabits.isEmpty ? nil : Double(habitDone) / Double(dueHabits.count)) { nav.go("habits") }
                    Tile(label: L("focus"), value: "\(focusMin)", hue: Hue.focus, icon: "scope",
                         caption: L("focus_today", fmtDuration(focusMin))) { nav.go("focus") }
                }
                GridRow {
                    Tile(label: L("journal"), value: "\(log.water)/\(prefs.waterGoal)", hue: Hue.water, icon: "drop.fill",
                         progress: Double(log.water) / Double(max(prefs.waterGoal, 1))) { nav.go("journal") }
                    Tile(label: L("screen_time"), value: "-:--", hue: Hue.screen, icon: "iphone", caption: L("screen_time")) { nav.go("screentime") }
                }
            }
            .padding(.top, 22)
        }
        .padding(.bottom, 18)
        .appear()
    }

    @ViewBuilder
    private func nextAlarmCard(_ f: BackupFile) -> some View {
        Card(accent: Hue.alarm, onTap: { nav.setTab("alarms") }) {
            HStack(spacing: 8) {
                Image(systemName: "alarm.fill").font(.system(size: 14, weight: .semibold))
                Text(L("next_alarm").uppercased()).font(.tMono).tracking(1.2)
            }
            .foregroundStyle(Hue.alarm)
            Spacer().frame(height: 12)
            if let next = nextAlarm(f) {
                let a = next.0, t = next.1
                HStack(alignment: .bottom) {
                    DotText(text: fmtTime(minOfDay(t)), dot: 5)
                    Spacer()
                    Text(L("in_time", fmtDuration(max(Int(t.timeIntervalSinceNow / 60), 0) + 1))).font(.tTitle).foregroundStyle(Hue.alarm)
                }
                if !a.label.isEmpty { Text(a.label).foregroundStyle(C.dim).padding(.top, 6) }
            } else {
                Text(L("no_alarms_set")).font(.tHeadlineSmall).foregroundStyle(C.dim)
            }
        }
        .padding(.bottom, 12)
    }

    @ViewBuilder
    private func holidayCard(_ f: BackupFile, _ d: LDate) -> some View {
        let hol = School.holidayOn(d, f.holidays)
        let nextHol = f.holidays.filter { $0.start > d.e }.min { $0.start < $1.start }
        if hol != nil || nextHol != nil {
            Card {
                HStack(spacing: 12) {
                    Image(systemName: "beach.umbrella")
                    if let hol {
                        Text(L("holiday_today", hol.name)).font(.tTitle)
                    } else if let n = nextHol {
                        Text(n.name + "  " + LP("in_days", daysUntil(LDate(n.start)))).font(.tTitle)
                    }
                }
            }
            .padding(.bottom, 12)
        }
    }

    @ViewBuilder
    private func nowNext(_ agenda: [AgendaItem]) -> some View {
        let current = agenda.first { a in if let s = a.start, let e = a.end { return now >= s && now < e } else { return false } }
        let upcoming = agenda.first { a in (a.start ?? -1) > now }
        if current != nil || upcoming != nil {
            Card {
                if let c = current, let s = c.start, let e = c.end {
                    Label(L("now_label"))
                    HStack(spacing: 10) {
                        Dot(color: tag(c.color))
                        Text(c.title).font(.tHeadlineSmall)
                        Spacer()
                        Text(L("min_left", e - now)).foregroundStyle(C.dim)
                    }
                    .padding(.top, 6)
                    ProgressView(value: Double(now - s), total: Double(max(e - s, 1)))
                        .tint(C.text).padding(.top, 10)
                    if upcoming != nil { Spacer().frame(height: 16) }
                }
                if let u = upcoming, let s = u.start {
                    Label(L("up_next"))
                    HStack {
                        Text(fmtTime(s)).font(.tTitle).foregroundStyle(C.dim).frame(width: 64, alignment: .leading)
                        Text(u.title).font(.tTitle)
                        Spacer()
                        if !u.sub.isEmpty { Text(u.sub).foregroundStyle(C.dim).lineLimit(1) }
                    }
                    .padding(.top, 4)
                }
            }
            .padding(.bottom, 12)
            .animation(.easeOut, value: current?.id)
        }
    }

    @ViewBuilder
    private func habitsSection(_ f: BackupFile, _ d: LDate) -> some View {
        let todayLogs = Set(f.habitLogs.filter { $0.date == d.e }.map(\.habitId))
        let due = f.habits.filter { Days.has($0.days, d.dow) }
        if !due.isEmpty {
            Label(L("habits_today")).padding(.top, 20).padding(.bottom, 10)
            Flow(spacing: 8) {
                ForEach(due) { h in
                    Pill(h.name, todayLogs.contains(h.id)) { store.save { $0.toggleHabit(h.id, d.e) } }
                }
            }
        }
    }

    @ViewBuilder
    private func dueSection(_ f: BackupFile, _ d: LDate) -> some View {
        let dueTodos = f.todos.filter { !$0.done && ($0.due ?? Int64.max) <= d.e }
        let dueHw = f.homework.filter { !$0.done && $0.due <= d.plus(1).e }
        if !dueTodos.isEmpty || !dueHw.isEmpty {
            Label(L("due")).padding(.top, 20).padding(.bottom, 4)
            ForEach(dueTodos) { t in
                ListRow(t.title, (t.due ?? 0) < d.e ? L("overdue") : (t.dueTime.map { fmtTime($0) } ?? L("today")), lead: {
                    Check(checked: false) { _ in store.save { var n = t; n.done = true; n.doneAt = nowMs(); $0.upsert(n) } }
                })
            }
            ForEach(dueHw) { h in
                let name = [f.subject(h.subjectId)?.name, h.title].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: ": ")
                ListRow(name, h.due < d.e ? L("overdue") : h.due == d.e ? L("today") : L("tomorrow"), lead: {
                    Check(checked: false) { _ in store.save { var n = h; n.done = true; n.doneAt = nowMs(); $0.upsert(n) } }
                })
            }
        }
    }

    @ViewBuilder
    private func examsSection(_ f: BackupFile, _ d: LDate) -> some View {
        let upcoming = Array(f.exams.filter { $0.date >= d.e }.sorted { $0.date < $1.date }.prefix(3))
        if !upcoming.isEmpty {
            Label(L("exams")).padding(.top, 20).padding(.bottom, 10)
            HStack(spacing: 10) {
                ForEach(upcoming) { e in
                    let n = daysUntil(LDate(e.date))
                    Card(pad: 14, accent: Hue.exam, onTap: { nav.setTab("school"); nav.go("exams") }) {
                        DotText(text: "\(n)", dot: 4, faint: false).padding(.bottom, 6)
                        Text(LP("days", n)).font(.tBodySmall).foregroundStyle(C.dim)
                        Text(f.subject(e.subjectId)?.name ?? e.title).font(.tTitle).lineLimit(1).padding(.top, 6)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func sleepSection() -> some View {
        if prefs.sleepStart > 0 || now >= 20 * 60 || now < 3 * 60 {
            Spacer().frame(height: 20)
            if prefs.sleepStart > 0 {
                Card(accent: Hue.sleep) {
                    Text(L("sleeping_since", fmtTimeMs(prefs.sleepStart))).font(.tTitle)
                    HStack(spacing: 10) {
                        Btn(L("woke_up")) { Sleep.wake(); Task { await SleepActivity.update() } }
                        GhostBtn(L("cancel_sleep")) { Sleep.cancel(); Task { await SleepActivity.update() } }
                    }
                    .padding(.top, 10)
                }
            } else {
                GhostBtn(L("going_to_sleep"), icon: "moon", color: Hue.sleep, fill: true) { Sleep.start(); Task { await SleepActivity.update() } }
            }
        }
    }
}

struct AgendaRow: View {
    var item: AgendaItem
    var now: Int
    var done: Bool? = nil
    var place: String? = nil
    var verified = false
    var onToggle: () -> Void = {}

    var body: some View {
        let past = (item.end.map { $0 <= now } ?? false) || done == true
        HStack(spacing: 0) {
            VStack(alignment: .leading) {
                Text(item.start.map { fmtTime($0) } ?? L(item.kind == .routine ? "any_time" : "all_day"))
                    .font(.tTitle).foregroundStyle(past ? C.faint : C.text).lineLimit(1).minimumScaleFactor(0.7)
                if let e = item.end { Text(fmtTime(e)).font(.tBodySmall).foregroundStyle(C.faint) }
            }
            .frame(width: 64, alignment: .leading)
            RoundedRectangle(cornerRadius: 2).fill(past ? C.line2 : tag(item.color)).frame(width: 3, height: 40)
                .padding(.trailing, 14)
            if !item.icon.isEmpty { IconChip(name: item.icon, color: past ? C.faint : tag(item.color)).padding(.trailing, 12) }
            VStack(alignment: .leading, spacing: 2) {
                Text(item.title).font(.tTitle).foregroundStyle(past ? C.faint : C.text)
                let kind = L(item.kind == .lesson ? "kind_lesson" : item.kind == .routine ? "kind_routine" : "kind_event")
                let placeText = place.map { verified ? "\($0)  [OK]" : "@ \($0)" }
                Text([kind, item.sub, placeText].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: "  /  "))
                    .font(.tBodySmall).foregroundStyle(verified ? C.good : C.dim).lineLimit(1)
            }
            Spacer(minLength: 0)
            if let done { Check(checked: done) { _ in onToggle() }.padding(.leading, 10) }
        }
        .padding(.vertical, 10)
    }
}

struct MoreScreen: View {
    var nav: Nav

    var body: some View {
        let tiles: [(String, String, String)] = [
            ("todos", "checklist", "todos"), ("habits", "scope", "habits"),
            ("focus", "timer", "focus"), ("clock", "stopwatch", "clock"),
            ("homework", "pencil.and.list.clipboard", "homework"), ("exams", "doc.text", "exams"),
            ("grades", "star", "grades"), ("holidays", "beach.umbrella", "holidays"),
            ("sleep", "moon", "sleep"), ("steps", "figure.walk", "steps"),
            ("screentime", "iphone", "screen_time"), ("journal", "drop", "journal"),
            ("places", "mappin.and.ellipse", "places"), ("blocker", "shield", "blocker_title"),
            ("briefing", "sun.max", "briefing"), ("stats", "chart.bar", "stats"),
            ("search", "magnifyingglass", "search"), ("settings", "gearshape", "settings"),
        ]
        Page(L("more"), onBack: { nav.back() }) {
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                ForEach(Array(tiles.enumerated()), id: \.element.0) { i, t in
                    VStack(alignment: .leading) {
                        HStack {
                            Image(systemName: t.1).font(.system(size: 22)).foregroundStyle(Hue.of(t.0))
                            Spacer()
                            if t.0 == "blocker" && Prefs.shared.blocker { Dot(color: C.red, size: 8) }
                        }
                        Spacer()
                        Text(L(t.2).uppercased()).font(.tMonoMedium)
                    }
                    .padding(18)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .aspectRatio(1.35, contentMode: .fit)
                    .background(C.surface, in: RoundedRectangle(cornerRadius: 20))
                    .background(Hue.of(t.0).opacity(0.08), in: RoundedRectangle(cornerRadius: 20))
                    .overlay(RoundedRectangle(cornerRadius: 20).stroke(Hue.of(t.0).opacity(0.22), lineWidth: 1))
                    .press { nav.go(t.0) }
                    .appear(i / 2)
                }
            }
        }
    }
}

/// The day as one dotted line: every agenda block sits on it in its own colour, the past fades,
/// and a red dot marks now.
struct DayStrip: View {
    var agenda: [AgendaItem]
    var now: Int

    var body: some View {
        let timed = agenda.filter { $0.start != nil }
        let lo = min(6 * 60, timed.compactMap(\.start).min() ?? 6 * 60, now)
        let from = lo - lo % 60
        let to = 24 * 60
        VStack(spacing: 6) {
            Canvas { ctx, size in
                let span = CGFloat(to - from)
                func x(_ m: Int) -> CGFloat { min(max(CGFloat(m - from) / span, 0), 1) * size.width }
                let cy = size.height / 2
                var px: CGFloat = 4.5
                while px < size.width {
                    let r: CGFloat = 1.6
                    ctx.fill(Path(ellipseIn: CGRect(x: px - r, y: cy - r, width: r * 2, height: r * 2)),
                             with: .color(px < x(now) ? C.line2 : C.faint.opacity(0.55)))
                    px += 9
                }
                let h: CGFloat = 12
                for it in timed {
                    let s = it.start!, e = it.end ?? (s + 30)
                    let x0 = x(s), x1 = max(x(e), x0 + h)
                    ctx.fill(Path(roundedRect: CGRect(x: x0, y: cy - h / 2, width: x1 - x0, height: h), cornerRadius: h / 2),
                             with: .color(tag(it.color).opacity(e <= now ? 0.35 : 1)))
                }
                let nx = x(now)
                ctx.fill(Path(CGRect(x: nx - 1, y: 0, width: 2, height: size.height)), with: .color(C.red))
                ctx.fill(Path(ellipseIn: CGRect(x: nx - 5, y: cy - 5, width: 10, height: 10)), with: .color(C.red))
                ctx.fill(Path(ellipseIn: CGRect(x: nx - 2, y: cy - 2, width: 4, height: 4)), with: .color(C.bg))
            }
            .frame(height: 34)
            HStack {
                ForEach(0..<4, id: \.self) { i in
                    if i > 0 { Spacer() }
                    Text(fmtTime((from + i * (to - from) / 3) % (24 * 60))).font(.tMono).foregroundStyle(C.faint)
                }
            }
        }
    }
}
