package com.example.hisaab.data.capture

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.hisaab.HisaabApplication
import kotlinx.coroutines.launch

/**
 * Android's notification access technically exposes every notification. This service looks at the app
 * package first and returns before reading anything unless the app is a wallet the user selected.
 */
class HisaabNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    /** Also pick up wallet alerts that are still showing from while the service was not connected. */
    override fun onListenerConnected() {
        runCatching { activeNotifications?.forEach(::handle) }
    }

    override fun onListenerDisconnected() {
        // Ask Android to reconnect after the system stopped the service (NFR5).
        runCatching { requestRebind(ComponentName(this, HisaabNotificationListener::class.java)) }
    }

    private fun handle(sbn: StatusBarNotification) {
        val app = applicationContext as HisaabApplication
        val packageName = sbn.packageName
        val notification = sbn.notification
        val postedAt = sbn.postTime
        app.applicationScope.launch {
            // Decide from the package alone; the text of any other app's notification is never looked at.
            if (!app.captureEngine.isWatchedPackage(packageName)) return@launch
            val extras = notification.extras
            val text = listOfNotNull(
                extras.getCharSequence(Notification.EXTRA_TITLE),
                extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT),
            ).joinToString(" ") { it.toString() }.trim()
            if (text.isNotEmpty()) app.captureEngine.onNotification(packageName, text, postedAt)
        }
    }
}
