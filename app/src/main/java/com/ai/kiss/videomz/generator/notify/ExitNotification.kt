package com.ai.kiss.videomz.generator.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ai.kiss.videomz.generator.R
import com.ai.kiss.videomz.generator.activity.SplashActivity

/**
 * Custom notification shown at once when the user leaves the app (Home button, or Back from the Home screen).
 * Tapping it opens the app again. It needs the notification permission on Android 13+; without it nothing is shown.
 */
object ExitNotification {

    // new id: the old "comeback" channel was created with default importance and Android never raises that afterwards
    private const val CHANNEL_ID = "comeback_popup"
    private const val NOTIFICATION_ID = 1001
    private const val CHECK_DELAY_MS = 700L

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private var started = 0
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Counts started activities, the ad screens (AdActivity) included: while an ad is up the app is not left. */
    fun init(application: android.app.Application) {
        application.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) { started++ }
            override fun onActivityStopped(activity: android.app.Activity) { started-- }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityResumed(activity: android.app.Activity) = Unit
            override fun onActivityPaused(activity: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: android.app.Activity) = Unit
        })
    }

    /**
     * Called when the user may be leaving. An interstitial opens AdActivity on top of us, which also looks like
     * "leaving"; so after a short wait the notification goes out only if no activity of the app is on screen.
     */
    fun show(context: Context) {
        val app = context.applicationContext
        handler.postDelayed({ if (started <= 0) post(app) }, CHECK_DELAY_MS)
    }

    private fun post(app: Context) {
        if (!canNotify(app)) return
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, app.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = PendingIntent.getActivity(
            app, 0,
            Intent(app, SplashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = app.getString(R.string.notif_exit_title)
        val text = app.getString(R.string.notif_exit_text)
        val view = RemoteViews(app.packageName, R.layout.notification_exit).apply {
            setTextViewText(R.id.notifTitle, title)
            setTextViewText(R.id.notifText, text)
        }
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_d_sparkles)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(view)
            .setCustomBigContentView(view)
            .setCustomHeadsUpContentView(view)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        com.ai.kiss.videomz.generator.analytics.Track.exitNotificationShown()
    }

    /** Removes it when the user is back in the app. */
    fun clear(context: Context) {
        handler.removeCallbacksAndMessages(null)
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
    }
}
