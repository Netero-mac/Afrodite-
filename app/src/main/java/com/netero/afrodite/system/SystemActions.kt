package com.netero.afrodite.system

import android.annotation.SuppressLint
import android.app.SearchManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.util.Log
import com.netero.afrodite.data.AppInfo
import com.netero.afrodite.util.toast

/**
 * Tudo que o launcher pede ao sistema Android: abrir apps, telas de configuração,
 * notificações, bloqueio de tela etc. Fica separado da interface para manter as
 * telas simples.
 */
object SystemActions {

    private const val TAG = "SystemActions"

    /** Perfil Android do app (principal, trabalho ou app duplicado). */
    private fun userOf(context: Context, app: AppInfo): UserHandle {
        if (app.isMainProfile) return Process.myUserHandle()
        return context.getSystemService(UserManager::class.java)?.getUserForSerialNumber(app.userSerial)
            ?: Process.myUserHandle()
    }

    /** Abre um app. Devolve `false` se não conseguiu (ex.: foi desinstalado agora). */
    fun launchApp(context: Context, app: AppInfo): Boolean = try {
        context.getSystemService(LauncherApps::class.java)
            .startMainActivity(app.componentName, userOf(context, app), null, null)
        true
    } catch (e: Exception) {
        Log.w(TAG, "Não foi possível abrir ${app.key}", e)
        context.toast("Não foi possível abrir ${app.label}")
        false
    }

    /** Tela "Informações do app" do sistema. */
    fun openAppInfo(context: Context, app: AppInfo) {
        try {
            context.getSystemService(LauncherApps::class.java)
                .startAppDetailsActivity(app.componentName, userOf(context, app), null, null)
        } catch (e: Exception) {
            start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)))
        }
    }

    /** Pede ao sistema para desinstalar (o Android mostra a confirmação). */
    fun uninstall(context: Context, app: AppInfo) {
        start(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)))
    }

    /**
     * Abre a barra de notificações.
     * 1º tenta pelo serviço de acessibilidade (se estiver ativo);
     * 2º usa o StatusBarManager por reflexão, como a maioria dos launchers faz.
     */
    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotifications(context: Context) {
        if (AccessibilityBridge.openNotifications()) return
        try {
            val service = context.getSystemService("statusbar") ?: return
            Class.forName("android.app.StatusBarManager")
                .getMethod("expandNotificationsPanel")
                .invoke(service)
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível abrir as notificações", e)
        }
    }

    /**
     * Bloqueia a tela.
     * 1º pelo serviço de acessibilidade (versão "completo"; mantém a digital);
     * 2º pelo administrador do dispositivo (funciona nas duas versões).
     */
    fun lockScreen(context: Context): Boolean {
        if (AccessibilityBridge.lockScreen()) return true
        if (DeviceLock.lock(context)) return true
        context.toast("Permita o bloqueio em Configurações › Gestos")
        return false
    }

    /** Toque no relógio: abre os alarmes. */
    fun openAlarms(context: Context) {
        start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
    }

    /** Toque na data: abre a agenda no dia de hoje. */
    fun openCalendar(context: Context) {
        val builder = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
        ContentUris.appendId(builder, System.currentTimeMillis())
        start(context, Intent(Intent.ACTION_VIEW, builder.build()))
    }

    /** Toque na bateria: tela de uso da bateria do Android. */
    fun openBatterySettings(context: Context) {
        if (start(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY), showError = false)) return
        start(context, Intent(Settings.ACTION_SETTINGS))
    }

    /**
     * Busca o texto na web: usa o app de busca do celular (ex.: Google) e,
     * se não houver, abre o navegador numa busca do Google.
     */
    fun webSearch(context: Context, query: String) {
        val text = query.trim()
        if (text.isEmpty()) return
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)
        if (start(context, search, showError = false)) return
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(text))))
    }

    /** O Afrodite é a tela inicial padrão? */
    fun isDefaultLauncher(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        val resolved = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /**
     * Intent da janelinha "Usar o Afrodite como app de início?" (Android 10+).
     * Devolve `null` em versões antigas; nesse caso use [openHomeSettings].
     */
    fun requestDefaultLauncherIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            ) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return null
    }

    /** Tela do sistema onde se escolhe o app de início. */
    fun openHomeSettings(context: Context) {
        if (start(context, Intent(Settings.ACTION_HOME_SETTINGS), showError = false)) return
        if (start(context, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), showError = false)) return
        start(context, Intent(Settings.ACTION_SETTINGS))
    }

    fun openAccessibilitySettings(context: Context) {
        start(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun start(context: Context, intent: Intent, showError: Boolean = true): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        if (showError) context.toast("Nenhum app disponível para isso")
        false
    } catch (e: SecurityException) {
        if (showError) context.toast("O Android não permitiu abrir essa tela")
        false
    }
}
