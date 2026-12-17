package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cleared_months")
data class ClearedMonth(
    @PrimaryKey
    val yearMonth: String, // YYYY-MM
    val clearedAt: Long = System.currentTimeMillis()
)
