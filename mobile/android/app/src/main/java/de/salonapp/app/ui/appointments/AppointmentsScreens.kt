package de.salonapp.app.ui.appointments

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.salonapp.app.AppContainer
import de.salonapp.app.AppEvent
import de.salonapp.app.R
import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.Appointment
import de.salonapp.app.data.AppointmentsResponse
import de.salonapp.app.ui.Fmt
import de.salonapp.app.ui.Loadable
import de.salonapp.app.ui.components.EmptyBox
import de.salonapp.app.ui.components.ErrorBox
import de.salonapp.app.ui.components.InfoBanner
import de.salonapp.app.ui.components.LoadingBox
import de.salonapp.app.ui.components.PrimaryButton
import de.salonapp.app.ui.components.SecondaryButton
import de.salonapp.app.ui.components.SectionTitle
import de.salonapp.app.ui.components.StatusChip
import de.salonapp.app.ui.components.SaCard
import de.salonapp.app.ui.safeStart
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.userMessage
import kotlinx.coroutines.launch

// ---------------- Liste ----------------

class AppointmentsViewModel(private val api: ApiClient) : ViewModel() {
    var state by mutableStateOf<Loadable<AppointmentsResponse>>(Loadable.Loading); private set
    init { load() }
    fun load() {
        if (state !is Loadable.Ready) state = Loadable.Loading
        viewModelScope.launch {
            state = try { Loadable.Ready(api.appointments()) } catch (e: Exception) { if (state is Loadable.Ready) state else Loadable.Failed(e) }
        }
    }
}

@Composable
fun AppointmentsScreen(container: AppContainer, onOpen: (String) -> Unit) {
    val vm: AppointmentsViewModel = viewModel { AppointmentsViewModel(container.api) }
    LaunchedEffect(Unit) { vm.load() }
    LaunchedEffect(Unit) { container.events.collect { if (it == AppEvent.AppointmentsChanged) vm.load() } }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.appointments_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp))
        TabRow(selectedTabIndex = tab, containerColor = SaColors.Black, contentColor = SaColors.BlueGlow) {
            listOf(R.string.tab_upcoming, R.string.tab_past, R.string.tab_cancelled).forEachIndexed { i, res ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(res), maxLines = 1) })
            }
        }
        when (val s = vm.state) {
            is Loadable.Loading -> LoadingBox()
            is Loadable.Failed -> ErrorBox(s.error.userMessage(stringResource(R.string.error_network), stringResource(R.string.error_generic)), vm::load)
            is Loadable.Ready -> {
                val (list, empty) = when (tab) {
                    0 -> s.data.upcoming to R.string.appointments_empty_upcoming
                    1 -> s.data.past to R.string.appointments_empty_past
                    else -> s.data.cancelled to R.string.appointments_empty_cancelled
                }
                if (list.isEmpty()) EmptyBox(stringResource(empty))
                else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.id }) { a -> AppointmentRow(a) { onOpen(a.id) } }
                }
            }
        }
    }
}

