import SwiftUI
import UserNotifications
import UIKit

struct ProfileView: View {
    @EnvironmentObject var state: AppState
    @State private var customer: Customer?
    @State private var loadError: String?
    @State private var vorname = ""
    @State private var nachname = ""
    @State private var busy = false
    @State private var message: String?
    @State private var error: String?
    @State private var confirmDelete = false
    @State private var notificationsAllowed = true

    var body: some View {
        ScrollView {
            if let c = customer { content(c) }
            else if let loadError { ErrorView(message: loadError) { Task { await load() } } }
            else { ProgressView().padding(40) }
        }
        .background(Theme.black)
        .navigationTitle("Profil & Einstellungen")
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
        .confirmationDialog("App-Konto löschen?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Endgültig löschen", role: .destructive) {
                op { try await state.api.deleteAccount(); state.loggedIn = false }
            }
            Button("Abbrechen", role: .cancel) {}
        } message: {
            Text("Ihr App-Konto, Ihre Nachrichten und Ihre Geräte-Registrierung werden gelöscht. Bereits gebuchte Termine bleiben beim Salon bestehen.")
        }
    }

    @ViewBuilder
    private func content(_ c: Customer) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            if let message { Banner(text: message, color: Theme.green) }
            if let error { Banner(text: error, color: Theme.red) }
            Card {
                SectionLabel(text: "Verifizierte Mobilnummer")
                Text(c.phone).font(Theme.body(16))
            }
            TextField("Vorname", text: $vorname).textContentType(.givenName).padding(14).background(Theme.surface).clipShape(RoundedRectangle(cornerRadius: 10))
            TextField("Nachname", text: $nachname).textContentType(.familyName).padding(14).background(Theme.surface).clipShape(RoundedRectangle(cornerRadius: 10))
            PrimaryButton(title: "Speichern", loading: busy,
                          enabled: !vorname.trimmed.isEmpty && !nachname.trimmed.isEmpty && (vorname != c.vorname || nachname != c.nachname)) {
                op {
                    customer = try await state.api.updateProfile(vorname: vorname.trimmed, nachname: nachname.trimmed)
                    message = "Gespeichert."
                }
            }

            SectionLabel(text: "Benachrichtigungen").padding(.top, 8)
            if !notificationsAllowed {
                Banner(text: "Benachrichtigungen sind in den Systemeinstellungen deaktiviert.", color: Theme.amber)
                SecondaryButton(title: "Einstellungen öffnen") {
                    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                }
            }
            Toggle("Terminbestätigungen und -änderungen", isOn: Binding(get: { c.prefs.pushAppointments }, set: { v in
                var p = c.prefs; p.pushAppointments = v; savePrefs(p)
            })).font(Theme.body(15)).disabled(busy).tint(Theme.blue)
            Toggle("Neue Nachrichten vom Salon", isOn: Binding(get: { c.prefs.pushMessages }, set: { v in
                var p = c.prefs; p.pushMessages = v; savePrefs(p)
            })).font(Theme.body(15)).disabled(busy).tint(Theme.blue)

            HStack(spacing: 24) {
                Spacer()
                Link("Datenschutz", destination: URL(string: "https://example.com/datenschutz.html")!)
                Link("Impressum", destination: URL(string: "https://example.com/impressum.html")!)
                Spacer()
            }.font(Theme.body(14, .semibold)).padding(.vertical, 8)

            SecondaryButton(title: "Abmelden", enabled: !busy) { op { await state.logout() } }
            SecondaryButton(title: "App-Konto löschen", danger: true, enabled: !busy) { confirmDelete = true }
            Text("Version \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")")
                .font(Theme.body(11)).foregroundStyle(Theme.muted).frame(maxWidth: .infinity)
        }
        .padding(20)
    }

    private func savePrefs(_ p: Prefs) { op { customer = try await state.api.updateProfile(prefs: p) } }

    private func op(_ block: @escaping () async throws -> Void) {
        busy = true
        error = nil
        message = nil
        Task {
            do { try await block() } catch { self.error = error.userMessage }
            busy = false
        }
    }

    private func load() async {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        notificationsAllowed = settings.authorizationStatus != .denied
        do {
            let (c, _) = try await state.api.me()
            customer = c
            vorname = c.vorname
            nachname = c.nachname
            loadError = nil
        } catch { loadError = error.userMessage }
    }
}
