import SwiftUI
import Shared

/// The tabs, in order. Each label lives in Localizable.strings under its tab.* key.
private enum AppTab: Hashable { case home, library, you }

struct RootView: View {
    let graph: AppGraph
    let account: AccountModel
    @StateObject private var settings: Observed<SettingsModel, SettingsUiState>
    @StateObject private var accountState: Observed<AccountModel, AccountState>
    @StateObject private var confirmedElsewhere: Observed<AccountModel, Bool>
    @Environment(\.scenePhase) private var scenePhase
    /// Listens for the email link opened on another device, while the app is in front and the email waits.
    @State private var watchingConfirmation: Cancellable?
    /// A sign-in, sign-up or email-link screen shown over the tabs.
    @State private var accountFlow: AccountFlowStart?
    /// Email confirmed, in a sheet over the tabs.
    @State private var emailConfirmed = false
    /// Email confirmed waits for the account screens to close, since a sheet can't show under them.
    @State private var confirmedAfterFlow = false
    @State private var tab = AppTab.home
    @State private var librarySection = LibrarySection.workouts
    @State private var settingsPath = NavigationPath()
    /// Devices opened from Live: going back from that page returns to Live, not to Settings.
    @State private var devicesFromLive = false
    /// Live over the tabs, from Record on Home or a recording left open.
    @State private var liveOpen = false
    @State private var incoming: IncomingWorkoutFile?

    init(graph: AppGraph, account: AccountModel) {
        self.graph = graph
        self.account = account
        _settings = StateObject(wrappedValue: graph.observedSettings())
        _accountState = StateObject(wrappedValue: account.observedState())
        _confirmedElsewhere = StateObject(wrappedValue: account.observedConfirmedElsewhere())
    }

    var body: some View {
        TabView(selection: $tab) {
            HomeView(graph: graph, onOpenLibrary: {
                librarySection = .workouts
                tab = .library
            }, onOpenLive: { liveOpen = true })
                .tabItem { Label("tab.home", lucide: .house) }
                .tag(AppTab.home)
            LibraryView(graph: graph, section: $librarySection)
                .tabItem { Label("tab.library", lucide: .libraryBig) }
                .tag(AppTab.library)
            SettingsView(graph: graph, settings: settings, account: accountState, path: $settingsPath) { step in
                accountFlow = AccountFlowStart(step: step)
            }
                .tabItem { Label("tab.you", lucide: .userRound) }
                .tag(AppTab.you)
        }
        // Recording a walk or run takes the whole display, with a way back to Home; recording goes on after closing.
        .fullScreenCover(isPresented: $liveOpen) {
            LiveView(graph: graph, onManageDevices: {
                devicesFromLive = true
                settingsPath = NavigationPath([SettingsPage.settings, SettingsPage.devices])
                tab = .you
                liveOpen = false
            }, onClose: { liveOpen = false })
        }
        .onChange(of: settingsPath.count) { count in
            if devicesFromLive && count < 2 {
                devicesFromLive = false
                tab = .home
                liveOpen = true
            }
        }
        // Text without its own font (list rows, buttons, forms) is set in Nunito.
        .font(.poulpy(.body))
        .environment(\.unitSystem, settings.value.units)
        .preferredColorScheme(settings.value.theme.colorScheme)
        // An account email link opens its screen over Settings; a .poulpyworkout file opened from another app opens in the builder, or says why it can’t.
        .onOpenURL { url in
            if let step = accountStep(for: url) {
                openFromLink(step)
            } else {
                incoming = IncomingWorkoutFile(url: url)
            }
        }
        .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { activity in
            if let url = activity.webpageURL, let step = accountStep(for: url) { openFromLink(step) }
        }
        .fullScreenCover(item: $accountFlow, onDismiss: {
            if confirmedAfterFlow {
                confirmedAfterFlow = false
                emailConfirmed = true
            }
        }) { start in
            AccountFlowView(account: account, start: start.step, onClose: { accountFlow = nil }, onConfirmed: showConfirmed)
        }
        .sheet(isPresented: $emailConfirmed) { EmailConfirmedSheet(account: account) }
        .modifier(ImportPresenter(graph: graph, incoming: $incoming))
        // The email confirmed on another device while the app is open: Email confirmed, over whatever is on screen.
        .onAppear(perform: updateConfirmationWatch)
        // The phone's steps feed Live and Today once Motion & Fitness is allowed (asked from Live or Today).
        .onAppear {
            let memory = UserDefaultsStore()
            PhoneSteps.shared.configure(devices: graph.devices(memory: memory), counter: graph.stepCounter(memory: memory))
        }
        .onChange(of: scenePhase) { _ in updateConfirmationWatch() }
        .onReceive(accountState.$value) { _ in updateConfirmationWatch() }
        .onReceive(confirmedElsewhere.$value) { confirmed in
            guard confirmed else { return }
            account.confirmedShown()
            showConfirmed()
        }
    }

    private func updateConfirmationWatch() {
        let waiting = accountState.value is AccountStatePending && scenePhase == .active
        if waiting, watchingConfirmation == nil {
            watchingConfirmation = account.watchConfirmation()
        } else if !waiting, let watching = watchingConfirmation {
            watching.cancel()
            watchingConfirmation = nil
        }
    }

    /// Shows Email confirmed, after closing the account screens if they are open.
    private func showConfirmed() {
        if accountFlow != nil {
            confirmedAfterFlow = true
            accountFlow = nil
        } else {
            emailConfirmed = true
        }
    }

    /// Universal Links need the Associated Domains entitlement and app.coach-poulpy.com's apple-app-site-association (#24).
    private func openFromLink(_ step: String) {
        tab = .you
        settingsPath = NavigationPath()
        accountFlow = AccountFlowStart(step: step)
    }
}