@Composable
private fun AppointmentRow(a: Appointment, onClick: () -> Unit) {
    SaCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(a.serviceLabel, style = MaterialTheme.typography.titleMedium)
                Text(Fmt.shortDate(a.date), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.time_range, a.time, a.end), style = MaterialTheme.typography.bodySmall, color = SaColors.Muted)
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(a.status)
        }
        if (a.pendingChange != null) {
            Text(stringResource(R.string.detail_pending_change, "${Fmt.shortDate(a.pendingChange.date)} ${a.pendingChange.time}"),
                style = MaterialTheme.typography.bodySmall, color = SaColors.Amber, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ---------------- Details ----------------

class AppointmentDetailViewModel(private val api: ApiClient, private val id: String) : ViewModel() {
    var state by mutableStateOf<Loadable<Appointment>>(Loadable.Loading); private set
    var minHours by mutableStateOf(3.0); private set
    var salonPhone by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var actionError by mutableStateOf<Throwable?>(null); private set
    var info by mutableStateOf<String?>(null)

    init { load() }

    fun load() {
        viewModelScope.launch {
            try {
                val cfg = api.config()
                minHours = cfg.selfCancelMinHours; salonPhone = cfg.salon.phone
            } catch (_: Exception) { }
            state = try { Loadable.Ready(api.appointment(id)) } catch (e: Exception) { if (state is Loadable.Ready) state else Loadable.Failed(e) }
        }
    }

    fun cancel(onSuccess: () -> Unit) {
        busy = true; actionError = null
        viewModelScope.launch {
            try {
                state = Loadable.Ready(api.cancel(id))
                onSuccess()
            } catch (e: Exception) { actionError = e; load() } finally { busy = false }
        }
    }

    suspend fun openConversation(): String = api.openConversation(id).id
}

@Composable
fun AppointmentDetailScreen(
    container: AppContainer,
    id: String,
    onChange: (String) -> Unit,
    onOpenConversation: (String) -> Unit,
) {
    val vm: AppointmentDetailViewModel = viewModel(key = "appt-$id") { AppointmentDetailViewModel(container.api, id) }
    LaunchedEffect(Unit) { container.events.collect { if (it == AppEvent.AppointmentsChanged) vm.load() } }
    val net = stringResource(R.string.error_network)
    val generic = stringResource(R.string.error_generic)
    val cancelledText = stringResource(R.string.cancel_success)
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var openingChat by rememberSaveable { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    when (val s = vm.state) {
        is Loadable.Loading -> LoadingBox()
        is Loadable.Failed -> ErrorBox(s.error.userMessage(net, generic), vm::load)
        is Loadable.Ready -> {
            val a = s.data
            if (confirmCancel) {
                AlertDialog(
                    onDismissRequest = { confirmCancel = false },
                    title = { Text(stringResource(R.string.cancel_confirm_title)) },
                    text = { Text(stringResource(R.string.cancel_confirm_text, "${Fmt.shortDate(a.date)}, ${a.time} Uhr")) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmCancel = false
                            vm.cancel { vm.info = cancelledText; container.emit(AppEvent.AppointmentsChanged) }
                        }) { Text(stringResource(R.string.cancel_confirm_yes), color = SaColors.Red) }
                    },
                    dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text(stringResource(R.string.cancel_keep)) } },
                )
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.appointment_detail), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    StatusChip(a.status)
                }
                vm.info?.let { InfoBanner(it, color = SaColors.Green) }
                vm.actionError?.let { InfoBanner(it.userMessage(net, generic), color = SaColors.Red) }
                SaCard {
                    DetailLine(stringResource(R.string.detail_service), a.serviceLabel)
                    DetailLine(stringResource(R.string.detail_when), "${Fmt.longDate(a.date)}\n${stringResource(R.string.time_range, a.time, a.end)}")
                    DetailLine(stringResource(R.string.detail_duration), stringResource(R.string.minutes_short, a.duration))
                    DetailLine(stringResource(R.string.detail_price), a.priceLabel.ifBlank { stringResource(R.string.price_on_request) })
                    DetailLine(stringResource(R.string.detail_person), "${a.vorname} ${a.nachname}".trim())
                }
                if (a.status == "pending") InfoBanner(stringResource(R.string.book_pending_note))
                a.pendingChange?.let {
                    InfoBanner(stringResource(R.string.detail_pending_change, "${Fmt.shortDate(it.date)} ${it.time}"), color = SaColors.Amber)
                }
                if (a.isUpcoming) {
                    if (a.canChange) PrimaryButton(stringResource(R.string.action_change_appointment), { onChange(a.id) })
                    if (a.canCancel) SecondaryButton(stringResource(R.string.action_cancel_appointment), { confirmCancel = true }, danger = true, enabled = !vm.busy)
                    if (!a.canCancel) {
                        InfoBanner(stringResource(R.string.too_late_info, vm.minHours.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }))
                        SecondaryButton(stringResource(R.string.call_salon), {
                            ctx.safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + vm.salonPhone.filter { it.isDigit() || it == '+' })))
                        })
                    }
                }
                SecondaryButton(stringResource(R.string.action_message_about), {
                    if (!openingChat) {
                        openingChat = true
                        scope.launch {
                            try { onOpenConversation(vm.openConversation()) }
                            catch (e: Exception) { vm.info = e.userMessage(net, generic) }
                            finally { openingChat = false }
                        }
                    }
                }, enabled = !openingChat)
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        SectionTitle(label, Modifier.padding(0.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
