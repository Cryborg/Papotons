package com.wobblebot.papotons.domain

/** Android's usual bound between a phone and a tablet, on the screen's smallest side. */
private const val TABLET_MIN_SMALLEST_WIDTH_DP = 600

/**
 * A cell size. A screen created in the settings is empty, at its home's dimensions, and can change size
 * later. Its size is read from its root's dimensions; its folders have its size's folder dimensions (or more,
 * see `screenResize`), which the folders the adult creates in it take. [homeBoardId]: the fixed id of its home
 * in `CoreVocabulary` (checked by the generator and CoreVocabularyTest), `null` for a size without a core
 * vocabulary set.
 */
enum class BoardSize(
    val homeBoardId: Long?,
    /**
     * Les dimensions de son accueil, que les Réglages dessinent (vérifiées par CoreVocabularyTest pour une
     * taille qui a un vocabulaire de base).
     */
    val homeRowCount: Int,
    val homeColumnCount: Int,
    val folderRowCount: Int,
    val folderColumnCount: Int,
) {
    LARGE_CELLS(homeBoardId = 13, homeRowCount = 3, homeColumnCount = 4, folderRowCount = 2, folderColumnCount = 3),
    MEDIUM(homeBoardId = 7, homeRowCount = 5, homeColumnCount = 6, folderRowCount = 3, folderColumnCount = 4),
    STANDARD(homeBoardId = HOME_BOARD_ID, homeRowCount = 7, homeColumnCount = 8, folderRowCount = 4, folderColumnCount = 6),
    SMALL_CELLS(homeBoardId = null, homeRowCount = 9, homeColumnCount = 10, folderRowCount = 9, folderColumnCount = 10),
    TINY_CELLS(homeBoardId = null, homeRowCount = 11, homeColumnCount = 12, folderRowCount = 11, folderColumnCount = 12);

    companion object {
        /** The size of a new user's first screen: on a phone, the standard home's cells are too small to read. */
        fun forNewProfile(smallestScreenWidthDp: Int): BoardSize =
            if (smallestScreenWidthDp < TABLET_MIN_SMALLEST_WIDTH_DP) MEDIUM else STANDARD

        /**
         * The size of a screen whose root has these dimensions, `null` outside the sizes. For a screen root
         * only: a medium folder is 3 × 4, like the large cells home.
         */
        fun ofHome(rowCount: Int, columnCount: Int): BoardSize? =
            entries.firstOrNull { it.homeRowCount == rowCount && it.homeColumnCount == columnCount }
    }
}
