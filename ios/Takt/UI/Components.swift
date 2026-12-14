import SwiftUI
import UIKit

// The building blocks every screen uses. Same look as ui/Components.kt.

enum Hx {
    case tap, tick, confirm, long

    @MainActor static func play(_ h: Hx) {
        guard Prefs.shared.haptics else { return }
        switch h {
        case .tap: UIImpactFeedbackGenerator(style: .light).impactOccurred()
        case .tick: UISelectionFeedbackGenerator().selectionChanged()
        case .confirm: UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        case .long: UINotificationFeedbackGenerator().notificationOccurred(.success)
        }
    }
}

/// Pressable: a subtle scale and a haptic tick.
struct PressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: configuration.isPressed ? 0.09 : 0.2), value: configuration.isPressed)
            .contentShape(Rectangle())
    }
}

extension View {
    /// Tap with press feedback and a haptic, like Modifier.press on Android.
    func press(_ h: Hx = .tap, enabled: Bool = true, _ action: @escaping () -> Void) -> some View {
        Button { Hx.play(h); action() } label: { self }
            .buttonStyle(PressStyle())
            .disabled(!enabled)
    }

    /// Fades and lifts content in once, the first time it shows. Stagger with `index`.
    func appear(_ index: Int = 0) -> some View { modifier(Appear(index: index)) }

    /// Tap for whole rows and cards. Uses a gesture, so buttons inside (checkboxes, toggles) still
    /// get their own taps.
    func tap(_ action: @escaping () -> Void) -> some View {
        contentShape(Rectangle()).onTapGesture { Hx.play(.tap); action() }
    }

    func card(pad: CGFloat = 18, accent: Color? = nil) -> some View {
        self.padding(pad)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(C.surface, in: RoundedRectangle(cornerRadius: 20))
            .background((accent ?? .clear).opacity(0.09), in: RoundedRectangle(cornerRadius: 20))
            .overlay(RoundedRectangle(cornerRadius: 20).stroke(accent?.opacity(0.28) ?? C.line, lineWidth: 1))
    }
}

private struct Appear: ViewModifier {
    var index: Int
    @State private var shown = false

    func body(content: Content) -> some View {
        content
            .opacity(shown ? 1 : 0)
            .offset(y: shown ? 0 : 12)
            .onAppear {
                withAnimation(.easeOut(duration: 0.32).delay(Double(min(index, 8)) * 0.035)) { shown = true }
            }
    }
}

struct Btn: View {
    var text: String
    var icon: String? = nil
    var enabled = true
    var height: CGFloat = 52
    var color: Color = C.text
    var action: () -> Void

    init(_ text: String, icon: String? = nil, enabled: Bool = true, height: CGFloat = 52, color: Color = C.text, action: @escaping () -> Void) {
        self.text = text; self.icon = icon; self.enabled = enabled; self.height = height; self.color = color; self.action = action
    }

    var body: some View {
        HStack(spacing: 8) {
            if let icon { Image(systemName: icon).font(.system(size: 17, weight: .semibold)) }
            Text(text).font(.tLabel).lineLimit(1)
        }
        .foregroundStyle(enabled ? C.bg : C.faint)
        .padding(.horizontal, 22)
        .frame(maxWidth: .infinity, minHeight: height)
        .background(enabled ? color : C.surface2, in: Capsule())
        .press(.confirm, enabled: enabled, action)
    }
}

struct GhostBtn: View {
    var text: String
    var icon: String? = nil
    var color: Color = C.text
    var fill = false
    var action: () -> Void

    init(_ text: String, icon: String? = nil, color: Color = C.text, fill: Bool = false, action: @escaping () -> Void) {
        self.text = text; self.icon = icon; self.color = color; self.fill = fill; self.action = action
    }

    var body: some View {
        HStack(spacing: 8) {
            if let icon { Image(systemName: icon).font(.system(size: 17, weight: .medium)) }
            Text(text).font(.tLabel).lineLimit(1)
        }
        .foregroundStyle(color)
        .padding(.horizontal, 20)
        .frame(maxWidth: fill ? .infinity : nil, minHeight: 52)
        .overlay(Capsule().stroke(color == C.text ? C.line2 : color.opacity(0.45), lineWidth: 1))
        .press { action() }
    }
}

struct IconBtn: View {
    var icon: String
    var label: String? = nil
    var filled = false
    var size: CGFloat = 44
    var action: () -> Void

