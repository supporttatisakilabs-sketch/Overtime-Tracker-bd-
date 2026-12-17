package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.PersonalExpenseRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalExpenseDao {
    @Query("SELECT * FROM personal_expenses WHERE yearMonth = :yearMonth ORDER BY date DESC, id DESC")
    fun getExpensesForMonth(yearMonth: String): Flow<List<PersonalExpenseRecord>>

    @Query("SELECT * FROM personal_expenses WHERE yearMonth = :yearMonth ORDER BY date DESC, id DESC")
    suspend fun getExpensesForMonthOnce(yearMonth: String): List<PersonalExpenseRecord>

    @Query("SELECT * FROM personal_expenses ORDER BY date DESC, id DESC")
    fun getAllExpensesFlow(): Flow<List<PersonalExpenseRecord>>

    @Query("SELECT * FROM personal_expenses ORDER BY date DESC, id DESC")
    suspend fun getAllExpenses(): List<PersonalExpenseRecord>

    @Query("SELECT * FROM personal_expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Long): PersonalExpenseRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(record: PersonalExpenseRecord): Long

    @Query("DELETE FROM personal_expenses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM personal_expenses WHERE yearMonth = :yearMonth")
    suspend fun deleteByYearMonth(yearMonth: String)

    @Query("DELETE FROM personal_expenses")
    suspend fun deleteAll()
}
