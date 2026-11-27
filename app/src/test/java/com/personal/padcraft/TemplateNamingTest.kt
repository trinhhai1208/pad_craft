package com.personal.padcraft

import com.personal.padcraft.domain.renderer.TemplateNaming
import org.junit.Assert.assertEquals
import org.junit.Test

class TemplateNamingTest {

    @Test
    fun copyNameCountsUpAndSkipsTakenNames() {
        assertEquals("Cloud Clock (2)", TemplateNaming.nextCopyName("Cloud Clock", listOf("Cloud Clock")))
        assertEquals("Cloud Clock (3)", TemplateNaming.nextCopyName("Cloud Clock (2)", listOf("Cloud Clock", "Cloud Clock (2)")))
        assertEquals(
            "Cloud Clock (4)",
            TemplateNaming.nextCopyName("Cloud Clock", listOf("Cloud Clock", "Cloud Clock (2)", "Cloud Clock (3)"))
        )
        assertEquals("Mẫu (2)", TemplateNaming.nextCopyName("", emptyList()))
    }
}
