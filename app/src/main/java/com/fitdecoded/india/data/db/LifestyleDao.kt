package com.fitdecoded.india.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class DayAmount(val epochDay: Long, val amount: Double)

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_measurements ORDER BY epochDay DESC, timestamp DESC") fun observeMeasurements(): Flow<List<BodyMeasurement>>
    @Query("SELECT * FROM body_measurements ORDER BY epochDay ASC") suspend fun measurements(): List<BodyMeasurement>
    @Insert suspend fun insertMeasurement(m: BodyMeasurement): Long
    @Update suspend fun updateMeasurement(m: BodyMeasurement)
    @Delete suspend fun deleteMeasurement(m: BodyMeasurement)

    @Query("SELECT * FROM progress_photos ORDER BY epochDay DESC, timestamp DESC") fun observePhotos(): Flow<List<ProgressPhoto>>
    @Query("SELECT * FROM progress_photos") suspend fun photos(): List<ProgressPhoto>
    @Insert suspend fun insertPhoto(p: ProgressPhoto): Long
    @Delete suspend fun deletePhoto(p: ProgressPhoto)
}

@Dao
interface LifestyleDao {
    @Query("SELECT * FROM water_entries WHERE epochDay = :day ORDER BY timestamp DESC") fun observeWater(day: Long): Flow<List<WaterEntry>>
    @Query("SELECT COUNT(*) FROM water_entries") fun observeWaterCount(): Flow<Int>
    @Query("SELECT COALESCE(SUM(amountMl),0) FROM water_entries WHERE epochDay = :day") fun observeWaterTotal(day: Long): Flow<Int>
    @Query("SELECT COALESCE(SUM(amountMl),0) FROM water_entries WHERE epochDay = :day") suspend fun waterTotal(day: Long): Int
    @Query("SELECT epochDay, SUM(amountMl) amount FROM water_entries WHERE epochDay BETWEEN :from AND :to GROUP BY epochDay ORDER BY epochDay")
    suspend fun waterByDay(from: Long, to: Long): List<DayAmount>
    @Query("SELECT * FROM water_entries WHERE epochDay BETWEEN :from AND :to ORDER BY timestamp DESC") suspend fun waterRange(from: Long, to: Long): List<WaterEntry>
    @Insert suspend fun insertWater(w: WaterEntry): Long
    @Delete suspend fun deleteWater(w: WaterEntry)

    @Query("SELECT * FROM sleep_entries ORDER BY sleepEnd DESC") fun observeSleep(): Flow<List<SleepEntry>>
    @Query("SELECT * FROM sleep_entries WHERE epochDay = :day ORDER BY sleepEnd DESC LIMIT 1") fun observeSleepOn(day: Long): Flow<SleepEntry?>
    @Query("SELECT * FROM sleep_entries WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") suspend fun sleepRange(from: Long, to: Long): List<SleepEntry>
    @Insert suspend fun insertSleep(s: SleepEntry): Long
    @Update suspend fun updateSleep(s: SleepEntry)
    @Delete suspend fun deleteSleep(s: SleepEntry)

    @Query("SELECT * FROM recovery_entries ORDER BY epochDay DESC, timestamp DESC") fun observeRecovery(): Flow<List<RecoveryEntry>>
    @Query("SELECT * FROM recovery_entries WHERE epochDay = :day ORDER BY timestamp DESC LIMIT 1") fun observeRecoveryOn(day: Long): Flow<RecoveryEntry?>
    /** True once any sleep or recovery check-in was logged: the Readiness score has something to work with (FIT-53). */
    @Query("SELECT EXISTS(SELECT 1 FROM sleep_entries) OR EXISTS(SELECT 1 FROM recovery_entries)") fun observeHasSleepOrRecovery(): Flow<Boolean>
    @Query("SELECT * FROM recovery_entries WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") suspend fun recoveryRange(from: Long, to: Long): List<RecoveryEntry>
    @Insert suspend fun insertRecovery(r: RecoveryEntry): Long
    @Update suspend fun updateRecovery(r: RecoveryEntry)
    @Delete suspend fun deleteRecovery(r: RecoveryEntry)

