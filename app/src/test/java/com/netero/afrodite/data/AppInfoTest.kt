package com.netero.afrodite.data

import com.netero.afrodite.util.TextUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppInfoTest {

    private val whatsapp = AppInfo("com.whatsapp", "com.whatsapp.Main", "WhatsApp", isSystem = false)

    @Test
    fun `app renomeado aparece na busca pelo nome novo e pelo original`() {
        val renamed = whatsapp.copy(label = "Zap", originalLabel = whatsapp.label)
        assertTrue(renamed.isRenamed)
        assertEquals('Z', renamed.sectionLetter)
        assertEquals(listOf(renamed), TextUtils.filter(listOf(renamed), "zap") { it.searchKey })
        assertEquals(listOf(renamed), TextUtils.filter(listOf(renamed), "whats") { it.searchKey })
    }

    @Test
    fun `chave nao muda quando o app e renomeado`() {
        val renamed = whatsapp.copy(label = "Zap", originalLabel = whatsapp.label)
        assertEquals(whatsapp.key, renamed.key)
        assertFalse(whatsapp.isRenamed)
    }
}
