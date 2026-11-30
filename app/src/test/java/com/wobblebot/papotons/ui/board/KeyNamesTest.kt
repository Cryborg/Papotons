package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.domain.ACCENT_VARIANTS
import com.wobblebot.papotons.domain.APOSTROPHE_KEY
import com.wobblebot.papotons.domain.HYPHEN_KEY
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyNamesTest {
    @Test
    fun `every accented letter and every sign has a spoken name, no plain letter does`() {
        val named = ACCENT_VARIANTS.values.flatMap { it.drop(1) } + APOSTROPHE_KEY + HYPHEN_KEY

        assertEquals(named.sorted(), KEY_NAMES.keys.sorted())
        assertEquals("one name per key", KEY_NAMES.size, KEY_NAMES.values.distinct().size)
    }
}