    init(_ icon: String, _ label: String? = nil, filled: Bool = false, size: CGFloat = 44, action: @escaping () -> Void) {
        self.icon = icon; self.label = label; self.filled = filled; self.size = size; self.action = action
    }

    var body: some View {
        Image(systemName: icon)
            .font(.system(size: size * 0.4, weight: .semibold))
            .foregroundStyle(filled ? C.bg : C.text)
            .frame(width: size, height: size)
            .background(filled ? C.text : Color.clear, in: Circle())
            .overlay(Circle().stroke(filled ? Color.clear : C.line2, lineWidth: 1))
            .press { action() }
            .accessibilityLabel(label ?? icon)
    }
}

struct Card<Content: View>: View {
    var pad: CGFloat = 18
    var accent: Color? = nil
    var onTap: (() -> Void)? = nil
    @ViewBuilder var content: Content

    var body: some View {
        let c = VStack(alignment: .leading, spacing: 0) { content }.card(pad: pad, accent: accent)
        if let onTap { c.tap(onTap) } else { c }
    }
}

/// Small mono caps label.
struct Label: View {
    var text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text.uppercased()).font(.tMono).tracking(1.2).foregroundStyle(C.dim)
    }
}

struct Dot: View {
    var color: Color
    var size: CGFloat = 10
    var body: some View { Circle().fill(color).frame(width: size, height: size) }
}

struct Divider: View {
    var body: some View { Rectangle().fill(C.line).frame(height: 1) }
}

struct ListRow<Lead: View, Trail: View>: View {
    var title: String
    var sub: String? = nil
    var color: Color? = nil
    var strike = false
    var lead: Lead
    var trail: Trail
    var onTap: (() -> Void)? = nil

    init(_ title: String, _ sub: String? = nil, color: Color? = nil, strike: Bool = false,
         onTap: (() -> Void)? = nil, @ViewBuilder lead: () -> Lead, @ViewBuilder trail: () -> Trail) {
        self.title = title; self.sub = sub; self.color = color; self.strike = strike; self.onTap = onTap
        self.lead = lead(); self.trail = trail()
    }

    var body: some View {
        let row = HStack(spacing: 14) {
            lead
            if Lead.self == EmptyView.self, let color { Dot(color: color) }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.tTitle).lineLimit(2)
                    .foregroundStyle(strike ? C.faint : C.text)
                    .strikethrough(strike, color: C.faint)
                if let sub, !sub.isEmpty {
                    Text(sub).font(.tBodySmall).foregroundStyle(C.dim).lineLimit(2)
                }
            }
            Spacer(minLength: 0)
            trail
        }
        .padding(.vertical, 14)
        .frame(maxWidth: .infinity, alignment: .leading)
        if let onTap { row.tap(onTap) } else { row }
    }
}

extension ListRow where Lead == EmptyView, Trail == EmptyView {
    init(_ title: String, _ sub: String? = nil, color: Color? = nil, strike: Bool = false, onTap: (() -> Void)? = nil) {
        self.init(title, sub, color: color, strike: strike, onTap: onTap, lead: { EmptyView() }, trail: { EmptyView() })
    }
}

extension ListRow where Lead == EmptyView {
    init(_ title: String, _ sub: String? = nil, color: Color? = nil, strike: Bool = false, onTap: (() -> Void)? = nil,
         @ViewBuilder trail: () -> Trail) {
        self.init(title, sub, color: color, strike: strike, onTap: onTap, lead: { EmptyView() }, trail: trail)
    }
}

extension ListRow where Trail == EmptyView {
    init(_ title: String, _ sub: String? = nil, color: Color? = nil, strike: Bool = false, onTap: (() -> Void)? = nil,
         @ViewBuilder lead: () -> Lead) {
        self.init(title, sub, color: color, strike: strike, onTap: onTap, lead: lead, trail: { EmptyView() })
    }
}

struct Toggle2: View {
    @Binding var on: Bool
    var body: some View {
        Toggle("", isOn: Binding(get: { on }, set: { Hx.play(.tick); on = $0 }))
            .labelsHidden()
            .tint(C.text)
    }
}

struct SettingRow: View {
    var title: String
    var sub: String? = nil
    var on: Bool
    var set: (Bool) -> Void

    init(_ title: String, _ sub: String? = nil, _ on: Bool, set: @escaping (Bool) -> Void) {
        self.title = title; self.sub = sub; self.on = on; self.set = set
    }

