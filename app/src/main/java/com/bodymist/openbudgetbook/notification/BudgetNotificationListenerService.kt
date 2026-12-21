package com.bodymist.openbudgetbook.notification

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import com.bodymist.openbudgetbook.appContainer
import com.bodymist.openbudgetbook.data.db.PendingNotificationEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BudgetNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName || sbn.isOngoing ||
            sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        ) return
        val container = appContainer
        container.applicationScope.launch {
            try {
                val prefs = container.settingsRepository.preferences.first()
                if (!prefs.notificationListenerEnabled) return@launch
                val extras = sbn.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                    ?.takeIf { it.isNotBlank() } ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                val parser = KoreanPaymentNotificationParser
                val parsed = parser.parse(sbn.packageName, title, text) ?: return@launch
                container.initialization.join()
                val repo = container.budgetRepository
                val db = container.database
                db.withTransaction {
                    val accountId = parser.matchAccountId(parsed.cardOrAccountHint, db.accountDao().getAll())
                    val categoryId = parser.matchCategoryId(parsed.merchant, parsed.type, db.categoryDao().getAll())
                    val id = repo.addPendingNotification(
                        PendingNotificationEntity(
                            packageName = sbn.packageName,
                            appName = parser.appName(sbn.packageName) ?: sbn.packageName,
                            rawTitle = title,
                            rawText = text.ifBlank { title },
                            parsedAmount = parsed.amount,
                            parsedMerchant = parsed.merchant,
                            parsedType = parsed.type,
                            parsedCardHint = parsed.cardOrAccountHint,
                            matchedAccountId = accountId,
                            matchedCategoryId = categoryId,
                            receivedAt = sbn.postTime,
                        ),
                    ) ?: return@withTransaction
                    if (prefs.autoRecordNotifications && parsed.amount > 0 && accountId != null) {
                        repo.approvePendingNotification(id, installmentMonths = parsed.installmentMonths)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never include the notification payload or exception message in device logs.
                Log.w("PaymentListener", "Capture failed (${e.javaClass.simpleName})")
            }
        }
    }

    companion object {
        fun isAccessGranted(context: Context) = NotificationAccessHelper.isListenerEnabled(context)
        fun componentName(context: Context) = ComponentName(context, BudgetNotificationListenerService::class.java)
        fun accessSettingsIntent(): Intent =
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

object NotificationAccessHelper {
    fun isListenerEnabled(context: Context) =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun openListenerSettings(context: Context) {
        context.startActivity(BudgetNotificationListenerService.accessSettingsIntent())
    }
}
