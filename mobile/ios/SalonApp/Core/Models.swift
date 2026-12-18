import Foundation

// Datenmodelle der Server-API (app-api.php) – identisch zur Android-App.
// Unbekannte Felder werden ignoriert, fehlende optionale Felder sind nil.

struct SalonInfo: Decodable, Equatable {
    var name: String = "Mein Salon"
    var phone: String = ""
    var address: String = ""
    var privacyUrl: String = ""
    var imprintUrl: String = ""
    enum CodingKeys: String, CodingKey { case name, phone, address, privacyUrl = "privacy_url", imprintUrl = "imprint_url" }
}

struct OpeningHours: Decodable, Equatable { let open: String; let close: String }

struct AppConfig: Decodable {
    let salon: SalonInfo
    let businessHours: [String: OpeningHours?]
    let bookingWindowDays: Int
    let selfCancelMinHours: Double
    enum CodingKeys: String, CodingKey {
        case salon, businessHours = "business_hours", bookingWindowDays = "booking_window_days", selfCancelMinHours = "self_cancel_min_hours"
    }
}

struct Service: Decodable, Identifiable, Equatable {
    let key: String
    let label: String
    let duration: Int
    let price: Double?
    let priceLabel: String
    let description: String
    let category: String
    var id: String { key }
    enum CodingKeys: String, CodingKey { case key, label, duration, price, priceLabel = "price_label", description, category }
}

struct Day: Decodable, Identifiable, Equatable {
    let date: String
    let closed: Bool
    var id: String { date }
}

struct Slot: Decodable, Equatable { let time: String; let end: String }

struct SlotsResponse: Decodable {
    let date: String
    let closed: Bool
    let outOfRange: Bool
    let slots: [Slot]
    enum CodingKeys: String, CodingKey { case date, closed, outOfRange = "out_of_range", slots }
}

struct Prefs: Codable, Equatable {
    var pushAppointments: Bool = true
    var pushMessages: Bool = true
    enum CodingKeys: String, CodingKey { case pushAppointments = "push_appointments", pushMessages = "push_messages" }
}

struct Customer: Decodable, Equatable {
    let id: String
    let phone: String
    let vorname: String
    let nachname: String
    let profileComplete: Bool
    let prefs: Prefs
    enum CodingKeys: String, CodingKey { case id, phone, vorname, nachname, profileComplete = "profile_complete", prefs }
}

struct PendingChange: Decodable, Equatable { let id: String; let date: String; let time: String }

struct Appointment: Decodable, Identifiable, Equatable {
    let id: String
    let date: String
    let time: String
    let end: String
    let duration: Int
    let service: String
    let serviceLabel: String
    let type: String
    let priceLabel: String
    let vorname: String
    let nachname: String
    let status: String
    let isUpcoming: Bool
    let canCancel: Bool
    let canChange: Bool
    let pendingChange: PendingChange?
    enum CodingKeys: String, CodingKey {
        case id, date, time, end, duration, service, serviceLabel = "service_label", type, priceLabel = "price_label"
        case vorname, nachname, status, isUpcoming = "is_upcoming", canCancel = "can_cancel", canChange = "can_change"
        case pendingChange = "pending_change"
    }
}

struct AppointmentsResponse: Decodable {
    let upcoming: [Appointment]
    let past: [Appointment]
    let cancelled: [Appointment]
}

struct ApptRef: Decodable, Equatable {
    let date: String
    let time: String
    let serviceLabel: String
    enum CodingKeys: String, CodingKey { case date, time, serviceLabel = "service_label" }
}

struct LastMessage: Decodable, Equatable {
    let sender: String
    let text: String
    let createdAt: String
    enum CodingKeys: String, CodingKey { case sender, text, createdAt = "created_at" }
}

struct Conversation: Decodable, Identifiable, Equatable {
    let id: String
    let appointmentId: String?
    let appointment: ApptRef?
    let subject: String
    let unread: Int
    let lastMessage: LastMessage?
    enum CodingKeys: String, CodingKey {
        case id, appointmentId = "appointment_id", appointment, subject, unread, lastMessage = "last_message"
    }
}

struct Message: Decodable, Equatable {
    let id: String
    let seq: Int
    let sender: String
    let text: String
    let createdAt: String
    let clientMsgId: String?
    let status: String
    enum CodingKeys: String, CodingKey { case id, seq, sender, text, createdAt = "created_at", clientMsgId = "client_msg_id", status }
}

struct MessagesPage: Decodable {
    let conversation: Conversation
    let messages: [Message]
    let hasMore: Bool
    enum CodingKeys: String, CodingKey { case conversation, messages, hasMore = "has_more" }
}
