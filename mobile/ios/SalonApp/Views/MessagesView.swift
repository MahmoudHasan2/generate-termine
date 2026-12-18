import SwiftUI

struct InboxView: View {
    @EnvironmentObject var state: AppState
    @State private var data: Loadable<[Conversation]> = .loading
    @State private var opening = false
    @State private var openError: String?
    @State private var openId: String?

    var body: some View {
        VStack(spacing: 12) {
            PrimaryButton(title: "Neue Anfrage", loading: opening) {
                opening = true
                openError = nil
                Task {
                    do { openId = try await state.api.openConversation(appointmentId: nil).id } catch { openError = error.userMessage }
                    opening = false
                }
            }
            .padding(.horizontal, 16).padding(.top, 8)
            if let openError { Banner(text: openError, color: Theme.red).padding(.horizontal, 16) }

            switch data {
            case .loading: Spacer(); ProgressView(); Spacer()
            case .failed(let msg): ErrorView(message: msg) { Task { await load() } }; Spacer()
            case .ready(let list):
                let visible = list.filter { $0.lastMessage != nil }
                if visible.isEmpty {
                    Spacer()
                    Text("Noch keine Nachrichten. Schreiben Sie uns bei Fragen jederzeit.")
                        .font(Theme.body(15)).foregroundStyle(Theme.muted).multilineTextAlignment(.center).padding(24)
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(spacing: 10) {
                            ForEach(visible) { c in
                                Button { openId = c.id } label: { row(c) }.buttonStyle(.plain)
                            }
                        }.padding(.horizontal, 16).padding(.bottom, 16)
                    }
                    .refreshable { await load() }
                }
            }
        }
        .background(Theme.black)
        .navigationTitle("Nachrichten")
        .navigationDestination(isPresented: Binding(get: { openId != nil }, set: { if !$0 { openId = nil; Task { await load() } } })) {
            if let openId { ConversationView(conversationId: openId) }
        }
        .task(id: state.refreshTick) {
            await load()
            if let id = state.pendingConversationId { state.pendingConversationId = nil; openId = id }
        }
    }

    private func row(_ c: Conversation) -> some View {
        Card {
            HStack {
                Text(c.appointmentId == nil ? "Allgemeine Anfrage" : c.subject)
                    .font(Theme.body(15, c.unread > 0 ? .bold : .semibold)).lineLimit(1)
                Spacer()
                if let m = c.lastMessage { Text(Fmt.messageTime(m.createdAt)).font(Theme.body(11)).foregroundStyle(Theme.muted) }
                if c.unread > 0 {
                    Text("\(c.unread)").font(Theme.body(11, .bold)).foregroundStyle(.white)
                        .padding(.horizontal, 7).padding(.vertical, 2).background(Theme.red).clipShape(Capsule())
                        .accessibilityLabel("\(c.unread) ungelesen")
                }
            }
            if let m = c.lastMessage {
                Text((m.sender == "customer" ? "Sie: " : "") + m.text).font(Theme.body(13)).foregroundStyle(Theme.muted).lineLimit(2)
            }
        }
    }

    private func load() async {
        do {
            let (list, unread) = try await state.api.conversations()
            data = .ready(list)
            state.unread = unread
        } catch { if case .ready = data { return }; data = .failed(error.userMessage) }
    }
}

/// Nachricht in der Anzeige: vom Server bestätigt oder noch lokal (wird gesendet / fehlgeschlagen)
struct UiMessage: Identifiable, Equatable {
    let id: String
    let seq: Int?
    let sender: String
    let text: String
    let createdAt: String
    var state: String // sending | failed | sent | read
    let clientId: String?
}

@MainActor
final class ConversationModel: ObservableObject {
    let api: APIClient
    let conversationId: String
    @Published var conversation: Conversation?
    @Published var items: [UiMessage] = []
    @Published var hasMore = false
    @Published var loadingOlder = false
    @Published var initialError: String?
    @Published var loaded = false

    init(api: APIClient, conversationId: String) { self.api = api; self.conversationId = conversationId }

    func refreshLatest() async {
        do {
            let page = try await api.messages(conversationId: conversationId)
            conversation = page.conversation
            if !items.contains(where: { $0.seq != nil }) { hasMore = page.hasMore }
            merge(page.messages)
            loaded = true
            initialError = nil
            if page.conversation.unread > 0 { _ = try? await api.markRead(conversationId: conversationId) }
        } catch {
            if !loaded { initialError = error.userMessage }
        }
    }

    private func merge(_ server: [Message]) {
        var bySeq: [Int: UiMessage] = [:]
        for m in items where m.seq != nil { bySeq[m.seq!] = m }
        for m in server { bySeq[m.seq] = UiMessage(id: "s" + m.id, seq: m.seq, sender: m.sender, text: m.text, createdAt: m.createdAt, state: m.status, clientId: m.clientMsgId) }
        let serverClientIds = Set(server.compactMap(\.clientMsgId))
        let local = items.filter { $0.seq == nil && !serverClientIds.contains($0.clientId ?? "") }
        items = bySeq.values.sorted { ($0.seq ?? 0) < ($1.seq ?? 0) } + local
    }

    func loadOlder() async {
        guard let oldest = items.first(where: { $0.seq != nil })?.seq, !loadingOlder else { return }
        loadingOlder = true
        if let page = try? await api.messages(conversationId: conversationId, beforeSeq: oldest) {
            hasMore = page.hasMore
            merge(page.messages)
        }
        loadingOlder = false
    }

