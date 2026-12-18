package de.salonapp.app.ui.booking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.salonapp.app.AppContainer
import de.salonapp.app.AppEvent
import de.salonapp.app.R
import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.ApiException
import de.salonapp.app.data.Appointment
import de.salonapp.app.data.Day
import de.salonapp.app.data.Service
import de.salonapp.app.data.SlotsResponse
import de.salonapp.app.ui.Fmt
import de.salonapp.app.ui.Loadable
import de.salonapp.app.ui.auth.NameFields
import de.salonapp.app.ui.components.ErrorBox
import de.salonapp.app.ui.components.InfoBanner
import de.salonapp.app.ui.components.LoadingBox
import de.salonapp.app.ui.components.PrimaryButton
import de.salonapp.app.ui.components.SectionTitle
import de.salonapp.app.ui.components.SaCard
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.userMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.util.UUID

data class BookingBase(val services: List<Service>, val days: List<Day>, val original: Appointment?, val minHours: Double)

class BookingViewModel(private val api: ApiClient, private val changeId: String?) : ViewModel() {
    var base by mutableStateOf<Loadable<BookingBase>>(Loadable.Loading); private set
    var type by mutableStateOf("mann"); private set
    var serviceKey by mutableStateOf<String?>(null); private set
    var date by mutableStateOf<String?>(null); private set
    var time by mutableStateOf<String?>(null); private set
    var slots by mutableStateOf<Loadable<SlotsResponse>?>(null); private set
    var vorname by mutableStateOf("")
    var nachname by mutableStateOf("")
    var submitting by mutableStateOf(false); private set
    var submitError by mutableStateOf<Throwable?>(null); private set
    var result by mutableStateOf<Pair<Appointment, String>?>(null); private set

    /** Bleibt gleich, bis sich die Auswahl ändert -> Wiederholung nach Netzwerkfehler bucht nicht doppelt */
    private var requestId = UUID.randomUUID().toString()
    private var slotJob: Job? = null

    init { load() }

    fun load() {
        base = Loadable.Loading
        viewModelScope.launch {
            base = try {
                val services = async { api.services() }
                val days = async { api.days() }
                val cfg = async { api.config() }
                val original = changeId?.let { api.appointment(it) }
                if (original == null) {
                    val (me, _) = api.me()
                    vorname = me.vorname; nachname = me.nachname
                } else {
                    type = if (original.type == "kind") "kind" else "mann"
                    serviceKey = original.service
                }
                val d = days.await()
                date = d.firstOrNull { !it.closed }?.date
                Loadable.Ready(BookingBase(services.await(), d, original, cfg.await().selfCancelMinHours)).also { loadSlots() }
            } catch (e: Exception) { Loadable.Failed(e) }
        }
    }

    fun selectType(t: String) {
        if (type == t) return
        type = t
        serviceKey = if (t == "kind") "kind" else null
        changed()
    }
    fun selectService(k: String) { serviceKey = k; changed() }
    fun selectDate(d: String) { date = d; changed() }
    fun selectTime(t: String) { time = t; newRequest() }

    private fun changed() { time = null; newRequest(); loadSlots() }
    private fun newRequest() { requestId = UUID.randomUUID().toString(); submitError = null }

    fun loadSlots() {
        val d = date ?: return
        val k = (if (type == "kind") "kind" else serviceKey) ?: run { slots = null; return }
        slotJob?.cancel()
        slots = Loadable.Loading
        slotJob = viewModelScope.launch {
            slots = try { Loadable.Ready(api.slots(d, type, k)) } catch (e: Exception) { Loadable.Failed(e) }
        }
    }

    val canSubmit: Boolean
        get() = date != null && time != null && (type == "kind" || serviceKey != null) &&
            (changeId != null || (vorname.isNotBlank() && nachname.isNotBlank()))

