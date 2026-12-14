import SwiftUI

private let FROM = 6 * 60
private let TO = 24 * 60

struct CalendarScreen: View {
    @State private var mode = 0
    @State private var selected = LDate.today()
    @State private var month = LDate.today().firstOfMonth
    @State private var editing: Event?
    @State private var now = nowMin()
    private var store: Store { .shared }

    var body: some View {
        let f = store.f
        let headline: String = {
            switch mode {
            case 0: return "\(monthLong(month.month)) \(month.year)"
            case 1: let m = selected.monday; let s = m.plus(6); return "\(m.day). - \(s.day). \(monthLong(s.month))"
            default: return fmtDate(selected)
            }
        }()

        Page(L("tab_calendar"), accent: Hue.calendar, onAdd: { editing = Event(date: selected.e, start: 9 * 60, end: 10 * 60) }, actions: {
            IconBtn("calendar.badge.clock", L("today")) { selected = .today(); month = LDate.today().firstOfMonth }
        }) {
            PillRow([L("month"), L("week"), L("day")], mode) { mode = $0 }
            HStack {
                Text(headline).font(.tHeadlineSmall)
                Spacer()
                IconBtn("chevron.left", size: 40) { shift(-1) }
                IconBtn("chevron.right", size: 40) { shift(1) }
            }
            .padding(.vertical, 16)

            Group {
                switch mode {
                case 0:
                    MonthGrid(month: month, selected: selected, onSelect: { selected = $0 }) { d in
                        (Events.on(d, f.events).count + (f.exams.contains { $0.date == d.e } ? 1 : 0), School.holidayOn(d, f.holidays) != nil)
                    }
                case 1:
                    WeekGrid(monday: selected.monday, agenda: { agendaFor($0, f) }, now: now) { selected = $0; mode = 2 }
                default:
                    DayTimeline(items: agendaFor(selected, f), isToday: selected == .today(), now: now) { item in
                        if item.kind == .event { editing = f.events.first { $0.id == item.itemId } }
                    }
                }
            }
            .id("\(mode)-\(month.e)-\(mode == 0 ? 0 : mode == 1 ? selected.monday.e : selected.e)")
            .transition(.opacity.combined(with: .move(edge: .trailing)))
            .gesture(DragGesture(minimumDistance: 30).onEnded { v in
                if abs(v.translation.width) > 120 && abs(v.translation.height) < 80 { shift(v.translation.width > 0 ? -1 : 1) }
            })

            if mode == 0 {
                Label(fmtDate(selected)).padding(.top, 18).padding(.bottom, 4)
                let list = agendaFor(selected, f)
                if list.isEmpty { Text(L("nothing_planned")).foregroundStyle(C.faint).padding(.vertical, 12) }
                ForEach(list) { a in
                    AgendaRow(item: a, now: selected == .today() ? now : -1)
                        .tap { if a.kind == .event { editing = f.events.first { $0.id == a.itemId } } }
                }
                ForEach(f.exams.filter { $0.date == selected.e }) { e in
                    Text(L("exam") + ": " + (f.subject(e.subjectId)?.name ?? e.title)).font(.tTitle).padding(.vertical, 10)
                }
            }
        }
        .onReceive(minuteTimer) { _ in now = nowMin() }
        .sheet(item: $editing) { EventEditor(initial: $0) }
    }

    private func shift(_ dir: Int) {
        withAnimation(.easeOut(duration: 0.25)) {
            switch mode {
            case 0: month = month.plusMonths(dir)
            case 1: selected = selected.plus(7 * dir)
            default: selected = selected.plus(dir)
            }
            if mode != 0 { month = selected.firstOfMonth }
        }
    }
}

private struct MonthGrid: View {
    var month: LDate
    var selected: LDate
    var onSelect: (LDate) -> Void
    var info: (LDate) -> (Int, Bool)

