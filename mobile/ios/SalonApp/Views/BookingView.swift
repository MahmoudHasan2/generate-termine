import SwiftUI

/// Termin buchen – oder (mit `changeOf`) eine Änderung eines bestehenden Termins anfragen.
struct BookingView: View {
    let changeOf: Appointment?
    @EnvironmentObject var state: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var services: [Service] = []
    @State private var days: [Day] = []
    @State private var baseError: String?
    @State private var loadingBase = true
    @State private var type = "mann"
    @State private var serviceKey: String?
    @State private var date: String?
    @State private var time: String?
    @State private var slots: Loadable<SlotsResponse>?
    @State private var vorname = ""
    @State private var nachname = ""
    @State private var requestId = UUID().uuidString
    @State private var submitting = false
    @State private var submitError: String?
    @State private var success: (Appointment, String)?

    private var effectiveService: String? { type == "kind" ? "kind" : serviceKey }
    private var canSubmit: Bool {
        date != nil && time != nil && effectiveService != nil && (changeOf != nil || (!vorname.trimmed.isEmpty && !nachname.trimmed.isEmpty))
    }

    var body: some View {
        ScrollView {
            if loadingBase { ProgressView().padding(40) }
            else if let baseError { ErrorView(message: baseError) { Task { await loadBase() } } }
            else { form }
        }
        .background(Theme.black)
        .navigationTitle(changeOf == nil ? "Termin buchen" : "Termin ändern")
        .navigationBarTitleDisplayMode(.inline)
        .task { if services.isEmpty { await loadBase() } }
        .alert("Anfrage gesendet", isPresented: Binding(get: { success != nil }, set: { if !$0 { finish() } })) {
            Button("OK") { finish() }
        } message: {
            Text(success?.1 ?? "")
        }
    }

    private var form: some View {
        VStack(alignment: .leading, spacing: 14) {
            if let original = changeOf {
                Banner(text: "Wählen Sie einen neuen Wunschtermin. Ihr bisheriger Termin bleibt bestehen, bis der Salon die Änderung bestätigt.")
                Card {
                    Text(original.serviceLabel).font(Theme.body(15, .semibold))
                    Text("\(Fmt.shortDate(original.date)) · \(original.time) – \(original.end) Uhr").font(Theme.body(13)).foregroundStyle(Theme.muted)
                }
            } else {
                SectionLabel(text: "Für wen ist der Termin?")
                HStack(spacing: 10) {
                    choice("Herr", selected: type == "mann") { selectType("mann") }
                    choice("Kind", selected: type == "kind") { selectType("kind") }
                }
            }

            if type == "mann" {
                SectionLabel(text: "Leistung")
                ForEach(services.filter { $0.category == "herr" }) { s in
                    Button { serviceKey = s.key; selectionChanged() } label: { serviceTile(s) }.buttonStyle(.plain)
                        .accessibilityAddTraits(serviceKey == s.key ? .isSelected : [])
                }
            }

            SectionLabel(text: "Tag")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(days) { d in
                        Button { date = d.date; selectionChanged() } label: { dayChip(d) }.buttonStyle(.plain).disabled(d.closed)
                    }
                }
            }

