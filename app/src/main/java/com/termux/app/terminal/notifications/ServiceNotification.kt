package com.termux.app.terminal.notifications

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import com.termux.R
import com.termux.app.TermuxActivity
import com.termux.app.TermuxService
import com.termux.shared.notification.NotificationUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE

class ServiceNotification(private val context: Context) {

    fun setupChannel() {
        NotificationUtils.setupNotificationChannel(
            context,
            TermuxConstants.TERMUX_APP_NOTIFICATION_CHANNEL_ID,
            TermuxConstants.TERMUX_APP_NOTIFICATION_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW
        )
    }

    // Notification channels define importance on API 26+; the legacy priority is still passed to
    // the shared NotificationUtils builder for compatibility.
    @Suppress("DEPRECATION")
    fun build(sessionCount: Int, taskCount: Int, wakeLockHeld: Boolean): Notification? {
        val res: Resources = context.resources

        // Set pending intent to be launched when notification is clicked
        val notificationIntent = TermuxActivity.newInstance(context)
        val contentIntent = PendingIntent.getActivity(context, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE)

        // Set notification text
        var notificationText = res.getQuantityString(
            R.plurals.notification_sessions, sessionCount, sessionCount,
        )
        if (taskCount > 0) {
            notificationText += ", " + res.getQuantityString(
                R.plurals.notification_tasks, taskCount, taskCount,
            )
        }

        if (wakeLockHeld) notificationText += " (" + res.getString(R.string.notification_wake_lock_held) + ")"

        // Set notification priority
        // If holding a wake or wifi lock consider the notification of high priority since it's using power,
        // otherwise use a low priority
        val priority = if (wakeLockHeld) Notification.PRIORITY_HIGH else Notification.PRIORITY_LOW

        // Build the notification
        val builder = NotificationUtils.geNotificationBuilder(
            context,
            TermuxConstants.TERMUX_APP_NOTIFICATION_CHANNEL_ID, priority,
            TermuxConstants.TERMUX_APP_NAME, notificationText, null,
            contentIntent, null, NotificationUtils.NOTIFICATION_MODE_SILENT
        ) ?: return null

        // No need to show a timestamp:
        builder.setShowWhen(false)

        // Set notification icon
        builder.setSmallIcon(R.drawable.ic_service_notification)

        // Set background color for small notification icon
        builder.setColor(0xFF607D8B.toInt())

        // TermuxSessions are always ongoing
        builder.setOngoing(true)

        // Set Exit button action
        val exitIntent = Intent(context, TermuxService::class.java).setAction(TERMUX_SERVICE.ACTION_STOP_SERVICE)
        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_delete,
                res.getString(R.string.notification_action_exit),
                PendingIntent.getService(context, 0, exitIntent, PendingIntent.FLAG_IMMUTABLE),
            ).build(),
        )

        // Set Wakelock button actions
        val newWakeAction = if (wakeLockHeld) TERMUX_SERVICE.ACTION_WAKE_UNLOCK else TERMUX_SERVICE.ACTION_WAKE_LOCK
        val toggleWakeLockIntent = Intent(context, TermuxService::class.java).setAction(newWakeAction)
        val actionTitle = res.getString(
            if (wakeLockHeld) R.string.notification_action_wake_unlock else R.string.notification_action_wake_lock
        )
        val actionIcon = if (wakeLockHeld) android.R.drawable.ic_lock_idle_lock else android.R.drawable.ic_lock_lock
        builder.addAction(
            Notification.Action.Builder(
                actionIcon,
                actionTitle,
                PendingIntent.getService(context, 0, toggleWakeLockIntent, PendingIntent.FLAG_IMMUTABLE),
            ).build(),
        )

        // Set Float button action to toggle the in-app floating terminal
        val toggleFloatIntent = Intent(context, TermuxService::class.java).setAction(TermuxService.ACTION_TOGGLE_FLOAT)
        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_view,
                res.getString(R.string.notification_action_float),
                PendingIntent.getService(context, 0, toggleFloatIntent, PendingIntent.FLAG_IMMUTABLE),
            ).build(),
        )

        return builder.build()
    }
}
