import SwiftUI

private struct Cell: Identifiable { var day: Int; var period: Int; var id: String { "\(day)-\(period)" } }

struct SchoolScreen: View {
    var nav: Nav
    @State private var viewWeek = max(School.weekType(.today()), 1)
    @State private var cell: Cell?
    @State private var now = nowMin()
    private var store: Store { .shared }
    private var prefs: Prefs { .shared }

    var body: some View {
        let f = store.f
        let thisWeek = School.weekType(.today())
        let showSat = f.lessons.contains { $0.day == 6 }
        let dayCount = showSat ? 6 : 5
        let todayDow = LDate.today().dow
        let openHw = f.homework.filter { !$0.done }.count

        Page(L("timetable"), accent: Hue.school, sub: prefs.abWeeks ? L("this_week_is", thisWeek == 1 ? "A" : "B") : nil) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    QuickLink(L("subjects"), "book") { nav.go("subjects") }
                    QuickLink(L("homework") + (openHw > 0 ? " \(openHw)" : ""), "pencil.and.list.clipboard") { nav.go("homework") }
                    QuickLink(L("exams"), "doc.text") { nav.go("exams") }
                    QuickLink(L("grades"), "star") { nav.go("grades") }
                    QuickLink(L("periods"), "clock") { nav.go("periods") }
                    QuickLink(L("holidays"), "beach.umbrella") { nav.go("holidays") }
                }
            }
            .padding(.bottom, 16)

            if prefs.abWeeks {
                PillRow([L("week_a"), L("week_b")], viewWeek - 1) { viewWeek = $0 + 1 }.padding(.bottom, 14)
            }
            if f.subjects.isEmpty {
                Card(onTap: { nav.go("subjects") }) {
                    Text(L("add_subjects_first")).font(.tTitle)
                    Text(L("add_subjects_hint")).foregroundStyle(C.dim)
                }
                .padding(.bottom, 14)
            }

            HStack(spacing: 0) {
                Spacer().frame(width: 44)
                ForEach(1...dayCount, id: \.self) { d in
                    Text(String(dayShort(d).prefix(2))).font(.tLabel).foregroundStyle(todayDow == d ? C.text : C.dim).frame(maxWidth: .infinity)
                }
            }
            .padding(.bottom, 6)

            ForEach(f.periods) { p in
                let active = todayDow <= dayCount && now >= p.start && now < p.end
                HStack(spacing: 0) {
                    VStack(alignment: .leading) {
                        Text("\(p.number)").font(.tTitle).foregroundStyle(active ? C.text : C.dim)
                        Text(fmtTime(p.start)).font(.system(size: 10)).foregroundStyle(C.faint)
                    }
                    .frame(width: 44, alignment: .leading)
                    ForEach(1...dayCount, id: \.self) { d in
                        let l = f.lessons.first { $0.day == d && $0.period == p.number && ($0.week == 0 || !prefs.abWeeks || $0.week == viewWeek) }
                        let sb = l.flatMap { f.subject($0.subjectId) }
                        let isNow = active && todayDow == d
                        VStack(spacing: 1) {
                            if let sb {
                                Text(sb.short.isEmpty ? String(sb.name.prefix(3)) : sb.short).font(.tTitle).lineLimit(1)
                                    .foregroundStyle(isNow ? C.bg : C.text)
                                let room = (l?.room.isEmpty ?? true) ? sb.room : l!.room
                                if !room.isEmpty { Text(room).font(.system(size: 10)).foregroundStyle(isNow ? C.bg : C.dim).lineLimit(1) }
                            }
                        }
                        .frame(maxWidth: .infinity, minHeight: 54)
                        .background(sb.map { tag($0.color).opacity(isNow ? 1 : 0.18) } ?? C.surface, in: RoundedRectangle(cornerRadius: 12))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(isNow ? C.text : .clear, lineWidth: 1.5))
                        .padding(2)
                        .press(.tick) { cell = Cell(day: d, period: p.number) }
                    }
                }
                .frame(height: 64)
            }
            if let hol = School.holidayOn(.today(), f.holidays) {
                Text(L("holiday_today", hol.name)).foregroundStyle(C.dim).padding(.top, 14)
            }
        }
        .onReceive(minuteTimer) { _ in now = nowMin() }
        .sheet(item: $cell) { c in
            LessonEditor(day: c.day, period: c.period, viewWeek: viewWeek,
                         existing: store.f.lessons.filter { $0.day == c.day && $0.period == c.period })
        }
    }
}

