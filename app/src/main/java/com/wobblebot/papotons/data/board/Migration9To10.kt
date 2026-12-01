package com.wobblebot.papotons.data.board

import androidx.room.DeleteColumn
import androidx.room.migration.AutoMigrationSpec

/**
 * L'appli quitte la case pour la liste de l'utilisateur (`profile_apps`, créée par Room) : une case
 * qui lançait une appli redevient un mot qui dit son libellé. Room recopie `cells` sans les deux
 * colonnes, ids et positions compris (invariant 3).
 */
@DeleteColumn.Entries(
    DeleteColumn(tableName = "cells", columnName = "app_package"),
    DeleteColumn(tableName = "cells", columnName = "app_minutes"),
)
class Migration9To10 : AutoMigrationSpec
