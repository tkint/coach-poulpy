import SwiftUI
import CoreBluetooth
import Security
import Shared

/// Remembers devices and settings between launches.
final class UserDefaultsStore: NSObject, KeyValueStore {
    func getString(key: String) -> String? { UserDefaults.standard.string(forKey: key) }

    func putString(key: String, value: String?) {
        if let value { UserDefaults.standard.set(value, forKey: key) } else { UserDefaults.standard.removeObject(forKey: key) }
    }
}

/// Keeps the sign-in in the Keychain, on this device only and readable once it was unlocked after a restart.
final class KeychainStore: NSObject, SecretStore {
    private let service = "ch.coachpoulpy.account"

    func getSecret(key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess, let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func putSecret(key: String, value: String?) {
        let match: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
        ]
        SecItemDelete(match as CFDictionary)
        guard let value, let data = value.data(using: .utf8) else { return }
        var item = match
        item[kSecValueData as String] = data
        item[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(item as CFDictionary, nil)
    }
}

/// Runs an action once Bluetooth is allowed and on. Kable turns off iOS's own "Turn on Bluetooth"
/// alert, so this manager keeps it: the system asks for access first, then to switch Bluetooth on.
final class BluetoothGate: NSObject, ObservableObject, CBCentralManagerDelegate {
    @Published private(set) var isOff = false
    @Published private(set) var isDenied = false
    private var manager: CBCentralManager?
    private var pending: (() -> Void)?

    /// True once the user allowed Bluetooth before, so connecting on its own never brings up a prompt.
    static var wasAllowed: Bool { CBCentralManager.authorization == .allowedAlways }

    func whenReady(_ action: @escaping () -> Void) {
        if let manager, manager.state == .poweredOn {
            action()
            return
        }
        pending = action
        if manager == nil {
            manager = CBCentralManager(delegate: self, queue: nil, options: [CBCentralManagerOptionShowPowerAlertKey: true])
        }
    }

    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        isOff = central.state == .poweredOff
        isDenied = central.state == .unauthorized
        if central.state == .poweredOn, let action = pending {
            pending = nil
            action()
        }
    }
}

/// The app-wide models. Devices, Live and Settings are shared by the whole app, so they are never closed.
extension AppGraph {
    func observedSettings() -> Observed<SettingsModel, SettingsUiState> {
        let model = settings(memory: UserDefaultsStore())
        return Observed(model, current: model.state.value as! SettingsUiState, watch: model.watch, close: { _ in })
    }

    /// You's statistics. Closed with the tab's screen, since it follows the database.
    func observedYou() -> Observed<YouModel, YouState> {
        let model = you(languageCode: Language.code, memory: UserDefaultsStore())
        return Observed(model, current: model.current, watch: model.watch, close: { $0.close() })
    }

    /// The Achievements page. Closed with the page, since it follows the database.
    func observedAchievements() -> Observed<AchievementsModel, AchievementsState> {
        let model = achievements(languageCode: Language.code, memory: UserDefaultsStore())
        return Observed(model, current: model.current, watch: model.watch, close: { $0.close() })
    }

    func observedProfile() -> Observed<ProfileModel, ProfileUi> {
        let model = profile(memory: UserDefaultsStore())
        return Observed(model, current: model.ui.value as! ProfileUi, watch: model.watch, close: { _ in })
    }

    /// One weight or height log. Closed with its screen, since each follows the database.
    func observedBody(_ metric: BodyMetric) -> Observed<BodyModel, BodyUi> {
        let model = body(metric: metric)
        return Observed(model, current: model.ui.value as! BodyUi, watch: model.watch, close: { $0.close() })
    }

    func observedDevices() -> Observed<DevicesModel, DevicesUiState> {
        let model = devices(memory: UserDefaultsStore())
        return Observed(model, current: model.state.value as! DevicesUiState, watch: model.watch, close: { _ in })
    }

    /// You's Today, one for the app: it follows the devices and the steps counted through the day.
    func observedToday() -> Observed<TodayModel, TodayState> {
        let model = today(memory: UserDefaultsStore())
        return Observed(model, current: model.current, watch: model.watch, close: { _ in })
    }

    func observedLive() -> Observed<LiveModel, LiveUiState> {
        let model = live(memory: UserDefaultsStore(), languageCode: Language.code)
        return Observed(model, current: model.state.value as! LiveUiState, watch: model.watch, close: { _ in })
    }
}

private struct UnitSystemKey: EnvironmentKey {
    static let defaultValue = UnitSystem.metric
}

extension EnvironmentValues {
    /// The units picked in Settings › General, for every screen that shows a distance or a speed.
    var unitSystem: UnitSystem {
        get { self[UnitSystemKey.self] }
        set { self[UnitSystemKey.self] = newValue }
    }
}

enum AppLanguage {
    /// iOS reads the app's language at launch, so a change shows the next time the app opens.
    static func apply(_ choice: LanguageChoice) {
        if let code = choice.code {
            UserDefaults.standard.set([code], forKey: "AppleLanguages")
        } else {
            UserDefaults.standard.removeObject(forKey: "AppleLanguages")
        }
    }
}

extension ThemeChoice {
    var colorScheme: ColorScheme? {
        switch self {
        case .light: return .light
        case .dark: return .dark
        default: return nil
        }
    }
}

extension Measure {
    /// "5.20 km", in the phone's number format.
    var text: String { "\(value.formatted(.number.precision(.fractionLength(Int(decimals))))) \(unit)" }
}
