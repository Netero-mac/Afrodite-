package com.netero.afrodite.system

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ponte entre o launcher e o leitor de notificações (bolinhas nos apps).
 *
 * O serviço que lê as notificações só existe na versão "completo" (src/completo), porque
 * o Google Play Protect bloqueia, no Brasil, APKs baixados pelo navegador com esse tipo
 * de serviço. Na versão "padrão" a lista fica sempre vazia.
 */
object NotificationBridge {

    private val _packages = MutableStateFlow<Set<String>>(emptySet())

    /** Pacotes que têm pelo menos uma notificação na barra agora. */
    val packages: StateFlow<Set<String>> = _packages.asStateFlow()

    fun update(packages: Set<String>) {
        _packages.value = packages
    }

    /** O usuário já liberou o "Acesso a notificações" para o Afrodite? */
    fun hasPermission(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun openPermissionSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
