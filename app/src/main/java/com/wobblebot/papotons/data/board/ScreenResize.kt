package com.wobblebot.papotons.data.board

import com.wobblebot.papotons.domain.BoardSize

data class BoardDimensions(val rowCount: Int, val columnCount: Int)

/** La place d'une case dans sa grille, ce que vérifie un changement de taille. */
data class CellSlot(val boardId: Long, val row: Int, val column: Int)

/**
 * Les grilles que le passage de l'écran [screenId] à [size] change, avec leurs nouvelles dimensions :
 * l'écran (en premier), puis ses dossiers propres ([ownFoldersOf]). Un dossier partagé avec un autre
 * écran garde les siennes.
 */
fun screenResize(screenId: Long, size: BoardSize, boards: List<BoardEntity>, folderCells: List<CellEntity>): Map<Long, BoardDimensions> =
    linkedMapOf(screenId to BoardDimensions(size.homeRowCount, size.homeColumnCount)) +
        ownFoldersOf(screenId, boards, folderCells).associateWith { BoardDimensions(size.folderRowCount, size.folderColumnCount) }

/**
 * La première grille de [resize] où une case visible tomberait hors des nouvelles dimensions, `null` si
 * tout tient (aucune case ne bouge, invariant 3). Une case déjà hors de sa grille (import ancien) est
 * cachée à l'affichage : elle ne bloque rien.
 */
fun blockingBoardOf(resize: Map<Long, BoardDimensions>, boards: List<BoardEntity>, slots: List<CellSlot>): Long? {
    val boardsById = boards.associateBy { it.id }
    val slotsByBoard = slots.groupBy { it.boardId }
    return resize.entries.firstOrNull { (boardId, target) ->
        val board = boardsById[boardId] ?: return@firstOrNull false
        slotsByBoard[boardId].orEmpty().any { slot ->
            val isVisible = slot.row in 0 until board.rowCount && slot.column in 0 until board.columnCount
            isVisible && (slot.row >= target.rowCount || slot.column >= target.columnCount)
        }
    }?.key
}
