package com.netero.afrodite.data

import android.content.Context
import android.net.Uri
import android.text.format.DateFormat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/** Arquivo único do DataStore com as preferências do launcher. */
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "afrodite_settings")

/**
 * Lê e grava as configurações do Afrodite usando o DataStore (Preferences).
 *
 * - Listas ordenadas (favoritos e dock) são texto separado por quebra de linha.
 * - Mapas (nomes personalizados) são linhas "chave<TAB>valor".
 * - Também exporta e importa tudo num arquivo JSON (backup).
 */
class SettingsRepository(private val context: Context) {

    /** Fluxo com as configurações atuais; emite de novo a cada alteração. */
    val settings: Flow<LauncherSettings> = context.dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs -> prefs.toSettings() }

    private fun Preferences.toSettings() = LauncherSettings(
        favorites = this[FAVORITES].toKeyList().take(LauncherSettings.MAX_FAVORITES),
        dock = toDockSlots(this[DOCK]),
        hidden = this[HIDDEN] ?: emptySet(),
        customLabels = decodeMap(this[CUSTOM_LABELS]),
        // Na primeira vez, segue o formato de hora do próprio celular.
        use24h = this[USE_24H] ?: DateFormat.is24HourFormat(context),
        showDock = this[SHOW_DOCK] ?: true,
        showNextAlarm = this[SHOW_NEXT_ALARM] ?: true,
        showBattery = this[SHOW_BATTERY] ?: true,
        showScreenTime = this[SHOW_SCREEN_TIME] ?: false,
        showMostUsed = this[SHOW_MOST_USED] ?: true,
        launchScores = decodeMap(this[LAUNCH_SCORES]).mapNotNull { (key, value) ->
            value.toFloatOrNull()?.let { key to it }
        }.toMap(),
        widgetId = this[WIDGET_ID] ?: -1,
        notificationDots = this[NOTIFICATION_DOTS] ?: true,
        goldenIcons = this[GOLDEN_ICONS] ?: true,
        goldTone = GoldTone.fromName(this[GOLD_TONE]),
        swipeLeftApp = this[SWIPE_LEFT].orEmpty(),
        swipeRightApp = this[SWIPE_RIGHT].orEmpty(),
        doubleTapLock = this[DOUBLE_TAP_LOCK] ?: false,
        onboardingDone = this[ONBOARDING_DONE] ?: false,
    )

    suspend fun setFavorites(keys: List<String>) = edit {
        it[FAVORITES] = keys.distinct().take(LauncherSettings.MAX_FAVORITES).joinToString(SEPARATOR)
    }

    suspend fun setDock(slots: List<String>) = edit {
        it[DOCK] = normalizeDock(slots).joinToString(SEPARATOR)
    }

    suspend fun setHidden(keys: Set<String>) = edit { it[HIDDEN] = keys }

    /** Dá um nome personalizado ao app; `null` ou vazio volta ao nome original. */
    suspend fun setCustomLabel(key: String, label: String?) = edit { prefs ->
        val labels = decodeMap(prefs[CUSTOM_LABELS]).toMutableMap()
        val clean = label?.replace('\n', ' ')?.replace('\t', ' ')?.trim()
        if (clean.isNullOrEmpty()) labels.remove(key) else labels[key] = clean
        prefs[CUSTOM_LABELS] = encodeMap(labels)
    }

    suspend fun setUse24h(value: Boolean) = edit { it[USE_24H] = value }

    suspend fun setShowDock(value: Boolean) = edit { it[SHOW_DOCK] = value }

    suspend fun setShowNextAlarm(value: Boolean) = edit { it[SHOW_NEXT_ALARM] = value }

    suspend fun setShowBattery(value: Boolean) = edit { it[SHOW_BATTERY] = value }

    suspend fun setShowScreenTime(value: Boolean) = edit { it[SHOW_SCREEN_TIME] = value }

    suspend fun setShowMostUsed(value: Boolean) = edit { it[SHOW_MOST_USED] = value }

    /**
     * Soma 1 ponto ao app aberto e diminui um pouco os pontos de todos os outros,
     * para que os apps usados recentemente subam mais rápido. Guarda só os 40 maiores.
     */
    suspend fun recordLaunch(key: String) = edit { prefs ->
        val scores = HashMap<String, Float>()
        decodeMap(prefs[LAUNCH_SCORES]).forEach { (appKey, value) ->
            value.toFloatOrNull()?.let { scores[appKey] = it * SCORE_DECAY }
        }
        scores[key] = (scores[key] ?: 0f) + 1f
        val top = scores.entries
            .filter { it.value >= MIN_SCORE }
            .sortedByDescending { it.value }
            .take(MAX_SCORES)
            .associate { it.key to String.format(Locale.US, "%.3f", it.value) }
        prefs[LAUNCH_SCORES] = encodeMap(top)
    }

    suspend fun setWidgetId(id: Int) = edit { it[WIDGET_ID] = id }

    suspend fun setNotificationDots(value: Boolean) = edit { it[NOTIFICATION_DOTS] = value }

    suspend fun setGoldenIcons(value: Boolean) = edit { it[GOLDEN_ICONS] = value }

    suspend fun setGoldTone(tone: GoldTone) = edit { it[GOLD_TONE] = tone.name }

    suspend fun setSwipeLeftApp(key: String) = edit { it[SWIPE_LEFT] = key }

    suspend fun setSwipeRightApp(key: String) = edit { it[SWIPE_RIGHT] = key }

    suspend fun setDoubleTapLock(value: Boolean) = edit { it[DOUBLE_TAP_LOCK] = value }

    suspend fun setOnboardingDone(value: Boolean) = edit { it[ONBOARDING_DONE] = value }

    // ----------------------------------------------------------------------------------
    // Backup
    // ----------------------------------------------------------------------------------

    /**
     * Grava as configurações num arquivo JSON escolhido pelo usuário.
     * Não inclui o que depende de permissão do próprio aparelho (como o toque duplo).
     */
    suspend fun exportTo(uri: Uri) = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val values = JSONObject()
        STRING_KEYS.forEach { key -> prefs[key]?.let { values.put(key.name, it) } }
        BOOLEAN_KEYS.forEach { key -> prefs[key]?.let { values.put(key.name, it) } }
        SET_KEYS.forEach { key -> prefs[key]?.let { values.put(key.name, JSONArray(it.toList())) } }

        val root = JSONObject()
            .put("app", BACKUP_APP)
            .put("formato", BACKUP_FORMAT)
            .put("configuracoes", values)

        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Não foi possível abrir o arquivo")
        output.use { it.write(root.toString(2).toByteArray()) }
    }

    /**
     * Lê um backup e substitui as configurações atuais pelas do arquivo.
     * @return quantas configurações foram restauradas.
     */
    suspend fun importFrom(uri: Uri): Int = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Não foi possível abrir o arquivo")
        val text = input.use { it.readBytes().decodeToString() }
        val root = JSONObject(text)
        if (root.optString("app") != BACKUP_APP) throw IOException("Este arquivo não é um backup do Afrodite")
        val values = root.getJSONObject("configuracoes")

        var restored = 0
        context.dataStore.edit { prefs ->
            STRING_KEYS.forEach { key ->
                prefs.remove(key)
                if (values.has(key.name)) {
                    prefs[key] = values.getString(key.name)
                    restored++
                }
            }
            BOOLEAN_KEYS.forEach { key ->
                prefs.remove(key)
                if (values.has(key.name)) {
                    prefs[key] = values.getBoolean(key.name)
                    restored++
                }
            }
            SET_KEYS.forEach { key ->
                prefs.remove(key)
                if (values.has(key.name)) {
                    val array = values.getJSONArray(key.name)
                    prefs[key] = (0 until array.length()).map { array.getString(it) }.toSet()
                    restored++
                }
            }
            prefs[ONBOARDING_DONE] = true
        }
        restored
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit { prefs -> block(prefs) }
    }

    private companion object {
        const val SEPARATOR = "\n"
        const val BACKUP_APP = "Afrodite"
        const val BACKUP_FORMAT = 1
        const val SCORE_DECAY = 0.97f
        const val MIN_SCORE = 0.05f
        const val MAX_SCORES = 40

        val FAVORITES = stringPreferencesKey("favorites")
        val DOCK = stringPreferencesKey("dock")
        val HIDDEN = stringSetPreferencesKey("hidden")
        val CUSTOM_LABELS = stringPreferencesKey("custom_labels")
        val USE_24H = booleanPreferencesKey("use_24h")
        val SHOW_DOCK = booleanPreferencesKey("show_dock")
        val SHOW_NEXT_ALARM = booleanPreferencesKey("show_next_alarm")
        val SHOW_BATTERY = booleanPreferencesKey("show_battery")
        val SHOW_SCREEN_TIME = booleanPreferencesKey("show_screen_time")
        val SHOW_MOST_USED = booleanPreferencesKey("show_most_used")
        val LAUNCH_SCORES = stringPreferencesKey("launch_scores")
        val WIDGET_ID = intPreferencesKey("widget_id")
        val NOTIFICATION_DOTS = booleanPreferencesKey("notification_dots")
        val GOLDEN_ICONS = booleanPreferencesKey("golden_icons")
        val GOLD_TONE = stringPreferencesKey("gold_tone")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left_app")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right_app")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")

        /** O que entra no backup, separado por tipo. */
        val STRING_KEYS = listOf(FAVORITES, DOCK, CUSTOM_LABELS, GOLD_TONE, SWIPE_LEFT, SWIPE_RIGHT)
        val BOOLEAN_KEYS = listOf(
            USE_24H, SHOW_DOCK, SHOW_NEXT_ALARM, SHOW_BATTERY, SHOW_MOST_USED, NOTIFICATION_DOTS, GOLDEN_ICONS,
        )
        val SET_KEYS = listOf(HIDDEN)

        fun String?.toKeyList(): List<String> =
            this?.split(SEPARATOR)?.filter { it.isNotBlank() } ?: emptyList()

        fun toDockSlots(raw: String?): List<String> =
            normalizeDock(raw?.split(SEPARATOR) ?: emptyList())

        /** Garante exatamente [LauncherSettings.DOCK_SIZE] posições. */
        fun normalizeDock(slots: List<String>): List<String> =
            List(LauncherSettings.DOCK_SIZE) { index -> slots.getOrNull(index).orEmpty() }

        fun encodeMap(map: Map<String, String>): String =
            map.entries.joinToString(SEPARATOR) { (key, value) -> "$key\t$value" }

        fun decodeMap(raw: String?): Map<String, String> =
            raw?.split(SEPARATOR)
                ?.mapNotNull { line ->
                    val tab = line.indexOf('\t')
                    if (tab <= 0) null else line.substring(0, tab) to line.substring(tab + 1)
                }
                ?.toMap()
                ?: emptyMap()
    }
}
