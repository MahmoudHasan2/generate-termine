import SwiftUI

struct AppointmentsView: View {
    @EnvironmentObject var state: AppState
    @State private var data: Loadable<AppointmentsResponse> = .loading
    @State private var tab = 0

    var body: some View {
        VStack(spacing: 0) {
            Picker("Ansicht", selection: $tab) {
                Text("Anstehend").tag(0)
                Text("Vergangen").tag(1)
                Text("Abgesagt").tag(2)
            }
            .pickerStyle(.segmented)
            .padding(16)

            switch data {
            case .loading: Spacer(); ProgressView(); Spacer()
            case .failed(let msg): ErrorView(message: msg) { Task { await load() } }; Spacer()
            case .ready(let r):
                let list = tab == 0 ? r.upcoming : (tab == 1 ? r.past : r.cancelled)
                if list.isEmpty {
                    Spacer()
                    Text(["Keine anstehenden Termine.", "Keine vergangenen Termine.", "Keine abgesagten Termine."][tab])
                        .font(Theme.body(15)).foregroundStyle(Theme.muted)
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(spacing: 10) {
                            ForEach(list) { a in
                                NavigationLink(value: a.id) { row(a) }.buttonStyle(.plain)
                            }
                        }.padding(.horizontal, 16).padding(.bottom, 16)
                    }
                    .refreshable { await load() }
                }
            }
        }
        .background(Theme.black)
        .navigationTitle("Meine Termine")
        .navigationDestination(for: String.self) { AppointmentDetailView(id: $0) }
        // Aus Push oder nach dem Buchen: Termin direkt als Blatt öffnen
        .sheet(item: Binding(get: { pendingDetail.map(IdBox.init) }, set: { pendingDetail = $0?.id })) { box in
            NavigationStack { AppointmentDetailView(id: box.id) }.environmentObject(state)
        }
        .task(id: state.refreshTick) {
            await load()
            if let id = state.pendingAppointmentId { state.pendingAppointmentId = nil; pendingDetail = id }
        }
    }

    @State private var pendingDetail: String?

    private func row(_ a: Appointment) -> some View {
        Card {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(a.serviceLabel).font(Theme.body(16, .semibold))
                    Text(Fmt.shortDate(a.date)).font(Theme.body(15))
                    Text("\(a.time) – \(a.end) Uhr").font(Theme.body(13)).foregroundStyle(Theme.muted)
                }
                Spacer()
                StatusChip(status: a.status)
            }
            if let c = a.pendingChange {
                Text("Änderungsanfrage auf \(Fmt.shortDate(c.date)) \(c.time) offen – wartet auf Bestätigung.")
                    .font(Theme.body(13)).foregroundStyle(Theme.amber)
            }
        }
    }

    private func load() async {
        do { data = .ready(try await state.api.appointments()) }
        catch { if case .ready = data { return }; data = .failed(error.userMessage) }
    }
}

struct IdBox: Identifiable { let id: String }

struct AppointmentDetailView: View {
    let id: String
    @EnvironmentObject var state: AppState
    @State private var data: Loadable<Appointment> = .loading
    @State private var config: AppConfig?
    @State private var confirmCancel = false
    @State private var busy = false
    @State private var info: String?
    @State private var actionError: String?
    @State private var conversationId: String?
    @State private var showChange = false

    var body: some View {
        ScrollView {
            switch data {
            case .loading: ProgressView().padding(40)
            case .failed(let msg): ErrorView(message: msg) { Task { await load() } }
            case .ready(let a): content(a)
            }
        }
        .background(Theme.black)
        .navigationTitle("Termindetails")
        .navigationBarTitleDisplayMode(.inline)
        .task(id: state.refreshTick) { await load() }
        .navigationDestination(isPresented: Binding(get: { conversationId != nil }, set: { if !$0 { conversationId = nil } })) {
            if let conversationId { ConversationView(conversationId: conversationId) }
        }
        .navigationDestination(isPresented: $showChange) {
            if case .ready(let a) = data { BookingView(changeOf: a) }
        }
    }

    @ViewBuilder
    private func content(_ a: Appointment) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack { Spacer(); StatusChip(status: a.status) }
            if let info { Banner(text: info, color: Theme.green) }
            if let actionError { Banner(text: actionError, color: Theme.red) }
            Card {
                line("Leistung", a.serviceLabel)
                line("Datum & Uhrzeit", "\(Fmt.longDate(a.date))\n\(a.time) – \(a.end) Uhr")
                line("Dauer", "\(a.duration) Min.")
                line("Preis", a.priceLabel.isEmpty ? "Preis nach Absprache" : a.priceLabel)
                line("Person", "\(a.vorname) \(a.nachname)")
            }
            if a.status == "pending" { Banner(text: "Online-Buchungen werden vom Salon bestätigt. Sie erhalten eine Benachrichtigung, sobald Ihr Termin angenommen wurde.") }
            if let c = a.pendingChange {
                Banner(text: "Änderungsanfrage auf \(Fmt.shortDate(c.date)) \(c.time) offen – wartet auf Bestätigung.", color: Theme.amber)
            }
            if a.isUpcoming {
                if a.canChange { PrimaryButton(title: "Termin ändern") { showChange = true } }
                if a.canCancel { SecondaryButton(title: "Termin stornieren", danger: true, enabled: !busy) { confirmCancel = true } }
                if !a.canCancel {
                    let h = config?.selfCancelMinHours ?? 3
                    Banner(text: "Änderungen und Stornierungen sind online nur bis \(h.truncatingRemainder(dividingBy: 1) == 0 ? String(Int(h)) : String(h)) Stunden vor dem Termin möglich. Bitte rufen Sie uns an.")
                    if let phone = config?.salon.phone, let url = telURL(phone) {
                        Link(destination: url) {
                            Text("Salon anrufen").font(Theme.body(15, .semibold)).frame(maxWidth: .infinity, minHeight: 48)
                                .foregroundStyle(.white).overlay(Capsule().stroke(Theme.blue.opacity(0.6)))
                        }
                    }
                }
            }
            SecondaryButton(title: "Nachricht zu diesem Termin", enabled: !busy) {
                busy = true
                Task {
                    do { conversationId = try await state.api.openConversation(appointmentId: a.id).id }
                    catch { actionError = error.userMessage }
                    busy = false
                }
            }
        }
        .padding(20)
        .confirmationDialog("Termin wirklich stornieren?", isPresented: $confirmCancel, titleVisibility: .visible) {
            Button("Ja, stornieren", role: .destructive) { cancel(a) }
            Button("Termin behalten", role: .cancel) {}
        } message: {
            Text("Ihr Termin am \(Fmt.shortDate(a.date)), \(a.time) Uhr wird storniert. Dies kann nicht rückgängig gemacht werden.")
        }
    }

    private func line(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            SectionLabel(text: label)
            Text(value).font(Theme.body(16))
        }.padding(.vertical, 4)
    }

    private func cancel(_ a: Appointment) {
        busy = true
        actionError = nil
        Task {
            do {
                data = .ready(try await state.api.cancel(id: a.id))
                info = "Ihr Termin wurde storniert."
                state.refreshTick += 1
            } catch {
                actionError = error.userMessage
                await load()
            }
            busy = false
        }
    }

    private func load() async {
        if config == nil { config = try? await state.api.config() }
        do { data = .ready(try await state.api.appointment(id: id)) }
        catch { if case .ready = data { return }; data = .failed(error.userMessage) }
    }
}
