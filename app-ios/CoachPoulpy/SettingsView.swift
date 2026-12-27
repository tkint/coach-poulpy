import SwiftUI
import Shared

/// The screens Settings › Devices opens.
enum DeviceRoute: Hashable {
    case add
    /// One reading's details: its sources compared, and for steps the stride length.
    case liveData(Quantity)
    case device(String)
}

/// The You tab: You itself, and the pages it opens (Settings, Profile, Account and Devices). The account's screens open over
/// the tabs through `onAccount`.
struct SettingsView: View {
    @ObservedObject var settings: Observed<SettingsModel, SettingsUiState>
    @ObservedObject var account: Observed<AccountModel, AccountState>
    let onAccount: (String) -> Void
    @StateObject private var you: Observed<YouModel, YouState>
    @StateObject private var devices: Observed<DevicesModel, DevicesUiState>
    @StateObject private var today: Observed<TodayModel, TodayState>
    @StateObject private var profile: Observed<ProfileModel, ProfileUi>
    @StateObject private var weight: Observed<BodyModel, BodyUi>
    @StateObject private var height: Observed<BodyModel, BodyUi>
    @StateObject private var bluetooth = BluetoothGate()
    @Binding var path: NavigationPath

    init(
        graph: AppGraph,
        settings: Observed<SettingsModel, SettingsUiState>,
        account: Observed<AccountModel, AccountState>,
        path: Binding<NavigationPath>,
        onAccount: @escaping (String) -> Void
    ) {
        self.settings = settings
        self.account = account
        self.onAccount = onAccount
        _you = StateObject(wrappedValue: graph.observedYou())
        _devices = StateObject(wrappedValue: graph.observedDevices())
        _today = StateObject(wrappedValue: graph.observedToday())
        _profile = StateObject(wrappedValue: graph.observedProfile())
        _weight = StateObject(wrappedValue: graph.observedBody(.weight))
        _height = StateObject(wrappedValue: graph.observedBody(.height))
        _path = path
    }

    var body: some View {
        NavigationStack(path: $path) {
            YouView(you: you, account: account, profile: profile, today: today)
                .navigationDestination(for: SettingsPage.self) { page in
                    Group {
                        switch page {
                        case .settings: SettingsPageView(settings: settings, devices: devices)
                        case .profile: ProfileView(profile: profile, account: account, weight: weight, height: height, units: settings.value.units)
                        case .account: AccountPage(account: account, onFlow: onAccount)
                        case .accountPassword: AccountPasswordPage(account: account)
                        case .accountDevices: AccountDevicesPage(account: account)
                        case .accountExport: AccountExportPage(account: account)
                        case .devices:
                            DevicesList(devices: devices, bluetooth: bluetooth, onAdd: { path.append(DeviceRoute.add) })
                                .navigationTitle("settings.devices")
                                .navigationBarTitleDisplayMode(.inline)
                                .toolbar {
                                    ToolbarItem(placement: .navigationBarTrailing) {
                                        NavigationLink(value: DeviceRoute.add) {
                                            LucideIcon(.plus)
                                        }
                                        .accessibilityLabel(Text("devices.add"))
                                    }
                                }
                        case .dataSources, .stepsSources: DataSourcesView(devices: devices)
                        case .steps: StepsView(today: today)
                        }
                    }
                    // These pages take the whole screen, as drawn.
                    .toolbar(.hidden, for: .tabBar)
                }
                .navigationDestination(for: DeviceRoute.self) { route in
                    Group {
                        switch route {
                        case .add: DeviceAddView(devices: devices)
                        case .liveData(let quantity): LiveDataDetailsView(devices: devices, quantity: quantity)
                        case .device(let key): DeviceView(devices: devices, key: key)
                        }
                    }
                    .toolbar(.hidden, for: .tabBar)
                }
        }
    }
}

/// Settings, opened by the cog on You: Appearance, Region, Devices, App icon and About.
private struct SettingsPageView: View {
    @ObservedObject var settings: Observed<SettingsModel, SettingsUiState>
    @ObservedObject var devices: Observed<DevicesModel, DevicesUiState>
    @State private var appIcon = AppIcon.current
    @State private var pickingIcon = false

