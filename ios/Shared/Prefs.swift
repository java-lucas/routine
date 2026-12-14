import Foundation
import Observation

enum AppGroup {
    /// Set in project.yml (APP_GROUP) and read from Info.plist, so it only lives in one place.
    static let id: String = Bundle.main.object(forInfoDictionaryKey: "AppGroup") as? String ?? "group.com.cuda.takt"
    static var defaults: UserDefaults { UserDefaults(suiteName: id) ?? .standard }
    static var container: URL {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: id)
            ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
    }
}

/// Settings, kept in the app group so widgets and extensions see them too. Same keys and
/// defaults as the Android app.
@Observable
final class Prefs {
    static let shared = Prefs()

    @ObservationIgnored private let d: UserDefaults

    private static func i(_ d: UserDefaults, _ k: String, _ def: Int) -> Int { d.object(forKey: k) as? Int ?? def }
    private static func l(_ d: UserDefaults, _ k: String, _ def: Int64) -> Int64 { (d.object(forKey: k) as? NSNumber)?.int64Value ?? def }
    private static func b(_ d: UserDefaults, _ k: String, _ def: Bool) -> Bool { d.object(forKey: k) as? Bool ?? def }
    private static func s(_ d: UserDefaults, _ k: String, _ def: String) -> String { d.string(forKey: k) ?? def }

    var name: String { didSet { d.set(name, forKey: "name") } }
    var use24h: Bool { didSet { d.set(use24h, forKey: "use24h") } }
    var haptics: Bool { didSet { d.set(haptics, forKey: "haptics") } }
    var timetableSeeded: Bool { didSet { d.set(timetableSeeded, forKey: "timetableSeeded") } }
    /// "" = system, "en", "de"
    var lang: String { didSet { d.set(lang, forKey: "lang") } }

    // Trackers
    var stepGoal: Int { didSet { d.set(stepGoal, forKey: "stepGoal") } }
    var waterGoal: Int { didSet { d.set(waterGoal, forKey: "waterGoal") } }
    var screenGoalMin: Int { didSet { d.set(screenGoalMin, forKey: "screenGoal") } }

    // Sleep and lock screen
    var autoSleep: Bool { didSet { d.set(autoSleep, forKey: "autoSleep") } }
    var nowCard: Bool { didSet { d.set(nowCard, forKey: "nowCard") } }

    // Places
    var placeNudgeMin: Int { didSet { d.set(placeNudgeMin, forKey: "placeNudge") } }

    // Site blocker
    var blocker: Bool { didSet { d.set(blocker, forKey: "blocker") } }
    var blockerDelaySec: Int { didSet { d.set(blockerDelaySec, forKey: "blockerDelay") } }

    // School
    var abWeeks: Bool { didSet { d.set(abWeeks, forKey: "abWeeks") } }
    /// Epoch day of a Monday that is in an A week.
    var abRef: Int64 { didSet { d.set(abRef, forKey: "abRef") } }
    var lessonRemind: Bool { didSet { d.set(lessonRemind, forKey: "lessonRemind") } }
    var lessonRemindMin: Int { didSet { d.set(lessonRemindMin, forKey: "lessonRemindMin") } }
    var homeworkRemind: Bool { didSet { d.set(homeworkRemind, forKey: "homeworkRemind") } }
    var homeworkRemindAt: Int { didSet { d.set(homeworkRemindAt, forKey: "homeworkRemindAt") } }
    var examRemind: Bool { didSet { d.set(examRemind, forKey: "examRemind") } }
    /// 0 = 1..6, 1 = 15 points
    var gradeSystem: Int { didSet { d.set(gradeSystem, forKey: "gradeSystem") } }

    // Sleep
    var bedtime: Bool { didSet { d.set(bedtime, forKey: "bedtime") } }
    var bedtimeAt: Int { didSet { d.set(bedtimeAt, forKey: "bedtimeAt") } }
    var bedtimeBefore: Int { didSet { d.set(bedtimeBefore, forKey: "bedtimeBefore") } }
    var sleepGoalMin: Int { didSet { d.set(sleepGoalMin, forKey: "sleepGoal") } }
    var sleepStart: Int64 { didSet { d.set(sleepStart, forKey: "sleepStart") } }

    // Alarm defaults
    var defSnooze: Int { didSet { d.set(defSnooze, forKey: "defSnooze") } }
    var defRamp: Int { didSet { d.set(defRamp, forKey: "defRamp") } }

