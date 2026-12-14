import SwiftUI

/// Icons you can put on blocks, events, habits and to-dos. Stored by the same names as on Android,
/// drawn with SF Symbols.
enum AppIcons {
    static let all: [(String, String)] = [
        ("gym", "dumbbell"), ("run", "figure.run"), ("bike", "bicycle"),
        ("swim", "figure.pool.swim"), ("ball", "soccerball"), ("basket", "basketball"),
        ("school", "graduationcap"), ("book", "book"), ("pen", "pencil"),
        ("code", "chevron.left.forwardslash.chevron.right"), ("laptop", "laptopcomputer"), ("game", "gamecontroller"),
        ("music", "music.note"), ("guitar", "pianokeys"), ("mic", "mic"),
        ("camera", "camera"), ("art", "paintpalette"), ("movie", "film"),
        ("food", "fork.knife"), ("coffee", "cup.and.saucer"), ("cook", "frying.pan"),
        ("water", "drop"), ("pill", "pills"), ("heart", "heart"),
        ("sleep", "moon"), ("sun", "sun.max"), ("shower", "shower"),
        ("clean", "bubbles.and.sparkles"), ("shop", "cart"), ("money", "creditcard"),
        ("work", "briefcase"), ("call", "phone"), ("chat", "bubble.left"),
        ("friends", "person.2"), ("home", "house"), ("car", "car"),
        ("bus", "bus"), ("walk", "figure.walk"), ("dog", "pawprint"),
        ("plant", "leaf"), ("spa", "figure.mind.and.body"), ("brain", "brain.head.profile"),
        ("star", "star"), ("flag", "flag"), ("bolt", "bolt"),
        ("place", "mappin.and.ellipse"), ("event", "calendar"), ("alarm", "alarm"),
    ]
    private static let map = Dictionary(all, uniquingKeysWith: { a, _ in a })

    static func symbol(_ name: String?) -> String? {
        guard let name, !name.isEmpty else { return nil }
        return map[name]
    }
}

/// Small square with the icon, or nothing when there is none.
struct IconChip: View {
    var name: String
    var color: Color = C.text
    var size: CGFloat = 32

    var body: some View {
        if let s = AppIcons.symbol(name) {
            Image(systemName: s)
                .font(.system(size: size * 0.5))
                .foregroundStyle(color)
                .frame(width: size, height: size)
                .background(C.surface2, in: RoundedRectangle(cornerRadius: 10))
        }
    }
}

struct IconPicker: View {
    var selected: String
    var onSelect: (String) -> Void

    var body: some View {
        Flow(spacing: 8) {
            Image(systemName: "nosign").font(.system(size: 18)).foregroundStyle(C.faint)
                .frame(width: 44, height: 44)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected.isEmpty ? C.text : C.line2, lineWidth: 1))
                .press(.tick) { onSelect("") }
            ForEach(AppIcons.all, id: \.0) { item in
                let on = item.0 == selected
                Image(systemName: item.1).font(.system(size: 19))
                    .foregroundStyle(on ? C.bg : C.text)
                    .frame(width: 44, height: 44)
                    .background(on ? C.text : C.surface2, in: RoundedRectangle(cornerRadius: 12))
                    .press(.tick) { onSelect(item.0) }
                    .accessibilityLabel(item.0)
            }
        }
    }
}
