package com.par9uet.jm.store

import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.database.dao.LocalFavoriteDao
import com.par9uet.jm.database.model.LocalFavoriteComic
import com.par9uet.jm.database.model.LocalFavoriteFolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 纯本地收藏夹管理：数据只保存在 Room 中，不依赖登录状态。
 */
fun LocalFavoriteComic.toComic(): Comic =
    Comic.create(
        id = comicId,
        name = name,
        authorList = authorList,
        coverUrl = coverUrl,
    )

class LocalFavoriteManager(
    private val dao: LocalFavoriteDao,
) {
    companion object {
        // 虚拟收藏夹：聚合所有本地收藏的漫画，不对应数据库记录
        const val ALL_FOLDER_ID = -1L
        const val DEFAULT_FOLDER_NAME = "\u9ed8\u8ba4\u6536\u85cf\u5939"
    }

    val folders: Flow<List<LocalFavoriteFolder>> = dao.observeFolders()

    val allComics: Flow<List<LocalFavoriteComic>> =
        dao.observeAllComics().map { list -> list.distinctBy { it.comicId } }

    fun comicsInFolder(folderId: Long): Flow<List<LocalFavoriteComic>> =
        if (folderId == ALL_FOLDER_ID) allComics else dao.observeComicsInFolder(folderId)

    fun folderIdsOf(comicId: Int): Flow<Set<Long>> =
        dao.observeFolderIdsOfComic(comicId).map { it.toSet() }

    fun isFavorite(comicId: Int): Flow<Boolean> =
        dao.observeFolderIdsOfComic(comicId).map { it.isNotEmpty() }

    fun folderCounts(): Flow<Map<Long, Int>> =
        dao.observeFolderCounts().map { counts -> counts.associate { it.folderId to it.count } }

    /**
     * 确保至少存在一个收藏夹；没有时自动创建「默认收藏夹」。
     */
    suspend fun ensureDefaultFolder(): Long {
        val existing = dao.getFolders()
        if (existing.isNotEmpty()) return existing.first().id
        return dao.insertFolder(
            LocalFavoriteFolder(
                name = DEFAULT_FOLDER_NAME,
                createTime = System.currentTimeMillis(),
            )
        )
    }

    suspend fun createFolder(name: String): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1
        return dao.insertFolder(
            LocalFavoriteFolder(
                name = trimmed,
                createTime = System.currentTimeMillis(),
            )
        )
    }

    suspend fun renameFolder(folderId: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || folderId == ALL_FOLDER_ID) return
        dao.updateFolderName(folderId, trimmed)
    }

    suspend fun deleteFolder(folderId: Long) {
        if (folderId == ALL_FOLDER_ID) return
        dao.deleteComicsInFolder(folderId)
        dao.deleteFolder(folderId)
    }

    /**
     * 将漫画的收藏夹设置为 [folderIds]：取消未选中的收藏夹，加入新选中的收藏夹。
     * 传入空集合即取消收藏。
     */
    suspend fun setFavoriteFolders(comic: Comic, folderIds: Set<Long>) {
        val ids = folderIds.filter { it != ALL_FOLDER_ID }
        if (ids.isEmpty()) {
            dao.deleteComicFromAll(comic.id)
            return
        }
        dao.deleteComicExceptFolders(comic.id, ids)
        val now = System.currentTimeMillis()
        dao.insertComics(
            ids.map { folderId ->
                LocalFavoriteComic(
                    comicId = comic.id,
                    folderId = folderId,
                    name = comic.name,
                    authorList = comic.authorList,
                    coverUrl = comic.coverUrl,
                    createTime = now,
                )
            }
        )
    }

    suspend fun removeFromAll(comicId: Int) {
        dao.deleteComicFromAll(comicId)
    }

    suspend fun removeFromFolder(comicId: Int, folderId: Long) {
        if (folderId == ALL_FOLDER_ID) {
            dao.deleteComicFromAll(comicId)
        } else {
            dao.deleteComicFromFolder(comicId, folderId)
        }
    }
}
