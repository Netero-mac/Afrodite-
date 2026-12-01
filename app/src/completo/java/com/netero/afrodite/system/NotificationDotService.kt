package com.netero.afrodite.system

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Leitor de notificações mínimo. Só existe na versão "completo".
 *
 * Não lê o texto das notificações: só anota QUAIS apps têm alguma notificação
 * (que dá para dispensar) e repassa ao [NotificationBridge], que desenha as bolinhas.
 */
class NotificationDotService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        publish()
    }

    override fun onListenerDisconnected() {
        NotificationBridge.update(emptySet())
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = publish()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = publish()

    private fun publish() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationBridge.update(
            active
                .filter { it.isClearable && !it.isOngoing }
                .map { it.packageName }
                .toSet(),
        )
    }
}