    var body: some View {
        ListRow(title, sub, onTap: { set(!on) }, trail: {
            Toggle2(on: Binding(get: { on }, set: { set($0) }))
        })
    }
}

struct Pill: View {
    var text: String
    var selected: Bool
    var pad: CGFloat = 16
    var fill = false
    var action: () -> Void

    init(_ text: String, _ selected: Bool, pad: CGFloat = 16, fill: Bool = false, action: @escaping () -> Void) {
        self.text = text; self.selected = selected; self.pad = pad; self.fill = fill; self.action = action
    }

    var body: some View {
        Text(text).font(.tLabel).lineLimit(1)
            .foregroundStyle(selected ? C.bg : C.text)
            .padding(.horizontal, pad)
            .frame(maxWidth: fill ? .infinity : nil, minHeight: 38)
            .background(selected ? C.text : C.bg, in: Capsule())
            .overlay(Capsule().stroke(selected ? C.text : C.line2, lineWidth: 1))
            .animation(.easeOut(duration: 0.2), value: selected)
            .press(.tick, action)
    }
}

struct PillRow: View {
    var options: [String]
    var selected: Int
    var onSelect: (Int) -> Void

    init(_ options: [String], _ selected: Int, onSelect: @escaping (Int) -> Void) {
        self.options = options; self.selected = selected; self.onSelect = onSelect
    }

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(options.indices, id: \.self) { i in Pill(options[i], i == selected) { onSelect(i) } }
            }
        }
    }
}

/// Wrapping row of views, like Compose's FlowRow.
struct Flow: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowH: CGFloat = 0, maxX: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > 0 && x + s.width > width { x = 0; y += rowH + spacing; rowH = 0 }
            x += s.width + spacing
            rowH = max(rowH, s.height)
            maxX = max(maxX, x - spacing)
        }
        return CGSize(width: proposal.width ?? maxX, height: y + rowH)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowH: CGFloat = 0
        for v in subviews {
            let s = v.sizeThatFits(.unspecified)
            if x > bounds.minX && x + s.width > bounds.maxX { x = bounds.minX; y += rowH + spacing; rowH = 0 }
            v.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(s))
            x += s.width + spacing
            rowH = max(rowH, s.height)
        }
    }
}

struct Field: View {
    var label: String
    @Binding var text: String
    var multiline = false
    var number = false

    init(_ label: String, _ text: Binding<String>, multiline: Bool = false, number: Bool = false) {
        self.label = label; self._text = text; self.multiline = multiline; self.number = number
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.tBodySmall).foregroundStyle(C.dim)
            Group {
                if multiline {
                    TextField("", text: $text, axis: .vertical).lineLimit(2...6)
                } else {
                    TextField("", text: $text).keyboardType(number ? .decimalPad : .default)
                }
            }
            .font(.tBody)
            .tint(C.text)
            .padding(.horizontal, 16).padding(.vertical, 14)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(C.line2, lineWidth: 1))
        }
    }
}

/// Bottom sheet for editors.
struct SheetBody<Content: View>: View {
    var title: String
    @ViewBuilder var content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text(title).font(.tHeadlineSmall).padding(.top, 8)
                content
            }
            .padding(.horizontal, 22).padding(.top, 18).padding(.bottom, 28)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(C.surface)
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(C.surface)
        .preferredColorScheme(.dark)
    }
}

/// Bottom of an editor sheet: delete (optional) and save.
struct SheetActions: View {
    var saveEnabled = true
    var onSave: () -> Void
    var onDelete: (() -> Void)? = nil

    var body: some View {
        HStack(spacing: 10) {
            if let onDelete { GhostBtn(L("delete"), color: C.danger, action: onDelete) }
            Btn(L("save"), enabled: saveEnabled, action: onSave)
        }
        .padding(.top, 8)
    }
}

struct DayPicker: View {
    var mask: Int
    var onChange: (Int) -> Void

    var body: some View {
        HStack {
            ForEach(1...7, id: \.self) { d in
                let on = Days.has(mask, d)
                Text(String(dayShort(d).prefix(2))).font(.tLabel)
                    .foregroundStyle(on ? C.bg : C.text)
                    .frame(width: 42, height: 42)
                    .background(on ? C.text : C.bg, in: Circle())
                    .overlay(Circle().stroke(on ? C.text : C.line2, lineWidth: 1))
                    .press(.tick) { onChange(Days.toggle(mask, d)) }
                if d < 7 { Spacer(minLength: 0) }
            }
        }
    }
}