    @Query("SELECT * FROM activity_entries ORDER BY epochDay DESC, timestamp DESC") fun observeActivity(): Flow<List<ActivityEntry>>
    @Query("SELECT * FROM activity_entries WHERE epochDay = :day") fun observeActivityOn(day: Long): Flow<List<ActivityEntry>>
    @Query("SELECT * FROM activity_entries WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") suspend fun activityRange(from: Long, to: Long): List<ActivityEntry>
    @Insert suspend fun insertActivity(a: ActivityEntry): Long
    /** Health Connect imports: replace on (source, externalId) so re-syncing never double counts. */
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertImported(a: ActivityEntry): Long
    @Delete suspend fun deleteActivity(a: ActivityEntry)
    /** Removes watch workouts that were deleted in Health Connect (only within the window that was just re-read). */
    @Query("""DELETE FROM activity_entries WHERE source = 'health_connect' AND type != 'steps' AND epochDay BETWEEN :from AND :to
              AND (externalId IS NULL OR externalId NOT IN (:keep))""")
    suspend fun deleteImportedWorkoutsExcept(from: Long, to: Long, keep: List<String>): Int
}

/** [packs] is how many stock entries exist: with none, the amount left is unknown, not 0. Doses from before the first entry don't count. */
data class SupplementStock(val supplementId: Long, val purchased: Double, val consumed: Double, val packs: Int = 0) {
    val left: Double? get() = if (packs > 0) purchased - consumed else null
}

@Dao
interface SupplementDao {
    @Query("SELECT * FROM supplements ORDER BY isActive DESC, name") fun observeAll(): Flow<List<Supplement>>
    @Query("SELECT * FROM supplements WHERE isActive = 1") suspend fun active(): List<Supplement>
    @Query("SELECT * FROM supplements ORDER BY name") suspend fun all(): List<Supplement>
    @Query("SELECT * FROM supplements WHERE id = :id") suspend fun get(id: Long): Supplement?
    @Insert suspend fun insert(s: Supplement): Long
    @Update suspend fun update(s: Supplement)
    @Delete suspend fun delete(s: Supplement)
    @Query("SELECT * FROM supplement_purchases WHERE supplementId = :id ORDER BY purchaseEpochDay DESC") fun observePurchases(id: Long): Flow<List<SupplementPurchase>>
    @Query("SELECT * FROM supplement_purchases") suspend fun allPurchases(): List<SupplementPurchase>
    @Insert suspend fun insertPurchase(p: SupplementPurchase): Long
    @Delete suspend fun deletePurchase(p: SupplementPurchase)
    @Query("SELECT * FROM supplement_intake WHERE supplementId = :id ORDER BY timestamp DESC LIMIT 60") fun observeIntake(id: Long): Flow<List<SupplementIntake>>
    @Query("SELECT * FROM supplement_intake WHERE epochDay = :day") fun observeIntakeOn(day: Long): Flow<List<SupplementIntake>>
    @Query("SELECT * FROM supplement_intake WHERE epochDay BETWEEN :from AND :to") suspend fun intakeRange(from: Long, to: Long): List<SupplementIntake>
    @Insert suspend fun insertIntake(i: SupplementIntake): Long
    @Delete suspend fun deleteIntake(i: SupplementIntake)
    @Query("""SELECT s.id supplementId,
              COALESCE((SELECT SUM(quantity) FROM supplement_purchases p WHERE p.supplementId = s.id),0) purchased,
              COALESCE((SELECT SUM(amount) FROM supplement_intake i WHERE i.supplementId = s.id
                AND i.epochDay >= (SELECT MIN(purchaseEpochDay) FROM supplement_purchases p WHERE p.supplementId = s.id)),0) consumed,
              (SELECT COUNT(*) FROM supplement_purchases p WHERE p.supplementId = s.id) packs
              FROM supplements s""")
    fun observeStock(): Flow<List<SupplementStock>>
    @Query("""SELECT s.id supplementId,
              COALESCE((SELECT SUM(quantity) FROM supplement_purchases p WHERE p.supplementId = s.id),0) purchased,
              COALESCE((SELECT SUM(amount) FROM supplement_intake i WHERE i.supplementId = s.id
                AND i.epochDay >= (SELECT MIN(purchaseEpochDay) FROM supplement_purchases p WHERE p.supplementId = s.id)),0) consumed,
              (SELECT COUNT(*) FROM supplement_purchases p WHERE p.supplementId = s.id) packs
              FROM supplements s""")
    suspend fun stock(): List<SupplementStock>
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM challenges ORDER BY isActive DESC, startEpochDay DESC") fun observeChallenges(): Flow<List<Challenge>>
    @Query("SELECT * FROM challenges WHERE isActive = 1") suspend fun activeChallenges(): List<Challenge>
    @Insert suspend fun insertChallenge(c: Challenge): Long
    @Update suspend fun updateChallenge(c: Challenge)
    @Delete suspend fun deleteChallenge(c: Challenge)
    @Query("SELECT * FROM habit_logs WHERE epochDay BETWEEN :from AND :to") suspend fun logs(from: Long, to: Long): List<HabitLog>
    @Query("SELECT * FROM habit_logs WHERE epochDay BETWEEN :from AND :to") fun observeLogs(from: Long, to: Long): Flow<List<HabitLog>>
    @Upsert suspend fun upsertLog(l: HabitLog)
    @Query("SELECT * FROM habit_logs WHERE epochDay = :day AND habit = :habit LIMIT 1") suspend fun log(day: Long, habit: String): HabitLog?

