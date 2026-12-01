package com.netero.afrodite.system

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.util.SizeF

/**
 * Tudo sobre widgets: listar os disponíveis, pedir permissão ao Android, abrir a tela de
 * configuração do widget e criar a View que aparece na tela inicial.
 *
 * Fluxo para adicionar um widget:
 * 1. [allocateId] reserva um número para o widget;
 * 2. [bindIfAllowed] liga o widget a esse número (se o Android ainda não deixou, abrimos
 *    [bindPermissionIntent], uma janelinha "Permitir que o Afrodite crie widgets?");
 * 3. se [needsConfiguration], abrimos a tela de configuração do próprio widget;
 * 4. no fim, o número é salvo nas configurações. Se algo for cancelado, [delete] libera o número.
 */
class WidgetHostController(context: Context) {

    private val appContext = context.applicationContext
    private val manager: AppWidgetManager = AppWidgetManager.getInstance(appContext)
    private val host = AppWidgetHost(appContext, HOST_ID)
    private var pendingConfiguration: ((Boolean) -> Unit)? = null

    /** Chamado no onStart da Activity: os widgets passam a receber atualizações. */
    fun startListening() {
        runCatching { host.startListening() }.onFailure { Log.w(TAG, "startListening falhou", it) }
    }

    /** Chamado no onStop: economiza bateria enquanto a tela inicial não está visível. */
    fun stopListening() {
        runCatching { host.stopListening() }
    }

    /** Widgets instalados no celular (perfil principal). */
    fun providers(): List<AppWidgetProviderInfo> =
        runCatching { manager.getInstalledProvidersForProfile(Process.myUserHandle()) }.getOrNull().orEmpty()

    fun info(widgetId: Int): AppWidgetProviderInfo? =
        if (widgetId < 0) null else runCatching { manager.getAppWidgetInfo(widgetId) }.getOrNull()

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun delete(widgetId: Int) {
        if (widgetId < 0) return
        runCatching { host.deleteAppWidgetId(widgetId) }
    }

    fun bindIfAllowed(widgetId: Int, info: AppWidgetProviderInfo): Boolean =
        runCatching { manager.bindAppWidgetIdIfAllowed(widgetId, info.profile, info.provider, null) }
            .getOrDefault(false)

    /** Janelinha do Android que pede permissão para o Afrodite hospedar widgets. */
    fun bindPermissionIntent(widgetId: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)

    /** O widget tem uma tela de configuração obrigatória (ex.: escolher a cidade do clima)? */
    fun needsConfiguration(info: AppWidgetProviderInfo): Boolean {
        if (info.configure == null) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        ) {
            return false
        }
        return true
    }

    /** Abre a tela de configuração do widget; o resultado volta por [onActivityResult]. */
    fun startConfiguration(context: Context, widgetId: Int, onResult: (Boolean) -> Unit) {
        val activity = context.findActivity()
        if (activity == null) {
            onResult(false)
            return
        }
        pendingConfiguration = onResult
        try {
            host.startAppWidgetConfigureActivityForResult(activity, widgetId, 0, REQUEST_CONFIGURE, null)
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível abrir a configuração do widget", e)
            pendingConfiguration = null
            onResult(false)
        }
    }

    /** A MainActivity repassa aqui os resultados de Activity. Devolve `true` se era nosso. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQUEST_CONFIGURE) return false
        val callback = pendingConfiguration
        pendingConfiguration = null
        callback?.invoke(resultCode == Activity.RESULT_OK)
        return true
    }

    /** Cria a View do widget para colocar na tela inicial. */
    fun createView(context: Context, widgetId: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        host.createView(context, widgetId, info)

    /** Informa ao widget o tamanho real que ele tem na tela (em dp). */
    fun updateSize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                @Suppress("DEPRECATION")
                view.updateAppWidgetSize(
                    Bundle(),
                    widthDp.toInt(),
                    heightDp.toInt(),
                    widthDp.toInt(),
                    heightDp.toInt(),
                )
            }
        }
    }

    private companion object {
        const val TAG = "WidgetHost"
        const val HOST_ID = 4247
        const val REQUEST_CONFIGURE = 4248

        fun Context.findActivity(): Activity? {
            var current: Context? = this
            while (current is ContextWrapper) {
                if (current is Activity) return current
                current = current.baseContext
            }
            return null
        }
    }
}