    var body: some View {
        let state = settings.value
        let model = settings.model
        List {
            Section {
                Menu {
                    Picker("settings.theme", selection: Binding(get: { state.theme }, set: { model.setTheme(theme: $0) })) {
                        Text("theme.system").tag(ThemeChoice.system)
                        Text("theme.light").tag(ThemeChoice.light)
                        Text("theme.dark").tag(ThemeChoice.dark)
                    }
                } label: {
                    row(.sunMoon, "settings.theme", L(themeKey(state.theme)), chevron: true)
                }
            } header: {
                Text("settings.appearance")
            } footer: {
                Text("settings.themeHint")
            }
            Section {
                // Language names stay in their own language, so anyone can find theirs.
                Menu {
                    Picker("settings.language", selection: Binding(get: { state.language }, set: {
                        model.setLanguage(language: $0)
                        AppLanguage.apply($0)
                    })) {
                        Text("language.system").tag(LanguageChoice.system)
                        Text(verbatim: "English").tag(LanguageChoice.english)
                        Text(verbatim: "Français").tag(LanguageChoice.french)
                    }
                } label: {
                    row(.languages, "settings.language", languageName(state.language), chevron: true)
                }
            } header: {
                Text("settings.region")
            }
            Section {
                Menu {
                    Picker("settings.units", selection: Binding(get: { state.units }, set: { model.setUnits(units: $0) })) {
                        Text("units.metric").tag(UnitSystem.metric)
                        Text("units.imperial").tag(UnitSystem.imperial)
                    }
                } label: {
                    row(.ruler, "settings.units", L(state.units == .metric ? "settings.unitsMetricLine" : "settings.unitsImperialLine"), chevron: true)
                }
            } footer: {
                // CLEANUP: the agreed mockup has no note about a new language; Android shows it in the language sheet. Move it into the iOS language menu or drop it.
                Text("settings.languageNextLaunch") + Text(verbatim: " ") + Text("settings.unitsHint")
            }
            Section("settings.app") {
                NavigationLink(value: SettingsPage.devices) { row(.gauge, "settings.devices", devicesLine()) }
            }
            Section {
                Button { pickingIcon = true } label: {
                    HStack(spacing: 12) {
                        Image(appIcon.drawing).resizable().scaledToFit().frame(width: 30, height: 30).scaleEffect(1.6).frame(width: 26).padding(.bottom, 4).accessibilityHidden(true)
                        VStack(alignment: .leading, spacing: 0) {
                            Text("settings.appIcon").font(.poulpy(.headline)).foregroundStyle(PoulpyColor.onSurface)
                            Text(appIcon.label).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                        }
                        Spacer()
                        LucideIcon(.chevronRight, size: 16).foregroundStyle(PoulpyColor.onSurfaceVariant.opacity(0.6))
                    }
                    .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                }
            }
            Section("settings.about") {
                row(.info, "settings.aboutApp", L("settings.aboutLine %@", Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—"))
            }
        }
        .navigationTitle("tab.settings")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $pickingIcon) {
            AppIconSheet(selected: appIcon) { picked in
                appIcon = picked
                picked.apply()
            }
        }
    }

    /// "3 connected · treadmill, foot pod, heart rate band", or that nothing was added.
    private func devicesLine() -> String {
        let known = devices.value.known
        if known.isEmpty { return L("settings.devicesNone") }
        var kinds: [String] = []
        for device in known {
            let name = kindLabel(device.kind).lowercased()
            if !kinds.contains(name) { kinds.append(name) }
        }
        let connected = known.filter { $0.status == .connected }.count
        if connected > 0 { return L("settings.devicesLine %lld %@", Int64(connected), kinds.joined(separator: ", ")) }
        return L("settings.devicesIdle %@", kinds.joined(separator: ", "))
    }

    /// A leading icon, a bold title with a line under it.
    private func row(_ symbol: Lucide, _ title: LocalizedStringKey, _ subtitle: String?, chevron: Bool = false) -> some View {
        HStack(spacing: 12) {
            LucideIcon(symbol, size: 24).foregroundStyle(PoulpyColor.primary).frame(width: 26)
            VStack(alignment: .leading, spacing: 0) {
                Text(title).font(.poulpy(.headline)).foregroundStyle(PoulpyColor.onSurface)
                if let subtitle { Text(subtitle).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant) }
            }
            if chevron {
                Spacer()
                LucideIcon(.chevronRight, size: 16).foregroundStyle(PoulpyColor.onSurfaceVariant.opacity(0.6))
            }
        }
        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
    }

    private func themeKey(_ theme: ThemeChoice) -> String {
        if theme == .light { return "theme.light" }
        return theme == .dark ? "theme.dark" : "theme.system"
    }

    private func languageName(_ language: LanguageChoice) -> String {
        if language == .english { return "English" }
        return language == .french ? "Français" : L("language.system")
    }
}

private struct DevicesList: View {
    @ObservedObject var devices: Observed<DevicesModel, DevicesUiState>
    @ObservedObject var bluetooth: BluetoothGate
    let onAdd: () -> Void

