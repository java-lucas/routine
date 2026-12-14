import SwiftUI

/// The Nothing look: OLED black, greys, one red dot. Same values as Theme.kt.
enum C {
    static let bg = Color(hex: 0x000000)
    static let surface = Color(hex: 0x111111)
    static let surface2 = Color(hex: 0x1A1A1A)
    static let line = Color(hex: 0x222222)
    static let line2 = Color(hex: 0x333333)
    static let text = Color(hex: 0xFFFFFF)
    static let body = Color(hex: 0xE8E8E8)
    static let dim = Color(hex: 0x999999)
    static let faint = Color(hex: 0x666666)
    /// The one signal colour. Now, alarms, over limit. Never decoration.
    static let red = Color(hex: 0xD71921)
    static let danger = red
    static let good = Color(hex: 0x4A9E5C)
    static let warn = Color(hex: 0xD4A843)
}

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(.sRGB, red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255,
                  blue: Double(hex & 0xFF) / 255, opacity: alpha)
    }
}

func tag(_ i: Int) -> Color { Color(hex: TagColors[min(max(i, 0), TagColors.count - 1)]) }

/// One hue per feature, same as Hue in Theme.kt. A feature's page, tiles, cards and widgets all
/// wear it, so you can tell them apart at a glance. Red stays reserved for now and alarms.
enum Hue {
    static let alarm = Color(hex: 0xFFA94D)
    static let sleep = Color(hex: 0x9D8CFF)
    static let steps = Color(hex: 0x69DB7C)
    static let focus = Color(hex: 0xFF8787)
    static let habit = Color(hex: 0xFFD43B)
    static let school = Color(hex: 0x4DABF7)
    static let screen = Color(hex: 0xF783AC)
    static let water = Color(hex: 0x3BC9DB)
    static let todo = Color(hex: 0xE9ECEF)
    static let calendar = Color(hex: 0x74C0FC)
    static let week = Color(hex: 0xB197FC)
    static let place = Color(hex: 0x63E6BE)
    static let blocker = Color(hex: 0xADB5BD)
    static let stats = Color(hex: 0xFFC078)
    static let clock = Color(hex: 0xDEE2E6)
    static let exam = Color(hex: 0xFF922B)
    static let grade = Color(hex: 0x94D82D)

    static func of(_ route: String) -> Color {
        switch route {
        case "alarms", "alarm": return alarm
        case "sleep", "bedtime", "nap": return sleep
        case "steps": return steps
        case "focus": return focus
        case "habits": return habit
        case "school", "subjects", "periods", "lesson", "holidays", "homework": return school
        case "exams", "exam": return exam
        case "grades": return grade
        case "screentime": return screen
        case "journal": return water
        case "todos", "todo": return todo
        case "calendar", "event": return calendar
        case "week", "routine": return week
        case "places": return place
        case "blocker": return blocker
        case "stats", "briefing": return stats
        case "clock": return clock
        default: return C.text
        }
    }
}

/// The house texture: a halftone of dots that grow toward the top right corner (or the middle
/// when `round`). Fill it with a gradient in a feature's hue.
struct Halftone: Shape {
    var step: CGFloat = 11
    var round = false

    func path(in rect: CGRect) -> Path {
        var p = Path()
        let cx = round ? rect.midX : rect.maxX
        let cy = round ? rect.midY : rect.minY
        let reach = round ? min(rect.width, rect.height) / 2 : hypot(rect.width, rect.height) * 0.62
        let maxR = step * 0.36
        var y = rect.minY + step / 2
        while y < rect.maxY {
            var x = rect.minX + step / 2
            while x < rect.maxX {
                let d = hypot(x - cx, y - cy) / reach
                if d < 1 {
                    let r = maxR * (0.25 + 0.75 * (1 - d))
                    p.addEllipse(in: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2))
                }
                x += step
            }
            y += step
        }
        return p
    }
}

extension View {
    /// A halftone corner in `hue`, fading out from the top right.
    func halftone(_ hue: Color, strength: Double = 0.55, step: CGFloat = 12) -> some View {
        background(alignment: .topTrailing) {
            Halftone(step: step)
                .fill(RadialGradient(colors: [hue.opacity(0.7 * strength), hue.opacity(0.08 * strength)],
                                     center: .topTrailing, startRadius: 0, endRadius: 260))
                .frame(maxWidth: 300, maxHeight: 240)
                .allowsHitTesting(false)
        }
    }
}

