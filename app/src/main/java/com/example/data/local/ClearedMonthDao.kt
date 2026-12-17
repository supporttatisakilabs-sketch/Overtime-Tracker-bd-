package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.ClearedMonth
import kotlinx.coroutines.flow.Flow

@Dao
interface ClearedMonthDao {
    @Query("SELECT * FROM cleared_months ORDER BY yearMonth DESC")
    fun getAllClearedMonthsFlow(): Flow<List<ClearedMonth>>

    @Query("SELECT * FROM cleared_months ORDER BY yearMonth DESC")
    suspend fun getAllClearedMonthsOnce(): List<ClearedMonth>

    @Query("SELECT * FROM cleared_months WHERE yearMonth = :yearMonth LIMIT 1")
    suspend fun getClearedMonthOnce(yearMonth: String): ClearedMonth?

    @Query("SELECT EXISTS(SELECT 1 FROM cleared_months WHERE yearMonth = :yearMonth LIMIT 1)")
    suspend fun isMonthCleared(yearMonth: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(clearedMonth: ClearedMonth)

    @Query("DELETE FROM cleared_months WHERE yearMonth = :yearMonth")
    suspend fun deleteByYearMonth(yearMonth: String)

    @Query("DELETE FROM cleared_months")
    suspend fun deleteAll()
}
