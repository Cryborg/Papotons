package com.wobblebot.papotons.data.profile

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Une appli de la liste d'un utilisateur, que l'enfant ouvre depuis la barre du bas pour [minutes].
 * [position] : son rang dans la liste, donc sa place sur la page des applis. L'utilisateur supprimé
 * emporte ses applis (CASCADE) : aucune écriture ne doit donc remplacer (REPLACE) une ligne de `profiles`.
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
