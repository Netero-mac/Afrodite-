package com.netero.afrodite.data

import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap
import com.netero.afrodite.util.TextUtils

/**
 * Um app que aparece na gaveta (uma atividade com ícone de launcher).
 *
 * O [key] é o identificador que salvamos nas configurações: favoritos, dock,
 * apps ocultos, nomes personalizados, gestos e "mais usados".
 *
 * @property label nome mostrado (pode ser um nome personalizado pelo usuário).
 * @property originalLabel nome original do app; continua valendo na busca.
 */
data class AppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystem: Boolean,
    val originalLabel: String = label,
    /** Número de série do perfil Android (0 no perfil principal). */
    val userSerial: Long = 0L,
    /** `false` para apps do perfil de trabalho ou apps duplicados (clonados). */
    val isMainProfile: Boolean = true,
) {
    /** "pacote/atividade" no perfil principal; "pacote/atividade@serial" nos outros perfis. */
    val key: String =
        if (isMainProfile) keyOf(packageName, activityName) else keyOf(packageName, activityName) + "@" + userSerial

    /** O usuário deu outro nome para este app? */
    val isRenamed: Boolean
        get() = label != originalLabel

    /** Nome sem acentos e em minúsculas, usado na busca (inclui o nome original). */
    val searchKey: String =
        if (label == originalLabel) {
            TextUtils.normalize(label)
        } else {
            TextUtils.normalize(label) + " " + TextUtils.normalize(originalLabel)
        }

    /** Letra da barra A–Z ('#' para números e símbolos). */
    val sectionLetter: Char = TextUtils.sectionLetter(label)

    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)

    companion object {
        fun keyOf(packageName: String, activityName: String) = "$packageName/$activityName"
    }
}

/**
 * Ícones já convertidos em bitmap, prontos para desenhar.
 *
 * @property monochrome camada monocromática do ícone adaptativo (Android 13+),
 *                      quando o app oferece uma. É a base dos ícones dourados.
 */
data class AppIcons(
    val original: ImageBitmap,
    val monochrome: ImageBitmap?,
)

/** Atalho de um app (ex.: "Nova conversa"), mostrado no toque longo. */
data class AppShortcut(
    val packageName: String,
    val id: String,
    val label: String,
    val userSerial: Long,
)
