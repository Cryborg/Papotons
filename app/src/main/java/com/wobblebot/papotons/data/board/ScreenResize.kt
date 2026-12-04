package com.wobblebot.papotons.data.board

import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.isInsideGrid

data class BoardDimensions(val rowCount: Int, val columnCount: Int)

/** Where a cell sits in its board: what a resize checks. */
data class CellSlot(val boardId: Long, val row: Int, val column: Int)

/**
 * The boards concerned by moving the screen [screenId] to [size], with their target dimensions: the screen
 * first, then its own folders ([ownFolders], see [ownFoldersOf]); a folder shared with another screen keeps
 * its own. Growing the screen never shrinks a folder: on each axis where the screen does not shrink, a folder
 * keeps at least its current dimension.
 */
fun screenResize(screenId: Long, size: BoardSize, boards: List<BoardEntity>, ownFolders: Set<Long>): Map<Long, BoardDimensions> {
    val boardsById = boards.associateBy { it.id }
    val screen = boardsById.getValue(screenId)
    fun axis(current: Int, target: Int, screenCurrent: Int, screenTarget: Int) = if (screenTarget >= screenCurrent) maxOf(current, target) else target
    fun folderTarget(folder: BoardEntity) = BoardDimensions(
        axis(folder.rowCount, size.folderRowCount, screen.rowCount, size.homeRowCount),
        axis(folder.columnCount, size.folderColumnCount, screen.columnCount, size.homeColumnCount),
    )
    return linkedMapOf(screenId to BoardDimensions(size.homeRowCount, size.homeColumnCount)) +
        ownFolders.mapNotNull { id -> boardsById[id]?.let { id to folderTarget(it) } }
}

/**
 * The first board of [resize] where a visible cell would fall outside its target dimensions, `null` if all
 * fit (no cell moves, invariant 3). A cell already outside its board (old import) is hidden on screen: it
 * blocks nothing.
 */
fun blockingBoardOf(resize: Map<Long, BoardDimensions>, boards: List<BoardEntity>, slots: List<CellSlot>): Long? {
    val boardsById = boards.associateBy { it.id }
    val slotsByBoard = slots.groupBy { it.boardId }
    return resize.entries.firstOrNull { (boardId, target) ->
        val board = boardsById[boardId] ?: return@firstOrNull false
        slotsByBoard[boardId].orEmpty().any { slot ->
            val isVisible = isInsideGrid(slot.row, slot.column, board.rowCount, board.columnCount)
            isVisible && (slot.row >= target.rowCount || slot.column >= target.columnCount)
        }
    }?.key
}
