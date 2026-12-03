package com.wobblebot.papotons.data.board

import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.FolderChoice
import com.wobblebot.papotons.domain.WordCategory
import kotlinx.collections.immutable.toImmutableList

/**
 * Les dossiers de [boards] (les grilles d'un utilisateur, [cells] leurs cases) qu'une case de
 * [targetBoardId] peut ouvrir : une grille de dossier atteinte depuis un de ses écrans, d'où
 * [targetBoardId] ne s'atteint pas (sinon la navigation et la suppression boucleraient), et qu'aucune
 * case de [targetBoardId] n'ouvre déjà (en édition, on retrouve la case d'un dossier par sa grille
 * parente : il n'y en a qu'une). Écrans dans l'ordre des onglets, puis dossiers dans l'ordre où on
 * les atteint. [size] : celle de l'écran affiché ; un dossier qu'aucun écran de cette taille n'atteint
 * est marqué.
 */
fun folderChoices(boards: List<BoardEntity>, cells: List<CellEntity>, targetBoardId: Long, size: BoardSize): List<FolderChoice> {
    val boardsById = boards.associateBy { it.id }
    val folderCells = cells.filter { it.linkedBoardId != null }.sortedWith(compareBy({ it.boardId }, { it.row }, { it.column }))
    val links = folderCells.groupBy({ it.boardId }, { checkNotNull(it.linkedBoardId) })
    val leadingToTarget = reachableFrom(targetBoardId, folderCells.groupBy({ checkNotNull(it.linkedBoardId) }, { it.boardId }))
    val openedFromTarget = links[targetBoardId].orEmpty().toSet()
    val screensByFolder = LinkedHashMap<Long, MutableList<BoardEntity>>()
    for ((screen, folders) in foldersByScreen(boards, folderCells)) {
        for (boardId in folders) {
            if (boardId in leadingToTarget || boardId in openedFromTarget) continue
            screensByFolder.getOrPut(boardId) { ArrayList() } += screen
        }
    }
    val openingCells = folderCells.sortedBy { it.pictogramId == null }.distinctBy { it.linkedBoardId }.associateBy { it.linkedBoardId }
    return screensByFolder.map { (boardId, screens) ->
        val board = checkNotNull(boardsById[boardId])
        val openingCell = openingCells[boardId]
        FolderChoice(
            boardId = boardId,
            name = board.name,
            screenNames = screens.map { it.name }.toImmutableList(),
            pictogramId = openingCell?.pictogramId,
            category = openingCell?.category?.let(WordCategory::fromStoredName),
            rowCount = board.rowCount,
            columnCount = board.columnCount,
            isOtherSize = screens.none { (BoardSize.ofHome(it.rowCount, it.columnCount) ?: BoardSize.STANDARD) == size },
        )
    }
}

/**
 * Les dossiers que chaque écran de [boards] atteint, dans l'ordre des onglets : par des dossiers seulement
 * (une case qui ouvre un autre écran ne mène pas à ses dossiers), dans l'ordre où on les atteint, sans
 * l'écran lui-même ni une grille disparue.
 */
private fun foldersByScreen(boards: List<BoardEntity>, folderCells: List<CellEntity>): Map<BoardEntity, Set<Long>> {
    val boardsById = boards.associateBy { it.id }
    val linksToFolders = folderCells.mapNotNull { cell -> cell.linkedBoardId?.let { cell.boardId to it } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, opened) -> opened.filter { boardsById[it]?.screenPosition == null } }
    return boards.filter { it.screenPosition != null }.sortedBy { it.screenPosition }.associateWith { screen ->
        reachableFrom(screen.id, linksToFolders).filterTo(LinkedHashSet()) { it != screen.id && it in boardsById }
    }
}

/** Les dossiers de l'écran [screenId] qu'aucun autre écran n'atteint, dans l'ordre où on les atteint. */
fun ownFoldersOf(screenId: Long, boards: List<BoardEntity>, folderCells: List<CellEntity>): Set<Long> {
    val folders = foldersByScreen(boards, folderCells)
    val ofOthers = folders.filterKeys { it.id != screenId }.values.flatten().toSet()
    return folders.entries.firstOrNull { it.key.id == screenId }?.value.orEmpty().filterTo(LinkedHashSet()) { it !in ofOthers }
}

/** Vrai si une case de [boardId] qui ouvrirait [folderBoardId] ferait un cycle : [boardId] s'atteint depuis le dossier, lui compris. */
fun wouldLoop(folderBoardId: Long, boardId: Long, cells: List<CellEntity>): Boolean =
    boardId in reachableFrom(folderBoardId, cells.filter { it.linkedBoardId != null }.groupBy({ it.boardId }, { checkNotNull(it.linkedBoardId) }))

/** [startBoardId] et tout ce qu'on atteint depuis elle par [links], dans l'ordre d'un parcours en largeur ; un cycle ne boucle pas. */
private fun reachableFrom(startBoardId: Long, links: Map<Long, List<Long>>): Set<Long> {
    val reached = LinkedHashSet<Long>()
    val toVisit = ArrayDeque(listOf(startBoardId))
    while (toVisit.isNotEmpty()) {
        val boardId = toVisit.removeFirst()
        if (reached.add(boardId)) toVisit.addAll(links[boardId].orEmpty())
    }
    return reached
}
