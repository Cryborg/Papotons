package com.wobblebot.papotons.data.pictogram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The display, the export and the startup sweep all name and recognize pictograms through these two. */
class PictogramFileNameTest {
    @Test
    fun `a pictogram file name reads back as its pictogram`() {
        assertEquals(987_654_321_000L, pictogramIdOf(pictogramFileName(987_654_321_000L)))
    }

    @Test
    fun `a name the app never writes is not a pictogram, so the sweep leaves it`() {
        for (name in listOf("4242", "0042.png", "4242.png.tmp", "-5.png", "abc.png", ".pending-4242", "4242.PNG")) {
            assertNull(name, pictogramIdOf(name))
        }
    }
}
