import NetworkExtension

/// The iOS blocker: an encrypted DNS setting that points at Cloudflare's family resolver.
/// iOS installs it, but the person has to pick it once in Settings > General > VPN & Device Management > DNS.
@MainActor
enum BlockerService {
    static let servers = ["1.1.1.3", "1.0.0.3", "2606:4700:4700::1113", "2606:4700:4700::1003"]
    static let url = URL(string: "https://family.cloudflare-dns.com/dns-query")!

    enum State { case off, installed, on }

    static var manager: NEDNSSettingsManager { NEDNSSettingsManager.shared() }

    static func state() async -> State {
        do { try await manager.loadFromPreferences() } catch { return .off }
        if manager.dnsSettings == nil { return .off }
        return manager.isEnabled ? .on : .installed
    }

    static func install() async throws {
        try await manager.loadFromPreferences()
        let s = NEDNSOverHTTPSSettings(servers: servers)
        s.serverURL = url
        manager.dnsSettings = s
        manager.localizedDescription = L("blocker_title")
        try await manager.saveToPreferences()
        Prefs.shared.blocker = true
    }

    static func remove() async {
        try? await manager.loadFromPreferences()
        try? await manager.removeFromPreferences()
        Prefs.shared.blocker = false
    }
}
