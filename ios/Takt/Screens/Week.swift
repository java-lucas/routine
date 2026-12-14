import SwiftUI

struct WeekScreen: View {
    @State private var day = LDate.today().dow
    @State private var editing: RoutineBlock?
    @State private var copying = false
    @State private var copyMask = 0
    @State private var clearing = false
    private var store: Store { .shared }

    var body: some View {
        let f = store.f
        let dayBlocks = f.routine.filter { $0.day == day }.sorted { (!$0.untimed ? 1 : 0, $0.start) < (!$1.untimed ? 1 : 0, $1.start) }
        let planned = dayBlocks.filter { !$0.untimed }.reduce(0) { $0 + max($1.end - $1.start, 0) }

        Page(L("week_title"), accent: Hue.week, sub: L("week_sub"), onAdd: {
            let last = dayBlocks.map(\.end).max() ?? 8 * 60
            editing = RoutineBlock(day: day, start: last, end: last + 60)
        }, actions: {
            IconBtn("doc.on.doc", L("copy_day")) { copyMask = 0; copying = true }
            IconBtn("trash", L("clear_day")) { clearing = true }
        }) {
            WeekOverview(blocks: f.routine, selected: day)
            HStack(spacing: 6) {
                ForEach(1...7, id: \.self) { d in Pill(String(dayShort(d).prefix(2)), d == day, pad: 0, fill: true) { day = d } }
            }
            .padding(.vertical, 16)
            HStack {
                Label(dayLong(day))
                Spacer()
                if planned > 0 { Label(L("planned", fmtDuration(planned))) }
            }
            .padding(.bottom, 4)
            if dayBlocks.isEmpty { Empty(L("no_blocks"), icon: "square.grid.3x1.below.line.grid.1x2", accent: Hue.week) }
            ForEach(Array(dayBlocks.enumerated()), id: \.element.id) { i, b in
                let place = b.placeId.flatMap { id in f.places.first { $0.id == id }?.name }
                let sub = [b.untimed ? L("any_time") : "\(fmtTime(b.start)) - \(fmtTime(b.end))",
                           b.note.isEmpty ? nil : b.note, place.map { "@ \($0)" }].compactMap { $0 }.joined(separator: "  /  ")
                Group {
                    if b.icon.isEmpty {
                        ListRow(b.title, sub, color: tag(b.color), onTap: { editing = b }, trail: { remindIcon(b) })
                    } else {
                        ListRow(b.title, sub, onTap: { editing = b }, lead: { IconChip(name: b.icon, color: tag(b.color), size: 36) },
                                trail: { remindIcon(b) })
                    }
                }
                .appear(i)
            }
        }
        .sheet(item: $editing) { b in BlockEditor(initial: b) }
        .sheet(isPresented: $copying) {
            SheetBody(title: L("copy_day_to", dayLong(day))) {
                DayPicker(mask: copyMask) { copyMask = $0 }
                Btn(L("copy"), enabled: copyMask != 0) { copy(); copying = false }
            }
            .presentationDetents([.height(260)])
        }
        .confirm(L("clear_day_q", dayLong(day)), isPresented: $clearing) {
            let d = day
            store.save { $0.routine.removeAll { $0.day == d } }
        }
    }

    @ViewBuilder private func remindIcon(_ b: RoutineBlock) -> some View {
        if b.remind { Image(systemName: "bell.badge").foregroundStyle(C.dim) }
    }

    private func copy() {
        let src = store.f.routine.filter { $0.day == day }
        let mask = copyMask, from = day
        store.save { f in
            for d in 1...7 where d != from && Days.has(mask, d) {
                f.routine.removeAll { $0.day == d }
                for b in src { var n = b; n.id = 0; n.day = d; f.upsert(n) }
            }
        }
    }
}

private struct WeekOverview: View {
    var blocks: [RoutineBlock]
    var selected: Int
    private let from = 6 * 60, to = 24 * 60