    var body: some View {
        let first = month.firstOfMonth
        let start = first.monday
        let weeks = ((first.dow - 1) + first.lengthOfMonth + 6) / 7
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                ForEach(1...7, id: \.self) { d in
                    Text(String(dayShort(d).prefix(2))).font(.tMono).foregroundStyle(C.faint).frame(maxWidth: .infinity).padding(.bottom, 8)
                }
            }
            ForEach(0..<weeks, id: \.self) { w in
                HStack(spacing: 0) {
                    ForEach(0..<7, id: \.self) { i in
                        let d = start.plus(w * 7 + i)
                        let inMonth = d.month == first.month
                        let isSel = d == selected
                        let isToday = d == .today()
                        let inf = info(d)
                        let count = inf.0, holiday = inf.1
                        VStack(spacing: 3) {
                            Text("\(d.day)").font(.system(size: 16, weight: .semibold))
                                .foregroundStyle(isSel ? C.bg : inMonth ? C.text : C.faint)
                            HStack(spacing: 3) {
                                ForEach(0..<min(count, 3), id: \.self) { _ in Circle().fill(isSel ? C.bg : C.text).frame(width: 4, height: 4) }
                            }
                            .frame(height: 5)
                        }
                        .frame(maxWidth: .infinity)
                        .aspectRatio(0.9, contentMode: .fit)
                        .background(isSel ? C.text : holiday ? C.surface2 : C.bg, in: RoundedRectangle(cornerRadius: 14))
                        .overlay(RoundedRectangle(cornerRadius: 14).stroke(isToday && !isSel ? C.text : .clear, lineWidth: 1))
                        .padding(2)
                        .press(.tick) { onSelect(d) }
                    }
                }
            }
        }
    }
}

private struct WeekGrid: View {
    var monday: LDate
    var agenda: (LDate) -> [AgendaItem]
    var now: Int
    var onDay: (LDate) -> Void
    private let hourH: CGFloat = 34

    var body: some View {
        let hours = (TO - FROM) / 60
        let total = hourH * CGFloat(hours)
        HStack(alignment: .top, spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(stride(from: 0, to: hours, by: 2)), id: \.self) { h in
                    Text(String(format: "%02d", FROM / 60 + h)).font(.system(size: 10)).foregroundStyle(C.faint)
                        .frame(height: hourH * 2, alignment: .top)
                }
            }
            .frame(width: 30)
            .padding(.top, 30)
            ForEach(0..<7, id: \.self) { i in
                let d = monday.plus(i)
                VStack(spacing: 0) {
                    Text("\(String(dayShort(d.dow).prefix(2))) \(d.day)").font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(d == .today() ? C.text : C.dim).frame(height: 30)
                    ZStack(alignment: .top) {
                        RoundedRectangle(cornerRadius: 8).fill(d == .today() ? C.surface2 : C.surface)
                        ForEach(agenda(d).filter { $0.start != nil }) { a in
                            let s = min(max(a.start! - FROM, 0), TO - FROM)
                            let e = min(max((a.end ?? a.start! + 60) - FROM, 0), TO - FROM)
                            if e > s {
                                Text(a.title).font(.system(size: 9)).foregroundStyle(C.bg).lineLimit(3)
                                    .padding(2)
                                    .frame(maxWidth: .infinity, alignment: .topLeading)
                                    .frame(height: total * CGFloat(e - s) / CGFloat(TO - FROM), alignment: .top)
                                    .background(tag(a.color).opacity(0.85), in: RoundedRectangle(cornerRadius: 4))
                                    .padding(1)
                                    .offset(y: total * CGFloat(s) / CGFloat(TO - FROM))
                                    .frame(maxHeight: .infinity, alignment: .top)
                            }
                        }
                        if d == .today() && now >= FROM && now < TO {
                            Rectangle().fill(C.text).frame(height: 2)
                                .offset(y: total * CGFloat(now - FROM) / CGFloat(TO - FROM))
                                .frame(maxHeight: .infinity, alignment: .top)
                        }
                    }
                    .frame(height: total)
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                    .padding(.horizontal, 1)
                }
                .frame(maxWidth: .infinity)
                .tap { onDay(d) }
            }
        }
    }
}

private struct DayTimeline: View {
    var items: [AgendaItem]
    var isToday: Bool
    var now: Int
    var onTap: (AgendaItem) -> Void
    private let hourH: CGFloat = 64

