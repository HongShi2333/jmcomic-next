package com.par9uet.jm.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.par9uet.jm.database.model.LocalFavoriteComic
import com.par9uet.jm.database.model.LocalFavoriteFolder
import kotlinx.coroutines.flow.Flow

data class FolderComicCount(
    val folderId: Long,
    val count: Int,
)

@Dao
interface LocalFavoriteDao {
    @Query("SELECT * FROM local_favorite_folders ORDER BY createTime ASC")
    fun observeFolders(): Flow<List<LocalFavoriteFolder>>

    @Query("SELECT * FROM local_favorite_folders ORDER BY createTime ASC")
    suspend fun getFolders(): List<LocalFavoriteFolder>

    @Insert
    suspend fun insertFolder(folder: LocalFavoriteFolder): Long

    @Query("UPDATE local_favorite_folders SET name = :name WHERE id = :folderId")
    suspend fun updateFolderName(folderId: Long, name: String)

    @Query("DELETE FROM local_favorite_folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: Long)

    @Query("SELECT * FROM local_favorite_comics ORDER BY createTime DESC")
    fun observeAllComics(): Flow<List<LocalFavoriteComic>>

    @Query("SELECT * FROM local_favorite_comics WHERE folderId = :folderId ORDER BY createTime DESC")
    fun observeComicsInFolder(folderId: Long): Flow<List<LocalFavoriteComic>>

    @Query("SELECT folderId FROM local_favorite_comics WHERE comicId = :comicId")
    fun observeFolderIdsOfComic(comicId: Int): Flow<List<Long>>

    @Query("SELECT folderId FROM local_favorite_comics WHERE comicId = :comicId")
    suspend fun getFolderIdsOfComic(comicId: Int): List<Long>

    @Query("SELECT folderId, COUNT(*) AS count FROM local_favorite_comics GROUP BY folderId")
    fun observeFolderCounts(): Flow<List<FolderComicCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComics(comics: List<LocalFavoriteComic>)

    @Query("DELETE FROM local_favorite_comics WHERE comicId = :comicId")
    suspend fun deleteComicFromAll(comicId: Int)

    @Query("DELETE FROM local_favorite_comics WHERE comicId = :comicId AND folderId = :folderId")
    suspend fun deleteComicFromFolder(comicId: Int, folderId: Long)

    @Query("DELETE FROM local_favorite_comics WHERE comicId = :comicId AND folderId NOT IN (:keepFolderIds)")
    suspend fun deleteComicExceptFolders(comicId: Int, keepFolderIds: List<Long>)

    @Query("DELETE FROM local_favorite_comics WHERE folderId = :folderId")
    suspend fun deleteComicsInFolder(folderId: Long)
}
