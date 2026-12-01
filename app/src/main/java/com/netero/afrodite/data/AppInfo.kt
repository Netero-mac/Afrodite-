package com.netero.afrodite.data

import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap
import com.netero.afrodite.util.TextUtils

/**
 * Um app que aparece na gaveta (uma atividade com ícone de launcher).
 *
 * O [key] ("pacote/atividade") é o identificador que salvamos nas configurações:
 * favoritos, dock, apps ocultos, nomes personalizados e apps dos gestos.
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
) {
    val key: String = keyOf(packageName, activityName)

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
