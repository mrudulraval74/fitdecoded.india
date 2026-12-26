package com.fitdecoded.india.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.fitdecoded.india.domain.MedicineUses
import kotlinx.coroutines.flow.Flow

/** Single-row personal medical & emergency (ICE) profile (id is always 1). Stored privately on device. */
@Entity(tableName = "medical_profile")
data class MedicalProfile(
    @PrimaryKey val id: Int = 1,
    val bloodGroup: String = "",
    val conditions: String = "",
    val drugAllergies: String = "",
    val pastSurgeries: String = "",
    val vaccinations: String = "",
    val doctorName: String = "",
    val doctorPhone: String = "",
    val emergencyContactName: String = "",
    val emergencyContactRelation: String = "",
    val emergencyContactPhone: String = "",
    val insuranceInfo: String = "",
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Medication / prescription item tracked with optional refill stock and schedule reminders. */
@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dosage: String = "",
    val form: String = "tablet",           // tablet | capsule | syrup | drops | inhaler | injection | cream | other
    val instructions: String = "",         // e.g. After breakfast, Empty stomach, Before bed
    val prescribedBy: String = "",
    val unitLabel: String = "tablet",      // tablet | capsule | ml | puff | dose
    val dosePerTake: Double = 1.0,
    val stockCount: Double? = null,
    val refillThreshold: Double = 5.0,
    val isAsNeeded: Boolean = false,
    val isActive: Boolean = true,
    val notes: String = "",
    /** What the user takes it for, e.g. "High blood pressure". */
    @ColumnInfo(defaultValue = "") val usedFor: String = "",
    /** True when [usedFor] is the medicine's common use filled in by the app, not something the user or a prescription said. */
    @ColumnInfo(defaultValue = "0") val usedForIsCommon: Boolean = false,
) {
    /** Text for screens: the saved use, or the common use for medicines added before this was recorded. Null if unknown. */
    fun useLine(): String? {
        val common = if (usedFor.isBlank()) MedicineUses.find(name) else usedFor.takeIf { usedForIsCommon }
        return common?.let { "Commonly used for: $it" } ?: usedFor.takeIf { it.isNotBlank() }?.let { "Used for: $it" }
    }
}

/** Adherence entry for a medication (taken or skipped). */
@Entity(
    tableName = "medication_intake",
    foreignKeys = [ForeignKey(Medication::class, ["id"], ["medicationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("medicationId"), Index("epochDay")],
)
data class MedicationIntake(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val epochDay: Long,
    val scheduleId: Long? = null,
    val status: String = "taken",          // taken | skipped
    val doseLabel: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Timed daily/weekday reminder attached to a specific Medication (`itemType = "medication"`)
 * or Supplement (`itemType = "supplement"`). Allows multiple dose times per day.
 */
@Entity(
    tableName = "item_schedules",
    indices = [Index(value = ["itemType", "itemId"])],
)
data class ItemSchedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemType: String,                  // medication | supplement
    val itemId: Long,
    val label: String = "",                // e.g. Morning, With dinner
    val hour: Int,
    val minute: Int,
    val daysMask: String = "1,2,3,4,5,6,7", // ISO DayOfWeek 1..7 CSV
    val enabled: Boolean = true,
)

@Dao
interface MedicalDao {
    @Query("SELECT * FROM medical_profile WHERE id = 1") fun observeProfile(): Flow<MedicalProfile?>
    @Query("SELECT * FROM medical_profile WHERE id = 1") suspend fun profile(): MedicalProfile?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertProfile(p: MedicalProfile)

    @Query("SELECT * FROM medications ORDER BY isActive DESC, name") fun observeMedications(): Flow<List<Medication>>
    @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY name") suspend fun activeMedications(): List<Medication>
    @Query("SELECT * FROM medications ORDER BY isActive DESC, name") suspend fun allMedications(): List<Medication>
    @Query("SELECT * FROM medications WHERE id = :id") suspend fun getMedication(id: Long): Medication?
    @Insert suspend fun insertMedication(m: Medication): Long
    @Update suspend fun updateMedication(m: Medication)
    @Delete suspend fun deleteMedication(m: Medication)

    @Query("SELECT * FROM medication_intake WHERE medicationId = :id ORDER BY timestamp DESC LIMIT 80")
    fun observeMedicationIntake(id: Long): Flow<List<MedicationIntake>>

    @Query("SELECT * FROM medication_intake WHERE epochDay = :day ORDER BY timestamp DESC")
    fun observeIntakeOn(day: Long): Flow<List<MedicationIntake>>

    @Query("SELECT * FROM medication_intake WHERE epochDay BETWEEN :from AND :to ORDER BY timestamp DESC")
    suspend fun intakeRange(from: Long, to: Long): List<MedicationIntake>

    @Insert suspend fun insertIntake(i: MedicationIntake): Long
    @Delete suspend fun deleteIntake(i: MedicationIntake)

    @Query("SELECT * FROM item_schedules ORDER BY hour, minute, id")
    fun observeAllSchedules(): Flow<List<ItemSchedule>>

    @Query("SELECT * FROM item_schedules WHERE itemType = :type AND itemId = :id ORDER BY hour, minute, id")
    fun observeSchedulesFor(type: String, id: Long): Flow<List<ItemSchedule>>

    @Query("SELECT * FROM item_schedules WHERE enabled = 1 ORDER BY hour, minute, id")
    suspend fun enabledSchedules(): List<ItemSchedule>

    @Query("SELECT * FROM item_schedules ORDER BY itemType, hour, minute, id")
    suspend fun allSchedules(): List<ItemSchedule>

    @Query("SELECT * FROM item_schedules WHERE id = :id")
    suspend fun getSchedule(id: Long): ItemSchedule?

    @Insert suspend fun insertSchedule(s: ItemSchedule): Long
    @Update suspend fun updateSchedule(s: ItemSchedule)
    @Delete suspend fun deleteSchedule(s: ItemSchedule)

    @Query("DELETE FROM item_schedules WHERE itemType = :type AND itemId = :id")
    suspend fun deleteSchedulesFor(type: String, id: Long)
}
