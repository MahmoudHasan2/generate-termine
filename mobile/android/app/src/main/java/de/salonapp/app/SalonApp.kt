package de.salonapp.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.KeystoreSessionStore
import de.salonapp.app.data.SessionStore
import de.salonapp.app.push.PushManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** Ereignisse, die mehrere Bildschirme betreffen (z.B. Push eingegangen -> neu laden) */
sealed interface AppEvent {
    data object MessagesChanged : AppEvent
    data object AppointmentsChanged : AppEvent
}

class AppContainer(app: Application) {
    val session: SessionStore = KeystoreSessionStore(app)
    val api = ApiClient(BuildConfig.API_BASE_URL, session, "SalonApp-Android/${BuildConfig.VERSION_NAME}")
    val push = PushManager(app, api, session)
    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppEvent> = _events
    fun emit(e: AppEvent) { _events.tryEmit(e) }
}

class SalonApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
        container.push.initialize()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_APPOINTMENTS, getString(R.string.channel_appointments), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_MESSAGES, getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH))
    }

    companion object {
        const val CHANNEL_APPOINTMENTS = "appointments"
        const val CHANNEL_MESSAGES = "messages"
    }
}
