package com.wobblebot.papotons.ui.about

import com.wobblebot.papotons.data.backup.ARASAAC_AUTHOR
import com.wobblebot.papotons.data.backup.ARASAAC_LICENSE_TYPE
import com.wobblebot.papotons.data.backup.ARASAAC_ORIGIN
import com.wobblebot.papotons.data.backup.ARASAAC_OWNER
import com.wobblebot.papotons.resourceStrings
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Test

/**
 * Invariant 5 : le crédit ARASAAC complet, dans chaque langue de l'appli. Les parties sont celles de
 * l'export (`BackupArchive.kt`) : l'appli et un `.obz` créditent de la même façon.
 */
class CreditStringsTest {
    private val requiredParts = listOf(ARASAAC_AUTHOR, ARASAAC_ORIGIN, ARASAAC_LICENSE_TYPE, ARASAAC_OWNER)

    @Test
    fun `the ARASAAC credit names author, origin, license and owner in every language`() {
        // Toute langue ajoutée à l'appli est vérifiée d'office.
        val languages = File("src/main/res").listFiles().orEmpty()
            .filter { it.name.startsWith("values") && File(it, "strings_about.xml").isFile }
            .map { it.name }
        assertTrue("values" in languages)
        for (values in languages) {
            val credit = checkNotNull(resourceStrings(values, "strings_about.xml")["about_arasaac_credit"]) { "$values: no credit" }
            for (part in requiredParts) {
                assertTrue("$values: « $part » missing from the credit", part in credit)
            }
        }
    }

    @Test
    fun `every Play listing carries the same ARASAAC credit`() {
        val descriptions = File("src/main/play/listings").listFiles().orEmpty()
            .map { File(it, "full-description.txt") }
            .filter { it.isFile }
        assertTrue("no Play listing found", descriptions.isNotEmpty())
        for (description in descriptions) {
            val text = description.readText()
            for (part in requiredParts) {
                assertTrue("${description.parentFile?.name}: « $part » missing from the Play listing", part in text)
            }
        }
    }
}
