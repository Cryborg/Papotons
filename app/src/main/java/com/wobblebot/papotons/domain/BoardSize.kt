package com.wobblebot.papotons.domain

/**
 * Une taille de cases : un jeu de grilles dans `CoreVocabulary`, dont l'accueil a un id fixe ([homeBoardId],
 * vérifié par le générateur et par CoreVocabularyTest). Un écran reçoit à sa création la copie du jeu de sa
 * taille, ou seulement une racine sans case aux dimensions de son accueil, et peut en changer ensuite. Sa
 * taille se lit aux dimensions de sa racine ; ses dossiers ont les dimensions de dossier de sa taille,
 * reprises par les dossiers que l'adulte y crée.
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
         * La taille d'un écran dont la racine a ces dimensions, `null` hors des tailles. Pour une racine
         * d'écran seulement : un dossier moyen fait 3 × 4, comme l'accueil des grandes cases.
         */
        fun ofHome(rowCount: Int, columnCount: Int): BoardSize? =
            entries.firstOrNull { it.homeRowCount == rowCount && it.homeColumnCount == columnCount }
    }
}