private struct QuickLink: View {
    var text: String
    var icon: String
    var action: () -> Void
    init(_ text: String, _ icon: String, action: @escaping () -> Void) { self.text = text; self.icon = icon; self.action = action }

    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: icon)
            Text(text).font(.tLabel)
        }
        .padding(.horizontal, 14)
        .frame(height: 40)
        .overlay(Capsule().stroke(C.line2, lineWidth: 1))
        .press { action() }
    }
}

private struct LessonEditor: View {
    var day: Int
    var period: Int
    var viewWeek: Int
    var existing: [Lesson]
    @State private var subjectId: Int64?
    @State private var room: String
    @State private var week: Int
    @Environment(\.dismiss) private var dismiss
    private let cur: Lesson?

    init(day: Int, period: Int, viewWeek: Int, existing: [Lesson]) {
        self.day = day; self.period = period; self.viewWeek = viewWeek; self.existing = existing
        let c = existing.first { $0.week == 0 || !Prefs.shared.abWeeks || $0.week == viewWeek }
        cur = c
        _subjectId = State(initialValue: c?.subjectId)
        _room = State(initialValue: c?.room ?? "")
        _week = State(initialValue: c?.week ?? 0)
    }

    var body: some View {
        let subjects = Store.shared.f.subjects.sorted { $0.name < $1.name }
        SheetBody(title: "\(dayShort(day)), \(L("period_n", period))") {
            if subjects.isEmpty { Empty(L("add_subjects_first"), icon: "graduationcap", accent: Hue.school) }
            Label(L("subject"))
            Flow(spacing: 8) {
                ForEach(subjects) { sb in Pill(sb.name, subjectId == sb.id) { subjectId = sb.id } }
            }
            Field(L("room_optional"), $room)
            if Prefs.shared.abWeeks {
                Label(L("which_weeks"))
                PillRow([L("every_week"), L("week_a"), L("week_b")], week) { week = $0 }
            }
            SheetActions(
                saveEnabled: subjectId != nil,
                onSave: {
                    guard let sid = subjectId else { return }
                    var l = cur ?? Lesson(day: day, period: period)
                    l.subjectId = sid; l.room = room; l.week = Prefs.shared.abWeeks ? week : 0
                    let ex = existing, v = l
                    Store.shared.save { f in
                        // Every-week lessons replace any A/B lesson in the same slot.
                        let drop = v.week == 0 ? ex.filter { $0.id != v.id } : ex.filter { $0.id != v.id && ($0.week == v.week || $0.week == 0) }
                        let ids = Set(drop.map(\.id))
                        f.lessons.removeAll { ids.contains($0.id) }
                        f.upsert(v)
                    }
                    dismiss()
                },
                onDelete: cur == nil ? nil : {
                    let cid = cur?.id ?? 0
                    Store.shared.save { $0.lessons.removeAll { $0.id == cid } }
                    dismiss()
                }
            )
        }
    }
}

struct SubjectsScreen: View {
    var back: () -> Void
    @State private var editing: Subject?

    var body: some View {
        let subjects = Store.shared.f.subjects.sorted { $0.name < $1.name }
        Page(L("subjects"), accent: Hue.school, onBack: back, onAdd: { editing = Subject(color: subjects.count % 8 + 1) }) {
            if subjects.isEmpty { Empty(L("no_subjects"), icon: "graduationcap", accent: Hue.school) }
            ForEach(subjects) { s in
                ListRow(s.name, [s.teacher, s.room].filter { !$0.isEmpty }.joined(separator: "  /  "), color: tag(s.color), onTap: { editing = s })
            }
        }
        .sheet(item: $editing) { SubjectEditor(initial: $0) }
    }
}

private struct SubjectEditor: View {
    var initial: Subject
    @State private var s: Subject
    @Environment(\.dismiss) private var dismiss

