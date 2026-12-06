package eu.kelosocial.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class KeloMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        // Never log or persist the token here. The authenticated website bridge
        // retrieves it after sign-in when it sends "push:register".
    }

    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        if (data.isEmpty()) return

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        KeloPush.ensureChannels(this)

        val type = data["type"] ?: "general"
        val isPrivateMessage = type == "message"
        val title = if (isPrivateMessage) {
            "Kelo Social"
        } else {
            data["title"]?.takeIf { it.isNotBlank() } ?: "Kelo Social"
        }
        // Never display private message contents in an Android notification.
        val body = if (isPrivateMessage) {
            "Nouveau message"
        } else {
            data["body"].orEmpty()
        }
        // Les notifications de chat ouvrent la boîte de réception. Toutes les
        // notifications d'activité (likes, réponses, abonnements, etc.) ouvrent
        // le centre de notifications plutôt qu'une page isolée.
        val url = if (isPrivateMessage) {
            "${KeloPush.SITE_URL}/messages"
        } else {
            "${KeloPush.SITE_URL}/notifications"
        }
        val notificationId = (data["id"]?.takeIf { it.isNotBlank() } ?: "$type|$url|$body").hashCode()

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(KeloPush.EXTRA_URL, url)
            data["id"]?.takeIf { it.isNotBlank() }?.let {
                putExtra(KeloPush.EXTRA_NOTIFICATION_ID, it)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, KeloPush.channelFor(type))
            .setSmallIcon(R.drawable.ic_stat_kelo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(this).notify(notificationId, notification)
        }
    }
}