    var body: some View {
        let state = devices.value
        List {
            BluetoothProblems(bluetooth: bluetooth)
            if state.known.isEmpty {
                Section {
                    EmptyState(
                        title: Text("devices.emptyTitle"),
                        message: Text("devices.emptyBody") + Text(" ") + Text("devices.switchOn"),
                        button: Text("devices.addFirst"),
                        icon: .plus,
                        action: onAdd
                    )
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }
            } else {
                Section("devices.yours") {
                    ForEach(state.known, id: \.key) { device in
                        NavigationLink(value: DeviceRoute.device(device.key)) {
                            KnownRow(device: device) {
                                bluetooth.whenReady { devices.model.connect(key: device.key) }
                            }
                        }
                    }
                }
            }
            if AppleHealth.connected {
                Section("you.healthApps") {
                    Button {
                        if let url = URL(string: "x-apple-health://") { UIApplication.shared.open(url) }
                    } label: {
                        HStack(spacing: 12) {
                            LucideIcon(.heartHandshake).foregroundStyle(PoulpyColor.primary).accessibilityHidden(true)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("you.appleHealth").font(.poulpy(.headline)).foregroundStyle(PoulpyColor.onSurface)
                                Text("you.healthConnected").font(.poulpy(.footnote).weight(.bold)).foregroundStyle(PoulpyColor.success)
                                Text("you.healthReads").font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Section {
                NavigationLink(value: SettingsPage.dataSources) {
                    HStack(spacing: 12) {
                        LucideIcon(.slidersHorizontal)
                            .foregroundStyle(PoulpyColor.onPrimaryContainer)
                            .frame(width: 44, height: 44)
                            .background(PoulpyColor.primaryContainer, in: Circle())
                            .accessibilityHidden(true)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("devices.dataSources").font(.poulpy(.headline))
                            Text("devices.dataSourcesHint").font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        .onAppear {
            if BluetoothGate.wasAllowed {
                bluetooth.whenReady { devices.model.connectAutomatically() }
            }
        }
    }
}

private struct KnownRow: View {
    let device: KnownDeviceUi
    let onConnect: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            DeviceAvatar(kind: device.kind, on: device.status == .connected)
            VStack(alignment: .leading, spacing: 2) {
                Text(device.name).font(.poulpy(.headline))
                StatusLine(device: device)
                Text(device.provides.map(quantityLabel).joined(separator: ", "))
                    .font(.poulpy(.footnote))
                    .foregroundStyle(PoulpyColor.onSurfaceVariant)
            }
            Spacer(minLength: 0)
            if device.status == .idle || device.status == .failed {
                // Borderless, so a tap on it connects instead of opening the device.
                Button(LocalizedStringKey("devices.connect"), action: onConnect)
                    .buttonStyle(.borderless)
                    .font(.poulpy(.headline))
            }
        }
        .padding(.vertical, 4)
    }
}

private struct StatusLine: View {
    let device: KnownDeviceUi

    var body: some View {
        let connected = device.status == .connected
        HStack(spacing: 6) {
            if device.status == .connecting || device.status == .reconnecting {
                PoulpyLoader(size: 16)
            } else {
                Circle().fill(connected ? PoulpyColor.success : PoulpyColor.outline).frame(width: 8, height: 8)
            }
            Text([statusLabel(device.status), device.batteryPercent.map { L("devices.battery %lld", Int64($0.intValue)) }].compactMap { $0 }.joined(separator: " · "))
                .font(.custom(PoulpyFontFace.nunitoBold, size: 15, relativeTo: .subheadline))
                .foregroundStyle(connected ? PoulpyColor.success : PoulpyColor.onSurfaceVariant)
        }
    }
}

private struct DeviceAvatar: View {
    let kind: DeviceKind?
    let on: Bool
    var size: CGFloat = 44

    var body: some View {
        LucideIcon(kindIcon(kind))
            .foregroundStyle(on ? PoulpyColor.onPrimaryContainer : PoulpyColor.onSurfaceVariant)
            .frame(width: size, height: size)
            .background(on ? PoulpyColor.primaryContainer : PoulpyColor.surfaceVariant, in: Circle())
            .accessibilityHidden(true)
    }
}

private struct BluetoothProblems: View {
    @ObservedObject var bluetooth: BluetoothGate

    var body: some View {
        if bluetooth.isOff || bluetooth.isDenied {
            Section {
                if bluetooth.isOff {
                    Text("devices.bluetoothOff").foregroundStyle(PoulpyColor.error)
                }
                if bluetooth.isDenied {
                    Text("devices.permissionNeeded").foregroundStyle(PoulpyColor.error)
                    Button(LocalizedStringKey("devices.openSettings")) {
                        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    }
                }
            }
        }
    }
}

/// Searches for devices to add, for as long as the screen is open.
private struct DeviceAddView: View {
    @ObservedObject var devices: Observed<DevicesModel, DevicesUiState>
    @StateObject private var bluetooth = BluetoothGate()
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let state = devices.value
        List {
            BluetoothProblems(bluetooth: bluetooth)
            Section {
                VStack(spacing: 8) {
                    if state.scanning {
                        PoulpyLoader(size: 112)
                    }
                    Text("treadmill.scanning").font(PoulpyFont.headline).multilineTextAlignment(.center)
                    Text("devices.scanHint").multilineTextAlignment(.center)
                }
                .foregroundStyle(PoulpyColor.onPrimaryContainer)
                .frame(maxWidth: .infinity)
                .padding(.vertical, PoulpySpace.md)
                .listRowBackground(PoulpyColor.primaryContainer)
                if let error = state.error {
                    Text(error).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.error)
                }
            }
            if !state.found.isEmpty {
                Section("devices.found") {
                    ForEach(state.found, id: \.key) { device in
                        HStack(spacing: 12) {
                            DeviceAvatar(kind: device.kind, on: device.kind != nil)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(device.name).font(.poulpy(.headline))
                                Text(kindLabel(device.kind)).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                            }
                            Spacer(minLength: 0)
                            Button(LocalizedStringKey("devices.addOne")) {
                                devices.model.add(key: device.key)
                                dismiss()
                            }
                            .buttonStyle(PoulpyButtonStyle(.primary, size: .md))
                        }
                    }
                }
            }
            Section {
            } footer: {
                Text("devices.addedHidden")
            }
        }
        .navigationTitle("devices.add")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { bluetooth.whenReady { devices.model.startScan() } }
        .onDisappear { devices.model.stopScan() }
    }
}

/// One added device: what it sends and how steady its signal is, plus connect, auto-connect and forget.
private struct DeviceView: View {
    @ObservedObject var devices: Observed<DevicesModel, DevicesUiState>
    let key: String
    @StateObject private var bluetooth = BluetoothGate()
    @State private var confirmForget = false
    @Environment(\.dismiss) private var dismiss
    @Environment(\.unitSystem) private var units

    var body: some View {
        let state = devices.value
        let model = devices.model
        if let device = state.known.first(where: { $0.key == key }) {
            let connected = device.status == .connected
            List {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text([statusLabel(device.status), device.batteryPercent.map { L("devices.battery %lld", Int64($0.intValue)) }].compactMap { $0 }.joined(separator: " · "))
                            .font(.poulpy(.subheadline))
                            .foregroundStyle(PoulpyColor.onSurfaceVariant)
                        if let error = device.error {
                            Text(error).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.error)
                        }
                    }
                    .listRowBackground(Color.clear)
                    if let silent = device.notSharing.first {
                        NotSharingCard(quantity: silent) {
                            model.disconnect(key: device.key)
                            bluetooth.whenReady { model.connect(key: device.key) }
                        }
                    }
                }
                Section("devices.sends") {
                    ForEach(device.provides, id: \.self) { quantity in
                        let row = state.liveData.first(where: { $0.quantity == quantity })?.rows.first(where: { $0.key == device.key })
                        let silent = device.notSharing.contains(quantity)
                        let value = silent ? nil : row?.value.map { formatValue(quantity, $0.doubleValue, units) }
                        MeasureRow(
                            title: quantityLabel(quantity),
                            hint: connected ? sendsLine(device, row: row, silent: silent) : nil,
                            value: value ?? "—",
                            choice: device.measures.first(where: { $0.quantity == quantity }),
                            onUse: { model.useDevice(key: device.key, quantity: quantity, on: $0) }
                        )
                    }
                    if let battery = device.batteryPercent {
                        MeasureRow(title: L("devices.battery2"), hint: L("devices.batteryHint"), value: "\(battery.intValue)%")
                    }
                }
                Section {
                    NavigationLink(value: SettingsPage.dataSources) {
                        Text("devices.changeSources").font(.poulpy(.headline))
                    }
                }
                if connected, let signal = device.signal, device.notSharing.isEmpty {
                    Section("devices.signal") {
                        MeasureRow(title: L("devices.updateRate"), hint: nil, value: L("devices.updateRateValue %@", signal.updatesPerSecond.formatted(.number.precision(.fractionLength(1)))))
                        MeasureRow(title: L("devices.gaps"), hint: L("devices.gapsHint"), value: "\(signal.gaps)")
                    }
                }
                Section("settings.devices") {
                    Toggle(isOn: Binding(get: { device.autoConnect }, set: { model.setAutoConnect(key: device.key, on: $0) })) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("devices.autoConnect").font(.poulpy(.headline))
                            Text("devices.autoConnectHint").font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                        }
                    }
                }
                BluetoothProblems(bluetooth: bluetooth)
                Section {
                    if device.status == .idle || device.status == .failed {
                        Button(LocalizedStringKey("devices.connect")) {
                            bluetooth.whenReady { model.connect(key: device.key) }
                        }
                    } else {
                        Button(LocalizedStringKey("devices.disconnect")) { model.disconnect(key: device.key) }
                    }
                    Button(LocalizedStringKey("devices.forget"), role: .destructive) { confirmForget = true }
                }
            }
            .navigationTitle(device.name)
            .navigationBarTitleDisplayMode(.inline)
            .alert(L("devices.forgetTitle %@", device.name), isPresented: $confirmForget) {
                Button(LocalizedStringKey("devices.forget"), role: .destructive) {
                    model.forget(key: device.key)
                    dismiss()
                }
                Button(LocalizedStringKey("action.cancel"), role: .cancel) {}
            } message: {
                Text("devices.forgetBody")
            }
        } else {
            Color.clear.onAppear { dismiss() }
        }
    }

    /// How often the number comes: about once a second, every few seconds, or when it last came if it stopped.
    private func sendsLine(_ device: KnownDeviceUi, row: SourceRowUi?, silent: Bool) -> String {
        if silent { return row?.ageSeconds.map { L("devices.sendsLast %@", age($0.doubleValue)) } ?? L("devices.sendsNothing") }
        guard let rate = device.signal?.updatesPerSecond else { return L("devices.sendsNothing") }
        if rate >= 0.8 { return L("devices.sendsOnceASecond") }
        return L("devices.sendsEvery %@", "\(max(Int(1 / rate), 1))")
    }
}