    // Focus
    var focusMin: Int { didSet { d.set(focusMin, forKey: "focusMin") } }
    var shortBreakMin: Int { didSet { d.set(shortBreakMin, forKey: "shortBreak") } }
    var longBreakMin: Int { didSet { d.set(longBreakMin, forKey: "longBreak") } }
    var focusEndAt: Int64 { didSet { d.set(focusEndAt, forKey: "focusEndAt") } }
    /// 0 focus, 1 short, 2 long
    var focusPhase: Int { didSet { d.set(focusPhase, forKey: "focusPhase") } }
    var focusRound: Int { didSet { d.set(focusRound, forKey: "focusRound") } }
    var focusPausedLeft: Int64 { didSet { d.set(focusPausedLeft, forKey: "focusPausedLeft") } }

    // Stopwatch
    var swStart: Int64 { didSet { d.set(swStart, forKey: "swStart") } }
    var swAccum: Int64 { didSet { d.set(swAccum, forKey: "swAccum") } }
    var swLaps: String { didSet { d.set(swLaps, forKey: "swLaps") } }

    // iOS only
    /// Set when an alarm with a challenge was stopped: the app opens straight to the challenge.
    var challengeAlarm: Int64 { didSet { d.set(challengeAlarm, forKey: "challengeAlarm") } }
    /// Show the morning briefing when the app opens before this time (epoch millis).
    var briefingUntil: Int64 { didSet { d.set(briefingUntil, forKey: "briefingUntil") } }

    init(defaults: UserDefaults = AppGroup.defaults) {
        let d = defaults
        self.d = d
        name = Self.s(d, "name", "")
        use24h = Self.b(d, "use24h", true)
        haptics = Self.b(d, "haptics", true)
        timetableSeeded = Self.b(d, "timetableSeeded", false)
        lang = Self.s(d, "lang", "")
        stepGoal = Self.i(d, "stepGoal", 8000)
        waterGoal = Self.i(d, "waterGoal", 8)
        screenGoalMin = Self.i(d, "screenGoal", 180)
        autoSleep = Self.b(d, "autoSleep", true)
        nowCard = Self.b(d, "nowCard", true)
        placeNudgeMin = Self.i(d, "placeNudge", 10)
        blocker = Self.b(d, "blocker", false)
        blockerDelaySec = Self.i(d, "blockerDelay", 60)
        abWeeks = Self.b(d, "abWeeks", false)
        abRef = Self.l(d, "abRef", 0)
        lessonRemind = Self.b(d, "lessonRemind", false)
        lessonRemindMin = Self.i(d, "lessonRemindMin", 5)
        homeworkRemind = Self.b(d, "homeworkRemind", true)
        homeworkRemindAt = Self.i(d, "homeworkRemindAt", 17 * 60)
        examRemind = Self.b(d, "examRemind", true)
        gradeSystem = Self.i(d, "gradeSystem", 0)
        bedtime = Self.b(d, "bedtime", false)
        bedtimeAt = Self.i(d, "bedtimeAt", 22 * 60 + 30)
        bedtimeBefore = Self.i(d, "bedtimeBefore", 30)
        sleepGoalMin = Self.i(d, "sleepGoal", 8 * 60)
        sleepStart = Self.l(d, "sleepStart", 0)
        defSnooze = Self.i(d, "defSnooze", 5)
        defRamp = Self.i(d, "defRamp", 30)
        focusMin = Self.i(d, "focusMin", 25)
        shortBreakMin = Self.i(d, "shortBreak", 5)
        longBreakMin = Self.i(d, "longBreak", 15)
        focusEndAt = Self.l(d, "focusEndAt", 0)
        focusPhase = Self.i(d, "focusPhase", 0)
        focusRound = Self.i(d, "focusRound", 0)
        focusPausedLeft = Self.l(d, "focusPausedLeft", 0)
        swStart = Self.l(d, "swStart", 0)
        swAccum = Self.l(d, "swAccum", 0)
        swLaps = Self.s(d, "swLaps", "")
        challengeAlarm = Self.l(d, "challengeAlarm", 0)
        briefingUntil = Self.l(d, "briefingUntil", 0)
    }

    /// Picks up values an extension or intent wrote while the app was in the background.
    func reload() {
        let f = Prefs(defaults: d)
        if sleepStart != f.sleepStart { sleepStart = f.sleepStart }
        if challengeAlarm != f.challengeAlarm { challengeAlarm = f.challengeAlarm }
        if briefingUntil != f.briefingUntil { briefingUntil = f.briefingUntil }
        if focusEndAt != f.focusEndAt { focusEndAt = f.focusEndAt }
    }

    // Small JSON blobs that only the app itself uses.
    func json<T: Decodable>(_ key: String, _ type: T.Type) -> T? {
        guard let data = d.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(type, from: data)
    }

    func setJson<T: Encodable>(_ key: String, _ value: T) {
        d.set(try? JSONEncoder().encode(value), forKey: key)
    }
}
