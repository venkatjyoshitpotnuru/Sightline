package com.example.mysearchapp

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "images")
data class ImageEntity(
    @PrimaryKey
    val imagePath: String,
    val lastModified: Long = 0L,
    val embeddingBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ImageEntity
        if (imagePath != other.imagePath) return false
        if (lastModified != other.lastModified) return false
        if (!embeddingBytes.contentEquals(other.embeddingBytes)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = imagePath.hashCode()
        result = 31 * result + lastModified.hashCode()
        result = 31 * result + embeddingBytes.contentHashCode()
        return result
    }
}