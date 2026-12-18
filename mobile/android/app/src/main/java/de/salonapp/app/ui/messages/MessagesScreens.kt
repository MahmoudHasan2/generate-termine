package de.salonapp.app.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.salonapp.app.AppContainer
import de.salonapp.app.AppEvent
import de.salonapp.app.R
import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.Conversation
import de.salonapp.app.data.Message
import de.salonapp.app.ui.Fmt
import de.salonapp.app.ui.Loadable
import de.salonapp.app.ui.components.EmptyBox
import de.salonapp.app.ui.components.ErrorBox
import de.salonapp.app.ui.components.InfoBanner
import de.salonapp.app.ui.components.LoadingBox
import de.salonapp.app.ui.components.PrimaryButton
import de.salonapp.app.ui.components.SaCard
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.userMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

// ---------------- Posteingang ----------------

class InboxViewModel(private val api: ApiClient) : ViewModel() {
    var state by mutableStateOf<Loadable<List<Conversation>>>(Loadable.Loading); private set
    var opening by mutableStateOf(false); private set
    var openError by mutableStateOf<Throwable?>(null); private set

    fun load() {
        if (state !is Loadable.Ready) state = Loadable.Loading
        viewModelScope.launch {
            state = try { Loadable.Ready(api.conversations().first) } catch (e: Exception) { if (state is Loadable.Ready) state else Loadable.Failed(e) }
        }
    }

    fun openGeneral(onOpened: (String) -> Unit) {
        if (opening) return
        opening = true; openError = null
        viewModelScope.launch {
            try { onOpened(api.openConversation(null).id) } catch (e: Exception) { openError = e } finally { opening = false }
        }
    }
}

@Composable
fun InboxScreen(container: AppContainer, onOpen: (String) -> Unit) {
    val vm: InboxViewModel = viewModel { InboxViewModel(container.api) }
    LaunchedEffect(Unit) { vm.load() }
    LaunchedEffect(Unit) { container.events.collect { if (it == AppEvent.MessagesChanged) vm.load() } }
    val net = stringResource(R.string.error_network)
    val generic = stringResource(R.string.error_generic)

    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.messages_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            PrimaryButton(stringResource(R.string.new_enquiry), { vm.openGeneral(onOpen) }, loading = vm.opening)
        }
        vm.openError?.let { InfoBanner(it.userMessage(net, generic), Modifier.padding(16.dp), color = SaColors.Red) }
        when (val s = vm.state) {
            is Loadable.Loading -> LoadingBox()
            is Loadable.Failed -> ErrorBox(s.error.userMessage(net, generic), vm::load)
            is Loadable.Ready -> {
                val list = s.data.filter { it.lastMessage != null }
                if (list.isEmpty()) EmptyBox(stringResource(R.string.messages_empty))
                else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.id }) { c -> ConversationRow(c) { onOpen(c.id) } }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(c: Conversation, onClick: () -> Unit) {
    SaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (c.appointmentId == null) stringResource(R.string.general_enquiry) else c.subject,
                style = MaterialTheme.typography.titleSmall, fontWeight = if (c.unread > 0) FontWeight.Bold else FontWeight.SemiBold,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            c.lastMessage?.let { Text(Fmt.messageTime(it.createdAt), style = MaterialTheme.typography.labelSmall, color = SaColors.Muted) }
            if (c.unread > 0) { Spacer(Modifier.width(8.dp)); Badge(containerColor = SaColors.Red) { Text(c.unread.toString()) } }
        }
        c.lastMessage?.let {
            Text(
                (if (it.sender == "customer") stringResource(R.string.you) + ": " else "") + it.text,
                style = MaterialTheme.typography.bodySmall, color = SaColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ---------------- Unterhaltung ----------------

/** Nachricht in der Anzeige: vom Server bestätigt oder noch lokal (wird gesendet / fehlgeschlagen) */
data class UiMessage(
    val key: String,
    val seq: Int?,
    val sender: String,
    val text: String,
    val createdAt: String,
    val state: String, // sending | failed | sent | read
    val clientId: String?,
)

private fun Message.toUi() = UiMessage("s$id", seq, sender, text, createdAt, status, clientMsgId)

class ConversationViewModel(private val api: ApiClient, val conversationId: String) : ViewModel() {
    var conversation by mutableStateOf<Conversation?>(null); private set
    var initial by mutableStateOf<Loadable<Unit>>(Loadable.Loading); private set
    var hasMore by mutableStateOf(false); private set
    var loadingOlder by mutableStateOf(false); private set
    val items = mutableStateListOf<UiMessage>()
    private var pollJob: Job? = null

    init { load() }

    fun load() {
        initial = Loadable.Loading
        viewModelScope.launch {
            initial = try { refreshLatest(); Loadable.Ready(Unit) } catch (e: Exception) { Loadable.Failed(e) }
        }
    }

    /** Neueste Seite holen und mit dem lokalen Stand zusammenführen (neue Nachrichten + Lesestatus) */
    private suspend fun refreshLatest() {
        val page = api.messages(conversationId, limit = 30)
        conversation = page.conversation
        if (items.none { it.seq != null }) hasMore = page.hasMore
        merge(page.messages)
        if (page.conversation.unread > 0) runCatching { api.markRead(conversationId) }
    }

    private fun merge(server: List<Message>) {
        val bySeq = items.filter { it.seq != null }.associateBy { it.seq!! }.toMutableMap()
        server.forEach { bySeq[it.seq] = it.toUi() }
        val serverClientIds = server.mapNotNull { it.clientMsgId }.toSet()
        val local = items.filter { it.seq == null && it.clientId !in serverClientIds }
        items.clear()
        items.addAll(bySeq.values.sortedBy { it.seq })
        items.addAll(local)
    }

    fun loadOlder() {
        val oldest = items.firstOrNull { it.seq != null }?.seq ?: return
        if (loadingOlder) return
        loadingOlder = true
        viewModelScope.launch {
            try {
                val page = api.messages(conversationId, beforeSeq = oldest, limit = 30)
                hasMore = page.hasMore
                merge(page.messages)
            } catch (_: Exception) { } finally { loadingOlder = false }
        }
    }

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val clientId = UUID.randomUUID().toString()
        val now = java.time.OffsetDateTime.now(Fmt.zone).toString()
        items.add(UiMessage("l$clientId", null, "customer", t, now, "sending", clientId))
        deliver(clientId)
    }

    /** Erneut senden mit DERSELBEN client_msg_id -> der Server legt keine Doppelnachricht an */
    fun retry(m: UiMessage) {
        val i = items.indexOfFirst { it.key == m.key }
        if (i < 0 || m.clientId == null) return
        items[i] = m.copy(state = "sending")
        deliver(m.clientId)
    }

    private fun deliver(clientId: String) {
        viewModelScope.launch {
            val m = items.firstOrNull { it.clientId == clientId && it.seq == null } ?: return@launch
            try {
                val saved = api.sendMessage(conversationId, m.text, clientId)
                val i = items.indexOfFirst { it.key == m.key }
                if (i >= 0) items.removeAt(i)
                merge(listOf(saved))
            } catch (e: Exception) {
                val i = items.indexOfFirst { it.key == m.key }
                if (i >= 0) items[i] = items[i].copy(state = "failed")
            }
        }
    }

    /** Solange die Unterhaltung sichtbar ist: alle 5 Sekunden auf neue Antworten prüfen */
    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000)
                runCatching { refreshLatest() }
            }
        }
    }

    fun stopPolling() { pollJob?.cancel() }
    fun refreshNow() { viewModelScope.launch { runCatching { refreshLatest() } } }
}

