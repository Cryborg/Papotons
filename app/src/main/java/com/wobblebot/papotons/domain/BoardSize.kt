package com.wobblebot.papotons.domain

/**
 * A cell size: a set of boards in `CoreVocabulary`, whose home has a fixed id ([homeBoardId], checked by the
 * generator and CoreVocabularyTest). A screen gets the set of its size when created, or only an empty root at
 * its home's dimensions, and can change size later. Its size is read from its root's dimensions; its folders
 * have its size's folder dimensions (or more, see `screenResize`), which the folders the adult creates in it take.
 */
enum class BoardSize(
    val homeBoardId: Long,
    /** Les dimensions de son accueil, que les Réglages dessinent (vérifiées par CoreVocabularyTest). */
    val homeRowCount: Int,
    val homeColumnCount: Int,
    val folderRowCount: Int,
    val folderColumnCount: Int,
) {
    LARGE_CELLS(homeBoardId = 13, homeRowCount = 3, homeColumnCount = 4, folderRowCount = 2, folderColumnCount = 3),
    MEDIUM(homeBoardId = 7, homeRowCount = 5, homeColumnCount = 6, folderRowCount = 3, folderColumnCount = 4),
    STANDARD(homeBoardId = HOME_BOARD_ID, homeRowCount = 7, homeColumnCount = 8, folderRowCount = 4, folderColumnCount = 6);

    companion object {
        /**
         * The size of a screen whose root has these dimensions, `null` outside the sizes. For a screen root
         * only: a medium folder is 3 × 4, like the large cells home.
         */
        fun ofHome(rowCount: Int, columnCount: Int): BoardSize? =
            entries.firstOrNull { it.homeRowCount == rowCount && it.homeColumnCount == columnCount }
    }
}
