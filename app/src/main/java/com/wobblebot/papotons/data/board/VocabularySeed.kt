package com.wobblebot.papotons.data.board

/** Les grilles et les cases à insérer ensemble, en une transaction (premier lancement, nouvel utilisateur). */
class VocabularySeed(val boards: List<BoardEntity>, val cells: List<CellEntity>)
