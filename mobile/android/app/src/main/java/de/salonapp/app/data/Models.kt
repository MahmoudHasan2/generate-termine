package de.salonapp.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Datenmodelle der Server-API (app-api.php). Unbekannte Felder werden ignoriert,
// damit neue Server-Versionen ältere Apps nicht brechen.

@Serializable
data class SalonInfo(
    val name: String = "Mein Salon",
    val phone: String = "",
    val address: String = "",
    val website: String = "",
    @SerialName("privacy_url") val privacyUrl: String = "",
    @SerialName("imprint_url") val imprintUrl: String = "",
)

@Serializable
data class OpeningHours(val open: String, val close: String)

@Serializable
data class AppConfig(
    @SerialName("api_version") val apiVersion: Int = 1,
    val salon: SalonInfo = SalonInfo(),
    @SerialName("business_hours") val businessHours: Map<String, OpeningHours?> = emptyMap(),
    @SerialName("booking_window_days") val bookingWindowDays: Int = 7,
    @SerialName("self_cancel_min_hours") val selfCancelMinHours: Double = 3.0,
    val today: String = "",
)

@Serializable
data class Service(
    val key: String,
    val label: String,
    val duration: Int,
    val price: Double? = null,
    @SerialName("price_label") val priceLabel: String = "",
    val description: String = "",
    val category: String = "herr",
)

@Serializable
data class Day(val date: String, val closed: Boolean, val open: String? = null, val close: String? = null)

@Serializable
data class Slot(val time: String, val end: String)

@Serializable
data class SlotsResponse(
    val date: String,
    val closed: Boolean = false,
    @SerialName("out_of_range") val outOfRange: Boolean = false,
    val duration: Int = 0,
    val slots: List<Slot> = emptyList(),
)

@Serializable
data class Prefs(
    @SerialName("push_appointments") val pushAppointments: Boolean = true,
    @SerialName("push_messages") val pushMessages: Boolean = true,
)

@Serializable
data class Customer(
    val id: String,
    val phone: String,
    val vorname: String = "",
    val nachname: String = "",
    @SerialName("profile_complete") val profileComplete: Boolean = false,
    val prefs: Prefs = Prefs(),
)

@Serializable
data class PendingChange(val id: String, val date: String, val time: String)

@Serializable
data class Appointment(
    val id: String,
    val date: String,
    val time: String,
    val end: String,
    val duration: Int,
    val service: String = "",
    @SerialName("service_label") val serviceLabel: String = "",
    val type: String = "",
    @SerialName("type_label") val typeLabel: String = "",
    val price: Double? = null,
    @SerialName("price_label") val priceLabel: String = "",
    val vorname: String = "",
    val nachname: String = "",
    val status: String,
    @SerialName("is_upcoming") val isUpcoming: Boolean = false,
    @SerialName("can_cancel") val canCancel: Boolean = false,
    @SerialName("can_change") val canChange: Boolean = false,
    @SerialName("pending_change") val pendingChange: PendingChange? = null,
    val replaces: String? = null,
)

@Serializable
data class AppointmentsResponse(
    val upcoming: List<Appointment> = emptyList(),
    val past: List<Appointment> = emptyList(),
    val cancelled: List<Appointment> = emptyList(),
)

@Serializable
data class ApptRef(val date: String, val time: String, @SerialName("service_label") val serviceLabel: String = "")

@Serializable
data class LastMessage(val sender: String, val text: String, @SerialName("created_at") val createdAt: String)

@Serializable
data class Conversation(
    val id: String,
    @SerialName("appointment_id") val appointmentId: String? = null,
    val appointment: ApptRef? = null,
    val subject: String = "",
    val unread: Int = 0,
    @SerialName("last_message") val lastMessage: LastMessage? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class Message(
    val id: String,
    val seq: Int,
    val sender: String,
    val text: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("client_msg_id") val clientMsgId: String? = null,
    val status: String = "sent",
)

@Serializable
data class MessagesPage(
    val conversation: Conversation,
    val messages: List<Message> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
)
