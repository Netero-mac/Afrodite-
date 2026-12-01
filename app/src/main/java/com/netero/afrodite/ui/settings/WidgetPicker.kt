package com.netero.afrodite.ui.settings

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netero.afrodite.system.WidgetHostController
import com.netero.afrodite.ui.components.GoldSearchField
import com.netero.afrodite.ui.components.consumeTouches
import com.netero.afrodite.ui.theme.Black
import com.netero.afrodite.ui.theme.LocalGold
import com.netero.afrodite.ui.theme.TextGray
import com.netero.afrodite.util.TextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

/** Um widget disponível, já com os textos prontos para a lista. */
private class WidgetOption(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val label: String,
    val size: String,
) {
    val searchKey = TextUtils.normalize("$appLabel $label")
}

/** Lista de todos os widgets instalados, agrupados por app, com busca. */
@Composable
fun WidgetPicker(
    host: WidgetHostController,
    onPick: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val gold = LocalGold.current
    var query by remember { mutableStateOf("") }
    val options by produceState<List<WidgetOption>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { loadOptions(context, host) }
    }
    val visible = remember(options, query) {
        options?.let { list -> TextUtils.filter(list, query) { it.searchKey } }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Black)
            .consumeTouches()
            .systemBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = gold.primary)
            }
            Text("Escolher widget", color = gold.primary, style = MaterialTheme.typography.titleLarge)
        }
        GoldSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "buscar",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 12.dp),
        )

        val list = visible
        when {
            list == null -> Message("carregando…")
            list.isEmpty() -> Message("nenhum widget encontrado")
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 8.dp),
            ) {
                items(list, key = { it.info.provider.flattenToString() }) { option ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onPick(option.info) }
                            .padding(vertical = 12.dp),
                    ) {
                        Text(
                            text = option.appLabel.uppercase(),
                            color = gold.secondary,
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 2.sp,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = option.label,
                                modifier = Modifier.weight(1f),
                                color = TextGray,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(option.size, color = gold.secondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = LocalGold.current.secondary, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Lê nome do app, nome do widget e tamanho aproximado em "células" (ex.: 4 × 2). */
private fun loadOptions(context: Context, host: WidgetHostController): List<WidgetOption> {
    val pm = context.packageManager
    val density = context.resources.displayMetrics.density
    val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }

    fun cells(px: Int): Int = ((px / density + 30f) / 70f).toInt().coerceAtLeast(1)

    return host.providers()
        .map { info ->
            val packageName = info.provider.packageName
            val appLabel = runCatching {
                @Suppress("DEPRECATION")
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault(packageName)
            val label = runCatching { info.loadLabel(pm) }.getOrNull()?.takeIf { it.isNotBlank() } ?: appLabel
            val columns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellWidth > 0) {
                info.targetCellWidth
            } else {
                cells(info.minWidth)
            }
            val rows = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellHeight > 0) {
                info.targetCellHeight
            } else {
                cells(info.minHeight)
            }
            WidgetOption(info, appLabel, label, "$columns × $rows")
        }
        .sortedWith { a, b ->
            val byApp = collator.compare(a.appLabel, b.appLabel)
            if (byApp != 0) byApp else collator.compare(a.label, b.label)
        }
}
