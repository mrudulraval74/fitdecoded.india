package com.fitdecoded.india.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Daily health metric imported from Health Connect (i.e. from the user's watch / phone health app).
 * type: steps | distance_km | active_kcal | avg_hr | min_hr | max_hr | resting_hr | hrv_ms | spo2 | sleep_min
 * One row per (type, day, source); re-syncing replaces it.
 */
@Entity(tableName = "health_metrics", indices = [Index(value = ["type", "epochDay", "source"], unique = true)])
data class HealthMetric(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val type: String,
    val value: Double,
    val source: String = "health_connect",
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Per-meal nutrition totals, used to write meals to Health Connect. */
data class MealTotals(val id: Long, val epochDay: Long, val mealType: String, val customName: String, val timestamp: Long,
                      val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double)

@Dao
interface HealthDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(m: HealthMetric): Long
    @Query("SELECT * FROM health_metrics WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") fun observeRange(from: Long, to: Long): Flow<List<HealthMetric>>
    @Query("SELECT * FROM health_metrics WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") suspend fun range(from: Long, to: Long): List<HealthMetric>
    @Query("SELECT * FROM water_entries WHERE epochDay BETWEEN :from AND :to") suspend fun waterEntries(from: Long, to: Long): List<WaterEntry>
    @Query("SELECT * FROM weight_entries WHERE epochDay BETWEEN :from AND :to") suspend fun weights(from: Long, to: Long): List<WeightEntry>
    @Query("SELECT COUNT(*) FROM sleep_entries WHERE epochDay = :day") suspend fun sleepCount(day: Long): Int
    @Query("""SELECT m.id, m.epochDay, m.mealType, m.customName, m.timestamp,
              COALESCE(SUM(i.kcal),0) AS kcal, COALESCE(SUM(i.protein),0) AS protein, COALESCE(SUM(i.carbs),0) AS carbs,
              COALESCE(SUM(i.fat),0) AS fat, COALESCE(SUM(i.fibre),0) AS fibre
              FROM meals m JOIN meal_items i ON i.mealId = m.id WHERE m.epochDay BETWEEN :from AND :to GROUP BY m.id""")
    suspend fun mealTotals(from: Long, to: Long): List<MealTotals>
}