    var body: some View {
        let hours = (TO - FROM) / 60
        VStack(alignment: .leading, spacing: 6) {
            ForEach(items.filter { $0.start == nil }) { a in
                HStack {
                    Text(L("all_day")).foregroundStyle(C.dim).frame(width: 80, alignment: .leading)
                    Text(a.title).font(.tTitle)
                    Spacer()
                }
                .padding(12)
                .background(C.surface, in: RoundedRectangle(cornerRadius: 12))
                .tap { onTap(a) }
            }
            ZStack(alignment: .topLeading) {
                ForEach(0..<hours, id: \.self) { h in
                    HStack(alignment: .top, spacing: 0) {
                        Text(String(format: "%02d:00", FROM / 60 + h)).font(.system(size: 11)).foregroundStyle(C.faint).frame(width: 52, alignment: .leading)
                        Rectangle().fill(C.line).frame(height: 1).padding(.top, 7)
                    }
                    .offset(y: hourH * CGFloat(h))
                }
                ForEach(items.filter { $0.start != nil }) { a in
                    let s = min(max(a.start! - FROM, 0), TO - FROM)
                    let e = min(max((a.end ?? a.start! + 60) - FROM, 0), TO - FROM)
                    if e > s {
                        HStack(spacing: 0) {
                            Rectangle().fill(tag(a.color)).frame(width: 4)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(a.title).font(.tTitle).lineLimit(1)
                                Text("\(fmtTime(a.start!)) - \(fmtTime(a.end ?? a.start! + 60))" + (a.sub.isEmpty ? "" : "  /  \(a.sub)"))
                                    .font(.system(size: 12)).foregroundStyle(C.dim).lineLimit(1)
                            }
                            .padding(.horizontal, 10).padding(.vertical, 6)
                            Spacer(minLength: 0)
                        }
                        .frame(height: max(hourH * CGFloat(e - s) / 60 - 2, 22), alignment: .top)
                        .background(C.surface2)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .padding(.leading, 56)
                        .offset(y: hourH * CGFloat(s) / 60 + 7)
                        .tap { onTap(a) }
                    }
                }
                if isToday && now >= FROM && now < TO {
                    HStack(spacing: 0) {
                        Spacer().frame(width: 46)
                        Circle().fill(C.text).frame(width: 8, height: 8)
                        Rectangle().fill(C.text).frame(height: 2)
                    }
                    .offset(y: hourH * CGFloat(now - FROM) / 60 + 4)
                }
            }
            .frame(height: hourH * CGFloat(hours), alignment: .topLeading)
        }
    }
}

struct EventEditor: View {
    var initial: Event
    @State private var e: Event
    @Environment(\.dismiss) private var dismiss

    init(initial: Event) {
        self.initial = initial
        _e = State(initialValue: initial)
    }

    var body: some View {
        let reminders = [-1, 0, 5, 15, 30, 60, 1440]
        let remLabels = reminders.map { r -> String in
            switch r {
            case -1: return L("none")
            case 0: return L("at_start")
            case 1440: return L("one_day")
            default: return L("n_min", r)
            }
        }
        SheetBody(title: L(initial.id == 0 ? "new_event" : "edit_event")) {
            Field(L("title"), $e.title)
            Field(L("location"), $e.location)
            DateField(L("date"), e.date) { if let v = $0 { e.date = v } }
            SettingRow(L("all_day"), nil, e.start == nil) { allDay in
                if allDay { e.start = nil; e.end = nil } else { e.start = 9 * 60; e.end = 10 * 60 }
            }
            if let s = e.start {
                TimeField(L("start"), s) { if let v = $0 { e.start = v; e.end = max(e.end ?? 0, v + 15) } }
                TimeField(L("end"), e.end) { if let v = $0 { e.end = v } }
            }
            Label(L("repeat"))
            PillRow([L("never"), L("daily"), L("weekly"), L("monthly"), L("yearly")], e.repeat) { e.repeat = $0 }
            Label(L("reminder"))
            PillRow(remLabels, max(reminders.firstIndex(of: e.remindMin) ?? 0, 0)) { e.remindMin = reminders[$0] }
            Label(L("color"))
            ColorPicker2(selected: e.color) { e.color = $0 }
            Label(L("icon"))
            IconPicker(selected: e.icon) { e.icon = $0 }
            Field(L("note"), $e.note, multiline: true)
            SheetActions(
                saveEnabled: !e.title.trimmingCharacters(in: .whitespaces).isEmpty,
                onSave: { let v = e; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { $0.events.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}