private struct MeasureRow: View {
    let title: String
    let hint: String?
    let value: String
    var choice: DeviceMeasureUi? = nil
    var onUse: (Bool) -> Void = { _ in }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.poulpy(.headline))
                    if let hint { Text(hint).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant) }
                }
                Spacer()
                Text(value).font(.poulpy(.headline).weight(.heavy)).monospacedDigit()
            }
            if let choice {
                if choice.canChoose {
                    Toggle(isOn: Binding(get: { choice.isSource }, set: onUse)) {
                        Text("devices.useDevice").font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                    }
                } else {
                    Text("devices.used").font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                }
            }
        }
        .accessibilityElement(children: choice?.canChoose == true ? .contain : .combine)
    }
}

/// The device is connected but one of its numbers never comes: what to turn on, in crimson with an icon, never ember.
private struct NotSharingCard: View {
    let quantity: Quantity
    let onCheckAgain: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            LucideIcon(.circleExclamationPoint).foregroundStyle(PoulpyColor.error).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 6) {
                Text(L("devices.notSharingTitle %@", quantityLabel(quantity).lowercased())).font(.poulpy(.headline).weight(.heavy))
                Text(LocalizedStringKey(quantity == Quantity.heartRate ? "devices.notSharingHeart" : "devices.notSharingOther")).font(.poulpy(.subheadline))
                Button(LocalizedStringKey("devices.checkAgain"), action: onCheckAgain)
                    .buttonStyle(PoulpyButtonStyle(.secondary, size: .sm))
            }
        }
        .padding(.vertical, 6)
        .listRowBackground(PoulpyColor.error.opacity(0.12))
    }
}

