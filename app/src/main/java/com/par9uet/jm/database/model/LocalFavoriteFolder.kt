package com.par9uet.jm.database.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_favorite_folders")
data class LocalFavoriteFolder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createTime: Long,
)
