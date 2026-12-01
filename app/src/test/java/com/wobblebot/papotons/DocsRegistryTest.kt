package com.wobblebot.papotons

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Contrat de `docs/en-cours.json`, le registre que Pupitre affiche : chaque document en cours existe
 * et dit ce qui reste, aucun n'est aussi terminé, et tout `.md` des dossiers suivis est classé, pour
 * qu'un nouveau document ne passe pas inaperçu. Chemins relatifs à `app/`, comme `InvariantsTest`.
 */
class DocsRegistryTest {
    private val projectRoot = File("..")
    private val registry = JSONObject(File(projectRoot, "docs/en-cours.json").readText())
    private val inProgress = registry.getJSONArray("en_cours").let { array -> List(array.length()) { array.getJSONObject(it) } }
    private val inProgressPaths = inProgress.map { it.getString("chemin") }
    private val finished = registry.getJSONArray("termines").let { array -> List(array.length()) { array.getString(it) } }
    private val trackedFolders = listOf("docs/designs", "docs/test-ferme")

    @Test
    fun `each document in progress exists and says what remains`() {
        for (entry in inProgress) {
            val path = entry.getString("chemin")
            assertTrue("$path does not exist", File(projectRoot, path).isFile)
            assertTrue("$path: empty « reste »", entry.optString("reste").isNotBlank())
            assertTrue("$path: « depuis » is not YYYY-MM-DD", DATE.matches(entry.optString("depuis")))
        }
    }

    @Test
    fun `each finished document exists`() {
        for (path in finished) {
            val file = File(projectRoot, path)
            assertTrue("$path is in « termines » but does not exist", if (path.endsWith("/")) file.isDirectory else file.isFile)
        }
    }

    @Test
    fun `no document is both in progress and finished`() {
        assertEquals(emptySet<String>(), inProgressPaths.toSet() intersect finished.toSet())
    }

    @Test
    fun `every document of the tracked folders is classified`() {
        val unclassified = trackedFolders.flatMap { folder ->
            File(projectRoot, folder).walkTopDown()
                .filter { it.isFile && it.extension == "md" }
                .map { it.relativeTo(projectRoot).invariantSeparatorsPath }
                .filterNot(::isClassified)
                .toList()
        }

        assertEquals("to classify in docs/en-cours.json (en_cours or termines)", emptyList<String>(), unclassified)
    }

    private fun isClassified(path: String): Boolean =
        path in inProgressPaths || finished.any { it == path || (it.endsWith("/") && path.startsWith(it)) }

    private companion object {
        val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    }
}