extension Font {
    static let tDisplayLarge = Font.system(size: 64, weight: .bold)
    static let tDisplay = Font.system(size: 44, weight: .bold)
    static let tHeadline = Font.system(size: 34, weight: .bold)
    static let tHeadlineSmall = Font.system(size: 22, weight: .semibold)
    static let tTitle = Font.system(size: 17, weight: .semibold)
    static let tBody = Font.system(size: 16)
    static let tBodySmall = Font.system(size: 14)
    static let tLabel = Font.system(size: 15, weight: .semibold)
    static let tMono = Font.system(size: 11, design: .monospaced)
    static let tMonoMedium = Font.system(size: 13, design: .monospaced)
}

/// 5x7 dot-matrix glyphs. Each row is 5 bits, top row first. Same font as Dots.kt.
enum DotFont {
    private static let g: [Character: [String]] = {
        let raw: [Character: String] = [
            "0": "01110 10001 10011 10101 11001 10001 01110", "1": "00100 01100 00100 00100 00100 00100 01110",
            "2": "01110 10001 00001 00010 00100 01000 11111", "3": "11110 00001 00001 01110 00001 00001 11110",
            "4": "00010 00110 01010 10010 11111 00010 00010", "5": "11111 10000 11110 00001 00001 10001 01110",
            "6": "00110 01000 10000 11110 10001 10001 01110", "7": "11111 00001 00010 00100 01000 01000 01000",
            "8": "01110 10001 10001 01110 10001 10001 01110", "9": "01110 10001 10001 01111 00001 00010 01100",
            ":": "0 1 0 0 0 1 0", ".": "0 0 0 0 0 0 1", "-": "000 000 000 111 000 000 000", " ": "00 00 00 00 00 00 00",
            "%": "11001 11010 00010 00100 01000 01011 10011", "/": "00001 00010 00010 00100 01000 01000 10000",
            "A": "01110 10001 10001 11111 10001 10001 10001", "B": "11110 10001 10001 11110 10001 10001 11110",
            "C": "01110 10001 10000 10000 10000 10001 01110", "D": "11110 10001 10001 10001 10001 10001 11110",
            "E": "11111 10000 10000 11110 10000 10000 11111", "F": "11111 10000 10000 11110 10000 10000 10000",
            "G": "01110 10001 10000 10111 10001 10001 01111", "H": "10001 10001 10001 11111 10001 10001 10001",
            "I": "111 010 010 010 010 010 111", "J": "00111 00010 00010 00010 00010 10010 01100",
            "K": "10001 10010 10100 11000 10100 10010 10001", "L": "10000 10000 10000 10000 10000 10000 11111",
            "M": "10001 11011 10101 10101 10001 10001 10001", "N": "10001 10001 11001 10101 10011 10001 10001",
            "O": "01110 10001 10001 10001 10001 10001 01110", "P": "11110 10001 10001 11110 10000 10000 10000",
            "Q": "01110 10001 10001 10001 10101 10010 01101", "R": "11110 10001 10001 11110 10100 10010 10001",
            "S": "01111 10000 10000 01110 00001 00001 11110", "T": "11111 00100 00100 00100 00100 00100 00100",
            "U": "10001 10001 10001 10001 10001 10001 01110", "V": "10001 10001 10001 10001 10001 01010 00100",
            "W": "10001 10001 10001 10101 10101 10101 01010", "X": "10001 10001 01010 00100 01010 10001 10001",
            "Y": "10001 10001 01010 00100 00100 00100 00100", "Z": "11111 00001 00010 00100 01000 10000 11111",
        ]
        return raw.mapValues { $0.split(separator: " ").map(String.init) }
    }()

    struct Layout { var lit: Set<Int>; var width: Int }

    /// Lit dots (as column * 7 + row) for a whole string, plus the width in columns.
    static func layout(_ text: String) -> Layout {
        var lit = Set<Int>()
        var x = 0
        for ch in text.uppercased() {
            let rows = g[ch] ?? g[" "]!
            for (r, row) in rows.enumerated() {
                for (c, b) in row.enumerated() where b == "1" { lit.insert((x + c) * 7 + r) }
            }
            x += rows[0].count + 1
        }
        return Layout(lit: lit, width: max(x - 1, 0))
    }
}

