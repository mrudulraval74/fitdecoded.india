package com.fitdecoded.india.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The last day an exercise was added to a workout (open or finished), for the library's "Today" / "Recent" filters. */
data class ExerciseLastDone(val exerciseId: Long, val lastDay: Long)

/** Flattened completed set with exercise info, used for history, volume, PRs and recommendations. */
data class SetRow(
    val sessionId: Long,
    val epochDay: Long,
    val startedAt: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val primaryMuscle: String,
    val trackingType: String,
    val weightKg: Double?,
    val reps: Int?,
    val durationSec: Int?,
    val distanceM: Double?,
    val isWarmup: Boolean,
    val setType: String = "normal",
    val rpe: Double? = null,
    val supersetGroup: Int? = null,
)

/** A finished workout's day and its completed non-warm-up set count, for XP and levels. */
data class SessionSetCount(val epochDay: Long, val workingSets: Int)

@Dao
interface ExerciseDao {
    @Query("SELECT COUNT(*) FROM exercises") suspend fun count(): Int
    @Query("SELECT * FROM exercises ORDER BY primaryMuscle, name") fun observeAll(): Flow<List<Exercise>>
    @Query("SELECT * FROM exercises ORDER BY primaryMuscle, name") suspend fun all(): List<Exercise>
    @Query("SELECT * FROM exercises WHERE id = :id") suspend fun get(id: Long): Exercise?
    @Query("SELECT * FROM exercises WHERE id = :id") fun observe(id: Long): Flow<Exercise?>
    @Query("SELECT * FROM exercises WHERE LOWER(name) = LOWER(:name) LIMIT 1") suspend fun byName(name: String): Exercise?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: Exercise): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(e: List<Exercise>)
    @Update suspend fun update(e: Exercise)
    @Delete suspend fun delete(e: Exercise)
    @Query("SELECT COUNT(*) FROM workout_exercises WHERE exerciseId = :id") suspend fun usageCount(id: Long): Int
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMuscleGroups(g: List<MuscleGroup>)
    @Query("SELECT * FROM muscle_groups ORDER BY id") suspend fun muscleGroups(): List<MuscleGroup>
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM workout_plans ORDER BY isActive DESC, createdAt DESC") fun observePlans(): Flow<List<WorkoutPlan>>
    @Query("SELECT * FROM workout_plans WHERE isActive = 1 LIMIT 1") fun observeActive(): Flow<WorkoutPlan?>
    @Query("SELECT * FROM workout_plans WHERE isActive = 1 LIMIT 1") suspend fun active(): WorkoutPlan?
    @Query("SELECT * FROM workout_plans WHERE id = :id") suspend fun get(id: Long): WorkoutPlan?
    @Query("SELECT COUNT(*) FROM workout_plans") suspend fun planCount(): Int
    @Query("SELECT * FROM plan_days WHERE planId = :planId ORDER BY orderIndex") fun observeDays(planId: Long): Flow<List<PlanDay>>
    @Query("SELECT * FROM plan_days WHERE planId = :planId ORDER BY orderIndex") suspend fun days(planId: Long): List<PlanDay>
    @Query("SELECT * FROM plan_days WHERE id = :id") suspend fun day(id: Long): PlanDay?
    @Query("SELECT * FROM plan_day_exercises WHERE planDayId = :dayId ORDER BY orderIndex") suspend fun dayExercises(dayId: Long): List<PlanDayExercise>
    @Query("SELECT * FROM plan_day_exercises WHERE planDayId = :dayId ORDER BY orderIndex") fun observeDayExercises(dayId: Long): Flow<List<PlanDayExercise>>
    @Insert suspend fun insertPlan(p: WorkoutPlan): Long
    @Update suspend fun updatePlan(p: WorkoutPlan)
    @Delete suspend fun deletePlan(p: WorkoutPlan)
    @Insert suspend fun insertDay(d: PlanDay): Long
    @Update suspend fun updateDay(d: PlanDay)
    @Delete suspend fun deleteDay(d: PlanDay)
    @Insert suspend fun insertDayExercise(e: PlanDayExercise): Long
    @Update suspend fun updateDayExercise(e: PlanDayExercise)
    @Delete suspend fun deleteDayExercise(e: PlanDayExercise)
    @Query("UPDATE workout_plans SET isActive = (id = :id)") suspend fun activate(id: Long)
    /** One plan at a time: removes every other plan (their days and exercises go with them; finished workouts stay). */
    @Query("DELETE FROM workout_plans WHERE id != :keep") suspend fun deleteAllExcept(keep: Long)
}

