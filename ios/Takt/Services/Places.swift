import CoreLocation
import MapKit

/// Places for routine blocks: arriving at one ticks the running block off, like the Android geofences.
@MainActor
final class PlacesService: NSObject, CLLocationManagerDelegate {
    static let shared = PlacesService()

    struct Hit: Identifiable {
        var id = UUID()
        var name: String
        var address: String
        var lat: Double
        var lon: Double
    }

    private let manager = CLLocationManager()
    private var monitor: CLMonitor?
    private var listening = false
    private var oneShot: [CheckedContinuation<CLLocation?, Never>] = []
    /// Bumped when permission changes, so screens can redraw.
    var onAuthChange: (() -> Void)?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    }

    var status: CLAuthorizationStatus { manager.authorizationStatus }
    var whenInUse: Bool { status == .authorizedWhenInUse || status == .authorizedAlways }
    var always: Bool { status == .authorizedAlways }

    func requestWhenInUse() { manager.requestWhenInUseAuthorization() }
    func requestAlways() { manager.requestAlwaysAuthorization() }

    nonisolated func locationManagerDidChangeAuthorization(_ m: CLLocationManager) {
        Task { @MainActor in
            self.onAuthChange?()
            await self.sync()
        }
    }

    nonisolated func locationManager(_ m: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        let loc = locations.last
        Task { @MainActor in self.finishOneShot(loc) }
    }

    nonisolated func locationManager(_ m: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in self.finishOneShot(nil) }
    }

    private func finishOneShot(_ loc: CLLocation?) {
        let waiting = oneShot
        oneShot = []
        waiting.forEach { $0.resume(returning: loc) }
    }

    /// Current position, or nil without permission.
    func here() async -> CLLocation? {
        guard whenInUse else { return nil }
        return await withCheckedContinuation { cont in
            oneShot.append(cont)
            if oneShot.count == 1 { manager.requestLocation() }
        }
    }

    // MARK: Monitoring

    /// Called at launch so region events that woke the app get handled.
    func start() {
        Task { await sync() }
    }

    private func ensureMonitor() async -> CLMonitor {
        if let monitor { return monitor }
        let m = await CLMonitor("takt-places")
        monitor = m
        if !listening {
            listening = true
            Task { [weak self] in
                do {
                    for try await event in await m.events where event.state == .satisfied {
                        if let id = Int64(event.identifier.replacingOccurrences(of: "place-", with: "")) {
                            await self?.entered(id)
                        }
                    }
                } catch {}
                self?.listening = false
            }
        }
        return m
    }

    /// Watches every place that a routine block uses.
    func sync() async {
        let f = Store.shared.f
        let used = Set(f.routine.compactMap(\.placeId))
        let places = f.places.filter { used.contains($0.id) }
        guard whenInUse || !places.isEmpty else { return }
        let m = await ensureMonitor()
        let want = Dictionary(places.map { ("place-\($0.id)", $0) }, uniquingKeysWith: { a, _ in a })
        for id in await m.identifiers where want[id] == nil { await m.remove(id) }
        guard always || whenInUse else { return }
        for (id, p) in want {
            let cond = CLMonitor.CircularGeographicCondition(
                center: CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon),
                radius: CLLocationDistance(max(p.radius, 100))
            )
            await m.add(cond, identifier: id, assuming: .unsatisfied)
        }
    }

    /// Blocks of today that want this place and are running now (or have no set time).
    static func activeFor(_ blocks: [RoutineBlock], _ placeId: Int64, now: Int = nowMin()) -> [RoutineBlock] {
        let d = LDate.today().dow
        return blocks.filter { $0.day == d && $0.placeId == placeId && ($0.untimed || (now >= $0.start - 15 && now <= $0.end)) }
    }

    /// You are at the place now: tick off what is running there.
    @discardableResult
    func arrived(_ placeId: Int64) -> [RoutineBlock] {
        let store = Store.shared
        store.reloadIfChanged()
        let day = LDate.today().e
        let f = store.f
        let hits = Self.activeFor(f.routine, placeId).filter { b in !f.done.contains { $0.blockId == b.id && $0.date == day && $0.verified } }
        guard !hits.isEmpty else { return [] }
        store.save { file in for b in hits { file.markDone(BlockDone(blockId: b.id, date: day, verified: true)) } }
        return hits
    }

    private func entered(_ placeId: Int64) async {
        guard let place = Store.shared.f.places.first(where: { $0.id == placeId }) else { return }
        let hits = arrived(placeId)
        if !hits.isEmpty {
            Notify.now(id: "geo\(placeId)", title: L("checked_in", place.name), body: hits.map(\.title).joined(separator: ", "), kind: "routine")
        }
    }

    /// Checks the current position against every place (when the app opens).
    func checkNow() async {
        guard whenInUse, let loc = await here() else { return }
        for p in Store.shared.f.places {
            let d = loc.distance(from: CLLocation(latitude: p.lat, longitude: p.lon))
            if d <= Double(max(p.radius, 100)) { arrived(p.id) }
        }
    }

    // MARK: Search

    static func search(_ q: String) async -> [Hit] {
        let req = MKLocalSearch.Request()
        req.naturalLanguageQuery = q
        req.resultTypes = [.address, .pointOfInterest]
        guard let res = try? await MKLocalSearch(request: req).start() else { return [] }
        return res.mapItems.prefix(8).map { item in
            let c = item.location.coordinate
            let address = item.address?.fullAddress ?? ""
            return Hit(name: item.name ?? address, address: address.replacingOccurrences(of: "\n", with: ", "), lat: c.latitude, lon: c.longitude)
        }
    }
}