/// The dots of a dot-matrix string as one shape. `on` picks lit or unlit dots.
struct DotGlyphs: Shape {
    var layout: DotFont.Layout
    var on: Bool
    var dot: CGFloat

    func path(in rect: CGRect) -> Path {
        var p = Path()
        let step = dot * 1.45
        for x in 0..<layout.width {
            for y in 0..<7 {
                let isOn = layout.lit.contains(x * 7 + y)
                if isOn != on { continue }
                let r = isOn ? dot / 2 : dot / 3.2
                let c = CGPoint(x: CGFloat(x) * step + dot / 2, y: CGFloat(y) * step + dot / 2)
                p.addEllipse(in: CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2))
            }
        }
        return p
    }
}

/// Text drawn as dot-matrix, Nothing style. Dots light up left to right when the text changes.
struct DotText: View {
    var text: String
    var dot: CGFloat = 6
    var color: Color = C.text
    var faint = true
    var animate = true
    @State private var sweep: CGFloat = 1

    var body: some View {
        let l = DotFont.layout(text)
        let step = dot * 1.45
        let w = step * CGFloat(l.width) + dot
        ZStack(alignment: .leading) {
            if faint { DotGlyphs(layout: l, on: false, dot: dot).fill(C.surface2) }
            DotGlyphs(layout: l, on: true, dot: dot).fill(color.opacity(0.15))
            DotGlyphs(layout: l, on: true, dot: dot).fill(color)
                .mask(alignment: .leading) { Rectangle().frame(width: w * sweep) }
        }
        .frame(width: w, height: step * 7, alignment: .leading)
        .onChange(of: text) { if animate { run() } }
        .onAppear { if animate { run() } }
        .accessibilityLabel(text)
    }

    private func run() {
        sweep = 0
        withAnimation(.easeOut(duration: 0.52)) { sweep = 1 }
    }
}

/// A ring made of dots that fill up to `progress`. The last lit dot can be red.
struct DotRingShape: Shape {
    var progress: Double
    var dots: Int
    var dotR: CGFloat
    /// 0 = lit dots, 1 = unlit dots, 2 = only the last lit dot
    var part: Int

    var animatableData: Double {
        get { progress }
        set { progress = newValue }
    }

    func path(in rect: CGRect) -> Path {
        var p = Path()
        let r = min(rect.width, rect.height) / 2 - dotR * 1.5
        let lit = Int(min(max(progress, 0), 1) * Double(dots))
        for i in 0..<dots {
            let include: Bool
            switch part {
            case 0: include = i < lit
            case 1: include = i >= lit
            default: include = i == lit - 1
            }
            if !include { continue }
            let a = -Double.pi / 2 + 2 * Double.pi * Double(i) / Double(dots)
            let c = CGPoint(x: rect.midX + r * CGFloat(cos(a)), y: rect.midY + r * CGFloat(sin(a)))
            p.addEllipse(in: CGRect(x: c.x - dotR, y: c.y - dotR, width: dotR * 2, height: dotR * 2))
        }
        return p
    }
}

struct DotRing: View {
    var progress: Double
    var size: CGFloat = 120
    var dots = 40
    var color: Color = C.text
    var accentEnd = false
    var animate = true
    @State private var shown: Double = 0

    var body: some View {
        let dotR = size / CGFloat(dots) * 1.1
        let p = animate ? shown : progress
        ZStack {
            DotRingShape(progress: p, dots: dots, dotR: dotR, part: 1).fill(C.line2)
            DotRingShape(progress: p, dots: dots, dotR: dotR, part: 0).fill(color)
            if accentEnd { DotRingShape(progress: p, dots: dots, dotR: dotR, part: 2).fill(C.red) }
        }
        .frame(width: size, height: size)
        .onAppear { if animate { withAnimation(.easeOut(duration: 0.7)) { shown = progress } } }
        .onChange(of: progress) { if animate { withAnimation(.easeOut(duration: 0.7)) { shown = progress } } }
    }
}
