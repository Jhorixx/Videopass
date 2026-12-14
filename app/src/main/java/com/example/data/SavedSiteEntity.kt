package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "saved_sites",
    indices = [Index(value = ["url"], unique = true)],
)
data class SavedSiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val rootDomain: String,
    val savedAtMillis: Long = System.currentTimeMillis(),
    val lastVisitedMillis: Long = System.currentTimeMillis(),
)
