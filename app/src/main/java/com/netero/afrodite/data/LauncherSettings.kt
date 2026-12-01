package com.netero.afrodite.data

/** Os três tons de dourado que o usuário pode escolher. */
enum class GoldTone(val label: String) {
    CLARO("Claro"),
    CLASSICO("Clássico"),
    ENVELHECIDO("Envelhecido");

    companion object {
        fun fromName(name: String?): GoldTone =
            entries.firstOrNull { it.name == name } ?: CLASSICO
    }
}

/**
 * Todas as preferências do launcher, como são lidas do DataStore.
 * Os apps são guardados pela chave "pacote/atividade" (veja [AppInfo.key]).
 */
data class LauncherSettings(
    val favorites: List<String> = emptyList(),
    /** Sempre [DOCK_SIZE] posições; posição vazia = "". */
    val dock: List<String> = List(DOCK_SIZE) { "" },
    val hidden: Set<String> = emptySet(),
    /** Nomes personalizados: chave do app → nome escolhido pelo usuário. */
    val customLabels: Map<String, String> = emptyMap(),
    val use24h: Boolean = true,
    val showDock: Boolean = true,
    val showNextAlarm: Boolean = true,
    val showBattery: Boolean = true,
    /** Tempo de tela de hoje embaixo da data (precisa da permissão "Acesso ao uso"). */
    val showScreenTime: Boolean = false,
    /** Seção "mais usados" no topo da gaveta. */
    val showMostUsed: Boolean = true,
    /** Pontuação de uso de cada app (aberturas pelo Afrodite, com peso maior para as recentes). */
    val launchScores: Map<String, Float> = emptyMap(),
    /** Número do widget da tela inicial no Android; -1 = sem widget. */
    val widgetId: Int = -1,
    /** Bolinha nos apps com notificação (só funciona na versão "completo"). */
    val notificationDots: Boolean = true,
    val goldenIcons: Boolean = true,
    val goldTone: GoldTone = GoldTone.CLASSICO,
    val swipeLeftApp: String = "",
    val swipeRightApp: String = "",
    val doubleTapLock: Boolean = false,
    val onboardingDone: Boolean = false,
) {
    companion object {
        const val MAX_FAVORITES = 6
        const val DOCK_SIZE = 4
        const val MOST_USED_COUNT = 4
    }
}
