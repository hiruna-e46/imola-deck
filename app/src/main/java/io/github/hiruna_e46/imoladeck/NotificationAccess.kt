package io.github.hiruna_e46.imoladeck

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.hiruna_e46.imoladeck.diag.Discover

/**
 * Imola Deck's notification access. Android only lets an app read what's playing in other apps
 * (media sessions) if the person has given it notification access, so this service is what
 * that permission is attached to: the Music card and Now playing depend on it.
 *
 * The notifications themselves are used for one thing. While Discover records, it notes which app
 * posted what kind of notification, and whether it had a title and text. The words are never read
 * out of the notification: a navigation app's are the driver's route.
 */
class NotificationAccess : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Discover.recording) return
        val n = sbn.notification ?: return
        val x = n.extras
        val cat = n.category ?: "-"
        val style = x?.getString(Notification.EXTRA_TEMPLATE)?.substringAfterLast('$') ?: "-"
        val title = if (x?.containsKey(Notification.EXTRA_TITLE) == true) "yes" else "no"
        val text = if (x?.containsKey(Notification.EXTRA_TEXT) == true) "yes" else "no"
        Discover.add("NOTIF", "${sbn.packageName} category=$cat style=$style ongoing=${sbn.isOngoing} title=$title text=$text")
    }
}