struct ColorPicker2: View {
    var selected: Int
    var onSelect: (Int) -> Void

    var body: some View {
        HStack {
            ForEach(TagColors.indices, id: \.self) { i in
                Circle().fill(tag(i)).padding(5)
                    .frame(width: 32, height: 32)
                    .overlay(Circle().stroke(i == selected ? C.text : Color.clear, lineWidth: 2))
                    .press(.tick) { onSelect(i) }
                if i < TagColors.count - 1 { Spacer(minLength: 0) }
            }
        }
    }
}

struct Stepper2: View {
    var label: String
    var value: Int
    var range: ClosedRange<Int>
    var step = 1
    var format: (Int) -> String = { "\($0)" }
    var onChange: (Int) -> Void

    init(_ label: String, _ value: Int, _ range: ClosedRange<Int>, step: Int = 1, format: @escaping (Int) -> String = { "\($0)" },
         onChange: @escaping (Int) -> Void) {
        self.label = label; self.value = value; self.range = range; self.step = step; self.format = format; self.onChange = onChange
    }

    var body: some View {
        HStack {
            Text(label).font(.tTitle)
            Spacer()
            IconBtn("minus", size: 36) { onChange(min(max(value - step, range.lowerBound), range.upperBound)) }
            Text(format(value)).font(.tTitle).frame(width: 76).multilineTextAlignment(.center)
            IconBtn("plus", size: 36) { onChange(min(max(value + step, range.lowerBound), range.upperBound)) }
        }
        .padding(.vertical, 6)
    }
}

private func timeLocale() -> Locale { Prefs.shared.use24h ? Locale(identifier: "de_DE") : Locale(identifier: "en_US") }

/// A minute-of-day value as a Date today, for DatePicker.
func minutesBinding(_ get: @escaping () -> Int, _ set: @escaping (Int) -> Void) -> Binding<Date> {
    Binding(get: { LDate.today().at(get()) }, set: { set(minOfDay($0)) })
}

struct TimeField: View {
    var label: String
    var minutes: Int?
    var clearable = false
    var onChange: (Int?) -> Void

    init(_ label: String, _ minutes: Int?, clearable: Bool = false, onChange: @escaping (Int?) -> Void) {
        self.label = label; self.minutes = minutes; self.clearable = clearable; self.onChange = onChange
    }

    var body: some View {
        HStack {
            Text(label).font(.tBodySmall).foregroundStyle(C.dim)
            Spacer()
            if let m = minutes {
                DatePicker("", selection: minutesBinding({ m }, { onChange($0) }), displayedComponents: .hourAndMinute)
                    .labelsHidden()
                    .environment(\.locale, timeLocale())
                if clearable { Button(L("clear")) { onChange(nil) }.foregroundStyle(C.dim) }
            } else {
                Button(L("none")) { onChange(9 * 60) }.font(.tTitle).foregroundStyle(C.text)
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(C.line2, lineWidth: 1))
    }
}

struct DateField: View {
    var label: String
    var day: Int64?
    var clearable = false
    var onChange: (Int64?) -> Void

    init(_ label: String, _ day: Int64?, clearable: Bool = false, onChange: @escaping (Int64?) -> Void) {
        self.label = label; self.day = day; self.clearable = clearable; self.onChange = onChange
    }

    var body: some View {
        HStack {
            Text(label).font(.tBodySmall).foregroundStyle(C.dim)
            Spacer()
            if let d = day {
                DatePicker("", selection: Binding(get: { LDate(d).at(12 * 60) }, set: { onChange(LDate($0).e) }), displayedComponents: .date)
                    .labelsHidden()
                    .environment(\.locale, L10n.locale)
                if clearable { Button(L("clear")) { onChange(nil) }.foregroundStyle(C.dim) }
            } else {
                Button(L("none")) { onChange(LDate.today().e) }.font(.tTitle).foregroundStyle(C.text)
            }
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(C.line2, lineWidth: 1))
    }
}

struct Check: View {
    var checked: Bool
    var onChange: (Bool) -> Void

