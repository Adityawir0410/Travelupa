package com.example.travelupa

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "images")
data class ImageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val localPath: String, // Lokasi file di HP
    val tempatWisataId: String? = null
)