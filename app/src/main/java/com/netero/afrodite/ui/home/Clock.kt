package com.netero.afrodite.ui.home

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.netero.afrodite.system.ScreenTime
import com.netero.afrodite.ui.components.OnResume
import com.netero.afrodite.ui.components.quietClickable
import com.netero.afrodite.ui.theme.LocalGold
import com.netero.afrodite.ui.theme.Montserrat
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Relógio grande em fonte fina dourada, com a data em letras pequenas embaixo.
 * Toque na hora abre os alarmes; toque na data abre a agenda.
 */
@Composable
fun Clock(
    use24h: Boolean,
    showNextAlarm: Boolean,
    showBattery: Boolean,
    showScreenTime: Boolean,
    onTimeClick: () -> Unit,
    onDateClick: () -> Unit,
    onBatteryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gold = LocalGold.current
    val now by rememberCurrentMinute()
    val locale: Locale = LocalConfiguration.current.locales[0]

    val time = remember(now, use24h, locale) {
        now.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm", locale))
    }
    val period = remember(now, use24h, locale) {
        if (use24h) null else now.format(DateTimeFormatter.ofPattern("a", locale))
    }
    val date = remember(now.toLocalDate(), locale) { formatDate(now, locale) }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.quietClickable(onTimeClick)) {
            Text(
                text = time,
                modifier = Modifier.alignByBaseline(),
                style = TextStyle(
                    fontFamily = Montserrat,
                    fontWeight = FontWeight.ExtraLight,
                    fontSize = 92.sp,
                    letterSpacing = 2.sp,
                    // Números com a mesma largura: o relógio não "pula" quando os dígitos mudam.
                    fontFeatureSettings = "tnum",
                    color = gold.primary,
                ),
            )
            if (period != null) {
                Text(
                    text = period,
                    modifier = Modifier
                        .alignByBaseline()
                        .padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = gold.secondary,
                )
            }
        }
        Text(
            text = date,
            modifier = Modifier
                .quietClickable(onDateClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 3.sp,
            color = gold.secondary,
        )
        if (showNextAlarm || showBattery) {
            InfoLine(
                now = now,
                use24h = use24h,
                locale = locale,
                showNextAlarm = showNextAlarm,
                showBattery = showBattery,
                onAlarmClick = onTimeClick,
                onBatteryClick = onBatteryClick,
            )
        }
        if (showScreenTime) ScreenTimeLine(now = now)
    }
}

/** "tempo de tela 2 h 14 min": atualiza a cada minuto e sempre que a tela inicial volta. */
@Composable
private fun ScreenTimeLine(now: LocalDateTime) {
    val context = LocalContext.current
    val gold = LocalGold.current
    var resumeTick by remember { mutableIntStateOf(0) }
    OnResume { resumeTick++ }
    val millis by produceState<Long?>(initialValue = null, now, resumeTick) {
        value = ScreenTime.todayMillis(context)
    }
    val today = millis ?: return
    Text(
        text = "tempo de tela " + ScreenTime.format(today),
        modifier = Modifier.padding(top = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 2.sp,
        color = gold.secondary,
    )
}

/** Linha discreta embaixo da data: próximo alarme e bateria. */
@Composable
private fun InfoLine(
    now: LocalDateTime,
    use24h: Boolean,
    locale: Locale,
    showNextAlarm: Boolean,
    showBattery: Boolean,
    onAlarmClick: () -> Unit,
    onBatteryClick: () -> Unit,
) {
    val gold = LocalGold.current
    val nextAlarm by rememberNextAlarm(enabled = showNextAlarm)
    val battery by rememberBattery(enabled = showBattery)

    val alarmText = nextAlarm?.let { millis -> "alarme " + formatAlarm(millis, now, use24h, locale) }
    val batteryText = battery?.let { (percent, charging) -> if (charging) "carregando $percent%" else "bateria $percent%" }
    if (alarmText == null && batteryText == null) return

    val style = MaterialTheme.typography.labelSmall
    Row(
        Modifier.padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alarmText != null) {
            Text(
                text = alarmText,
                modifier = Modifier
                    .quietClickable(onAlarmClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                style = style,
                letterSpacing = 2.sp,
                color = gold.secondary,
            )
        }
        if (alarmText != null && batteryText != null) {
            Text("·", style = style, color = gold.secondary)
        }
        if (batteryText != null) {
            Text(
                text = batteryText,
                modifier = Modifier
                    .quietClickable(onBatteryClick)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                style = style,
                letterSpacing = 2.sp,
                color = gold.secondary,
            )
        }
    }
}

/** Alarme nas próximas 24 h: só a hora. Mais longe: dia da semana + hora ("ter 07:30"). */
private fun formatAlarm(millis: Long, now: LocalDateTime, use24h: Boolean, locale: Locale): String {
    val alarm = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    val time = alarm.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a", locale))
    return if (alarm.isBefore(now.plusHours(24))) {
        time
    } else {
        alarm.format(DateTimeFormatter.ofPattern("EEE", locale)).trimEnd('.').lowercase(locale) + " " + time
    }
}

/** Horário (em milissegundos) do próximo despertador; `null` se não houver. */
@Composable
private fun rememberNextAlarm(enabled: Boolean): State<Long?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<Long?>(null) }
    DisposableEffect(enabled) {
        if (!enabled) {
            state.value = null
            return@DisposableEffect onDispose { }
        }
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        fun read() {
            state.value = alarmManager?.nextAlarmClock?.triggerTime
        }
        read()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = read()
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state
}

/** Porcentagem da bateria e se está carregando; `null` se desligado. */
@Composable
private fun rememberBattery(enabled: Boolean): State<Pair<Int, Boolean>?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    DisposableEffect(enabled) {
        if (!enabled) {
            state.value = null
            return@DisposableEffect onDispose { }
        }
        fun read(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            state.value = (level * 100 / scale) to charging
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = read(intent)
        }
        // ACTION_BATTERY_CHANGED é "sticky": o registro já devolve o estado atual.
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        read(sticky)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state
}

/** Data no idioma do celular, sem o ano. Ex.: "SEGUNDA-FEIRA, 23 DE NOVEMBRO". */
private fun formatDate(now: LocalDateTime, locale: Locale): String {
    val text = runCatching {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        now.format(DateTimeFormatter.ofPattern(pattern, locale))
    }.getOrElse {
        now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    }
    return text.uppercase(locale)
}

/**
 * Hora atual, atualizada na virada de cada minuto.
 * Só roda enquanto a tela está visível (economiza bateria).
 */
@Composable
private fun rememberCurrentMinute(): State<LocalDateTime> {
    val state = remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                state.value = LocalDateTime.now()
                val millis = System.currentTimeMillis()
                delay(60_000L - (millis % 60_000L) + 25L)
            }
        }
    }
    return state
}
