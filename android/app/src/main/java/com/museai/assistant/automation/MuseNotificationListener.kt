package com.museai.assistant.automation

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Permission-based Notification Listener allowing MUSE AI to summarize
 * recent notifications only when the user asks.
 */
class MuseNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val entry = "${sbn.packageName.substringAfterLast('.')}: $title — $text".trim()
        recentNotifications.add(0, entry)
        while (recentNotifications.size > MAX_ITEMS) {
            recentNotifications.removeAt(recentNotifications.lastIndex)
        }
    }

    companion object {
        private const val MAX_ITEMS = 12
        private val recentNotifications = CopyOnWriteArrayList<String>()

        fun getRecentSummaries(limit: Int = 5): List<String> =
            recentNotifications.take(limit)

        fun clear() {
            recentNotifications.clear()
        }
    }
}
