package de.salonapp.app.push

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import de.salonapp.app.AppEvent
import de.salonapp.app.MainActivity
import de.salonapp.app.R
import de.salonapp.app.SalonApp

class SalonMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        (application as SalonApp).container.push.registerAsync(token)
    }

    @android.annotation.SuppressLint("MissingPermission") // Berechtigung wird unten geprüft
    /** Läuft nur, wenn die App im Vordergrund ist (sonst zeigt Android die Benachrichtigung selbst). */
    override fun onMessageReceived(message: RemoteMessage) {
        val container = (application as SalonApp).container
        val type = message.data["type"]
        container.emit(if (type == "message") AppEvent.MessagesChanged else AppEvent.AppointmentsChanged)

        val title = message.notification?.title ?: getString(R.string.app_name)
        val body = message.notification?.body ?: return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33) return

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            message.data.forEach { (k, v) -> putExtra(k, v) }
        }
        val pi = PendingIntent.getActivity(this, (System.currentTimeMillis() % 100000).toInt(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val channel = if (type == "message") SalonApp.CHANNEL_MESSAGES else SalonApp.CHANNEL_APPOINTMENTS
        val n = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.sa_blue))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(this).notify((message.data["conversation_id"] ?: message.data["appointment_id"] ?: "wf").hashCode(), n)
    }
}
