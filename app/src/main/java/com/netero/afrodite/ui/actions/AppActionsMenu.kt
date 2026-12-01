package com.netero.afrodite.ui.actions

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netero.afrodite.data.AppInfo
import com.netero.afrodite.data.AppShortcut
import com.netero.afrodite.system.SystemActions
import com.netero.afrodite.ui.DockResult
import com.netero.afrodite.ui.LauncherUiState
import com.netero.afrodite.ui.LauncherViewModel
import com.netero.afrodite.ui.components.AppIcon
import com.netero.afrodite.ui.components.GoldDivider
import com.netero.afrodite.ui.components.GoldSearchField
import com.netero.afrodite.ui.components.GoldTextButton
import com.netero.afrodite.ui.components.consumeTouches
import com.netero.afrodite.ui.components.quietClickable
import com.netero.afrodite.ui.components.rememberLastNonNull
import com.netero.afrodite.ui.theme.Black
import com.netero.afrodite.ui.theme.LocalGold
import com.netero.afrodite.ui.theme.TextGray
import com.netero.afrodite.util.toast

/**
 * Menu do toque longo num app (na gaveta ou nos favoritos da tela inicial),
 * com todas as ações já ligadas ao ViewModel. Inclui o diálogo de renomear.
 *
 * @param app app selecionado; `null` = menu fechado.
 */
@Composable
fun AppActionsHost(
    app: AppInfo?,
    state: LauncherUiState,
    viewModel: LauncherViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var renaming by remember { mutableStateOf<AppInfo?>(null) }

    val shownApp = rememberLastNonNull(app)
    AnimatedVisibility(
        visible = app != null,
        enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.97f, animationSpec = tween(160)),
        exit = fadeOut(tween(140)),
    ) {
        val current = shownApp
        if (current != null) {
            // Atalhos do app ("Nova conversa", "Câmera frontal"…), carregados em segundo plano.
            val shortcuts by produceState(initialValue = emptyList<AppShortcut>(), current.key) {
                value = viewModel.loadShortcuts(current)
            }
            AppActionsMenu(
                app = current,
                shortcuts = shortcuts,
                onShortcut = { shortcut ->
                    onDismiss()
                    if (!viewModel.startShortcut(shortcut)) context.toast("Não foi possível abrir o atalho")
                },
                isFavorite = state.isFavorite(current),
                goldenIcons = state.settings.goldenIcons,
                onDismiss = onDismiss,
                onInfo = {
                    onDismiss()
                    SystemActions.openAppInfo(context, current)
                },
                onUninstall = {
                    onDismiss()
                    SystemActions.uninstall(context, current)
                },
                onToggleFavorite = {
                    onDismiss()
                    val wasFavorite = state.isFavorite(current)
                    if (viewModel.toggleFavorite(current)) {
                        context.toast(if (wasFavorite) "Removido dos favoritos" else "Adicionado aos favoritos")
                    } else {
                        context.toast("Você já tem 6 favoritos")
                    }
                },
                onAddToDock = {
                    onDismiss()
                    val message = when (viewModel.addToDock(current)) {
                        DockResult.ADDED -> "Adicionado ao dock"
                        DockResult.ALREADY_THERE -> "Esse app já está no dock"
                        DockResult.FULL -> "O dock está cheio (4 apps)"
                    }
                    context.toast(message)
                },
                onRename = {
                    onDismiss()
                    renaming = current
                },
                onHide = {
                    onDismiss()
                    viewModel.hideApp(current)
                    context.toast("${current.label} foi ocultado. Reexiba em Configurações.")
                },
            )
        }
    }

    val shownRename = rememberLastNonNull(renaming)
    AnimatedVisibility(
        visible = renaming != null,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(140)),
    ) {
        val target = shownRename
        if (target != null) {
            RenameDialog(
                app = target,
                onSave = { name ->
                    viewModel.renameApp(target, name)
                    renaming = null
                },
                onReset = {
                    viewModel.renameApp(target, "")
                    renaming = null
                    context.toast("Nome original restaurado")
                },
                onDismiss = { renaming = null },
            )
        }
    }
}

/** O cartão do menu em si. */
@Composable
fun AppActionsMenu(
    app: AppInfo,
    shortcuts: List<AppShortcut>,
    onShortcut: (AppShortcut) -> Unit,
    isFavorite: Boolean,
    goldenIcons: Boolean,
    onDismiss: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToDock: () -> Unit,
    onRename: () -> Unit,
    onHide: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val gold = LocalGold.current
    val shape = RoundedCornerShape(4.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(Black.copy(alpha = 0.86f))
            .quietClickable(onDismiss)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 40.dp, vertical = 16.dp)
                .fillMaxWidth()
                .border(0.5.dp, gold.secondary, shape)
                .background(Black, shape)
                .consumeTouches()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 20.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(app = app, golden = goldenIcons, size = 36.dp)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = app.label,
                    color = gold.primary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(16.dp))
            GoldDivider(Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))

            if (shortcuts.isNotEmpty()) {
                shortcuts.forEach { shortcut ->
                    MenuItem(shortcut.label, onClick = { onShortcut(shortcut) }, color = gold.primary)
                }
                Spacer(Modifier.height(8.dp))
                GoldDivider(Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }

            MenuItem("Informações do app", onInfo)
            MenuItem("Renomear", onRename)
            MenuItem(if (isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos", onToggleFavorite)
            MenuItem("Adicionar ao dock", onAddToDock)
            MenuItem("Ocultar da gaveta", onHide)
            // Apps do sistema e de outros perfis (trabalho, duplicados) não são desinstalados daqui.
            if (!app.isSystem && app.isMainProfile) MenuItem("Desinstalar", onUninstall)
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit, color: Color = TextGray) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
        letterSpacing = 0.5.sp,
    )
}

/** Diálogo para dar outro nome ao app (o nome original continua valendo na busca). */
@Composable
private fun RenameDialog(
    app: AppInfo,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val gold = LocalGold.current
    val shape = RoundedCornerShape(4.dp)
    var text by remember(app.key) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(app.key) { runCatching { focusRequester.requestFocus() } }

    fun save() = onSave(text.ifBlank { app.label })

    Box(
        Modifier
            .fillMaxSize()
            .background(Black.copy(alpha = 0.88f))
            .quietClickable(onDismiss)
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 32.dp)
                .fillMaxWidth()
                .border(0.5.dp, gold.secondary, shape)
                .background(Black, shape)
                .consumeTouches()
                .padding(24.dp),
        ) {
            Text("Renomear", color = gold.primary, style = MaterialTheme.typography.titleLarge)
            if (app.isRenamed) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "nome original: ${app.originalLabel}",
                    color = gold.secondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(18.dp))
            GoldSearchField(
                value = text,
                onValueChange = { text = it },
                placeholder = app.label,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                onGo = { save() },
            )
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (app.isRenamed) {
                    GoldTextButton("Restaurar", gold.secondary, onReset)
                    Spacer(Modifier.weight(1f))
                }
                GoldTextButton("Cancelar", gold.secondary, onDismiss)
                Spacer(Modifier.width(8.dp))
                GoldTextButton("Salvar", gold.primary) { save() }
            }
        }
    }
}
