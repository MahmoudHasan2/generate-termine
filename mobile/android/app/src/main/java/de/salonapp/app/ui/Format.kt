package de.salonapp.app.ui

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Datums-/Zeitformatierung (deutsch). Für weitere Sprachen später Locale.getDefault() verwenden. */
object Fmt {
    private val locale = Locale.GERMANY
    val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val longDate = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", locale)
    private val shortDate = DateTimeFormatter.ofPattern("EEE, dd.MM.yyyy", locale)
    private val dayChip = DateTimeFormatter.ofPattern("EEE", locale)
    private val dayNum = DateTimeFormatter.ofPattern("dd.MM.", locale)
    private val timeOnly = DateTimeFormatter.ofPattern("HH:mm", locale)
    private val dateTime = DateTimeFormatter.ofPattern("dd.MM.yy, HH:mm", locale)

    fun longDate(iso: String): String = runCatching { LocalDate.parse(iso).format(longDate) }.getOrDefault(iso)
    fun shortDate(iso: String): String = runCatching { LocalDate.parse(iso).format(shortDate) }.getOrDefault(iso)
    fun weekday(iso: String): String = runCatching { LocalDate.parse(iso).format(dayChip).removeSuffix(".") }.getOrDefault("")
    fun dayMonth(iso: String): String = runCatching { LocalDate.parse(iso).format(dayNum) }.getOrDefault(iso)

    /** Zeitstempel einer Nachricht: heute nur Uhrzeit, sonst Datum + Uhrzeit */
    fun messageTime(isoDateTime: String): String = runCatching {
        val t = OffsetDateTime.parse(isoDateTime).atZoneSameInstant(zone)
        if (t.toLocalDate() == LocalDate.now(zone)) t.format(timeOnly) else t.format(dateTime)
    }.getOrDefault("")
}

/** Fehlermeldung für die Anzeige: Servertext bevorzugen, sonst allgemeine Meldung */
fun Throwable.userMessage(network: String, generic: String): String = when (this) {
    is de.salonapp.app.data.NetworkException -> network
    is de.salonapp.app.data.ApiException -> message.ifBlank { generic }
    else -> generic
}

/** Startet eine externe App (Telefon, Karten, Browser) ohne Absturz, falls keine installiert ist */
fun android.content.Context.safeStart(intent: android.content.Intent) {
    try { startActivity(intent) } catch (_: android.content.ActivityNotFoundException) { }
}
