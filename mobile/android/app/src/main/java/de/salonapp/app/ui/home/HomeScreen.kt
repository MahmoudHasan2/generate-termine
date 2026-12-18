package de.salonapp.app.ui.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import de.salonapp.app.data.AppConfig
import de.salonapp.app.data.Appointment
import de.salonapp.app.data.Customer
import de.salonapp.app.ui.Fmt
import de.salonapp.app.ui.Loadable
import de.salonapp.app.ui.components.BrandHeader
import de.salonapp.app.ui.components.ErrorBox
import de.salonapp.app.ui.components.InfoBanner
import de.salonapp.app.ui.components.LoadingBox
import de.salonapp.app.ui.components.PrimaryButton
import de.salonapp.app.ui.components.SecondaryButton
import de.salonapp.app.ui.components.SectionTitle
import de.salonapp.app.ui.components.StatusChip
import de.salonapp.app.ui.components.SaCard
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.safeStart
import de.salonapp.app.ui.userMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

data class HomeData(val config: AppConfig, val customer: Customer, val next: Appointment?, val unread: Int)

class HomeViewModel(private val api: ApiClient) : ViewModel() {
    var state by mutableStateOf<Loadable<HomeData>>(Loadable.Loading); private set

    init { load() }

    fun load() {
        if (state !is Loadable.Ready) state = Loadable.Loading
        viewModelScope.launch {
            state = try {
                val cfg = async { api.config() }
                val me = async { api.me() }
                val appts = async { api.appointments() }
                val (customer, unread) = me.await()
                Loadable.Ready(HomeData(cfg.await(), customer, appts.await().upcoming.firstOrNull(), unread))
            } catch (e: Exception) {
                if (state is Loadable.Ready) state else Loadable.Failed(e)
            }
        }
    }
}

private val DAY_ORDER = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

@Composable
fun HomeScreen(
    container: AppContainer,
    onBook: () -> Unit,
    onOpenAppointment: (String) -> Unit,
    onMessages: () -> Unit,
) {
    val vm: HomeViewModel = viewModel { HomeViewModel(container.api) }
    LaunchedEffect(Unit) { container.events.collect { vm.load() } }
    LaunchedEffect(Unit) { vm.load() }

    when (val s = vm.state) {
        is Loadable.Loading -> LoadingBox()
        is Loadable.Failed -> ErrorBox(s.error.userMessage(stringResource(R.string.error_network), stringResource(R.string.error_generic)), vm::load)
        is Loadable.Ready -> HomeContent(s.data, onBook, onOpenAppointment, onMessages)
    }
}

@Composable
private fun HomeContent(d: HomeData, onBook: () -> Unit, onOpenAppointment: (String) -> Unit, onMessages: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BrandHeader(stringResource(R.string.home_tagline))
        Text(
            if (d.customer.vorname.isNotBlank()) stringResource(R.string.home_greeting, d.customer.vorname) else stringResource(R.string.home_greeting_plain),
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        )
        if (d.unread > 0) {
            SaCard(onClick = onMessages) { Text(stringResource(R.string.unread_banner, d.unread), color = SaColors.BlueGlow, fontWeight = FontWeight.SemiBold) }
        }

        SectionTitle(stringResource(R.string.home_next_appointment))
        val next = d.next
        if (next != null) {
            SaCard(onClick = { onOpenAppointment(next.id) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(next.serviceLabel, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    StatusChip(next.status)
                }
                Text(Fmt.longDate(next.date), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                Text(stringResource(R.string.time_range, next.time, next.end), style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted)
            }
        } else {
            InfoBanner(stringResource(R.string.home_no_appointment))
        }
        PrimaryButton(stringResource(R.string.home_book_cta), onBook)
        SecondaryButton(stringResource(R.string.home_message_cta), onMessages)

        SectionTitle(stringResource(R.string.home_opening_hours), Modifier.padding(top = 8.dp))
        SaCard {
            val names = listOf(R.string.day_mon, R.string.day_tue, R.string.day_wed, R.string.day_thu, R.string.day_fri, R.string.day_sat, R.string.day_sun)
            DAY_ORDER.forEachIndexed { i, key ->
                val h = d.config.businessHours[key]
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(names[i]), style = MaterialTheme.typography.bodyMedium)
                    Text(if (h != null) "${h.open} – ${h.close}" else stringResource(R.string.closed),
                        style = MaterialTheme.typography.bodyMedium, color = if (h != null) SaColors.White else SaColors.Muted)
                }
            }
        }

        SectionTitle(stringResource(R.string.home_contact), Modifier.padding(top = 8.dp))
        SaCard {
            Text(d.config.salon.address, style = MaterialTheme.typography.bodyMedium)
            Text(d.config.salon.phone, style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted)
        }
        SecondaryButton(stringResource(R.string.call_salon), {
            ctx.safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d.config.salon.phone.filter { it.isDigit() || it == '+' })))
        })
        SecondaryButton(stringResource(R.string.open_maps), {
            ctx.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(d.config.salon.address))))
        })
        Spacer(Modifier.padding(8.dp))
    }
}
