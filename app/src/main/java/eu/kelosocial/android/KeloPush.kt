package eu.kelosocial.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.firebase.messaging.FirebaseMessaging

object KeloPush {
    const val SITE_URL = "https://kelosocial.eu"
    const val EXTRA_URL = "kelo_url"
    const val CHANNEL_ACTIVITY = "kelo_activity"
    const val CHANNEL_MESSAGES = "kelo_messages"

    /** Accepts only HTTPS URLs on kelosocial.eu / www.kelosocial.eu, or a local absolute path. */
    fun safeUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val candidate = if (raw.startsWith("/") && !raw.startsWith("//")) SITE_URL + raw else raw
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val allowedHost = host == "kelosocial.eu" || host == "www.kelosocial.eu"
        val allowedPort = uri.port == -1 || uri.port == 443
        val allowed = uri.scheme.equals("https", ignoreCase = true) &&
            allowedHost && allowedPort && uri.userInfo == null
        return if (allowed) uri.toString() else null
    }

    /** Reads the notification URL once so activity recreation cannot replay it. */
    fun consumeUrl(intent: Intent?): String? {
        val raw = intent?.getStringExtra(EXTRA_URL) ?: return null
        intent.removeExtra(EXTRA_URL)
        return safeUrl(raw)
    }

    fun channelFor(type: String): String =
        if (type == "message") CHANNEL_MESSAGES else CHANNEL_ACTIVITY

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ACTIVITY,
                "Activité",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Nouveaux abonnés, mentions, réponses et likes"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications de nouveaux messages privés"
            }
        )
    }

    fun fetchToken(onResult: (String?) -> Unit) {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            onResult(if (task.isSuccessful) task.result else null)
        }
    }

    fun deleteToken(onDone: () -> Unit) {
        FirebaseMessaging.getInstance().deleteToken().addOnCompleteListener { onDone() }
    }
}
