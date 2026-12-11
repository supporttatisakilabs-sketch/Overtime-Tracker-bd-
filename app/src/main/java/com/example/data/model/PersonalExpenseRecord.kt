package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "personal_expenses",
    indices = [Index(value = ["yearMonth"])]
)
data class PersonalExpenseRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val category: String, // HOME_REMITTANCE, HOUSE_RENT, FOOD_MESS, SAVINGS, OTHER
    val date: String,     // YYYY-MM-DD
    val yearMonth: String,// YYYY-MM
    val amount: Double,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
)