/// Settings › Devices › Data sources: one card per reading, every device that sends it, one source picked.
private struct DataSourcesView: View {
    @ObservedObject var devices: Observed<DevicesModel, DevicesUiState>
    @Environment(\.unitSystem) private var units

    var body: some View {
        let state = devices.value
        let stride = devices.model.stride.meters?.doubleValue
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                ForEach(state.liveData, id: \.quantity) { card in
                    SourceCardView(title: cardTitle(card.quantity), link: card.hasDetails ? DeviceRoute.liveData(card.quantity) : nil) {
                        ForEach(card.rows, id: \.self) { row in
                            SourceRowView(quantity: card.quantity, row: row, stride: stride, units: units) {
                                devices.model.setSource(quantity: card.quantity, key: row.key)
                            }
                        }
                        if card.rows.isEmpty {
                            // A reading nothing sends yet: what can, so the screen shows everything the app reads.
                            VStack(alignment: .leading, spacing: 0) {
                                Text("devices.noSource").font(.custom(PoulpyFontFace.nunitoBold, size: 15, relativeTo: .subheadline))
                                Text(canSend(card.quantity)).font(.poulpy(.footnote))
                            }
                            .foregroundStyle(PoulpyColor.onSurfaceVariant)
                            .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
                            .padding(.horizontal, PoulpySpace.md)
                            .accessibilityElement(children: .combine)
                        }
                    }
                }
            }
            .padding(.horizontal, PoulpySpace.lg)
            .padding(.vertical, PoulpySpace.md)
        }
        .background(PoulpyColor.background)
        .navigationTitle("devices.dataSources")
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// One number's details: pick the source, compare the devices over the last minute, and for steps the stride length.
private struct LiveDataDetailsView: View {
    @ObservedObject var devices: Observed<DevicesModel, DevicesUiState>
    let quantity: Quantity
    @State private var calibrating = false
    @State private var distance = ""
    @State private var count = ""
    @State private var invalid = false
    @Environment(\.dismiss) private var dismiss
    @Environment(\.unitSystem) private var units

