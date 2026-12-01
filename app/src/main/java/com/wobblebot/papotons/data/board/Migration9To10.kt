package com.wobblebot.papotons.data.board

import androidx.room.DeleteColumn
import androidx.room.migration.AutoMigrationSpec

/**
 * The app leaves the cell for the user's list (`profile_apps`, created by Room): a cell that launched an
 * app becomes a word again, which says its label. Room copies `cells` without the two columns, ids and
 * positions included (invariant 3).
 */
@DeleteColumn.Entries(
    DeleteColumn(tableName = "cells", columnName = "app_package"),
    DeleteColumn(tableName = "cells", columnName = "app_minutes"),
)
class Migration9To10 : AutoMigrationSpec
