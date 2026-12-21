package com.bodymist.openbudgetbook.notification

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

/**
 * Receives card / bank payment notifications. Stage 2 implements parsing and stores results via
 * `BudgetRepository.addPendingNotification` (or records them directly when
 * `UserPreferences.autoRecordNotifications` is on).
 */
class BudgetNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Stage 2: filter supported packages, parse, and enqueue a PendingNotificationEntity.
    }

    companion object {
        /** True when the user granted notification access to this app. */
        fun isAccessGranted(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun componentName(context: Context): ComponentName =
            ComponentName(context, BudgetNotificationListenerService::class.java)

        /** Opens the system screen where notification access is granted. */
        fun accessSettingsIntent(): Intent =
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