    var body: some View {
        ZStack {
            Circle().fill(checked ? C.text : C.bg)
            Circle().stroke(checked ? C.text : C.line2, lineWidth: 1.5)
            if checked { Image(systemName: "checkmark").font(.system(size: 12, weight: .bold)).foregroundStyle(C.bg) }
        }
        .frame(width: 26, height: 26)
        .animation(.easeOut(duration: 0.2), value: checked)
        .press(.confirm) { onChange(!checked) }
    }
}

struct Empty: View {
    var text: String
    var icon: String? = nil
    var accent: Color = C.dim
    var actionText: String? = nil
    var action: (() -> Void)? = nil
    init(_ text: String, icon: String? = nil, accent: Color = C.dim, actionText: String? = nil, action: (() -> Void)? = nil) {
        self.text = text; self.icon = icon; self.accent = accent; self.actionText = actionText; self.action = action
    }
    var body: some View {
        VStack(spacing: 0) {
            if let icon {
                ZStack {
                    Halftone(step: 11, round: true)
                        .fill(RadialGradient(colors: [accent.opacity(0.65), accent.opacity(0.1)], center: .center, startRadius: 0, endRadius: 66))
                    Circle().fill(C.bg).frame(width: 64, height: 64)
                        .overlay(Circle().stroke(accent.opacity(0.5), lineWidth: 1))
                    Image(systemName: icon).font(.system(size: 26, weight: .medium)).foregroundStyle(accent)
                }
                .frame(width: 132, height: 132)
                .padding(.bottom, 16)
            }
            Text(text).font(.tBody).foregroundStyle(C.dim).multilineTextAlignment(.center).padding(.horizontal, 24)
            if let actionText, let action {
                GhostBtn(actionText, icon: "plus", color: accent, action: action).fixedSize().padding(.top, 18)
            }
        }
        .frame(maxWidth: .infinity).padding(.vertical, 28)
    }
}

/// A live feature tile: hue, icon, a dot-matrix value and a caption.
struct Tile: View {
    var label: String
    var value: String
    var hue: Color = C.text
    var icon: String? = nil
    var caption: String? = nil
    var progress: Double? = nil
    var overIsBad = false
    var onTap: (() -> Void)? = nil

    var body: some View {
        let t = VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 8) {
                if let icon { Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundStyle(hue) }
                Text(label.uppercased()).font(.tMono).tracking(1.2).foregroundStyle(hue).lineLimit(1)
            }
            DotText(text: value, dot: 3.4, faint: false).padding(.top, 14)
            if let caption { Text(caption).font(.tBodySmall).foregroundStyle(C.dim).lineLimit(1).padding(.top, 8) }
            if let progress {
                SegBar(progress: overIsBad ? progress : min(progress, 1), segments: 14, over: overIsBad && progress > 1, color: hue).padding(.top, 12)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(C.surface, in: RoundedRectangle(cornerRadius: 20))
        .background(hue.opacity(0.08), in: RoundedRectangle(cornerRadius: 20))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(hue.opacity(0.22), lineWidth: 1))
        if let onTap { t.tap(onTap) } else { t }
    }
}

struct Stat: View {
    var value: String
    var label: String
    var hue: Color? = nil
    init(_ value: String, _ label: String, hue: Color? = nil) { self.value = value; self.label = label; self.hue = hue }
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value).font(.tHeadline).foregroundStyle(hue ?? C.text)
            Text(label).font(.tBodySmall).foregroundStyle(C.dim)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Segmented bar, Nothing style.
struct SegBar: View {
    var progress: Double
    var segments = 20
    var over = false
    var color: Color = C.text

    var body: some View {
        let p = min(max(progress, 0), 1)
        let lit = max(Int(p * Double(segments)), p > 0 ? 1 : 0)
        HStack(spacing: 3) {
            ForEach(0..<segments, id: \.self) { i in
                RoundedRectangle(cornerRadius: 2).fill(i < lit ? (over ? C.red : color) : C.line)
            }
        }
        .frame(height: 10)
        .animation(.easeOut(duration: 0.6), value: lit)
    }
}

struct BarChart: View {
    var values: [Double]
    var labels: [String]
    var goal: Double? = nil

    var body: some View {
        let mx = max(values.max() ?? 0, goal ?? 0, 1)
        VStack(spacing: 6) {
            GeometryReader { g in
                let slot = g.size.width / CGFloat(max(values.count, 1))
                ZStack(alignment: .bottomLeading) {
                    ForEach(values.indices, id: \.self) { i in
                        let h = max(g.size.height * CGFloat(values[i] / mx), 4)
                        RoundedRectangle(cornerRadius: 6).fill(values[i] > 0 ? C.text : C.line)
                            .frame(width: slot * 0.56, height: h)
                            .offset(x: CGFloat(i) * slot + slot * 0.22)
                    }
                    if let goal {
                        Path { p in
                            let y = g.size.height - g.size.height * CGFloat(goal / mx)
                            p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: g.size.width, y: y))
                        }
                        .stroke(C.dim, style: StrokeStyle(lineWidth: 1, dash: [5, 5]))
                    }
                }
            }
            .frame(height: 140)
            HStack(spacing: 0) {
                ForEach(labels.indices, id: \.self) { i in
                    Text(labels[i]).font(.system(size: 11)).foregroundStyle(C.faint).frame(maxWidth: .infinity)
                }
            }
        }
    }
}

