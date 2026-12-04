package com.wobblebot.papotons.data.board

import com.wobblebot.papotons.domain.BoardSize

/** The sizes that have a set of boards in `CoreVocabulary`. */
internal val sizesWithCoreVocabulary: List<BoardSize> = BoardSize.entries.filter { it.homeBoardId != null }

/** The id of this size's home in `CoreVocabulary`; fails for a size without one. */
internal val BoardSize.coreHomeId: Long get() = checkNotNull(homeBoardId) { "$this has no core vocabulary" }