    var body: some View {
        GeometryReader { g in
            let colW = g.size.width / 7
            let gap: CGFloat = 6
            ZStack(alignment: .topLeading) {
                ForEach(1...7, id: \.self) { d in
                    let x = CGFloat(d - 1) * colW
                    RoundedRectangle(cornerRadius: 10).fill(d == selected ? C.surface2 : C.surface)
                        .frame(width: colW - gap, height: g.size.height)
                        .offset(x: x + gap / 2)
                    ForEach(blocks.filter { $0.day == d && !$0.untimed }) { b in
                        let s = CGFloat(max(b.start - from, 0)) / CGFloat(to - from)
                        let e = CGFloat(min(max(b.end - from, 0), to - from)) / CGFloat(to - from)
                        if e > s {
                            RoundedRectangle(cornerRadius: 4).fill(tag(b.color).opacity(d == selected ? 1 : 0.55))
                                .frame(width: colW - gap - 10, height: max((e - s) * g.size.height, 3))
                                .offset(x: x + gap / 2 + 5, y: s * g.size.height)
                        }
                    }
                }
            }
        }
        .frame(height: 120)
    }
}

private struct BlockEditor: View {
    var initial: RoutineBlock
    @State private var b: RoutineBlock
    @State private var mask: Int
    @State private var addingPlace = false
    @Environment(\.dismiss) private var dismiss
    private var store: Store { .shared }

    init(initial: RoutineBlock) {
        self.initial = initial
        _b = State(initialValue: initial)
        _mask = State(initialValue: 1 << (initial.day - 1))
    }

    var body: some View {
        let isNew = initial.id == 0
        SheetBody(title: L(isNew ? "new_block" : "edit_block")) {
            Field(L("title"), $b.title)
            Field(L("note"), $b.note)
            SettingRow(L("no_set_time"), L("no_set_time_sub"), b.untimed) { b.untimed = $0 }
            if !b.untimed {
                TimeField(L("start"), b.start) { if let v = $0 { b.start = v; b.end = max(b.end, v + 5) } }
                TimeField(L("end"), b.end) { if let v = $0 { b.end = v } }
            }
            if isNew {
                Label(L("days"))
                DayPicker(mask: mask) { mask = $0 }
            }
            Label(L("icon"))
            IconPicker(selected: b.icon) { b.icon = $0 }
            Label(L("color"))
            ColorPicker2(selected: b.color) { b.color = $0 }
            if !b.untimed { SettingRow(L("remind_me"), nil, b.remind) { b.remind = $0 } }
            PlacePick(selected: b.placeId, onSelect: { b.placeId = $0 }, onAdd: { addingPlace = true })
            SheetActions(
                saveEnabled: !b.title.trimmingCharacters(in: .whitespaces).isEmpty && (b.untimed || b.end > b.start) && (!isNew || mask != 0),
                onSave: {
                    let v = b, m = mask
                    store.save { f in
                        if isNew { for d in 1...7 where Days.has(m, d) { var n = v; n.day = d; f.upsert(n) } }
                        else { f.upsert(v) }
                    }
                    dismiss()
                },
                onDelete: isNew ? nil : {
                    let id = initial.id
                    store.save { $0.routine.removeAll { $0.id == id } }
                    dismiss()
                }
            )
        }
        .sheet(isPresented: $addingPlace) { PlaceEditor(initial: Place()) }
    }
}

/// Pick one of your places (or add one on the map) for a block you have to be at.
private struct PlacePick: View {
    var selected: Int64?
    var onSelect: (Int64?) -> Void
    var onAdd: () -> Void

    var body: some View {
        Label(L("must_be_at"))
        Flow(spacing: 8) {
            Pill(L("anywhere"), selected == nil) { onSelect(nil) }
            ForEach(Store.shared.f.places) { p in Pill(p.name, selected == p.id) { onSelect(p.id) } }
            Pill("+ " + L("new_place"), false, action: onAdd)
        }
        if selected != nil { LocationPermsCard() }
    }
}