    var body: some View {
        // The state changes with every reading, so the details follow it.
        let _ = devices.value
        let model = devices.model
        let steps = quantity == Quantity.steps
        if let details = model.details(quantity: quantity) {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(LocalizedStringKey(steps ? "devices.stepsSub" : "devices.detailsSub")).font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                    SourceCardView(title: L("devices.sourceCard"), link: nil) {
                        ForEach(details.card.rows, id: \.self) { row in
                            SourceRowView(quantity: quantity, row: row, stride: details.strideMeters?.doubleValue, units: units) {
                                model.setSource(quantity: quantity, key: row.key)
                            }
                        }
                    }
                    SourceCardView(title: L(steps ? "devices.sinceStart" : "devices.last60"), link: nil) {
                        CompareChart(details: details, units: units)
                        if let gap = details.gap {
                            HStack {
                                Text("devices.biggestGap").font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                                Spacer()
                                let difference = formatValue(quantity, gap.difference, units)
                                Text(steps ? L("devices.gapSteps %@ %@", difference, gap.percent.formatted(.number.precision(.fractionLength(1)))) : difference)
                                    .font(.poulpy(.headline).weight(.heavy))
                            }
                            .padding(.top, 4)
                        }
                    }
                    if steps {
                        Text("devices.estimateLabel").textCase(.uppercase).font(PoulpyFont.label).kerning(1).foregroundStyle(PoulpyColor.onSurfaceVariant).padding(.horizontal, 4)
                        Button { calibrating = true } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("devices.strideTitle").font(.poulpy(.headline).weight(.heavy))
                                    Text(LocalizedStringKey(details.strideCalibrated ? "devices.strideCalibrated" : "devices.strideFromHeight")).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                                }
                                Spacer()
                                Text(details.strideMeters.map { strideText($0.doubleValue) } ?? "—").font(.poulpy(.headline).weight(.heavy))
                                LucideIcon(.chevronRight, size: 20).foregroundStyle(PoulpyColor.onSurfaceVariant)
                            }
                            .foregroundStyle(PoulpyColor.onSurface)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 12)
                            .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
                            .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, PoulpySpace.lg)
                .padding(.vertical, PoulpySpace.md)
            }
            .background(PoulpyColor.background)
            .navigationTitle(cardTitle(quantity))
            .navigationBarTitleDisplayMode(.inline)
            .alert(L("devices.strideCalibrate"), isPresented: $calibrating) {
                TextField(L("devices.strideDistance"), text: $distance).keyboardType(.decimalPad)
                TextField(L("devices.strideSteps"), text: $count).keyboardType(.numberPad)
                Button(LocalizedStringKey("devices.strideSave")) {
                    let meters = Double(distance.replacingOccurrences(of: ",", with: "."))
                    let counted = Int32(count)
                    invalid = !(meters != nil && counted != nil && model.calibrateStride(steps: counted!, distanceMeters: meters!))
                }
                if details.strideCalibrated {
                    Button(LocalizedStringKey("devices.strideReset")) { model.resetStride() }
                }
                Button(LocalizedStringKey("action.cancel"), role: .cancel) {}
            } message: {
                Text("devices.strideCalibrateBody")
            }
            .alert(L("devices.strideInvalid"), isPresented: $invalid) {
                Button(LocalizedStringKey("action.done")) { calibrating = true }
            }
        } else {
            Color.clear.onAppear { dismiss() }
        }
    }
}

/// A card of Data sources: its title, which opens the details when it has several sources, then its rows.
private struct SourceCardView<Content: View>: View {
    let title: String
    let link: DeviceRoute?
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: PoulpySpace.xs) {
            if let link {
                NavigationLink(value: link) { header(chevron: true) }.buttonStyle(.plain)
            } else {
                header(chevron: false)
            }
            content()
        }
        .padding(PoulpySpace.md)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
    }

    private func header(chevron: Bool) -> some View {
        HStack {
            Text(title).font(.custom(PoulpyFontFace.nunitoExtraBold, size: 16, relativeTo: .headline))
            Spacer()
            if chevron { LucideIcon(.chevronRight, size: 20).foregroundStyle(PoulpyColor.onSurfaceVariant) }
        }
        .foregroundStyle(PoulpyColor.onSurface)
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }
}

private struct SourceRowView: View {
    let quantity: Quantity
    let row: SourceRowUi
    let stride: Double?
    let units: UnitSystem
    let onPick: () -> Void

