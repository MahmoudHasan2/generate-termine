package de.salonapp.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Fehler vom Server ({"ok": false, "error": code, "message": text}) */
class ApiException(val httpCode: Int, val error: String, override val message: String) : Exception(message)

/** Keine Verbindung / Zeitüberschreitung – Anfrage kann sicher wiederholt werden */
class NetworkException(cause: Throwable) : IOException(cause)

/**
 * Zugriff auf app-api.php. Alle Prüfungen (Verfügbarkeit, Eigentum, Fristen)
 * passieren auf dem Server – die App zeigt nur deren Ergebnis an.
 */
class ApiClient(
    private val baseUrl: String,
    private val session: SessionStore,
    private val userAgent: String,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    private val _unauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Sitzung abgelaufen/ungültig -> App zeigt Anmeldung */
    val unauthorized: SharedFlow<Unit> = _unauthorized

    private suspend fun call(
        route: String,
        method: String = "GET",
        query: Map<String, String> = emptyMap(),
        body: JsonObject? = null,
    ): JsonObject = withContext(Dispatchers.IO) {
        val url = baseUrl.toHttpUrl().newBuilder().apply {
            addQueryParameter("r", route)
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val req = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("Accept-Language", "de")
            .header("User-Agent", userAgent)
            .apply {
                session.token?.let { header("Authorization", "Bearer $it") }
                if (method == "POST") post((body ?: JsonObject(emptyMap())).toString().toRequestBody(JSON_TYPE)) else get()
            }.build()

        val response = try {
            http.newCall(req).execute()
        } catch (e: IOException) {
            throw NetworkException(e)
        }
        response.use { res ->
            val text = res.body?.string().orEmpty()
            val obj = try { json.parseToJsonElement(text).jsonObject } catch (e: Exception) { null }
            val ok = obj?.get("ok")?.jsonPrimitive?.booleanOrNull == true
            if (ok && res.isSuccessful) return@withContext obj!!
            val error = obj?.get("error")?.jsonPrimitive?.content ?: "http_${res.code}"
            val message = obj?.get("message")?.jsonPrimitive?.content ?: ""
            if (res.code == 401 && session.token != null) {
                session.clear()
                _unauthorized.tryEmit(Unit)
            }
            throw ApiException(res.code, error, message)
        }
    }

    private inline fun <reified T> JsonObject.decode(key: String): T = json.decodeFromJsonElement(this[key]!!)
    private inline fun <reified T> JsonObject.decodeSelf(): T = json.decodeFromJsonElement(this as JsonElement)

    // ---- Öffentlich ----
    suspend fun config(): AppConfig = call("config").decodeSelf()
    suspend fun services(): List<Service> = call("services").decode("services")
    suspend fun days(): List<Day> = call("days").decode("days")
    suspend fun slots(date: String, type: String, service: String): SlotsResponse =
        call("slots", query = mapOf("date" to date, "type" to type, "service" to service)).decodeSelf()

    // ---- Anmeldung ----
    suspend fun requestCode(phone: String) {
        call("auth/request_code", "POST", body = buildJsonObject { put("phone", phone) })
    }

    suspend fun verifyCode(phone: String, code: String, deviceName: String): Customer {
        val r = call("auth/verify", "POST", body = buildJsonObject {
            put("phone", phone); put("code", code); put("device_name", deviceName)
        })
        session.token = r["token"]!!.jsonPrimitive.content
        return r.decode("customer")
    }

    suspend fun logout(pushToken: String?) {
        try {
            call("auth/logout", "POST", body = buildJsonObject { pushToken?.let { put("push_token", it) } })
        } finally {
            session.clear()
        }
    }

    suspend fun me(): Pair<Customer, Int> {
        val r = call("me")
        return r.decode<Customer>("customer") to (r["unread_messages"]?.jsonPrimitive?.int ?: 0)
    }

    suspend fun updateProfile(vorname: String? = null, nachname: String? = null, prefs: Prefs? = null): Customer =
        call("me", "POST", body = buildJsonObject {
            vorname?.let { put("vorname", it) }
            nachname?.let { put("nachname", it) }
            prefs?.let {
                put("prefs", buildJsonObject {
                    put("push_appointments", it.pushAppointments); put("push_messages", it.pushMessages)
                })
            }
        }).decode("customer")

    suspend fun deleteAccount() {
        call("account/delete", "POST")
        session.clear()
    }

    // ---- Termine ----
    suspend fun appointments(): AppointmentsResponse = call("appointments").decodeSelf()
    suspend fun appointment(id: String): Appointment = call("appointment", query = mapOf("id" to id)).decode("appointment")

    /** [requestId] bleibt bei Wiederholungen gleich -> Server legt nie doppelt an. */
    suspend fun book(type: String, service: String, date: String, time: String, vorname: String, nachname: String, requestId: String): Pair<Appointment, String> {
        val r = call("appointments/book", "POST", body = buildJsonObject {
            put("type", type); put("service", service); put("date", date); put("time", time)
            put("vorname", vorname); put("nachname", nachname); put("request_id", requestId)
        })
        return r.decode<Appointment>("appointment") to (r["message"]?.jsonPrimitive?.content ?: "")
    }

    suspend fun requestChange(id: String, service: String, date: String, time: String, requestId: String): Pair<Appointment, String> {
        val r = call("appointments/change", "POST", body = buildJsonObject {
            put("id", id); put("service", service); put("date", date); put("time", time); put("request_id", requestId)
        })
        return r.decode<Appointment>("appointment") to (r["message"]?.jsonPrimitive?.content ?: "")
    }

    suspend fun cancel(id: String): Appointment =
        call("appointments/cancel", "POST", body = buildJsonObject { put("id", id) }).decode("appointment")

    // ---- Nachrichten ----
    suspend fun conversations(): Pair<List<Conversation>, Int> {
        val r = call("conversations")
        return r.decode<List<Conversation>>("conversations") to (r["unread_total"]?.jsonPrimitive?.int ?: 0)
    }

    suspend fun openConversation(appointmentId: String?): Conversation =
        call("conversations", "POST", body = buildJsonObject { appointmentId?.let { put("appointment_id", it) } }).decode("conversation")

    suspend fun messages(conversationId: String, beforeSeq: Int? = null, afterSeq: Int? = null, limit: Int = 30): MessagesPage {
        val q = mutableMapOf("conversation_id" to conversationId, "limit" to limit.toString())
        beforeSeq?.let { q["before_seq"] = it.toString() }
        afterSeq?.let { q["after_seq"] = it.toString() }
        return call("messages", query = q).decodeSelf()
    }

    suspend fun sendMessage(conversationId: String, text: String, clientMsgId: String): Message =
        call("messages", "POST", query = mapOf("conversation_id" to conversationId), body = buildJsonObject {
            put("conversation_id", conversationId); put("text", text); put("client_msg_id", clientMsgId)
        }).decode("message")

    suspend fun markRead(conversationId: String): Int =
        call("conversations/read", "POST", body = buildJsonObject { put("conversation_id", conversationId) })["unread_total"]?.jsonPrimitive?.int ?: 0

    suspend fun unread(): Int = call("unread")["unread_total"]?.jsonPrimitive?.int ?: 0

    // ---- Push ----
    suspend fun registerDevice(token: String, appVersion: String) {
        call("devices/register", "POST", body = buildJsonObject {
            put("platform", "android"); put("token", token); put("locale", java.util.Locale.getDefault().toLanguageTag())
            put("app_version", appVersion)
        })
    }

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

/** Hilfsfunktion, um JSON-Primitive bequem auszulesen (für Tests) */
internal fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.boolean ?: false