@Composable
fun ConversationScreen(container: AppContainer, conversationId: String) {
    val vm: ConversationViewModel = viewModel(key = "conv-$conversationId") { ConversationViewModel(container.api, conversationId) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) { vm.refreshNow(); vm.startPolling() }
            if (e == Lifecycle.Event.ON_PAUSE) vm.stopPolling()
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); vm.stopPolling() }
    }
    LaunchedEffect(Unit) { container.events.collect { if (it == AppEvent.MessagesChanged) vm.refreshNow() } }
    val net = stringResource(R.string.error_network)
    val generic = stringResource(R.string.error_generic)
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(vm.items.lastOrNull()?.key) {
        if (vm.items.isNotEmpty()) listState.animateScrollToItem(vm.items.size - 1 + if (vm.hasMore) 1 else 0)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        val c = vm.conversation
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                if (c == null || c.appointmentId == null) stringResource(R.string.general_enquiry) else c.subject,
                style = MaterialTheme.typography.titleLarge,
            )
            c?.appointment?.let { Text(it.serviceLabel, style = MaterialTheme.typography.bodySmall, color = SaColors.Muted) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val s = vm.initial) {
                is Loadable.Loading -> LoadingBox()
                is Loadable.Failed -> ErrorBox(s.error.userMessage(net, generic), vm::load)
                is Loadable.Ready -> if (vm.items.isEmpty()) EmptyBox(stringResource(R.string.conversation_empty)) else LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (vm.hasMore) item(key = "older") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (vm.loadingOlder) CircularProgressIndicator(color = SaColors.BlueGlow)
                            else TextButton(onClick = vm::loadOlder) { Text(stringResource(R.string.load_older)) }
                        }
                    }
                    items(vm.items, key = { it.key }) { m -> Bubble(m) { vm.retry(m) } }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(2000) },
                placeholder = { Text(stringResource(R.string.message_placeholder)) },
                maxLines = 5,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = { vm.send(draft); draft = "" },
                enabled = draft.isNotBlank() && vm.initial is Loadable.Ready,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = SaColors.Blue),
                modifier = Modifier.padding(bottom = 4.dp),
            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.send)) }
        }
    }
}

@Composable
private fun Bubble(m: UiMessage, onRetry: () -> Unit) {
    val mine = m.sender == "customer"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(14.dp, 14.dp, if (mine) 4.dp else 14.dp, if (mine) 14.dp else 4.dp))
                .background(if (mine) SaColors.Blue else Color(0x14FFFFFF))
                .then(if (m.state == "failed") Modifier.clickable(onClick = onRetry) else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (!mine) Text(stringResource(R.string.salon), style = MaterialTheme.typography.labelSmall, color = SaColors.BlueGlow, fontWeight = FontWeight.Bold)
            Text(m.text, style = MaterialTheme.typography.bodyMedium)
            val status = when {
                !mine -> ""
                m.state == "sending" -> stringResource(R.string.msg_sending)
                m.state == "failed" -> stringResource(R.string.msg_failed)
                m.state == "read" -> stringResource(R.string.msg_read)
                else -> stringResource(R.string.msg_sent)
            }
            Text(
                listOf(Fmt.messageTime(m.createdAt), status).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = if (m.state == "failed") Color(0xFFFFB4B4) else SaColors.Muted,
                modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
            )
        }
    }
}
