package com.fitdecoded.india.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** An intermittent fast. [endAt] is null while the fast is running. */
@Entity(tableName = "fasting_sessions", indices = [Index("startAt")])
data class FastingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startAt: Long,
    val endAt: Long? = null,
    val targetHours: Int,
    val notes: String = "",
)

@Dao
interface FastingDao {
    @Query("SELECT * FROM fasting_sessions WHERE endAt IS NULL ORDER BY startAt DESC LIMIT 1") fun observeActive(): Flow<FastingSession?>
    @Query("SELECT * FROM fasting_sessions WHERE endAt IS NULL ORDER BY startAt DESC LIMIT 1") suspend fun active(): FastingSession?
    @Query("SELECT * FROM fasting_sessions WHERE endAt IS NOT NULL ORDER BY startAt DESC LIMIT 60") fun observeHistory(): Flow<List<FastingSession>>
    @Query("SELECT * FROM fasting_sessions ORDER BY startAt DESC") suspend fun all(): List<FastingSession>
    @Insert suspend fun insert(f: FastingSession): Long
    @Update suspend fun update(f: FastingSession)
    @Delete suspend fun delete(f: FastingSession)
}