    @Query("SELECT * FROM reminders") fun observeReminders(): Flow<List<ReminderSetting>>
    @Query("SELECT * FROM reminders") suspend fun reminders(): List<ReminderSetting>
    @Upsert suspend fun upsertReminder(r: ReminderSetting)

    @Query("SELECT * FROM ai_recommendations ORDER BY createdAt DESC LIMIT 30") fun observeRecommendations(): Flow<List<AiRecommendation>>
    @Insert suspend fun insertRecommendation(r: AiRecommendation): Long
    @Query("UPDATE ai_recommendations SET status = :status WHERE id = :id") suspend fun setRecommendationStatus(id: Long, status: String)

    @Query("SELECT * FROM coach_messages ORDER BY createdAt ASC, id ASC") fun observeCoachMessages(): Flow<List<CoachMessage>>
    @Query("SELECT * FROM coach_messages ORDER BY createdAt DESC, id DESC LIMIT :limit") suspend fun recentCoachMessages(limit: Int = 12): List<CoachMessage>
    /** Questions the user asked the coach between [from] and [to] (epoch ms). */
    @Query("SELECT COUNT(*) FROM coach_messages WHERE isUser = 1 AND createdAt BETWEEN :from AND :to") suspend fun countCoachQuestionsBetween(from: Long, to: Long): Int
    @Insert suspend fun insertCoachMessage(m: CoachMessage): Long
    @Query("UPDATE coach_messages SET actionApplied = 1 WHERE id = :id") suspend fun markCoachActionApplied(id: Long)
    @Query("DELETE FROM coach_messages") suspend fun clearCoachMessages()

    @Query("SELECT * FROM biomarkers ORDER BY epochDay DESC, timestamp DESC") fun observeBiomarkers(): Flow<List<BiomarkerEntry>>
    @Query("SELECT * FROM biomarkers ORDER BY epochDay ASC, timestamp ASC") suspend fun allBiomarkers(): List<BiomarkerEntry>
    @Query("SELECT * FROM biomarkers WHERE type = :type ORDER BY epochDay ASC, timestamp ASC") suspend fun biomarkersByType(type: String): List<BiomarkerEntry>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertBiomarker(b: BiomarkerEntry): Long
    @Delete suspend fun deleteBiomarker(b: BiomarkerEntry)

    @Query("SELECT * FROM cycle_logs ORDER BY epochDay DESC") fun observeCycleLogs(): Flow<List<CycleLog>>
    @Query("SELECT * FROM cycle_logs ORDER BY epochDay ASC") suspend fun cycleLogs(): List<CycleLog>
    @Query("SELECT * FROM cycle_logs WHERE epochDay = :day LIMIT 1") suspend fun cycleLogOn(day: Long): CycleLog?
    @Upsert suspend fun upsertCycleLog(c: CycleLog): Long
    @Delete suspend fun deleteCycleLog(c: CycleLog)
}