@Dao
interface SessionDao {
    @Query("""SELECT we.exerciseId AS exerciseId, MAX(s.epochDay) AS lastDay FROM workout_exercises we
        JOIN workout_sessions s ON s.id = we.sessionId GROUP BY we.exerciseId""")
    fun observeExerciseLastDone(): Flow<List<ExerciseLastDone>>
    @Query("SELECT * FROM workout_sessions WHERE status IN ('in_progress','paused') ORDER BY startedAt DESC LIMIT 1") fun observeOpen(): Flow<WorkoutSession?>
    @Query("SELECT * FROM workout_sessions WHERE status IN ('in_progress','paused') ORDER BY startedAt DESC LIMIT 1") suspend fun open(): WorkoutSession?
    @Query("SELECT * FROM workout_sessions WHERE id = :id") fun observe(id: Long): Flow<WorkoutSession?>
    @Query("SELECT * FROM workout_sessions WHERE id = :id") suspend fun get(id: Long): WorkoutSession?
    @Query("SELECT * FROM workout_sessions WHERE status = 'completed' ORDER BY startedAt DESC") fun observeCompleted(): Flow<List<WorkoutSession>>
    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = 'completed'") fun observeCompletedCount(): Flow<Int>
    @Query("SELECT * FROM workout_sessions WHERE status = 'completed' AND epochDay BETWEEN :from AND :to ORDER BY startedAt") suspend fun completedInRange(from: Long, to: Long): List<WorkoutSession>
    @Query("""SELECT s.epochDay AS epochDay, (SELECT COUNT(*) FROM workout_sets ws JOIN workout_exercises we ON ws.workoutExerciseId = we.id
              WHERE we.sessionId = s.id AND ws.completed = 1 AND ws.isWarmup = 0 AND ws.setType != 'warmup') AS workingSets
              FROM workout_sessions s WHERE s.status = 'completed' AND s.epochDay <= :to ORDER BY s.startedAt""")
    suspend fun completedSetCounts(to: Long): List<SessionSetCount>
    @Query("SELECT * FROM workout_sessions WHERE status = 'completed' AND epochDay = :day") fun observeCompletedOn(day: Long): Flow<List<WorkoutSession>>
    @Insert suspend fun insert(s: WorkoutSession): Long
    @Update suspend fun update(s: WorkoutSession)
    @Query("UPDATE workout_sessions SET notes = :notes WHERE id = :id") suspend fun setSessionNotes(id: Long, notes: String)
    @Delete suspend fun delete(s: WorkoutSession)

    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sid ORDER BY orderIndex") fun observeExercises(sid: Long): Flow<List<WorkoutExercise>>
    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sid ORDER BY orderIndex") suspend fun exercises(sid: Long): List<WorkoutExercise>
    @Insert suspend fun insertExercise(e: WorkoutExercise): Long
    @Update suspend fun updateExercise(e: WorkoutExercise)
    @Query("UPDATE workout_exercises SET notes = :notes WHERE id = :id") suspend fun setExerciseNotes(id: Long, notes: String)
    @Update suspend fun updateExercises(e: List<WorkoutExercise>)
    @Delete suspend fun deleteExercise(e: WorkoutExercise)

