package com.netero.afrodite.system

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * Tempo de tela de hoje, calculado a partir dos eventos de uso do Android
 * (permissão "Acesso ao uso", dada pelo usuário nas configurações).
 *
 * Soma o tempo em que cada atividade ficou em primeiro plano desde a meia-noite,
 * sem contar o próprio launcher nem a interface do sistema.
 */
object ScreenTime {

    private const val TAG = "ScreenTime"

    // Tipos de evento (valores fixos do Android; os nomes mudaram no Android 10).
    private const val ACTIVITY_RESUMED = 1 // antes: MOVE_TO_FOREGROUND
    private const val ACTIVITY_PAUSED = 2 // antes: MOVE_TO_BACKGROUND
    private const val ACTIVITY_STOPPED = 23

    /** O usuário já deu a permissão "Acesso ao uso"? */
    fun hasPermission(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT ->
                context.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                    PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    /** Abre a tela do Android onde se dá o "Acesso ao uso". */
    fun openPermissionSettings(context: Context) {
        try {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            SystemActions.openHomeSettings(context)
        }
    }

    /** Milissegundos de uso hoje; `null` sem permissão ou se o Android não responder. */
    suspend fun todayMillis(context: Context): Long? = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext null
        runCatching {
            val usageStats = context.getSystemService(UsageStatsManager::class.java)
                ?: return@runCatching null
            val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val end = System.currentTimeMillis()
            val ignored = setOf(context.packageName, "com.android.systemui")

            val events = usageStats.queryEvents(start, end)
            val event = UsageEvents.Event()
            val resumedAt = HashMap<String, Long>()
            var total = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg in ignored) continue
                val activity = pkg + "/" + event.className
                when (event.eventType) {
                    ACTIVITY_RESUMED -> resumedAt[activity] = event.timeStamp
                    ACTIVITY_PAUSED, ACTIVITY_STOPPED ->
                        resumedAt.remove(activity)?.let { since -> total += event.timeStamp - since }
                }
            }
            // Atividades sem "pausa" registrada são descartadas: se o launcher está
            // na tela, nenhum outro app está aberto agora.
            total
        }.onFailure { Log.w(TAG, "Falha ao ler o tempo de tela", it) }.getOrNull()
    }

    /** 38 min · 2 h 14 min */
    fun format(millis: Long): String {
        val minutes = millis / 60_000
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            hours == 0L -> "$rest min"
            rest == 0L -> "$hours h"
            else -> "$hours h $rest min"
        }
    }
}
