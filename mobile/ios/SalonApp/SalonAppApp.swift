import SwiftUI
import UserNotifications
import UIKit

/// Gemeinsamer App-Zustand: API-Client, Anmeldestatus, Ungelesen-Zähler, Push-Ziel.
@MainActor
final class AppState: ObservableObject {
    static let shared = AppState()

    let api: APIClient
    @Published var loggedIn: Bool
    @Published var sessionExpired = false
    @Published var unread = 0
    @Published var selectedTab: AppTab = .home
    /// Ziel aus einer angetippten Push-Benachrichtigung
    @Published var pendingConversationId: String?
    @Published var pendingAppointmentId: String?
    /// Wird erhöht, wenn Push eintrifft -> Listen neu laden
    @Published var refreshTick = 0
    var pushToken: String?

    private init() {
        let base = (Bundle.main.object(forInfoDictionaryKey: "SAApiBaseURL") as? String).flatMap(URL.init(string:))
            ?? URL(string: "https://example.com/app-api.php")!
        let store = KeychainTokenStore()
        api = APIClient(baseURL: base, store: store)
        loggedIn = store.token != nil
        api.onUnauthorized = { [weak self] in
            Task { @MainActor in self?.loggedIn = false; self?.sessionExpired = true }
        }
    }

    func refreshUnread() async {
        guard loggedIn, let n = try? await api.unread() else { return }
        unread = n
    }

    func didLogin() {
        loggedIn = true
        sessionExpired = false
        PushRegistrar.requestAuthorization()
        registerPushIfPossible()
    }

    func registerPushIfPossible() {
        guard loggedIn, let token = pushToken else { return }
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        #if DEBUG
        let sandbox = true
        #else
        let sandbox = false
        #endif
        Task { try? await api.registerDevice(token: token, sandbox: sandbox, appVersion: version) }
    }

    func logout() async {
        await api.logout(pushToken: pushToken)
        loggedIn = false
        unread = 0
        selectedTab = .home
    }
}

enum AppTab: Hashable { case home, book, appointments, messages, profile }

/// Push über APNs (direkt, ohne Drittanbieter-SDK). Der Server sendet mit dem .p8-Schlüssel.
enum PushRegistrar {
    static func requestAuthorization() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
            guard granted else { return }
            DispatchQueue.main.async { UIApplication.shared.registerForRemoteNotifications() }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        UNUserNotificationCenter.current().getNotificationSettings { s in
            if s.authorizationStatus == .authorized { DispatchQueue.main.async { application.registerForRemoteNotifications() } }
        }
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        let token = deviceToken.map { String(format: "%02x", $0) }.joined()
        Task { @MainActor in
            AppState.shared.pushToken = token
            AppState.shared.registerPushIfPossible()
        }
    }

    // Push im Vordergrund: anzeigen und Daten neu laden
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        await MainActor.run { AppState.shared.refreshTick += 1 }
        await AppState.shared.refreshUnread()
        return [.banner, .sound]
    }

    // Push angetippt: passende Ansicht öffnen
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        await MainActor.run {
            let state = AppState.shared
            if let conv = info["conversation_id"] as? String {
                state.selectedTab = .messages
                state.pendingConversationId = conv
            } else if let appt = info["appointment_id"] as? String {
                state.selectedTab = .appointments
                state.pendingAppointmentId = appt
            }
            state.refreshTick += 1
        }
    }
}

@main
struct SalonAppApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var delegate
    @StateObject private var state = AppState.shared
    @Environment(\.scenePhase) private var phase

    init() { Theme.configureAppearance() }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(state)
                .preferredColorScheme(.dark)
                .tint(Theme.blueGlow)
                .environment(\.locale, Locale(identifier: "de_DE"))
        }
        .onChange(of: phase) { p in
            if p == .active { Task { await state.refreshUnread() }; state.refreshTick += 1 }
        }
    }
}
