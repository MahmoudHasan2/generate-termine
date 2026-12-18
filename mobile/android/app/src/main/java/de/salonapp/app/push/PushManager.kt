package de.salonapp.app.push

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import de.salonapp.app.BuildConfig
import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Push über Firebase Cloud Messaging. Die Firebase-Kennungen kommen aus
 * local.properties (nicht im Quellcode). Fehlen sie, läuft die App ohne Push –
 * Nachrichten und Termine werden dann beim Öffnen/Aktualisieren geladen.
 */
class PushManager(
    private val context: Context,
    private val api: ApiClient,
    private val session: SessionStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var enabled = false
        private set

    fun initialize() {
        if (BuildConfig.FIREBASE_APP_ID.isBlank() || BuildConfig.FIREBASE_PROJECT_ID.isBlank()) return
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(
                    context,
                    FirebaseOptions.Builder()
                        .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                        .setApiKey(BuildConfig.FIREBASE_API_KEY)
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                        .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                        .build()
                )
            }
            enabled = true
        } catch (e: Exception) {
            Log.w(TAG, "Firebase-Initialisierung fehlgeschlagen", e)
        }
    }

    suspend fun currentToken(): String? {
        if (!enabled) return null
        return suspendCancellableCoroutine { cont ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                cont.resume(if (task.isSuccessful) task.result else null)
            }
        }
    }

    /** Nach Anmeldung und bei neuem Token: Gerät beim Server registrieren. */
    fun registerAsync(token: String? = null) {
        if (!enabled || session.token == null) return
        scope.launch {
            try {
                val t = token ?: currentToken() ?: return@launch
                api.registerDevice(t, BuildConfig.VERSION_NAME)
            } catch (e: Exception) {
                Log.w(TAG, "Geräteregistrierung fehlgeschlagen: ${e.javaClass.simpleName}")
            }
        }
    }

    private companion object { const val TAG = "SalonPush" }
}