    init(initial: Subject) { self.initial = initial; _s = State(initialValue: initial) }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_subject" : "edit_subject")) {
            Field(L("name"), $s.name)
            Field(L("short_name"), Binding(get: { s.short }, set: { s.short = String($0.prefix(4)) }))
            Field(L("teacher"), $s.teacher)
            Field(L("room"), $s.room)
            Label(L("color"))
            ColorPicker2(selected: s.color) { s.color = $0 }
            SheetActions(
                saveEnabled: !s.name.trimmingCharacters(in: .whitespaces).isEmpty,
                onSave: { let v = s; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { f in f.lessons.removeAll { $0.subjectId == id }; f.subjects.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}

struct PeriodsScreen: View {
    var back: () -> Void

    var body: some View {
        let periods = Store.shared.f.periods
        Page(L("periods"), accent: Hue.school, sub: L("periods_sub"), onBack: back, onAdd: {
            let last = periods.last
            let start = (last?.end ?? (8 * 60 - 5)) + 5
            Store.shared.save { $0.upsert(PeriodTime((last?.number ?? 0) + 1, start, start + 45)) }
        }) {
            ForEach(periods) { p in
                Card {
                    HStack {
                        Text(L("period_n", p.number)).font(.tTitle)
                        Spacer()
                        if p.number == periods.last?.number {
                            GhostBtn(L("remove")) { Store.shared.save { $0.periods.removeAll { $0.number == p.number } } }
                        }
                    }
                    VStack(spacing: 10) {
                        TimeField(L("start"), p.start) { v in if let v { Store.shared.save { var n = p; n.start = v; $0.upsert(n) } } }
                        TimeField(L("end"), p.end) { v in if let v { Store.shared.save { var n = p; n.end = v; $0.upsert(n) } } }
                    }
                    .padding(.top, 10)
                }
                .padding(.bottom, 10)
            }
        }
    }
}

struct HolidaysScreen: View {
    var back: () -> Void
    @State private var editing: Holiday?

    var body: some View {
        let holidays = Store.shared.f.holidays.sorted { $0.start < $1.start }
        let today = LDate.today()
        Page(L("holidays"), accent: Hue.school, sub: L("holidays_sub"), onBack: back, onAdd: { editing = Holiday(start: today.e, end: today.plus(6).e) }) {
            if holidays.isEmpty { Empty(L("no_holidays"), icon: "beach.umbrella", accent: Hue.school) }
            ForEach(holidays) { h in
                let n = daysUntil(LDate(h.start))
                ListRow(h.name, "\(fmtDate(LDate(h.start))) - \(fmtDate(LDate(h.end)))", strike: h.end < today.e, onTap: { editing = h }, trail: {
                    if n > 0 { Text(LP("in_days", n)).foregroundStyle(C.dim) }
                })
            }
        }
        .sheet(item: $editing) { HolidayEditor(initial: $0) }
    }
}

private struct HolidayEditor: View {
    var initial: Holiday
    @State private var h: Holiday
    @Environment(\.dismiss) private var dismiss

    init(initial: Holiday) { self.initial = initial; _h = State(initialValue: initial) }

    var body: some View {
        SheetBody(title: L("holidays")) {
            Field(L("name"), $h.name)
            DateField(L("from"), h.start) { if let v = $0 { h.start = v; h.end = max(h.end, v) } }
            DateField(L("until"), h.end) { if let v = $0 { h.end = v } }
            SheetActions(
                saveEnabled: !h.name.isEmpty && h.end >= h.start,
                onSave: { let v = h; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { $0.holidays.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}

private struct SubjectPicker: View {
    var selected: Int64?
    var onSelect: (Int64?) -> Void

    var body: some View {
        let subjects = Store.shared.f.subjects.sorted { $0.name < $1.name }
        if !subjects.isEmpty {
            Label(L("subject"))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(subjects) { s in Pill(s.name, selected == s.id) { onSelect(selected == s.id ? nil : s.id) } }
                }
            }
        }
    }
}

struct HomeworkScreen: View {
    var back: () -> Void
    @State private var editing: Homework?
    @State private var showDone = false

    var body: some View {
        let f = Store.shared.f
        let all = f.homework.sorted { ($0.done ? 1 : 0, $0.due) < ($1.done ? 1 : 0, $1.due) }
        let open = all.filter { !$0.done }
        let done = all.filter(\.done)
        func name(_ h: Homework) -> String { [f.subject(h.subjectId)?.name, h.title.isEmpty ? nil : h.title].compactMap { $0 }.joined(separator: ": ") }

        Page(L("homework"), accent: Hue.school, onBack: back, onAdd: { editing = Homework(due: LDate.today().plus(1).e) }) {
            if open.isEmpty { Empty(L("no_homework"), icon: "square.and.pencil", accent: Hue.school) }
            ForEach(open) { h in
                let n = daysUntil(LDate(h.due))
                let when = n < 0 ? L("overdue") : n == 0 ? L("today") : n == 1 ? L("tomorrow") : fmtDate(LDate(h.due))
                ListRow(name(h), when + (h.note.isEmpty ? "" : "  /  \(h.note)"), onTap: { editing = h }, lead: {
                    Check(checked: false) { _ in Store.shared.save { var x = h; x.done = true; x.doneAt = nowMs(); $0.upsert(x) } }
                })
            }
            if !done.isEmpty {
                GhostBtn(showDone ? L("hide_done") : L("show_done_n", done.count)) { showDone.toggle() }.padding(.top, 16)
            }
            if showDone {
                ForEach(done) { h in
                    ListRow(name(h), fmtDate(LDate(h.due)), strike: true, onTap: { editing = h }, lead: {
                        Check(checked: true) { _ in Store.shared.save { var x = h; x.done = false; x.doneAt = nil; $0.upsert(x) } }
                    })
                }
            }
        }
        .sheet(item: $editing) { HomeworkEditor(initial: $0) }
    }
}

private struct HomeworkEditor: View {
    var initial: Homework
    @State private var h: Homework
    @Environment(\.dismiss) private var dismiss

    init(initial: Homework) { self.initial = initial; _h = State(initialValue: initial) }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_homework" : "homework")) {
            SubjectPicker(selected: h.subjectId) { h.subjectId = $0 }
            Field(L("task"), $h.title)
            Field(L("note"), $h.note, multiline: true)
            DateField(L("due_date"), h.due) { if let v = $0 { h.due = v } }
            SheetActions(
                saveEnabled: !h.title.isEmpty || h.subjectId != nil,
                onSave: { let v = h; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { $0.homework.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}

struct ExamsScreen: View {
    var back: () -> Void
    @State private var editing: Exam?

    var body: some View {
        let f = Store.shared.f
        let today = LDate.today().e
        let exams = f.exams.sorted { $0.date < $1.date }
        let upcoming = exams.filter { $0.date >= today }
        let past = Array(exams.filter { $0.date < today }.reversed())
        func name(_ e: Exam) -> String { [f.subject(e.subjectId)?.name, e.title.isEmpty ? nil : e.title].compactMap { $0 }.joined(separator: ": ") }

        Page(L("exams"), accent: Hue.exam, onBack: back, onAdd: { editing = Exam(date: LDate.today().plus(7).e) }) {
            if exams.isEmpty { Empty(L("no_exams"), icon: "doc.text", accent: Hue.exam) }
            ForEach(upcoming) { e in
                let n = daysUntil(LDate(e.date))
                Card(onTap: { editing = e }) {
                    HStack {
                        VStack(alignment: .leading) {
                            Text(name(e)).font(.tTitle)
                            Text(fmtDate(LDate(e.date)) + (e.time.map { "  " + fmtTime($0) } ?? "")).foregroundStyle(C.dim)
                        }
                        Spacer()
                        VStack(alignment: .trailing) {
                            Text(n == 0 ? L("today") : "\(n)").font(.tHeadline)
                            if n > 0 { Text(LP("days", n)).font(.tBodySmall).foregroundStyle(C.dim) }
                        }
                    }
                }
                .padding(.bottom, 10)
            }
            if !past.isEmpty { Label(L("past")).padding(.top, 16) }
            ForEach(past) { e in ListRow(name(e), fmtDate(LDate(e.date)), strike: true, onTap: { editing = e }) }
        }
        .sheet(item: $editing) { ExamEditor(initial: $0) }
    }
}

private struct ExamEditor: View {
    var initial: Exam
    @State private var e: Exam
    @Environment(\.dismiss) private var dismiss

    init(initial: Exam) { self.initial = initial; _e = State(initialValue: initial) }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_exam" : "exam")) {
            SubjectPicker(selected: e.subjectId) { e.subjectId = $0 }
            Field(L("topic"), $e.title)
            DateField(L("date"), e.date) { if let v = $0 { e.date = v } }
            TimeField(L("time"), e.time, clearable: true) { e.time = $0 }
            Field(L("note"), $e.note, multiline: true)
            SheetActions(
                saveEnabled: !e.title.isEmpty || e.subjectId != nil,
                onSave: { let v = e; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { $0.exams.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}

struct GradesScreen: View {
    var back: () -> Void
    @State private var editing: Grade?
    @State private var openSubject: Int64?
    private var prefs: Prefs { .shared }

    var body: some View {
        let f = Store.shared.f
        let subjects = f.subjects.sorted { $0.name < $1.name }
        let grades = f.grades.sorted { $0.date > $1.date }
        let points = prefs.gradeSystem == 1
        let perSubject = subjects.compactMap { sb in School.average(grades.filter { $0.subjectId == sb.id }) }
        let overall = perSubject.isEmpty ? nil : perSubject.reduce(0, +) / Double(perSubject.count)

        Page(L("grades"), accent: Hue.grade, onBack: back, onAdd: subjects.isEmpty ? nil : {
            editing = Grade(subjectId: openSubject ?? subjects[0].id, value: points ? 10 : 2, date: LDate.today().e)
        }) {
            PillRow([L("grades_1_6"), L("points_0_15")], prefs.gradeSystem) { prefs.gradeSystem = $0 }
            Card {
                HStack {
                    Stat(overall.map { String(format: "%.2f", $0) } ?? "-", L("average"))
                    Stat("\(grades.count)", L("grades_count"))
                }
            }
            .padding(.vertical, 16)
            if subjects.isEmpty { Empty(L("add_subjects_first"), icon: "graduationcap", accent: Hue.school) }
            ForEach(subjects) { sb in
                let list = grades.filter { $0.subjectId == sb.id }
                let avg = School.average(list)
                ListRow(sb.name, list.isEmpty ? L("no_grades") : list.map { fmtGrade($0.value) }.joined(separator: "  "), color: tag(sb.color),
                        onTap: { withAnimation { openSubject = openSubject == sb.id ? nil : sb.id } }, trail: {
                    Text(avg.map { String(format: "%.2f", $0) } ?? "-").font(.tHeadlineSmall)
                })
                if openSubject == sb.id {
                    ForEach(list) { g in
                        ListRow((g.label.isEmpty ? L("grade") : g.label) + "  x\(fmtGrade(g.weight))", fmtDate(LDate(g.date)),
                                onTap: { editing = g }, trail: { Text(fmtGrade(g.value)).font(.tTitle) })
                            .padding(.leading, 24)
                    }
                }
            }
        }
        .sheet(item: $editing) { GradeEditor(initial: $0) }
    }
}

private struct GradeEditor: View {
    var initial: Grade
    @State private var g: Grade
    @State private var valueText: String
    @Environment(\.dismiss) private var dismiss

    init(initial: Grade) {
        self.initial = initial
        _g = State(initialValue: initial)
        _valueText = State(initialValue: fmtGrade(initial.value))
    }

    var body: some View {
        let points = Prefs.shared.gradeSystem == 1
        let value = Double(valueText.replacingOccurrences(of: ",", with: "."))
        let valid = value.map { points ? (0...15).contains($0) : (1...6).contains($0) } ?? false
        SheetBody(title: L(initial.id == 0 ? "new_grade" : "grade")) {
            SubjectPicker(selected: g.subjectId) { if let v = $0 { g.subjectId = v } }
            Field(L(points ? "points" : "grade"), $valueText, number: true)
            Field(L("grade_label"), $g.label)
            Stepper2(L("weight"), Int(g.weight * 2), 1...8, format: { fmtGrade(Double($0) / 2) + "x" }) { g.weight = Double($0) / 2 }
            DateField(L("date"), g.date) { if let v = $0 { g.date = v } }
            SheetActions(
                saveEnabled: valid,
                onSave: { var v = g; v.value = value ?? v.value; Store.shared.save { $0.upsert(v) }; dismiss() },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { $0.grades.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
    }
}