    var body: some View {
        Button(action: onPick) {
            HStack(spacing: PoulpySpace.md) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(rowTitle(row)).font(.custom(PoulpyFontFace.nunitoBold, size: 15, relativeTo: .subheadline))
                    if let detail = rowDetail(row, stride: stride) {
                        Text(detail).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                    }
                }
                Spacer(minLength: 0)
                Text(row.value.map { (row.origin == Origin.calculated ? "≈ " : "") + formatValue(quantity, $0.doubleValue, units) } ?? "—")
                    .font(.custom(PoulpyFontFace.nunitoExtraBold, size: 16, relativeTo: .headline))
                    .monospacedDigit()
                if row.selected { LucideIcon(.check, size: 20).foregroundStyle(PoulpyColor.primary) }
            }
            .foregroundStyle(PoulpyColor.onSurface)
            .padding(.horizontal, PoulpySpace.md)
            .padding(.vertical, PoulpySpace.sm)
            .frame(minHeight: 52)
            .background(row.selected ? PoulpyColor.primaryContainer.opacity(0.4) : Color.clear, in: RoundedRectangle(cornerRadius: PoulpyRadius.sm))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(row.selected ? [.isButton, .isSelected] : .isButton)
    }
}

private func rowTitle(_ row: SourceRowUi) -> String {
    switch row.kind {
    case .automatic: return L("devices.sourceAutomatic")
    case .phonePedometer: return L("devices.pedometerSource")
    case .cadenceEstimate: return L("devices.estimateSource")
    case .healthApp: return L("you.appleHealth")
    default: return row.name
    }
}

private func rowDetail(_ row: SourceRowUi, stride: Double?) -> String? {
    switch row.kind {
    case .automatic:
        if row.via == RowKind.device { return row.name }
        if row.via == RowKind.phonePedometer { return L("devices.pedometerSource") }
        if row.via == RowKind.cadenceEstimate { return L("devices.estimateSource") }
        if row.via == RowKind.healthApp { return L("you.appleHealth") }
        return nil
    case .phonePedometer: return L("devices.pedometerDetail")
    case .cadenceEstimate: return L("devices.estimateDetail %@", stride.map(strideText) ?? "—")
    case .healthApp: return L("devices.healthDetail")
    default:
        if !row.connected { return L("devices.statusIdle") }
        return row.ageSeconds.map { L("devices.ageMeasured %@", age($0.doubleValue)) } ?? L("devices.waitingMeasured")
    }
}

/// Every source of the number on one chart, the chosen one on top in the primary colour, the others dashed after the
/// second; steps since the start of the session, the others over the last minute.
private struct CompareChart: View {
    let details: LiveDataDetailsUi
    let units: UnitSystem

    var body: some View {
        let quantity = details.card.quantity
        let points = details.series.flatMap { $0.points }
        if !points.isEmpty {
            let (low, high) = scale(points.map { display(quantity, $0.value, units) })
            let times = points.map { $0.atMillis }
            let end = times.max() ?? 0
            let start = quantity == Quantity.steps ? (times.min() ?? 0) : end - Int64(LiveDataDetailsUi.Companion.shared.WINDOW_SECONDS) * 1000
            let span = Double(max(end - start, 1))
            let others = details.series.filter { !$0.chosen }
            VStack(alignment: .leading, spacing: 8) {
                HStack(alignment: .top, spacing: 6) {
                    VStack(alignment: .trailing) {
                        Text(axis(high))
                        Spacer(minLength: 0)
                        Text(axis((high + low) / 2))
                        Spacer(minLength: 0)
                        Text(axis(low))
                    }
                    .font(.poulpy(.caption2))
                    .foregroundStyle(PoulpyColor.onSurfaceVariant)
                    .frame(height: 130)
                    GeometryReader { geometry in
                        let size = geometry.size
                        ZStack {
                            ForEach([0.1, 0.5, 0.9] as [CGFloat], id: \.self) { fraction in
                                Path { path in
                                    path.move(to: CGPoint(x: 0, y: size.height * fraction))
                                    path.addLine(to: CGPoint(x: size.width, y: size.height * fraction))
                                }
                                .stroke(PoulpyColor.outline, lineWidth: 1)
                            }
                            ForEach(details.series.sorted { !$0.chosen && $1.chosen }, id: \.key) { series in
                                let dashed = !series.chosen && (others.firstIndex(of: series) ?? 0) >= 1
                                Path { path in
                                    for (index, point) in series.points.enumerated() {
                                        let x = min(max(Double(point.atMillis - start) / span, 0), 1) * size.width
                                        let y = (1 - (display(quantity, point.value, units) - low) / (high - low)) * size.height
                                        if index == 0 { path.move(to: CGPoint(x: x, y: y)) } else { path.addLine(to: CGPoint(x: x, y: y)) }
                                    }
                                }
                                .stroke(
                                    series.chosen ? PoulpyColor.primary : PoulpyColor.onSurfaceVariant,
                                    style: StrokeStyle(lineWidth: 3, lineCap: .round, dash: dashed ? [2, 6] : [])
                                )
                            }
                        }
                    }
                    .frame(height: 130)
                }
                HStack(spacing: 14) {
                    ForEach(details.series, id: \.key) { series in
                        HStack(spacing: 6) {
                            Circle().fill(series.chosen ? PoulpyColor.primary : PoulpyColor.onSurfaceVariant).frame(width: 10, height: 10)
                            Text(seriesLabel(series)).font(.poulpy(.footnote))
                        }
                    }
                }
            }
            .accessibilityElement(children: .combine)
        }
    }

