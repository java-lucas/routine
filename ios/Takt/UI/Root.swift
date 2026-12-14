import SwiftUI

/// Simple back stack. The first entry is always one of the bottom tabs.
@Observable
final class Nav {
    static let shared = Nav()
    var stack: [String] = ["today"]
    /// +1 when going deeper, -1 when going back, for the slide direction.
    var direction = 1

    var current: String { stack.last ?? "today" }
    var tab: String { stack.first ?? "today" }

    func go(_ route: String) {
        guard current != route else { return }
        direction = 1
        withAnimation(.easeOut(duration: 0.3)) { stack.append(route) }
    }

    @discardableResult
    func back() -> Bool {
        guard stack.count > 1 else { return false }
        direction = -1
        withAnimation(.easeOut(duration: 0.3)) { _ = stack.removeLast() }
        return true
    }

    func setTab(_ t: String) {
        direction = 0
        withAnimation(.easeOut(duration: 0.2)) { stack = [t] }
    }

    /// Deep links from notifications, widgets and controls. Same routes as MainActivity.handle().
    func open(_ t: String) {
        switch t {
        case "event": setTab("calendar")
        case "routine": setTab("week")
        case "lesson": setTab("school")
        case "homework": setTab("school"); go("homework")
        case "exam": setTab("school"); go("exams")
        case "todo": setTab("today"); go("todos")
        case "bedtime": setTab("today"); go("sleep")
        case "steps", "screentime", "blocker", "places", "journal", "briefing", "focus", "habits", "sleep", "clock", "todos", "stats":
            setTab("today"); go(t)
        case "exams", "grades": setTab("school"); go(t)
        case "nap": setTab("alarms")
        default: if Tabs.contains(t) { setTab(t) }
        }
    }
}

let Tabs = ["today", "week", "calendar", "school", "alarms"]

struct Root: View {
    @State private var nav = Nav.shared
    @State private var toaster = Toaster.shared
    @State private var prefs = Prefs.shared

    var body: some View {
        let route = nav.current
        let isTab = Tabs.contains(route)
        ZStack(alignment: .bottom) {
            C.bg.ignoresSafeArea()
            screen(route)
                .id(route + prefs.lang)
                .environment(\.barInset, isTab ? 76 : 0)
                .transition(transition)
                .gesture(backSwipe, including: isTab ? .none : .all)
            if isTab {
                BottomBar(nav: nav).transition(.move(edge: .bottom).combined(with: .opacity))
            }
            if let t = toaster.text {
                Text(t).font(.tBodySmall).foregroundStyle(C.bg)
                    .padding(.horizontal, 18).padding(.vertical, 12)
                    .background(C.text, in: Capsule())
                    .padding(.bottom, isTab ? 96 : 30)
                    .transition(.opacity.combined(with: .move(edge: .bottom)))
            }
        }
        .animation(.easeOut(duration: 0.25), value: toaster.text)
        .fullScreenCover(isPresented: Binding(get: { prefs.challengeAlarm != 0 }, set: { _ in })) {
            ChallengeScreen(alarmId: prefs.challengeAlarm)
        }
        .preferredColorScheme(.dark)
        .environment(\.locale, L10n.locale)
    }

    private var transition: AnyTransition {
        switch nav.direction {
        case 1: return .asymmetric(insertion: .move(edge: .trailing).combined(with: .opacity), removal: .opacity)
        case -1: return .asymmetric(insertion: .opacity, removal: .move(edge: .trailing).combined(with: .opacity))
        default: return .opacity
        }
    }

    /// Swipe right from the left edge to go back, like a navigation stack.
    private var backSwipe: some Gesture {
        DragGesture(minimumDistance: 20)
            .onEnded { v in
                if v.startLocation.x < 40 && v.translation.width > 90 && abs(v.translation.height) < 80 { nav.back() }
            }
    }

    @ViewBuilder
    private func screen(_ route: String) -> some View {
        let back: () -> Void = { nav.back() }
        switch route {
        case "today": TodayScreen(nav: nav)
        case "week": WeekScreen()
        case "calendar": CalendarScreen()
        case "school": SchoolScreen(nav: nav)
        case "alarms": AlarmsScreen()
        case "more": MoreScreen(nav: nav)
        case "todos": TodosScreen(back: back)
        case "homework": HomeworkScreen(back: back)
        case "exams": ExamsScreen(back: back)
        case "grades": GradesScreen(back: back)
        case "habits": HabitsScreen(back: back)
        case "focus": FocusScreen(back: back)
        case "clock": ClockScreen(back: back)
        case "sleep": SleepScreen(back: back)
        case "stats": StatsScreen(back: back)
        case "search": SearchScreen(back: back, nav: nav)
        case "settings": SettingsScreen(back: back)
        case "holidays": HolidaysScreen(back: back)
        case "subjects": SubjectsScreen(back: back)
        case "periods": PeriodsScreen(back: back)
        case "steps": StepsScreen(back: back)
        case "screentime": ScreenTimeScreen(back: back)
        case "journal": JournalScreen(back: back)
        case "blocker": BlockerScreen(back: back)
        case "places": PlacesScreen(back: back)
        case "briefing": BriefingScreen(back: back, nav: nav)
        default: TodayScreen(nav: nav)
        }
    }
}

private struct BottomBar: View {
    var nav: Nav

    var body: some View {
        let items: [(String, String, String)] = [
            ("today", "sun.max", "tab_today"), ("week", "square.grid.3x1.below.line.grid.1x2", "tab_week"),
            ("calendar", "calendar", "tab_calendar"), ("school", "graduationcap", "tab_school"),
            ("alarms", "alarm", "tab_alarms"),
        ]
        VStack(spacing: 0) {
            Divider()
            HStack {
                ForEach(items, id: \.0) { item in
                    let sel = nav.tab == item.0
                    VStack(spacing: 4) {
                        Image(systemName: item.1).font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(sel ? C.bg : C.dim)
                            .frame(width: 56, height: 30)
                            .background(sel ? C.text : C.bg, in: Capsule())
                        Text(L(item.2)).font(.tMono).foregroundStyle(sel ? C.text : C.dim).lineLimit(1)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .press(.tick) { nav.setTab(item.0) }
                }
            }
            .padding(.horizontal, 8).padding(.top, 8)
        }
        .background(C.bg.ignoresSafeArea(edges: .bottom))
    }
}
