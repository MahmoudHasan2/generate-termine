package de.salonapp.app.ui.profile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.salonapp.app.AppContainer
import de.salonapp.app.BuildConfig
import de.salonapp.app.R
import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.Customer
import de.salonapp.app.data.Prefs
import de.salonapp.app.push.PushManager
import de.salonapp.app.ui.Loadable
import de.salonapp.app.ui.auth.NameFields
import de.salonapp.app.ui.components.ErrorBox
import de.salonapp.app.ui.components.InfoBanner
import de.salonapp.app.ui.components.LoadingBox
import de.salonapp.app.ui.components.PrimaryButton
import de.salonapp.app.ui.components.SecondaryButton
import de.salonapp.app.ui.components.SectionTitle
import de.salonapp.app.ui.components.SaCard
import de.salonapp.app.ui.safeStart
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.userMessage
import kotlinx.coroutines.launch

class ProfileViewModel(private val api: ApiClient, private val push: PushManager) : ViewModel() {
    var state by mutableStateOf<Loadable<Customer>>(Loadable.Loading); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var error by mutableStateOf<Throwable?>(null); private set

    init { load() }

    fun load() {
        viewModelScope.launch {
            state = try { Loadable.Ready(api.me().first) } catch (e: Exception) { Loadable.Failed(e) }
        }
    }

    private fun op(block: suspend () -> Unit) {
        busy = true; error = null; message = null
        viewModelScope.launch { try { block() } catch (e: Exception) { error = e } finally { busy = false } }
    }

    fun saveName(v: String, n: String, saved: String) = op { state = Loadable.Ready(api.updateProfile(v.trim(), n.trim())); message = saved }
    fun savePrefs(p: Prefs) = op { state = Loadable.Ready(api.updateProfile(prefs = p)) }

    /** Abmelden: Push-Token beim Server entfernen, damit dieses Gerät nichts mehr erhält */
    fun logout(done: () -> Unit) = op {
        try { api.logout(push.currentToken()) } catch (_: Exception) { }
        done()
    }

    fun deleteAccount(done: () -> Unit) = op { api.deleteAccount(); done() }
}

@Composable
fun ProfileScreen(container: AppContainer, onLoggedOut: () -> Unit) {
    val vm: ProfileViewModel = viewModel { ProfileViewModel(container.api, container.push) }
    val net = stringResource(R.string.error_network)
    val generic = stringResource(R.string.error_generic)
    val savedText = stringResource(R.string.profile_saved)
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    var notificationsAllowed by remember { mutableStateOf(NotificationManagerCompat.from(ctx).areNotificationsEnabled()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        if (granted) container.push.registerAsync()
    }

    when (val s = vm.state) {
        is Loadable.Loading -> LoadingBox()
        is Loadable.Failed -> ErrorBox(s.error.userMessage(net, generic), vm::load)
        is Loadable.Ready -> {
            val c = s.data
            var vorname by rememberSaveable(c.id) { mutableStateOf(c.vorname) }
            var nachname by rememberSaveable(c.id) { mutableStateOf(c.nachname) }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(stringResource(R.string.delete_account_title)) },
                    text = { Text(stringResource(R.string.delete_account_text)) },
                    confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteAccount(onLoggedOut) }) { Text(stringResource(R.string.delete_account_confirm), color = SaColors.Red) } },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
                vm.message?.let { InfoBanner(it, color = SaColors.Green) }
                vm.error?.let { InfoBanner(it.userMessage(net, generic), color = SaColors.Red) }

                SaCard {
                    SectionTitle(stringResource(R.string.profile_phone))
                    Text(c.phone, style = MaterialTheme.typography.bodyLarge)
                }
                NameFields(vorname, { vorname = it }, nachname, { nachname = it })
                PrimaryButton(stringResource(R.string.save), { vm.saveName(vorname, nachname, savedText) },
                    enabled = vorname.isNotBlank() && nachname.isNotBlank() && (vorname != c.vorname || nachname != c.nachname), loading = vm.busy)

                SectionTitle(stringResource(R.string.notifications), Modifier.padding(top = 8.dp))
                if (!notificationsAllowed) {
                    InfoBanner(stringResource(R.string.notif_permission_hint), color = SaColors.Amber)
                    SecondaryButton(stringResource(R.string.notif_permission_button), {
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            ctx.safeStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                        }
                    })
                }
                PrefSwitch(stringResource(R.string.notif_appointments), c.prefs.pushAppointments, !vm.busy) { vm.savePrefs(c.prefs.copy(pushAppointments = it)) }
                PrefSwitch(stringResource(R.string.notif_messages), c.prefs.pushMessages, !vm.busy) { vm.savePrefs(c.prefs.copy(pushMessages = it)) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { uri.openUri("https://example.com/datenschutz.html") }) { Text(stringResource(R.string.privacy)) }
                    TextButton(onClick = { uri.openUri("https://example.com/impressum.html") }) { Text(stringResource(R.string.imprint)) }
                }
                SecondaryButton(stringResource(R.string.logout), { vm.logout(onLoggedOut) }, enabled = !vm.busy)
                SecondaryButton(stringResource(R.string.delete_account), { confirmDelete = true }, danger = true, enabled = !vm.busy)
                Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.labelSmall,
                    color = SaColors.Muted, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.padding(8.dp))
            }
        }
    }
}

@Composable
private fun PrefSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = SaColors.Blue))
    }
}