    /// The lowest and highest values with a tenth of room around them, never a flat range.
    private func scale(_ values: [Double]) -> (Double, Double) {
        var low = values.min() ?? 0
        var high = values.max() ?? 1
        if high - low < 1e-6 {
            low -= 1
            high += 1
        }
        let pad = (high - low) * 0.1
        return (low - pad, high + pad)
    }

    private func seriesLabel(_ series: SourceSeriesUi) -> String {
        if series.key == DevicesModel.Companion.shared.PEDOMETER { return L("devices.pedometerSource") }
        if series.key == DevicesModel.Companion.shared.ESTIMATE { return L("devices.estimateSource") }
        if series.key == DevicesModel.Companion.shared.HEALTH_APP { return L("you.appleHealth") }
        return series.name
    }
}

/// What can send each reading, for a card with no source yet.
private func canSend(_ quantity: Quantity) -> String {
    switch quantity {
    case .speed: return L("devices.noSourceSpeed")
    case .heartRate: return L("devices.noSourceHeartRate")
    case .cadence: return L("devices.noSourceCadence")
    case .incline: return L("devices.noSourceIncline")
    case .energy: return L("devices.noSourceEnergy")
    case .power: return L("devices.noSourcePower")
    default: return L("devices.noSourceSteps")
    }
}

private func cardTitle(_ quantity: Quantity) -> String {
    quantity == Quantity.speed ? L("devices.cardSpeed") : quantityLabel(quantity)
}

/// A value in the person's units, for the chart's scale.
private func display(_ quantity: Quantity, _ value: Double, _ units: UnitSystem) -> Double {
    quantity == Quantity.speed ? Units.shared.speed(kmh: value, system: units).value : value
}

private func formatValue(_ quantity: Quantity, _ value: Double, _ units: UnitSystem) -> String {
    func decimal(_ v: Double, _ digits: Int) -> String { v.formatted(.number.precision(.fractionLength(digits))) }
    switch quantity {
    case .speed:
        let speed = Units.shared.speed(kmh: value, system: units)
        return "\(decimal(speed.value, Int(speed.decimals))) \(speed.unit)"
    case .heartRate: return decimal(value, 0) + " bpm"
    case .cadence: return decimal(value, 0) + " spm"
    case .incline: return decimal(value, 1) + " %"
    case .energy: return decimal(value, 0) + " kcal"
    case .power: return decimal(value, 0) + " W"
    default: return Int64(value).formatted(.number)
    }
}

private func axis(_ value: Double) -> String { value.formatted(.number.precision(.fractionLength(value >= 100 ? 0 : 1))) }

private func strideText(_ meters: Double) -> String { meters.formatted(.number.precision(.fractionLength(2))) + " m" }

/// "0.4 s" under a minute, else "2 min".
private func age(_ seconds: Double) -> String {
    seconds < 60 ? seconds.formatted(.number.precision(.fractionLength(1))) + " s" : "\(Int(seconds / 60)) min"
}

private func statusLabel(_ status: ConnectionStatus) -> String {
    switch status {
    case .connected: return L("devices.statusConnected")
    case .connecting: return L("devices.statusConnecting")
    case .reconnecting: return L("devices.statusReconnecting")
    case .failed: return L("devices.statusFailed")
    default: return L("devices.statusIdle")
    }
}

private func quantityLabel(_ quantity: Quantity) -> String {
    switch quantity {
    case .speed: return L("quantity.speed")
    case .heartRate: return L("quantity.heartRate")
    case .cadence: return L("quantity.cadence")
    case .incline: return L("quantity.incline")
    case .energy: return L("quantity.energy")
    case .steps: return L("quantity.steps")
    default: return L("quantity.power")
    }
}

private func kindLabel(_ kind: DeviceKind?) -> String {
    if kind == DeviceKind.treadmill { return L("kind.treadmill") }
    if kind == DeviceKind.footPod { return L("kind.footPod") }
    if kind == DeviceKind.heartRate { return L("kind.heartRate") }
    return L("kind.unknown")
}

private func kindIcon(_ kind: DeviceKind?) -> Lucide {
    guard let kind else { return .bluetooth }
    if kind == DeviceKind.heartRate { return .heartPulse }
    return kind == DeviceKind.footPod ? .footprints : .gauge
}

/// A localized string with printf-style arguments, as in Localizable.strings.
private func L(_ key: String, _ args: CVarArg...) -> String {
    String(format: NSLocalizedString(key, comment: ""), locale: Locale.current, arguments: args)
}
