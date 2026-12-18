import SwiftUI

struct HomeView: View {
    @EnvironmentObject var state: AppState
    @State private var data: Loadable<(AppConfig, Customer, Appointment?)> = .loading

    private let days: [(String, String)] = [("mon", "Montag"), ("tue", "Dienstag"), ("wed", "Mittwoch"), ("thu", "Donnerstag"),
                                            ("fri", "Freitag"), ("sat", "Samstag"), ("sun", "Sonntag")]

    var body: some View {
        ScrollView {
            switch data {
            case .loading: ProgressView().padding(40)
            case .failed(let msg): ErrorView(message: msg) { Task { await load() } }
            case .ready(let (cfg, customer, next)): content(cfg, customer, next)
            }
        }
        .background(Theme.black)
        .navigationTitle("Start")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable { await load() }
        .task(id: state.refreshTick) { await load() }
    }

    @ViewBuilder
    private func content(_ cfg: AppConfig, _ customer: Customer, _ next: Appointment?) -> some View {
        VStack(alignment: .leading, spacing: 16) {
            BrandHeader(subtitle: "Ihr Friseur in Ihrer Stadt")
            Text(customer.vorname.isEmpty ? "Willkommen!" : "Hallo \(customer.vorname)!")
                .font(Theme.title(22)).frame(maxWidth: .infinity)
            if state.unread > 0 {
                Button { state.selectedTab = .messages } label: {
                    Banner(text: "Sie haben \(state.unread) ungelesene Nachricht(en).")
                }.buttonStyle(.plain)
            }
            SectionLabel(text: "Ihr nächster Termin")
            if let next {
                NavigationLink { AppointmentDetailView(id: next.id) } label: {
                    Card {
                        HStack(alignment: .top) {
                            Text(next.serviceLabel).font(Theme.body(16, .semibold))
                            Spacer()
                            StatusChip(status: next.status)
                        }
                        Text(Fmt.longDate(next.date)).font(Theme.body(15))
                        Text("\(next.time) – \(next.end) Uhr").font(Theme.body(14)).foregroundStyle(Theme.muted)
                    }
                }.buttonStyle(.plain)
            } else {
                Banner(text: "Sie haben aktuell keinen anstehenden Termin.")
            }
            PrimaryButton(title: "Termin buchen") { state.selectedTab = .book }
            SecondaryButton(title: "Nachricht an den Salon") { state.selectedTab = .messages }

            SectionLabel(text: "Öffnungszeiten").padding(.top, 8)
            Card {
                ForEach(days, id: \.0) { key, name in
                    let h = cfg.businessHours[key] ?? nil
                    HStack {
                        Text(name).font(Theme.body(15))
                        Spacer()
                        Text(h.map { "\($0.open) – \($0.close)" } ?? "Geschlossen")
                            .font(Theme.body(15)).foregroundStyle(h == nil ? Theme.muted : .white)
                    }
                }
            }
            SectionLabel(text: "Kontakt").padding(.top, 8)
            Card {
                Text(cfg.salon.address).font(Theme.body(15))
                Text(cfg.salon.phone).font(Theme.body(15)).foregroundStyle(Theme.muted)
            }
            if let tel = telURL(cfg.salon.phone) { Link(destination: tel) { secondaryLabel("Salon anrufen") } }
            if let maps = URL(string: "http://maps.apple.com/?q=" + (cfg.salon.address.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "")) {
                Link(destination: maps) { secondaryLabel("Route planen") }
            }
        }
        .padding(20)
    }

    private func secondaryLabel(_ t: String) -> some View {
        Text(t).font(Theme.body(15, .semibold)).frame(maxWidth: .infinity, minHeight: 48).foregroundStyle(.white)
            .overlay(Capsule().stroke(Theme.blue.opacity(0.6)))
    }

    private func load() async {
        do {
            async let cfg = state.api.config()
            async let me = state.api.me()
            async let appts = state.api.appointments()
            let (c, (customer, unread), a) = try await (cfg, me, appts)
            state.unread = unread
            data = .ready((c, customer, a.upcoming.first))
        } catch {
            if case .ready = data { return }
            data = .failed(error.userMessage)
        }
    }
}
