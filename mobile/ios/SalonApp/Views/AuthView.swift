import SwiftUI
import UIKit

struct AuthView: View {
    enum Step { case phone, code, profile }
    @EnvironmentObject var state: AppState
    @State private var step: Step = .phone
    @State private var phone = ""
    @State private var code = ""
    @State private var vorname = ""
    @State private var nachname = ""
    @State private var loading = false
    @State private var error: String?

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                BrandHeader().padding(.top, 24)
                switch step {
                case .phone: phoneStep
                case .code: codeStep
                case .profile: profileStep
                }
                if let error { Text(error).font(Theme.body(14)).foregroundStyle(Theme.red).multilineTextAlignment(.center) }
            }
            .frame(maxWidth: 480)
            .padding(24)
            .frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.interactively)
    }

    private var phoneStep: some View {
        VStack(spacing: 16) {
            Text("Willkommen bei Mein Salon").font(Theme.title(24)).multilineTextAlignment(.center)
            Text("Melden Sie sich mit Ihrer Mobilnummer an. Wir senden Ihnen einen Code per SMS – ein Passwort brauchen Sie nicht.")
                .font(Theme.body(15)).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            field("Mobilnummer (z. B. 0151 12345678)", text: $phone)
                .keyboardType(.phonePad).textContentType(.telephoneNumber)
            PrimaryButton(title: "Code per SMS senden", loading: loading, enabled: phone.filter(\.isNumber).count >= 6) {
                run { try await state.api.requestCode(phone: phone); step = .code }
            }
            Text("Mit der Anmeldung akzeptieren Sie unsere Datenschutzerklärung. Ihre bisherigen Online-Termine mit dieser Nummer werden automatisch angezeigt.")
                .font(Theme.body(12, relativeTo: .caption)).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            Link("Datenschutz", destination: URL(string: "https://example.com/datenschutz.html")!).font(Theme.body(14, .semibold))
        }
    }

    private var codeStep: some View {
        VStack(spacing: 16) {
            Text("Code eingeben").font(Theme.title(24))
            Text("Wir haben einen 6-stelligen Code an \(phone) gesendet.").font(Theme.body(15)).foregroundStyle(Theme.muted).multilineTextAlignment(.center)
            field("Bestätigungscode", text: $code)
                .keyboardType(.numberPad).textContentType(.oneTimeCode)
                .onChange(of: code) { v in
                    code = String(v.filter(\.isNumber).prefix(6))
                    if code.count == 6 && !loading { verify() }
                }
            PrimaryButton(title: "Anmelden", loading: loading, enabled: code.count == 6, action: verify)
            Button("Neuen Code anfordern") { code = ""; run { try await state.api.requestCode(phone: phone) } }.disabled(loading)
            Button("Andere Nummer verwenden") { error = nil; step = .phone }
        }
    }

    private var profileStep: some View {
        VStack(spacing: 16) {
            Text("Wie dürfen wir Sie nennen?").font(Theme.title(24)).multilineTextAlignment(.center)
            Text("Ihr Name wird für Ihre Terminbuchungen verwendet.").font(Theme.body(15)).foregroundStyle(Theme.muted)
            field("Vorname", text: $vorname).textContentType(.givenName)
            field("Nachname", text: $nachname).textContentType(.familyName)
            PrimaryButton(title: "Weiter", loading: loading, enabled: !vorname.trimmed.isEmpty && !nachname.trimmed.isEmpty) {
                run {
                    _ = try await state.api.updateProfile(vorname: vorname.trimmed, nachname: nachname.trimmed)
                    state.didLogin()
                }
            }
        }
    }

    private func verify() {
        run {
            let customer = try await state.api.verify(phone: phone, code: code, device: UIDevice.current.model)
            if customer.profileComplete { state.didLogin() } else { step = .profile }
        }
    }

    private func field(_ label: String, text: Binding<String>) -> some View {
        TextField(label, text: text)
            .font(Theme.body(16))
            .padding(14)
            .background(Theme.surface)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Theme.outline))
            .clipShape(RoundedRectangle(cornerRadius: 10))
    }

    private func run(_ op: @escaping () async throws -> Void) {
        loading = true
        error = nil
        Task {
            do { try await op() } catch { self.error = error.userMessage }
            loading = false
        }
    }
}

extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