/// Height taken by the bottom tab bar on tab screens.
private struct BarInsetKey: EnvironmentKey { static let defaultValue: CGFloat = 0 }
extension EnvironmentValues {
    var barInset: CGFloat {
        get { self[BarInsetKey.self] }
        set { self[BarInsetKey.self] = newValue }
    }
}

/// Standard page: big title with the red dot, optional back and action icons, scrolling content
/// and an optional floating add button.
struct Page<Actions: View, Content: View>: View {
    var title: String
    var accent: Color? = nil
    var sub: String? = nil
    var onBack: (() -> Void)? = nil
    var onAdd: (() -> Void)? = nil
    @ViewBuilder var actions: Actions
    @ViewBuilder var content: Content
    @Environment(\.barInset) private var barInset

    init(_ title: String, accent: Color? = nil, sub: String? = nil, onBack: (() -> Void)? = nil, onAdd: (() -> Void)? = nil,
         @ViewBuilder actions: () -> Actions, @ViewBuilder content: () -> Content) {
        self.title = title; self.accent = accent; self.sub = sub; self.onBack = onBack; self.onAdd = onAdd
        self.actions = actions(); self.content = content()
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 8) {
                        if let onBack { IconBtn("arrow.left", L("back"), action: onBack) }
                        Spacer()
                        actions
                    }
                    .frame(minHeight: 44)
                    .padding(.top, 12)
                    HStack(alignment: .lastTextBaseline, spacing: 6) {
                        Text(title).font(.tDisplay).tracking(-2).lineLimit(2).minimumScaleFactor(0.6)
                        Circle().fill(C.red).frame(width: 8, height: 8)
                    }
                    .padding(.top, 18)
                    if let sub { Text(sub).font(.tBody).foregroundStyle(accent ?? C.dim).padding(.top, 4) }
                    Spacer().frame(height: 24)
                    content
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 120 + barInset)
            }
            .scrollDismissesKeyboard(.interactively)
            if let onAdd {
                IconBtn("plus", L("add"), filled: true, size: 60, action: onAdd)
                    .padding(.trailing, 20)
                    .padding(.bottom, 24 + barInset)
            }
        }
        .background(alignment: .topTrailing) {
            if let accent {
                Halftone(step: 12)
                    .fill(RadialGradient(colors: [accent.opacity(0.4), accent.opacity(0.05)], center: .topTrailing, startRadius: 0, endRadius: 280))
                    .frame(maxWidth: 290, maxHeight: 240)
                    .ignoresSafeArea(edges: .top)
                    .allowsHitTesting(false)
            }
        }
        .background(C.bg)
    }
}

extension Page where Actions == EmptyView {
    init(_ title: String, accent: Color? = nil, sub: String? = nil, onBack: (() -> Void)? = nil, onAdd: (() -> Void)? = nil,
         @ViewBuilder content: () -> Content) {
        self.init(title, accent: accent, sub: sub, onBack: onBack, onAdd: onAdd, actions: { EmptyView() }, content: content)
    }
}

/// Short messages at the bottom, like Android's Toast.
@Observable
final class Toaster {
    static let shared = Toaster()
    var text: String?
    @ObservationIgnored private var task: Task<Void, Never>?

    @MainActor func show(_ s: String) {
        text = s
        task?.cancel()
        task = Task { @MainActor in
            try? await Task.sleep(for: .seconds(2.2))
            if !Task.isCancelled { self.text = nil }
        }
    }
}

@MainActor func toast(_ s: String) { Toaster.shared.show(s) }

/// A simple confirm dialog for deletes and clears.
extension View {
    func confirm(_ title: String, isPresented: Binding<Bool>, button: String = L("delete"), action: @escaping () -> Void) -> some View {
        alert(title, isPresented: isPresented) {
            Button(button, role: .destructive, action: action)
            Button(L("cancel"), role: .cancel) {}
        }
    }
}
