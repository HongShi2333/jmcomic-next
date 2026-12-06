package com.par9uet.jm.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.par9uet.jm.database.converter.ListStringToStringConverter
import com.par9uet.jm.database.dao.DownloadComicDao
import com.par9uet.jm.database.dao.LocalFavoriteDao
import com.par9uet.jm.database.model.DownloadComic
import com.par9uet.jm.database.model.LocalFavoriteComic
import com.par9uet.jm.database.model.LocalFavoriteFolder

@Database(
    entities = [DownloadComic::class, LocalFavoriteFolder::class, LocalFavoriteComic::class],
    version = 5,
    exportSchema = false,
)
@TypeConverters(ListStringToStringConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadComicDao(): DownloadComicDao
    abstract fun localFavoriteDao(): LocalFavoriteDao
}
