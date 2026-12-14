import CoreMotion
import SwiftUI

// MARK: Blocker

struct BlockerScreen: View {
    var back: () -> Void
    @State private var state: BlockerService.State = .off
    @State private var countdown = -1
    @Environment(\.scenePhase) private var phase
    private var p: Prefs { .shared }

    private func refresh() async { state = await BlockerService.state() }

    var body: some View {
        Page(L("blocker_title"), accent: Hue.blocker, sub: L("blocker_sub"), onBack: back) {
            Card {
                Label(L("status"))
                DotText(text: state == .on ? "ON" : "OFF", dot: 7, color: state == .on ? C.text : C.faint).padding(.vertical, 12)
                if countdown > 0 {
                    Text(L("blocker_wait", countdown)).foregroundStyle(C.dim)
                    Btn(L("keep_on")) { countdown = -1 }.padding(.top, 10)
                } else if state == .off {
                    Btn(L("turn_on")) {
                        Task {
                            do { try await BlockerService.install() } catch { toast(L("failed", error.localizedDescription)) }
                            await refresh()
                        }
                    }
                } else {
                    if state == .installed {
                        Text(L("ios_blocker_ready")).foregroundStyle(C.dim).padding(.bottom, 10)
                    }
                    GhostBtn(L("turn_off")) { countdown = max(p.blockerDelaySec, 1) }
                }
            }
            .appear()
            if state == .installed {
                Card {
                    Text(L("ios_blocker_enable")).font(.tTitle)
                    Text(L("ios_blocker_enable_text")).foregroundStyle(C.dim).padding(.top, 4).padding(.bottom, 12)
                    GhostBtn(L("open_settings")) {
                        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    }
                }
                .padding(.top, 14)
            }
            Text(L("ios_blocker_how")).foregroundStyle(C.dim).padding(.top, 18)
            Stepper2(L("off_delay"), p.blockerDelaySec, 0...600, step: 30, format: { "\($0)s" }) { p.blockerDelaySec = $0 }
            Text(L("blocker_dns_title")).font(.tTitle).padding(.top, 20)
            Text(L("ios_blocker_dns_text")).foregroundStyle(C.dim).padding(.top, 4)
        }
        .task { await refresh() }
        .onChange(of: phase) { _, ph in if ph == .active { Task { await refresh() } } }
        .task(id: countdown) {
            guard countdown >= 0 else { return }
            if countdown == 0 {
                await BlockerService.remove()
                countdown = -1
                await refresh()
                return
            }
            try? await Task.sleep(for: .seconds(1))
            if !Task.isCancelled && countdown > 0 { countdown -= 1 }
        }
    }
}

// MARK: Briefing

/// What you see after the morning alarm: last night, today's plan, what's due.
struct BriefingScreen: View {
    var back: () -> Void
    var nav: Nav

    var body: some View {
        let f = Store.shared.f
        let d = LDate.today()
        let agenda = agendaFor(d, f)
        let night = f.sleep.filter { $0.end > nowMs() - 14 * 3_600_000 }.max { $0.end < $1.end }
        let due = f.homework.filter { !$0.done && $0.due <= d.plus(1).e }
        let exams = f.exams.filter { (0...7).contains(daysUntil(LDate($0.date))) }
        let todos = f.todos.filter { !$0.done && ($0.due ?? .max) <= d.e }
        let hour = Calendar.current.component(.hour, from: Date())
        let hello = (4...10).contains(hour) ? "good_morning" : (11...17).contains(hour) ? "good_afternoon" : "good_evening"
        let now = nowMin()

        Page(L("briefing"), accent: Hue.stats, onBack: back) {
            Label(fmtDate(d).uppercased()).appear()
            Text(L(hello)).font(.tDisplay).padding(.top, 10).appear(1)
            HStack {
                Stat(night.map { fmtDuration(Int(($0.end - $0.start) / 60_000)) } ?? "--", L("slept"))
                Stat("\(agenda.count)", L("on_today"))
                Stat("\(due.count + todos.count)", L("due"))
            }
            .padding(.vertical, 20)
            .appear(2)
            if let e = exams.min(by: { $0.date < $1.date }) {
                let n = daysUntil(LDate(e.date))
                Label(L("next_exam")).padding(.bottom, 8)
                HStack(alignment: .top, spacing: 14) {
                    DotText(text: "\(n)", dot: 5, color: n <= 2 ? C.red : C.text)
                    Text([f.subject(e.subjectId)?.name, e.title.isEmpty ? nil : e.title].compactMap { $0 }.joined(separator: ": "))
                        .font(.tTitle).padding(.top, 6)
                }
                .appear(3)
                .padding(.bottom, 20)
            }
            if !agenda.isEmpty { Label(L("today_plan")).padding(.bottom, 4) }
            ForEach(Array(agenda.prefix(8).enumerated()), id: \.element.id) { i, item in
                AgendaRow(item: item, now: now).appear(i + 4)
            }
            if !due.isEmpty || !todos.isEmpty { Label(L("due")).padding(.top, 18).padding(.bottom, 6) }
            ForEach(due) { h in Text("- " + [f.subject(h.subjectId)?.name, h.title].compactMap { $0 }.joined(separator: ": ")).padding(.vertical, 4) }
            ForEach(todos) { t in Text("- \(t.title)").padding(.vertical, 4) }
            Btn(L("lets_go")) { Prefs.shared.briefingUntil = 0; nav.setTab("today") }.padding(.top, 24)
        }
    }
}

