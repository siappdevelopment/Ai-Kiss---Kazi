package com.ai.kiss.videomz.generator.services

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ai.kiss.videomz.generator.BuildConfig
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.SplashActivity
import com.ai.kiss.videomz.generator.analytics.Track
import com.ai.kiss.videomz.generator.notify.ExitNotification
import com.ai.kiss.videomz.generator.view.NotifReward
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Notifications sent from the Firebase console (Messaging) or a server.
 *  - App closed / in background: Firebase shows "notification" messages itself (channel [CHANNEL] below).
 *  - App open, or a data-only message (keys "title" and "body"): shown here as a pop-up notification.
 * Tapping opens the app. Everyone is subscribed to the topic "all_users" (see [subscribe]).
 */
class PushService : FirebaseMessagingService() {

    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"].orEmpty()
        if (BuildConfig.DEBUG) Log.d(Track.TAG, "push received: $title")
        Track.event("push_received")
        if (!ExitNotification.canNotify(this)) return
        ensureChannel(this)
        val open = PendingIntent.getActivity(
            this, ID,
            Intent(this, SplashActivity::class.java).putExtra(EXTRA_FROM_PUSH, true).apply {
                // a reward push has "coin" (and maybe "campaign_id"); without campaign_id the message id is used
                message.data[NotifReward.EXTRA_COIN]?.let { putExtra(NotifReward.EXTRA_COIN, it) }
                (message.data[NotifReward.EXTRA_CAMPAIGN] ?: message.messageId.takeIf { NotifReward.EXTRA_COIN in message.data })
                    ?.let { putExtra(NotifReward.EXTRA_CAMPAIGN, it) }
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_d_sparkles)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try { NotificationManagerCompat.from(this).notify(ID, n) } catch (_: SecurityException) {}
    }

    override fun onNewToken(token: String) {
        if (BuildConfig.DEBUG) Log.i(Track.TAG, "fcm token: $token")
        subscribe()
    }

    companion object {
        const val CHANNEL = "announcements"
        const val EXTRA_FROM_PUSH = "from_push"
        private const val TOPIC = "all_users"
        private const val ID = 4102

        fun ensureChannel(context: android.content.Context) {
            NotificationManagerCompat.from(context).createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(context.getString(R.string.push_channel)).build()
            )
        }

        /** One topic for announcements; the token is also printed in debug builds (Logcat tag KissTrack) for "Send test message". */
        fun subscribe() {
            val fm = com.google.firebase.messaging.FirebaseMessaging.getInstance()
            fm.subscribeToTopic(TOPIC)
            if (BuildConfig.DEBUG) fm.token.addOnSuccessListener { Log.i(Track.TAG, "fcm token: $it") }
        }
    }
}
