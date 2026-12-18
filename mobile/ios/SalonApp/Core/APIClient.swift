import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Fehler vom Server ({"ok": false, "error": code, "message": text}) oder Netzwerkfehler.
enum APIError: Error, Equatable {
    case server(status: Int, code: String, message: String)
    case network
    case decoding

    var userMessage: String {
        switch self {
        case .server(_, _, let message) where !message.isEmpty: return message
        case .network: return "Keine Verbindung zum Server. Bitte prüfen Sie Ihre Internetverbindung."
        default: return "Etwas ist schiefgelaufen. Bitte versuchen Sie es erneut."
        }
    }
    var status: Int { if case .server(let s, _, _) = self { return s }; return 0 }
    var code: String { if case .server(_, let c, _) = self { return c }; return "" }
}

/// Speicher für das Anmelde-Token (iOS: Keychain, Tests: Speicher).
protocol TokenStore: AnyObject {
    var token: String? { get set }
}

final class MemoryTokenStore: TokenStore {
    var token: String?
    init(token: String? = nil) { self.token = token }
}

/// Zugriff auf app-api.php. Alle Geschäftsregeln (Verfügbarkeit, Eigentum, Fristen)
/// prüft der Server – die App zeigt nur das Ergebnis an.
final class APIClient {
    let baseURL: URL
    let store: TokenStore
    private let session: URLSession
    /// Wird bei abgelaufener Sitzung (HTTP 401) aufgerufen -> App zeigt Anmeldung.
    var onUnauthorized: (() -> Void)?

    init(baseURL: URL, store: TokenStore, session: URLSession? = nil) {
        self.baseURL = baseURL
        self.store = store
        if let session { self.session = session } else {
            let cfg = URLSessionConfiguration.ephemeral
            cfg.timeoutIntervalForRequest = 20
            cfg.httpAdditionalHeaders = ["Accept": "application/json", "Accept-Language": "de"]
            self.session = URLSession(configuration: cfg)
        }
    }

    // MARK: - Kern