// MARK: Challenge

/// Shown after Stop on an alarm with a challenge. The alarm rings again in a minute until this is solved.
struct ChallengeScreen: View {
    var alarmId: Int64
    @State private var now = Date()

    var body: some View {
        let a = Store.shared.f.alarms.first { $0.id == alarmId }
        let kind = a?.challenge ?? 1
        let difficulty = a?.difficulty ?? 1
        ZStack {
            C.bg.ignoresSafeArea()
            VStack(spacing: 0) {
                Text((a?.label.isEmpty == false ? a!.label : L("alarm")).uppercased()).font(.tLabel).foregroundStyle(C.dim).padding(.top, 40)
                DotText(text: fmtTime(minOfDay(now)), dot: 6).padding(.top, 20)
                Text(L("ios_solve_text")).font(.tBodySmall).foregroundStyle(C.faint).padding(.top, 10)
                Spacer()
                if kind == 2 {
                    ShakeChallenge(difficulty: difficulty, onDone: solved)
                } else {
                    MathChallenge(difficulty: difficulty, onDone: solved)
                }
                Spacer()
            }
            .padding(24)
        }
        .preferredColorScheme(.dark)
        .interactiveDismissDisabled()
        .onReceive(minuteTimer) { _ in now = Date() }
    }

    private func solved() {
        Hx.play(.long)
        Task { await AlarmEngine.challengeSolved() }
    }
}

private struct MathChallenge: View {
    var difficulty: Int
    var onDone: () -> Void
    @State private var solved = 0
    @State private var q = MathChallenge.make(1)
    @State private var input = ""
    @State private var wrong = false

    static func make(_ difficulty: Int) -> (String, Int) {
        switch difficulty {
        case 1:
            let a = Int.random(in: 5..<30), b = Int.random(in: 5..<30)
            return ("\(a) + \(b)", a + b)
        case 2:
            let a = Int.random(in: 11..<40), b = Int.random(in: 3..<10), c = Int.random(in: 10..<60)
            return ("\(a) x \(b) + \(c)", a * b + c)
        default:
            let a = Int.random(in: 13..<50), b = Int.random(in: 11..<30), c = Int.random(in: 50..<300)
            return ("\(a) x \(b) - \(c)", a * b - c)
        }
    }

    var body: some View {
        let total = difficulty + 1
        let keys = [["1", "2", "3"], ["4", "5", "6"], ["7", "8", "9"], ["-", "0", "<"]]
        VStack(spacing: 10) {
            SegBar(progress: Double(solved) / Double(total))
            Text(q.0).font(.tDisplay).padding(.top, 10)
            Text(input.isEmpty ? "?" : input).font(.tHeadline).foregroundStyle(wrong ? C.danger : C.text).padding(.vertical, 12)
            ForEach(keys, id: \.self) { row in
                HStack(spacing: 10) {
                    ForEach(row, id: \.self) { k in
                        Text(k).font(.tHeadlineSmall)
                            .frame(maxWidth: .infinity, minHeight: 56)
                            .background(C.surface2, in: RoundedRectangle(cornerRadius: 18))
                            .press(.tap) {
                                wrong = false
                                switch k {
                                case "<": input = String(input.dropLast())
                                case "-": input = input.hasPrefix("-") ? String(input.dropFirst()) : "-" + input
                                default: input = String((input + k).prefix(6))
                                }
                            }
                    }
                }
            }
            Btn(L("check")) {
                if Int(input) == q.1 {
                    solved += 1
                    if solved >= total { onDone() } else { q = Self.make(difficulty); input = "" }
                } else {
                    wrong = true; input = ""
                }
            }
        }
        .onAppear { q = Self.make(difficulty) }
    }
}

private struct ShakeChallenge: View {
    var difficulty: Int
    var onDone: () -> Void
    @State private var count = 0
    @State private var motion = CMMotionManager()
    @State private var last = Date.distantPast

    private var goal: Int { difficulty == 1 ? 15 : difficulty == 2 ? 30 : 50 }

    var body: some View {
        VStack(spacing: 16) {
            Text(L("shake_it")).font(.tHeadlineSmall)
            Text("\(max(goal - count, 0))").font(.tDisplayLarge).contentTransition(.numericText())
            SegBar(progress: Double(count) / Double(goal))
            if !motion.isAccelerometerAvailable {
                GhostBtn(L("no_sensor_fallback")) { bump() }.padding(.top, 8)
            }
        }
        .onAppear {
            guard motion.isAccelerometerAvailable else { return }
            motion.accelerometerUpdateInterval = 1.0 / 50
            motion.startAccelerometerUpdates(to: .main) { data, _ in
                guard let a = data?.acceleration else { return }
                let g = (a.x * a.x + a.y * a.y + a.z * a.z).squareRoot()
                if g > 2.2 && Date().timeIntervalSince(last) > 0.25 { last = Date(); bump() }
            }
        }
        .onDisappear { motion.stopAccelerometerUpdates() }
    }

    private func bump() {
        guard count < goal else { return }
        withAnimation { count += 1 }
        Hx.play(.tick)
        if count >= goal { motion.stopAccelerometerUpdates(); onDone() }
    }
}
