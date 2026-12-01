package com.wobblebot.papotons.data.profile

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * An app of a user's list, which the child opens from the bottom bar for [minutes] a day. [position]: its
 * rank in the list, shown in the Apps menu and the Settings. A deleted user takes their apps along (CASCADE), so no
 * write may REPLACE a row of `profiles`.
 */
@Entity(
    tableName = "profile_apps",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profile_id", "package_name"], unique = true)],
)
data class ProfileAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "profile_id") val profileId: Long,
    @ColumnInfo(name = "package_name") val packageName: String,
    val minutes: Int,
    val position: Int,
)