            if effectiveService != nil {
                SectionLabel(text: "Uhrzeit")
                switch slots {
                case .none, .some(.loading): ProgressView().frame(maxWidth: .infinity).padding()
                case .some(.failed(let msg)): ErrorView(message: msg) { Task { await loadSlots() } }
                case .some(.ready(let r)):
                    if r.closed { Banner(text: "An diesem Tag ist der Salon geschlossen.") }
                    else if r.slots.isEmpty { Banner(text: "An diesem Tag ist leider keine Uhrzeit mehr frei.") }
                    else {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 78), spacing: 8)], spacing: 8) {
                            ForEach(r.slots, id: \.time) { s in
                                Button { time = s.time; requestId = UUID().uuidString; submitError = nil } label: {
                                    Text(s.time).font(Theme.body(15, .semibold)).frame(maxWidth: .infinity, minHeight: 44)
                                        .background(time == s.time ? Theme.blue : Theme.surface)
                                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(time == s.time ? Theme.blueGlow : Theme.outline))
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                }.buttonStyle(.plain)
                            }
                        }
                    }
                }
            }

            if changeOf == nil {
                SectionLabel(text: "Name der Person")
                TextField("Vorname", text: $vorname).textContentType(.givenName).padding(14).background(Theme.surface).clipShape(RoundedRectangle(cornerRadius: 10))
                TextField("Nachname", text: $nachname).textContentType(.familyName).padding(14).background(Theme.surface).clipShape(RoundedRectangle(cornerRadius: 10))
            }

            if let submitError { Banner(text: submitError, color: Theme.red) }
            if let time, let date, let s = services.first(where: { $0.key == effectiveService }) {
                Card {
                    SectionLabel(text: "Zusammenfassung")
                    Text(s.label).font(Theme.body(16, .semibold))
                    Text("\(Fmt.longDate(date)), \(time) Uhr").font(Theme.body(15))
                    Text("\(s.duration) Min. · \(s.priceLabel.isEmpty ? "Preis nach Absprache" : s.priceLabel)").font(Theme.body(13)).foregroundStyle(Theme.muted)
                }
            }
            Banner(text: "Online-Buchungen werden vom Salon bestätigt. Sie erhalten eine Benachrichtigung, sobald Ihr Termin angenommen wurde.")
            PrimaryButton(title: changeOf == nil ? "Verbindlich anfragen" : "Änderung anfragen", loading: submitting, enabled: canSubmit, action: submit)
        }
        .padding(20)
    }

    // MARK: - Bausteine

    private func choice(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(Theme.body(16, .semibold)).frame(maxWidth: .infinity, minHeight: 52)
                .background(selected ? Theme.blue.opacity(0.35) : Theme.surface)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? Theme.blueGlow : Theme.outline, lineWidth: selected ? 2 : 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }.buttonStyle(.plain).accessibilityAddTraits(selected ? .isSelected : [])
    }

    private func serviceTile(_ s: Service) -> some View {
        let selected = serviceKey == s.key
        return VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .top) {
                Text(s.label).font(Theme.body(16, .semibold))
                Spacer()
                Text(s.priceLabel).font(Theme.body(16, .bold)).foregroundStyle(Theme.blueGlow)
            }
            Text("\(s.duration) Min.").font(Theme.body(13)).foregroundStyle(Theme.muted)
            if !s.description.isEmpty { Text(s.description).font(Theme.body(13)).foregroundStyle(Theme.muted) }
        }
        .padding(14).frame(maxWidth: .infinity, alignment: .leading)
        .background(selected ? Theme.blue.opacity(0.3) : Theme.surface)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? Theme.blueGlow : Theme.outline, lineWidth: selected ? 2 : 1))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func dayChip(_ d: Day) -> some View {
        let selected = date == d.date
        return VStack(spacing: 2) {
            Text(Fmt.weekday(d.date)).font(Theme.body(12))
            Text(Fmt.dayMonth(d.date)).font(Theme.body(14, .semibold))
            if d.closed { Text("Geschlossen").font(Theme.body(10)) }
        }
        .foregroundStyle(d.closed ? Theme.muted.opacity(0.5) : .white)
        .frame(minWidth: 64, minHeight: 56).padding(.horizontal, 6)
        .background(selected ? Theme.blue : Theme.surface)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(selected ? Theme.blueGlow : Theme.outline))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Logik

    private func selectType(_ t: String) {
        guard type != t else { return }
        type = t
        serviceKey = t == "kind" ? "kind" : nil
        selectionChanged()
    }

    private func selectionChanged() {
        time = nil
        requestId = UUID().uuidString
        submitError = nil
        Task { await loadSlots() }
    }

    private func loadBase() async {
        loadingBase = true
        baseError = nil
        do {
            async let s = state.api.services()
            async let d = state.api.days()
            let (loadedServices, loadedDays) = try await (s, d)
            services = loadedServices
            days = loadedDays
            if let o = changeOf {
                type = o.type == "kind" ? "kind" : "mann"
                serviceKey = o.service
            } else {
                let (me, _) = try await state.api.me()
                vorname = me.vorname
                nachname = me.nachname
            }
            date = days.first { !$0.closed }?.date
            loadingBase = false
            await loadSlots()
        } catch {
            baseError = error.userMessage
            loadingBase = false
        }
    }

    private func loadSlots() async {
        guard let date, let key = effectiveService else { slots = nil; return }
        slots = .loading
        do {
            let r = try await state.api.slots(date: date, type: type, service: key)
            if self.date == date && effectiveService == key { slots = .ready(r) }
        } catch { slots = .failed(error.userMessage) }
    }

    private func submit() {
        guard canSubmit, let date, let time, let key = effectiveService else { return }
        submitting = true
        submitError = nil
        Task {
            do {
                if let o = changeOf {
                    success = try await state.api.requestChange(id: o.id, service: key, date: date, time: time, requestId: requestId)
                } else {
                    success = try await state.api.book(type: type, service: key, date: date, time: time,
                                                       vorname: vorname.trimmed, nachname: nachname.trimmed, requestId: requestId)
                }
            } catch {
                submitError = error.userMessage
                // Slot inzwischen vergeben -> freie Zeiten neu laden (gleiche ID nur bei Netzwerkfehlern wiederverwenden)
                if let e = error as? APIError, e.status == 409 { self.time = nil; requestId = UUID().uuidString; await loadSlots() }
            }
            submitting = false
        }
    }

    private func finish() {
        guard let result = success else { return }
        let appt = result.0
        success = nil
        state.refreshTick += 1
        if changeOf != nil {
            dismiss()
        } else {
            time = nil
            requestId = UUID().uuidString
            state.pendingAppointmentId = appt.id
            state.selectedTab = .appointments
            Task { await loadSlots() }
        }
    }
}
