import CoreMotion
import Foundation

/// Step counting through the motion coprocessor. iOS keeps 7 days of history, so a sample
/// writes today and fills in the days before.
@MainActor
final class Steps {
    static let shared = Steps()
    private let pedometer = CMPedometer()
    private var liveHandler: ((Int) -> Void)?

    static var available: Bool { CMPedometer.isStepCountingAvailable() }
    static var authorized: Bool { CMPedometer.authorizationStatus() == .authorized }
    static var denied: Bool { [.denied, .restricted].contains(CMPedometer.authorizationStatus()) }

    static func km(_ steps: Int) -> Double { Double(steps) * 0.000_75 }
    static func kcal(_ steps: Int) -> Int { Int(Double(steps) * 0.04) }

    private func count(_ day: LDate) async -> Int? {
        guard Steps.available else { return nil }
        let start = day.at(0)
        let end = min(day.plus(1).at(0), Date())
        return await withCheckedContinuation { cont in
            pedometer.queryPedometerData(from: start, to: end) { data, _ in
                cont.resume(returning: data?.numberOfSteps.intValue)
            }
        }
    }

    /// Reads the last 7 days into the day logs. Also asks for access the first time.
    func sample() async {
        var counts: [Int64: Int] = [:]
        for i in 0..<7 {
            let d = LDate.today().minus(i)
            if let n = await count(d) { counts[d.e] = n }
        }
        guard !counts.isEmpty else { return }
        let store = Store.shared
        let changed = counts.contains { store.f.dayLog($0.key).steps != $0.value }
        guard changed else { return }
        store.save { f in
            for (day, n) in counts {
                var log = f.dayLog(day)
                log.steps = n
                f.upsert(log)
            }
        }
    }

    /// Live count for today while a screen is open.
    func startLive(_ onSteps: @escaping (Int) -> Void) {
        guard Steps.available else { return }
        liveHandler = onSteps
        pedometer.startUpdates(from: LDate.today().at(0)) { data, _ in
            guard let n = data?.numberOfSteps.intValue else { return }
            Task { @MainActor in Steps.shared.liveHandler?(n) }
        }
    }

    func stopLive() {
        pedometer.stopUpdates()
        liveHandler = nil
        Task { await sample() }
    }
}
