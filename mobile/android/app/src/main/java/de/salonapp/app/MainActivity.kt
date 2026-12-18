package de.salonapp.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.salonapp.app.ui.appointments.AppointmentDetailScreen
import de.salonapp.app.ui.appointments.AppointmentsScreen
import de.salonapp.app.ui.auth.AuthScreen
import de.salonapp.app.ui.booking.BookingScreen
import de.salonapp.app.ui.home.HomeScreen
import de.salonapp.app.ui.messages.ConversationScreen
import de.salonapp.app.ui.messages.InboxScreen
import de.salonapp.app.ui.profile.ProfileScreen
import de.salonapp.app.ui.theme.SaColors
import de.salonapp.app.ui.theme.SalonTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** Ziel aus einer angetippten Push-Benachrichtigung */
    private val deepLink = MutableStateFlow<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLink.value = DeepLink.from(intent)
        val container = (application as SalonApp).container
        setContent { SalonTheme { SalonRoot(container, deepLink) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        deepLink.value = DeepLink.from(intent)
    }
}

data class DeepLink(val conversationId: String?, val appointmentId: String?) {
    companion object {
        fun from(i: Intent?): DeepLink? {
            val e = i?.extras ?: return null
            val conv = e.getString("conversation_id")
            val appt = e.getString("appointment_id")
            return if (conv == null && appt == null) null else DeepLink(conv, appt)
        }
    }
}

private object Routes {
    const val HOME = "home"
    const val BOOK = "book"
    const val CHANGE = "change/{id}"
    const val APPOINTMENTS = "appointments"
    const val APPOINTMENT = "appointment/{id}"
    const val MESSAGES = "messages"
    const val CONVERSATION = "conversation/{id}"
    const val PROFILE = "profile"
    fun appointment(id: String) = "appointment/$id"
    fun change(id: String) = "change/$id"
    fun conversation(id: String) = "conversation/$id"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)
private val TABS = listOf(
    Tab(Routes.HOME, R.string.nav_home, Icons.Filled.Home),
    Tab(Routes.BOOK, R.string.nav_book, Icons.Filled.DateRange),
    Tab(Routes.APPOINTMENTS, R.string.nav_appointments, Icons.AutoMirrored.Filled.List),
    Tab(Routes.MESSAGES, R.string.nav_messages, Icons.Filled.Email),
    Tab(Routes.PROFILE, R.string.nav_profile, Icons.Filled.Person),
)

@Composable
fun SalonRoot(container: AppContainer, deepLink: MutableStateFlow<DeepLink?>) {
    var loggedIn by rememberSaveable { mutableStateOf(container.session.token != null) }
    val snackbar = remember { SnackbarHostState() }
    val expired = stringResource(R.string.session_expired)

    LaunchedEffect(Unit) {
        container.api.unauthorized.collect {
            loggedIn = false
            snackbar.showSnackbar(expired)
        }
    }

    if (!loggedIn) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = SaColors.Black) { p ->
            Box(Modifier.padding(p)) { AuthScreen(container) { loggedIn = true } }
        }
    } else {
        MainScaffold(container, deepLink, snackbar) { loggedIn = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(
    container: AppContainer,
    deepLink: MutableStateFlow<DeepLink?>,
    snackbar: SnackbarHostState,
    onLoggedOut: () -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var unread by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Benachrichtigungen erlauben (Android 13+), einmalig nach der Anmeldung
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) container.push.registerAsync() }
    LaunchedEffect(Unit) {
        container.push.registerAsync()
        if (Build.VERSION.SDK_INT >= 33 && container.push.enabled &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Ungelesen-Zähler: im Vordergrund jede Minute + sofort bei Push
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                runCatching { unread = container.api.unread() }
                delay(60_000)
            }
        }
    }
    LaunchedEffect(Unit) { container.events.collect { runCatching { unread = container.api.unread() } } }
    LaunchedEffect(route) { if (route == Routes.MESSAGES || route == Routes.CONVERSATION) runCatching { unread = container.api.unread() } }

    // Push angetippt -> passende Ansicht öffnen
    val link by deepLink.collectAsState()
    LaunchedEffect(link) {
        val l = link ?: return@LaunchedEffect
        when {
            l.conversationId != null -> nav.navigate(Routes.conversation(l.conversationId))
            l.appointmentId != null -> nav.navigate(Routes.appointment(l.appointmentId))
        }
        deepLink.value = null
    }

    val isTopLevel = TABS.any { it.route == route }
    Scaffold(
        containerColor = SaColors.Black,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (!isTopLevel && route != null) {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SaColors.Black),
                )
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color0x1F) {
                TABS.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = { nav.goTab(tab.route) },
                        icon = {
                            if (tab.route == Routes.MESSAGES && unread > 0) {
                                BadgedBox(badge = { Badge(containerColor = SaColors.Red) { Text(unread.toString()) } }) { Icon(tab.icon, null) }
                            } else Icon(tab.icon, null)
                        },
                        label = { Text(stringResource(tab.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SaColors.White, selectedTextColor = SaColors.BlueGlow,
                            indicatorColor = SaColors.Blue, unselectedIconColor = SaColors.Muted, unselectedTextColor = SaColors.Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize().padding(padding)) {
            composable(Routes.HOME) {
                HomeScreen(container,
                    onBook = { nav.goTab(Routes.BOOK) },
                    onOpenAppointment = { nav.navigate(Routes.appointment(it)) },
                    onMessages = { nav.goTab(Routes.MESSAGES) })
            }
            composable(Routes.BOOK) {
                BookingScreen(container, null) { appt ->
                    nav.goTab(Routes.APPOINTMENTS)
                    nav.navigate(Routes.appointment(appt.id))
                }
            }
            composable(Routes.CHANGE, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                BookingScreen(container, e.arguments?.getString("id")) { appt ->
                    nav.popBackStack()
                    nav.navigate(Routes.appointment(appt.id))
                }
            }
            composable(Routes.APPOINTMENTS) { AppointmentsScreen(container) { nav.navigate(Routes.appointment(it)) } }
            composable(Routes.APPOINTMENT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                AppointmentDetailScreen(container, e.arguments?.getString("id").orEmpty(),
                    onChange = { nav.navigate(Routes.change(it)) },
                    onOpenConversation = { nav.navigate(Routes.conversation(it)) })
            }
            composable(Routes.MESSAGES) { InboxScreen(container) { nav.navigate(Routes.conversation(it)) } }
            composable(Routes.CONVERSATION, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                ConversationScreen(container, e.arguments?.getString("id").orEmpty())
            }
            composable(Routes.PROFILE) { ProfileScreen(container, onLoggedOut) }
        }
    }
}

private val Color0x1F = androidx.compose.ui.graphics.Color(0xFF1F1F1F)

/** Tab wechseln wie in nativen Apps üblich: Zustand je Tab bleibt erhalten, kein Stapeln */
private fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

