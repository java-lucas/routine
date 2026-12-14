import Foundation

/// English and Deutsch, switchable inside the app like on Android. Strings come from the Android
/// resources (Localizable.strings, generated) plus a few iOS-only ones (iOS.strings).
enum L10n {
    private static var cache: (String, Bundle)?

    /// The language in use: the one picked in settings, else the phone's if it is German.
    static var code: String {
        let picked = Prefs.shared.lang
        if !picked.isEmpty { return picked }
        return Locale.preferredLanguages.first?.hasPrefix("de") == true ? "de" : "en"
    }

    static var locale: Locale { Locale(identifier: code == "de" ? "de_DE" : "en_GB") }

    static var bundle: Bundle {
        let c = code
        if let cached = cache, cached.0 == c { return cached.1 }
        let b = Bundle.main.path(forResource: c, ofType: "lproj").flatMap { Bundle(path: $0) } ?? .main
        cache = (c, b)
        return b
    }

    static func raw(_ key: String) -> String {
        let s = bundle.localizedString(forKey: key, value: "\u{1}", table: nil)
        if s != "\u{1}" { return s }
        let t = bundle.localizedString(forKey: key, value: "\u{1}", table: "iOS")
        return t == "\u{1}" ? key : t
    }
}

/// Looks up a string by its Android key and fills in the arguments.
func L(_ key: String, _ args: CVarArg...) -> String {
    let f = L10n.raw(key)
    return args.isEmpty ? f : String(format: f, locale: L10n.locale, arguments: args)
}

/// Plural strings (Android <plurals>): `key.one` or `key.other`.
func LP(_ key: String, _ n: Int) -> String {
    String(format: L10n.raw(n == 1 ? "\(key).one" : "\(key).other"), locale: L10n.locale, n)
}
