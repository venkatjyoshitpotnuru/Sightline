package com.example.mysearchapp

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ImageDao {

    @Query("SELECT * FROM images")
    fun getAll(): List<ImageEntity>

    @Query("SELECT COUNT(*) FROM images")
    fun getCount(): Int

    @Query("SELECT * FROM images WHERE imagePath = :path LIMIT 1")
    fun getCachedImage(path: String): ImageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertImage(entity: ImageEntity)
}