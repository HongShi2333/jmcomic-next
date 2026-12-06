package com.par9uet.jm.database.model

import androidx.room.Entity
import androidx.room.Index

/**
 * 本地收藏关系：一部漫画可以同时属于多个收藏夹。
 * [comicId] + [folderId] 组成联合主键，[LocalFavoriteComic.name] 等字段为收藏时的快照，
 * 保证离线时也能展示收藏列表。
 */
@Entity(
    tableName = "local_favorite_comics",
    primaryKeys = ["comicId", "folderId"],
    indices = [Index("folderId")],
)
data class LocalFavoriteComic(
    val comicId: Int,
    val folderId: Long,
    val name: String,
    val authorList: List<String>,
    val coverUrl: String,
    val createTime: Long,
)
