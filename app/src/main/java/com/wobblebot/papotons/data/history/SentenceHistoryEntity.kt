package com.wobblebot.papotons.data.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wobblebot.papotons.data.profile.ProfileEntity

/**
 * A sentence said by [profileId], newest first by [id]. CASCADE: deleting a user, or replacing every
 * user at a restore, takes their history with them (never another child's sentences under reused ids).
 */
@Entity(
    tableName = "sentence_history",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profile_id"])],
)
data class SentenceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "profile_id") val profileId: Long,
)
