package de.salonapp.app.ui.auth

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.salonapp.app.AppContainer
import de.salonapp.app.R
import de.salonapp.app.data.ApiClient
import de.salonapp.app.push.PushManager
import de.salonapp.app.ui.components.BrandHeader
import de.salonapp.app.ui.components.PrimaryButton
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.userMessage
import kotlinx.coroutines.launch

enum class AuthStep { Phone, Code, Profile }

class AuthViewModel(private val api: ApiClient, private val push: PushManager) : ViewModel() {
    var step by mutableStateOf(AuthStep.Phone); private set
    var phone by mutableStateOf(""); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set
    var done by mutableStateOf(false); private set

    fun requestCode(input: String) {
        if (loading) return
        phone = input.trim()
        launchOp { api.requestCode(phone); step = AuthStep.Code }
    }

    fun resend() = launchOp { api.requestCode(phone) }

    fun verify(code: String, device: String) = launchOp {
        val customer = api.verifyCode(phone, code.filter(Char::isDigit), device)
        push.registerAsync()
        if (customer.profileComplete) done = true else step = AuthStep.Profile
    }

    fun saveProfile(vorname: String, nachname: String) = launchOp {
        api.updateProfile(vorname.trim(), nachname.trim())
        done = true
    }

    fun back() { error = null; step = AuthStep.Phone }

    private fun launchOp(block: suspend () -> Unit) {
        loading = true
        error = null
        viewModelScope.launch {
            try { block() } catch (e: Exception) { error = e } finally { loading = false }
        }
    }
}

@Composable
fun AuthScreen(container: AppContainer, onLoggedIn: () -> Unit) {
    val vm: AuthViewModel = viewModel { AuthViewModel(container.api, container.push) }
    LaunchedEffect(vm.done) { if (vm.done) onLoggedIn() }
    val errorText = vm.error?.userMessage(stringResource(R.string.error_network), stringResource(R.string.error_generic))
    val uri = LocalUriHandler.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BrandHeader()
            Spacer(Modifier.height(8.dp))
            when (vm.step) {
                AuthStep.Phone -> PhoneStep(vm, errorText)
                AuthStep.Code -> CodeStep(vm, errorText)
                AuthStep.Profile -> ProfileStep(vm, errorText)
            }
            if (vm.step == AuthStep.Phone) {
                Text(stringResource(R.string.login_privacy_note), style = MaterialTheme.typography.bodySmall, color = SaColors.Muted, textAlign = TextAlign.Center)
                TextButton(onClick = { uri.openUri("https://example.com/datenschutz.html") }) { Text(stringResource(R.string.privacy)) }
            }
        }
    }
}

@Composable
private fun PhoneStep(vm: AuthViewModel, errorText: String?) {
    var phone by rememberSaveable { mutableStateOf(vm.phone) }
    Text(stringResource(R.string.login_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(stringResource(R.string.login_subtitle), style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted, textAlign = TextAlign.Center)
    OutlinedTextField(
        value = phone,
        onValueChange = { phone = it.filter { c -> c.isDigit() || c in "+ /-()" }.take(25) },
        label = { Text(stringResource(R.string.phone_label)) },
        placeholder = { Text(stringResource(R.string.phone_hint)) },
        singleLine = true,
        isError = errorText != null,
        supportingText = errorText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (phone.isNotBlank()) vm.requestCode(phone) }),
        modifier = Modifier.fillMaxWidth(),
    )
    PrimaryButton(stringResource(R.string.send_code), { vm.requestCode(phone) }, enabled = phone.count(Char::isDigit) >= 6, loading = vm.loading)
}

@Composable
private fun CodeStep(vm: AuthViewModel, errorText: String?) {
    var code by rememberSaveable { mutableStateOf("") }
    val device = remember { "${Build.MANUFACTURER} ${Build.MODEL}".take(80) }
    Text(stringResource(R.string.code_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.code_subtitle, vm.phone), style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted, textAlign = TextAlign.Center)
    OutlinedTextField(
        value = code,
        onValueChange = { v ->
            code = v.filter(Char::isDigit).take(6)
            if (code.length == 6 && !vm.loading) vm.verify(code, device)
        },
        label = { Text(stringResource(R.string.code_label)) },
        singleLine = true,
        isError = errorText != null,
        supportingText = errorText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (code.length == 6) vm.verify(code, device) }),
        modifier = Modifier.fillMaxWidth(),
    )
    PrimaryButton(stringResource(R.string.verify), { vm.verify(code, device) }, enabled = code.length == 6, loading = vm.loading)
    TextButton(onClick = { code = ""; vm.resend() }, enabled = !vm.loading) { Text(stringResource(R.string.resend_code)) }
    TextButton(onClick = vm::back) { Text(stringResource(R.string.change_number)) }
}

@Composable
private fun ProfileStep(vm: AuthViewModel, errorText: String?) {
    var vorname by rememberSaveable { mutableStateOf("") }
    var nachname by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.profile_setup_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(stringResource(R.string.profile_setup_subtitle), style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted, textAlign = TextAlign.Center)
    NameFields(vorname, { vorname = it }, nachname, { nachname = it })
    if (errorText != null) Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    PrimaryButton(stringResource(R.string.continue_label), { vm.saveProfile(vorname, nachname) },
        enabled = vorname.isNotBlank() && nachname.isNotBlank(), loading = vm.loading)
}

@Composable
fun NameFields(vorname: String, onVorname: (String) -> Unit, nachname: String, onNachname: (String) -> Unit) {
    val opts = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
    OutlinedTextField(vorname, { onVorname(it.take(60)) }, label = { Text(stringResource(R.string.first_name)) },
        singleLine = true, keyboardOptions = opts, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(nachname, { onNachname(it.take(60)) }, label = { Text(stringResource(R.string.last_name)) },
        singleLine = true, keyboardOptions = opts.copy(imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth())
}