    func send(_ text: String) {
        let t = text.trimmed
        guard !t.isEmpty else { return }
        let clientId = UUID().uuidString
        items.append(UiMessage(id: "l" + clientId, seq: nil, sender: "customer", text: t, createdAt: Fmt.nowISO(), state: "sending", clientId: clientId))
        Task { await deliver(clientId) }
    }

    /// Erneut senden mit DERSELBEN client_msg_id -> der Server legt keine Doppelnachricht an
    func retry(_ m: UiMessage) {
        guard let i = items.firstIndex(where: { $0.id == m.id }), let cid = m.clientId else { return }
        items[i].state = "sending"
        Task { await deliver(cid) }
    }

    private func deliver(_ clientId: String) async {
        guard let m = items.first(where: { $0.clientId == clientId && $0.seq == nil }) else { return }
        do {
            let saved = try await api.send(conversationId: conversationId, text: m.text, clientMsgId: clientId)
            items.removeAll { $0.id == m.id }
            merge([saved])
        } catch {
            if let i = items.firstIndex(where: { $0.id == m.id }) { items[i].state = "failed" }
        }
    }
}

struct ConversationView: View {
    let conversationId: String
    @EnvironmentObject var state: AppState
    @StateObject private var model: ConversationModel
    @State private var draft = ""
    @Environment(\.scenePhase) private var phase

    init(conversationId: String) {
        self.conversationId = conversationId
        _model = StateObject(wrappedValue: ConversationModel(api: AppState.shared.api, conversationId: conversationId))
    }

    var body: some View {
        VStack(spacing: 0) {
            if let msg = model.initialError, !model.loaded {
                ErrorView(message: msg) { Task { await model.refreshLatest() } }
                Spacer()
            } else if !model.loaded {
                Spacer(); ProgressView(); Spacer()
            } else if model.items.isEmpty {
                Spacer()
                Text("Schreiben Sie Ihre erste Nachricht. Wir antworten so schnell wie möglich.")
                    .font(Theme.body(15)).foregroundStyle(Theme.muted).multilineTextAlignment(.center).padding(24)
                Spacer()
            } else {
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 6) {
                            if model.hasMore {
                                Button(model.loadingOlder ? "Wird geladen…" : "Ältere Nachrichten laden") { Task { await model.loadOlder() } }
                                    .font(Theme.body(14, .semibold)).padding(8)
                            }
                            ForEach(model.items) { m in bubble(m).id(m.id) }
                        }.padding(12)
                    }
                    .onChange(of: model.items.last?.id) { last in
                        if let last { withAnimation { proxy.scrollTo(last, anchor: .bottom) } }
                    }
                    .onAppear { if let last = model.items.last?.id { proxy.scrollTo(last, anchor: .bottom) } }
                }
            }
            HStack(alignment: .bottom, spacing: 8) {
                TextField("Nachricht schreiben…", text: $draft, axis: .vertical)
                    .lineLimit(1...5)
                    .font(Theme.body(16))
                    .padding(12)
                    .background(Theme.surface)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Theme.outline))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .onChange(of: draft) { v in if v.count > 2000 { draft = String(v.prefix(2000)) } }
                Button {
                    model.send(draft)
                    draft = ""
                } label: {
                    Image(systemName: "paperplane.fill").frame(width: 48, height: 48).background(Theme.blue).clipShape(Circle()).foregroundStyle(.white)
                }
                .disabled(draft.trimmed.isEmpty || !model.loaded)
                .accessibilityLabel("Senden")
            }
            .padding(10)
        }
        .background(Theme.black)
        .navigationTitle(model.conversation.map { $0.appointmentId == nil ? "Allgemeine Anfrage" : $0.subject } ?? "Nachrichten")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            // Solange die Unterhaltung sichtbar ist: alle 5 Sekunden auf neue Antworten prüfen
            while !Task.isCancelled {
                if phase == .active { await model.refreshLatest(); await state.refreshUnread() }
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
        .onChange(of: state.refreshTick) { _ in Task { await model.refreshLatest() } }
    }

    private func bubble(_ m: UiMessage) -> some View {
        let mine = m.sender == "customer"
        let status: String = {
            guard mine else { return "" }
            switch m.state {
            case "sending": return "Wird gesendet…"
            case "failed": return "Nicht gesendet – tippen zum Wiederholen"
            case "read": return "Gelesen"
            default: return "Gesendet"
            }
        }()
        return HStack {
            if mine { Spacer(minLength: 40) }
            VStack(alignment: .leading, spacing: 3) {
                if !mine { Text("Mein Salon").font(Theme.body(11, .bold)).foregroundStyle(Theme.blueGlow) }
                Text(m.text).font(Theme.body(15)).textSelection(.enabled)
                Text([Fmt.messageTime(m.createdAt), status].filter { !$0.isEmpty }.joined(separator: " · "))
                    .font(Theme.body(11)).foregroundStyle(m.state == "failed" ? Color(red: 1, green: 0.7, blue: 0.7) : Theme.muted)
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
            .padding(.horizontal, 12).padding(.vertical, 8)
            .background(mine ? Theme.blue : Color.white.opacity(0.08))
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .onTapGesture { if m.state == "failed" { model.retry(m) } }
            if !mine { Spacer(minLength: 40) }
        }
    }
}
