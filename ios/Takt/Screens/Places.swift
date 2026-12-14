import CoreLocation
import MapKit
import SwiftUI

struct PlacesScreen: View {
    var back: () -> Void
    @State private var editing: Place?

    var body: some View {
        let places = Store.shared.f.places
        Page(L("places"), accent: Hue.place, sub: L("places_sub"), onBack: back, onAdd: { editing = Place() }) {
            LocationPermsCard()
            if places.isEmpty { Empty(L("no_places"), icon: "mappin.and.ellipse", accent: Hue.place) }
            ForEach(Array(places.enumerated()), id: \.element.id) { i, p in
                ListRow(p.name, p.address.isEmpty ? nil : p.address, onTap: { editing = p }, lead: {
                    Image(systemName: "mappin.and.ellipse").foregroundStyle(C.text)
                })
                .appear(i)
            }
        }
        .sheet(item: $editing) { PlaceEditor(initial: $0) }
    }
}

/// Asks for location, then for "Always" so arrivals count with Takt closed.
struct LocationPermsCard: View {
    @State private var tick = 0

    var body: some View {
        let s = PlacesService.shared
        let _ = tick
        if !s.always {
            Card {
                Text(L(s.whenInUse ? "loc_bg_perm" : "loc_perm")).font(.tTitle)
                Text(L(s.whenInUse ? "ios_loc_always" : "loc_perm_text")).foregroundStyle(C.dim).padding(.top, 6)
                Btn(L(s.status == .denied ? "open_settings" : "allow")) {
                    switch s.status {
                    case .notDetermined: s.requestWhenInUse()
                    case .authorizedWhenInUse: s.requestAlways()
                    default:
                        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    }
                }
                .padding(.top, 12)
            }
            .padding(.bottom, 16)
            .onAppear { s.onAuthChange = { tick += 1 } }
        }
    }
}

struct PlaceEditor: View {
    var initial: Place
    @State private var p: Place
    @State private var query = ""
    @State private var hits: [PlacesService.Hit] = []
    @State private var searching = false
    @State private var camera: MapCameraPosition
    @Environment(\.dismiss) private var dismiss

    init(initial: Place) {
        self.initial = initial
        _p = State(initialValue: initial)
        let has = initial.lat != 0 || initial.lon != 0
        let center = has ? CLLocationCoordinate2D(latitude: initial.lat, longitude: initial.lon) : CLLocationCoordinate2D(latitude: 51.1, longitude: 10.4)
        _camera = State(initialValue: .region(MKCoordinateRegion(center: center, latitudinalMeters: has ? 800 : 900_000, longitudinalMeters: has ? 800 : 900_000)))
    }

    private var hasPin: Bool { p.lat != 0 || p.lon != 0 }

    private func moveTo(_ lat: Double, _ lon: Double) {
        p.lat = lat; p.lon = lon
        withAnimation {
            camera = .region(MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: lat, longitude: lon), latitudinalMeters: 800, longitudinalMeters: 800))
        }
    }

    var body: some View {
        SheetBody(title: L(initial.id == 0 ? "new_place" : "edit_place")) {
            Field(L("search_address"), $query)
            if searching { Label("[SEARCHING]") }
            ForEach(hits) { h in
                ListRow(h.name, h.address, onTap: {
                    if p.name.isEmpty { p.name = h.name }
                    p.address = h.address
                    moveTo(h.lat, h.lon)
                    query = ""; hits = []
                })
            }
            GhostBtn(L("use_my_location"), icon: "location") {
                Task {
                    if !PlacesService.shared.whenInUse { PlacesService.shared.requestWhenInUse() }
                    if let loc = await PlacesService.shared.here() { moveTo(loc.coordinate.latitude, loc.coordinate.longitude) }
                }
            }
            MapReader { proxy in
                Map(position: $camera) {
                    if hasPin {
                        let c = CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon)
                        MapCircle(center: c, radius: CLLocationDistance(p.radius))
                            .foregroundStyle(C.red.opacity(0.2))
                            .stroke(C.red, lineWidth: 2)
                        Annotation("", coordinate: c) {
                            Circle().fill(C.red).frame(width: 14, height: 14).overlay(Circle().stroke(.white, lineWidth: 2))
                        }
                    }
                }
                .mapStyle(.standard(pointsOfInterest: .excludingAll))
                .onTapGesture { pt in
                    if let c = proxy.convert(pt, from: .local) { p.lat = c.latitude; p.lon = c.longitude }
                }
            }
            .frame(height: 280)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .environment(\.colorScheme, .dark)
            Label(L("tap_map"))
            Field(L("name"), $p.name)
            Stepper2(L("radius"), p.radius, 50...1000, step: 50, format: { "\($0) m" }) { p.radius = $0 }
            SheetActions(
                saveEnabled: !p.name.trimmingCharacters(in: .whitespaces).isEmpty && hasPin,
                onSave: {
                    let v = p
                    Store.shared.save { $0.upsert(v) }
                    if !PlacesService.shared.always { PlacesService.shared.requestAlways() }
                    dismiss()
                },
                onDelete: initial.id == 0 ? nil : {
                    let id = initial.id
                    Store.shared.save { f in
                        for i in f.routine.indices where f.routine[i].placeId == id { f.routine[i].placeId = nil }
                        f.places.removeAll { $0.id == id }
                    }
                    dismiss()
                }
            )
        }
        .task(id: query) {
            guard query.count >= 3 else { hits = []; return }
            try? await Task.sleep(for: .milliseconds(500))
            if Task.isCancelled { return }
            searching = true
            hits = await PlacesService.search(query)
            searching = false
        }
    }
}
