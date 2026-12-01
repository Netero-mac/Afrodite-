package com.netero.afrodite.ui.home

import android.appwidget.AppWidgetHostView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.netero.afrodite.system.WidgetHostController

/**
 * Widget do Android na tela inicial (clima, agenda, música…).
 * A View do widget é criada pelo próprio Android e colocada no Compose com [AndroidView].
 * Se o app do widget foi desinstalado, não aparece nada.
 */
@Composable
fun HomeWidget(
    widgetId: Int,
    host: WidgetHostController,
    modifier: Modifier = Modifier,
) {
    val info = remember(widgetId) { host.info(widgetId) } ?: return
    val density = LocalDensity.current
    // minHeight vem em pixels; limitamos a altura para o widget não engolir a tela.
    val height = with(density) { info.minHeight.toDp() }.coerceIn(64.dp, 280.dp)

    key(widgetId) {
        val viewRef = remember { arrayOfNulls<AppWidgetHostView>(1) }
        AndroidView(
            factory = { context -> host.createView(context, widgetId, info).also { viewRef[0] = it } },
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .onSizeChanged { size ->
                    val view = viewRef[0] ?: return@onSizeChanged
                    with(density) {
                        host.updateSize(view, size.width.toDp().value, size.height.toDp().value)
                    }
                },
        )
    }
}