    @Query("SELECT * FROM workout_sets WHERE workoutExerciseId IN (SELECT id FROM workout_exercises WHERE sessionId = :sid) ORDER BY setIndex")
    fun observeSets(sid: Long): Flow<List<WorkoutSet>>
    @Query("SELECT * FROM workout_sets WHERE workoutExerciseId = :weId ORDER BY setIndex") suspend fun sets(weId: Long): List<WorkoutSet>
    @Query("SELECT * FROM workout_sets WHERE id = :id") suspend fun set(id: Long): WorkoutSet?
    @Insert suspend fun insertSet(s: WorkoutSet): Long
    @Insert suspend fun insertSets(s: List<WorkoutSet>)
    @Update suspend fun updateSet(s: WorkoutSet)
    @Delete suspend fun deleteSet(s: WorkoutSet)

    @Query("""SELECT s.id sessionId, s.epochDay, s.startedAt, e.id exerciseId, e.name exerciseName, e.primaryMuscle, e.trackingType,
              ws.weightKg, ws.reps, ws.durationSec, ws.distanceM, ws.isWarmup, ws.setType, ws.rpe, we.supersetGroup
              FROM workout_sets ws JOIN workout_exercises we ON ws.workoutExerciseId = we.id
              JOIN workout_sessions s ON we.sessionId = s.id JOIN exercises e ON we.exerciseId = e.id
              WHERE s.status = 'completed' AND ws.completed = 1 AND s.epochDay BETWEEN :from AND :to
              ORDER BY s.startedAt, we.orderIndex, ws.setIndex""")
    suspend fun completedSets(from: Long, to: Long): List<SetRow>

    @Query("""SELECT s.id sessionId, s.epochDay, s.startedAt, e.id exerciseId, e.name exerciseName, e.primaryMuscle, e.trackingType,
              ws.weightKg, ws.reps, ws.durationSec, ws.distanceM, ws.isWarmup, ws.setType, ws.rpe, we.supersetGroup
              FROM workout_sets ws JOIN workout_exercises we ON ws.workoutExerciseId = we.id
              JOIN workout_sessions s ON we.sessionId = s.id JOIN exercises e ON we.exerciseId = e.id
              WHERE s.status = 'completed' AND ws.completed = 1 AND e.id = :exerciseId
              ORDER BY s.startedAt, ws.setIndex""")
    suspend fun exerciseHistory(exerciseId: Long): List<SetRow>

    @Query("""SELECT s.id sessionId, s.epochDay, s.startedAt, e.id exerciseId, e.name exerciseName, e.primaryMuscle, e.trackingType,
              ws.weightKg, ws.reps, ws.durationSec, ws.distanceM, ws.isWarmup, ws.setType, ws.rpe, we.supersetGroup
              FROM workout_sets ws JOIN workout_exercises we ON ws.workoutExerciseId = we.id
              JOIN workout_sessions s ON we.sessionId = s.id JOIN exercises e ON we.exerciseId = e.id
              WHERE s.id = :sid AND ws.completed = 1 ORDER BY we.orderIndex, ws.setIndex""")
    suspend fun sessionSets(sid: Long): List<SetRow>

    @Query("SELECT * FROM personal_records ORDER BY achievedAt DESC") fun observeRecords(): Flow<List<PersonalRecord>>
    @Query("SELECT * FROM personal_records WHERE exerciseId = :exId") suspend fun records(exId: Long): List<PersonalRecord>
    @Query("SELECT * FROM personal_records") suspend fun allRecords(): List<PersonalRecord>
    @Upsert suspend fun upsertRecord(r: PersonalRecord)
    @Query("DELETE FROM personal_records WHERE exerciseId = :exId") suspend fun clearRecords(exId: Long)
    @Transaction suspend fun replaceRecords(exId: Long, list: List<PersonalRecord>) { clearRecords(exId); list.forEach { upsertRecord(it) } }
}