    private func request(_ route: String, method: String = "GET", query: [String: String] = [:], body: [String: Any]? = nil) async throws -> [String: Any] {
        var comps = URLComponents(url: baseURL, resolvingAgainstBaseURL: false)!
        comps.queryItems = [URLQueryItem(name: "r", value: route)] + query.sorted { $0.key < $1.key }.map { URLQueryItem(name: $0.key, value: $0.value) }
        var req = URLRequest(url: comps.url!)
        req.httpMethod = method
        if let token = store.token { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if method == "POST" {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try JSONSerialization.data(withJSONObject: body ?? [:])
        }
        let data: Data
        let response: URLResponse
        do { (data, response) = try await session.data(for: req) } catch { throw APIError.network }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        if let obj, obj["ok"] as? Bool == true, (200..<300).contains(status) { return obj }
        if status == 401, store.token != nil {
            store.token = nil
            onUnauthorized?()
        }
        throw APIError.server(status: status, code: obj?["error"] as? String ?? "http_\(status)", message: obj?["message"] as? String ?? "")
    }

    private func decode<T: Decodable>(_ type: T.Type, _ obj: Any) throws -> T {
        do {
            let data = try JSONSerialization.data(withJSONObject: obj)
            return try JSONDecoder().decode(T.self, from: data)
        } catch { throw APIError.decoding }
    }

    // MARK: - Öffentlich

    func config() async throws -> AppConfig { try decode(AppConfig.self, try await request("config")) }
    func services() async throws -> [Service] { try decode([Service].self, try await request("services")["services"] as Any) }
    func days() async throws -> [Day] { try decode([Day].self, try await request("days")["days"] as Any) }
    func slots(date: String, type: String, service: String) async throws -> SlotsResponse {
        try decode(SlotsResponse.self, try await request("slots", query: ["date": date, "type": type, "service": service]))
    }

    // MARK: - Anmeldung

    func requestCode(phone: String) async throws { _ = try await request("auth/request_code", method: "POST", body: ["phone": phone]) }

    func verify(phone: String, code: String, device: String) async throws -> Customer {
        let r = try await request("auth/verify", method: "POST", body: ["phone": phone, "code": code, "device_name": device])
        store.token = r["token"] as? String
        return try decode(Customer.self, r["customer"] as Any)
    }

    func logout(pushToken: String?) async {
        var body: [String: Any] = [:]
        if let pushToken { body["push_token"] = pushToken }
        _ = try? await request("auth/logout", method: "POST", body: body)
        store.token = nil
    }

    func me() async throws -> (Customer, Int) {
        let r = try await request("me")
        return (try decode(Customer.self, r["customer"] as Any), r["unread_messages"] as? Int ?? 0)
    }

    func updateProfile(vorname: String? = nil, nachname: String? = nil, prefs: Prefs? = nil) async throws -> Customer {
        var body: [String: Any] = [:]
        if let vorname { body["vorname"] = vorname }
        if let nachname { body["nachname"] = nachname }
        if let prefs { body["prefs"] = ["push_appointments": prefs.pushAppointments, "push_messages": prefs.pushMessages] }
        return try decode(Customer.self, try await request("me", method: "POST", body: body)["customer"] as Any)
    }

    func deleteAccount() async throws {
        _ = try await request("account/delete", method: "POST")
        store.token = nil
    }

    // MARK: - Termine

    func appointments() async throws -> AppointmentsResponse { try decode(AppointmentsResponse.self, try await request("appointments")) }
    func appointment(id: String) async throws -> Appointment { try decode(Appointment.self, try await request("appointment", query: ["id": id])["appointment"] as Any) }

    /// `requestId` bleibt bei Wiederholungen gleich -> der Server legt nie doppelt an.
    func book(type: String, service: String, date: String, time: String, vorname: String, nachname: String, requestId: String) async throws -> (Appointment, String) {
        let r = try await request("appointments/book", method: "POST", body: [
            "type": type, "service": service, "date": date, "time": time, "vorname": vorname, "nachname": nachname, "request_id": requestId,
        ])
        return (try decode(Appointment.self, r["appointment"] as Any), r["message"] as? String ?? "")
    }

    func requestChange(id: String, service: String, date: String, time: String, requestId: String) async throws -> (Appointment, String) {
        let r = try await request("appointments/change", method: "POST", body: [
            "id": id, "service": service, "date": date, "time": time, "request_id": requestId,
        ])
        return (try decode(Appointment.self, r["appointment"] as Any), r["message"] as? String ?? "")
    }

    func cancel(id: String) async throws -> Appointment {
        try decode(Appointment.self, try await request("appointments/cancel", method: "POST", body: ["id": id])["appointment"] as Any)
    }

    // MARK: - Nachrichten

    func conversations() async throws -> ([Conversation], Int) {
        let r = try await request("conversations")
        return (try decode([Conversation].self, r["conversations"] as Any), r["unread_total"] as? Int ?? 0)
    }

    func openConversation(appointmentId: String?) async throws -> Conversation {
        var body: [String: Any] = [:]
        if let appointmentId { body["appointment_id"] = appointmentId }
        return try decode(Conversation.self, try await request("conversations", method: "POST", body: body)["conversation"] as Any)
    }

    func messages(conversationId: String, beforeSeq: Int? = nil, limit: Int = 30) async throws -> MessagesPage {
        var q = ["conversation_id": conversationId, "limit": String(limit)]
        if let beforeSeq { q["before_seq"] = String(beforeSeq) }
        return try decode(MessagesPage.self, try await request("messages", query: q))
    }

    func send(conversationId: String, text: String, clientMsgId: String) async throws -> Message {
        let r = try await request("messages", method: "POST", query: ["conversation_id": conversationId],
                                  body: ["conversation_id": conversationId, "text": text, "client_msg_id": clientMsgId])
        return try decode(Message.self, r["message"] as Any)
    }

    @discardableResult
    func markRead(conversationId: String) async throws -> Int {
        try await request("conversations/read", method: "POST", body: ["conversation_id": conversationId])["unread_total"] as? Int ?? 0
    }

    func unread() async throws -> Int { try await request("unread")["unread_total"] as? Int ?? 0 }

    // MARK: - Push

    func registerDevice(token: String, sandbox: Bool, appVersion: String) async throws {
        _ = try await request("devices/register", method: "POST", body: [
            "platform": "ios", "token": token, "apns_env": sandbox ? "sandbox" : "production",
            "locale": Locale.current.identifier, "app_version": appVersion,
        ])
    }
}