    fun submit() {
        if (!canSubmit || submitting) return
        submitting = true
        submitError = null
        val k = if (type == "kind") "kind" else serviceKey!!
        viewModelScope.launch {
            try {
                result = if (changeId != null) api.requestChange(changeId, k, date!!, time!!, requestId)
                else api.book(type, k, date!!, time!!, vorname.trim(), nachname.trim(), requestId)
            } catch (e: Exception) {
                submitError = e
                // Slot inzwischen vergeben -> freie Zeiten neu laden
                if (e is ApiException && e.httpCode == 409) { time = null; newRequest(); submitError = e; loadSlots() }
            } finally { submitting = false }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingScreen(container: AppContainer, changeId: String?, onDone: (Appointment) -> Unit) {
    val vm: BookingViewModel = viewModel(key = "booking-$changeId") { BookingViewModel(container.api, changeId) }
    val net = stringResource(R.string.error_network)
    val generic = stringResource(R.string.error_generic)

    vm.result?.let { (appt, message) ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.book_success_title)) },
            text = { Text(message.ifBlank { stringResource(R.string.book_pending_note) }) },
            confirmButton = {
                TextButton(onClick = {
                    container.emit(AppEvent.AppointmentsChanged)
                    onDone(appt)
                }) { Text(stringResource(R.string.ok)) }
            },
        )
    }

    when (val b = vm.base) {
        is Loadable.Loading -> LoadingBox()
        is Loadable.Failed -> ErrorBox(b.error.userMessage(net, generic), vm::load)
        is Loadable.Ready -> Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(if (changeId != null) R.string.change_title else R.string.book_title), style = MaterialTheme.typography.headlineSmall)
            val original = b.data.original
            if (original != null) {
                InfoBanner(stringResource(R.string.change_info))
                SaCard {
                    Text(original.serviceLabel, style = MaterialTheme.typography.titleSmall)
                    Text("${Fmt.shortDate(original.date)} · ${stringResource(R.string.time_range, original.time, original.end)}",
                        style = MaterialTheme.typography.bodySmall, color = SaColors.Muted)
                }
            } else {
                SectionTitle(stringResource(R.string.book_who))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChoiceTile(stringResource(R.string.type_man), vm.type == "mann", { vm.selectType("mann") }, Modifier.weight(1f))
                    ChoiceTile(stringResource(R.string.type_child), vm.type == "kind", { vm.selectType("kind") }, Modifier.weight(1f))
                }
            }

            if (vm.type == "mann") {
                SectionTitle(stringResource(R.string.book_service))
                b.data.services.filter { it.category == "herr" }.forEach { s ->
                    ServiceTile(s, vm.serviceKey == s.key) { vm.selectService(s.key) }
                }
            }

            SectionTitle(stringResource(R.string.book_day))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(b.data.days, key = { it.date }) { d -> DayChip(d, vm.date == d.date) { vm.selectDate(d.date) } }
            }

            if (vm.type == "kind" || vm.serviceKey != null) {
                SectionTitle(stringResource(R.string.book_time))
                when (val s = vm.slots) {
                    null, is Loadable.Loading -> Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = SaColors.BlueGlow)
                    }
                    is Loadable.Failed -> ErrorBox(s.error.userMessage(net, generic), vm::loadSlots)
                    is Loadable.Ready -> when {
                        s.data.closed -> InfoBanner(stringResource(R.string.book_closed))
                        s.data.slots.isEmpty() -> InfoBanner(stringResource(R.string.book_no_slots))
                        else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            s.data.slots.forEach { slot -> SlotChip(slot.time, vm.time == slot.time) { vm.selectTime(slot.time) } }
                        }
                    }
                }
            }

            if (original == null) {
                SectionTitle(stringResource(R.string.book_person_name))
                NameFields(vm.vorname, { vm.vorname = it }, vm.nachname, { vm.nachname = it })
            }

            vm.submitError?.let { InfoBanner(it.userMessage(net, generic), color = SaColors.Red) }
            if (vm.time != null) {
                val service = b.data.services.firstOrNull { it.key == (if (vm.type == "kind") "kind" else vm.serviceKey) }
                SaCard {
                    SectionTitle(stringResource(R.string.book_summary))
                    Text(service?.label ?: "", style = MaterialTheme.typography.titleMedium)
                    Text("${Fmt.longDate(vm.date!!)}, ${vm.time} Uhr", style = MaterialTheme.typography.bodyMedium)
                    if (service != null) Text(
                        stringResource(R.string.minutes_short, service.duration) + " · " + service.priceLabel.ifBlank { stringResource(R.string.price_on_request) },
                        style = MaterialTheme.typography.bodySmall, color = SaColors.Muted,
                    )
                }
            }
            InfoBanner(stringResource(R.string.book_pending_note))
            PrimaryButton(stringResource(if (changeId != null) R.string.change_confirm else R.string.book_confirm), vm::submit,
                enabled = vm.canSubmit, loading = vm.submitting)
            Spacer(Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun ChoiceTile(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.heightIn(min = 52.dp).selectable(selected, onClick = onClick, role = Role.RadioButton),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) SaColors.Blue.copy(alpha = 0.35f) else Color(0x0DFFFFFF),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SaColors.BlueGlow else SaColors.Outline),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun ServiceTile(s: Service, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().selectable(selected, onClick = onClick, role = Role.RadioButton),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) SaColors.Blue.copy(alpha = 0.30f) else Color(0x0DFFFFFF),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SaColors.BlueGlow else SaColors.Outline),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(s.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(s.priceLabel, style = MaterialTheme.typography.titleMedium, color = SaColors.BlueGlow, fontWeight = FontWeight.Bold)
            }
            Text(stringResource(R.string.minutes_short, s.duration), style = MaterialTheme.typography.bodySmall, color = SaColors.Muted)
            if (s.description.isNotBlank()) Text(s.description, style = MaterialTheme.typography.bodySmall, color = SaColors.Muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun DayChip(d: Day, selected: Boolean, onClick: () -> Unit) {
    val enabledColor = if (d.closed) SaColors.Muted.copy(alpha = 0.4f) else SaColors.White
    Column(
        Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) SaColors.Blue else Color(0x0DFFFFFF))
            .border(1.dp, if (selected) SaColors.BlueGlow else SaColors.Outline, RoundedCornerShape(12.dp))
            .clickable(enabled = !d.closed, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(Fmt.weekday(d.date), style = MaterialTheme.typography.labelMedium, color = enabledColor)
        Text(Fmt.dayMonth(d.date), style = MaterialTheme.typography.titleSmall, color = enabledColor)
        if (d.closed) Text(stringResource(R.string.closed), style = MaterialTheme.typography.labelSmall, color = enabledColor)
    }
}

@Composable
private fun SlotChip(time: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        time,
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(min = 76.dp).clip(RoundedCornerShape(10.dp))
            .background(if (selected) SaColors.Blue else Color(0x0DFFFFFF))
            .border(1.dp, if (selected) SaColors.BlueGlow else SaColors.Outline, RoundedCornerShape(10.dp))
            .selectable(selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}
