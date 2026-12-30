package com.fitdecoded.india.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** All circumferences in cm; null means "not measured" (distinct from zero). */
@Entity(tableName = "body_measurements", indices = [Index("epochDay")])
data class BodyMeasurement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val chest: Double? = null,
    val waist: Double? = null,
    val abdomen: Double? = null,
    val shoulders: Double? = null,
    val leftArm: Double? = null,
    val rightArm: Double? = null,
    val leftForearm: Double? = null,
    val rightForearm: Double? = null,
    val leftThigh: Double? = null,
    val rightThigh: Double? = null,
    val leftCalf: Double? = null,
    val rightCalf: Double? = null,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/** Transformation photo. [filePath] is in app-internal storage (never public/media store). */
@Entity(tableName = "progress_photos", indices = [Index("epochDay")])
data class ProgressPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val pose: String,                 // front | back | left | right | custom
    val filePath: String,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "water_entries", indices = [Index("epochDay")])
data class WaterEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val amountMl: Int,
    val timestamp: Long = System.currentTimeMillis(),
)

/** Sleep is attributed to the wake-up day. */
@Entity(tableName = "sleep_entries", indices = [Index("epochDay")])
data class SleepEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val sleepStart: Long,
    val sleepEnd: Long,
    val quality: Int,                 // 1-5
    val notes: String = "",
)

/** Subjective 1-5 ratings. soreMuscles = comma separated muscle group names. */
@Entity(tableName = "recovery_entries", indices = [Index("epochDay")])
data class RecoveryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val soreness: Int,
    val fatigue: Int,
    val energy: Int,
    val motivation: Int,
    val overall: Int,
    val soreMuscles: String = "",
    val isRestDay: Boolean = false,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Activity. [externalId] holds the Health Connect record id; the unique index prevents
 * double-importing the same record. Steps for one day from Health Connect are stored as a single
 * daily aggregate row (type = steps, source = health_connect) that is replaced, not added to.
 */
@Entity(
    tableName = "activity_entries",
    indices = [Index("epochDay"), Index(value = ["source", "externalId"], unique = true)],
)
data class ActivityEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val type: String,                 // steps | treadmill | walking | running | cycling | cardio | other
    val steps: Int? = null,
    val distanceKm: Double? = null,
    val durationMin: Int? = null,
    val activeKcal: Double? = null,
    val source: String = "manual",    // manual | health_connect
    val externalId: String? = null,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "supplements")
data class Supplement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String = "",
    val category: String,             // whey | creatine | mass_gainer | vitamins | electrolytes | other
    val servingSize: Double,
    val servingUnit: String,          // g | ml | capsule | tablet | scoop
    val userDirectedDose: String = "",// user's own clinician/manufacturer-directed intake (never auto-prescribed)
    val reorderThreshold: Double = 0.0, // remaining quantity that triggers a reorder reminder
    val isActive: Boolean = true,
)

@Entity(
    tableName = "supplement_purchases",
    foreignKeys = [ForeignKey(Supplement::class, ["id"], ["supplementId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("supplementId")],
)
data class SupplementPurchase(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplementId: Long,
    val purchaseEpochDay: Long,
    val cost: Double?,
    val quantity: Double,             // in servingUnit
    val expiryEpochDay: Long?,
)

@Entity(
    tableName = "supplement_intake",
    foreignKeys = [ForeignKey(Supplement::class, ["id"], ["supplementId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("supplementId"), Index("epochDay")],
)
data class SupplementIntake(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplementId: Long,
    val epochDay: Long,
    val amount: Double,               // in servingUnit
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "challenges")
data class Challenge(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val durationDays: Int,
    val startEpochDay: Long,
    val habits: String,               // comma separated HabitType names tracked by this challenge
    val isActive: Boolean = true,
)

/**
 * Daily habit completion. Most habits are derived automatically from real records (workout done,
 * nutrition logged, ...); manual check-ins are stored here. Missed days are simply absent rows,
 * so history is never erased.
 */
@Entity(tableName = "habit_logs", indices = [Index(value = ["epochDay", "habit"], unique = true)])
data class HabitLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val habit: String,
    val done: Boolean,
)

@Entity(tableName = "reminders")
data class ReminderSetting(
    @PrimaryKey val type: String,     // workout | water | meals | supplements | sleep | weight | measurements | challenges
    val enabled: Boolean,
    val hour: Int,
    val minute: Int,
    val intervalHours: Int = 0,       // water: repeat every N hours between 8:00 and 22:00
)

@Entity(tableName = "ai_recommendations", indices = [Index("createdAt")])
data class AiRecommendation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,                 // next_workout | nutrition | recovery | coach_answer
    val title: String,
    val body: String,
    val explanation: String,
    val payloadJson: String = "",
    val status: String = "pending",   // pending | accepted | edited | rejected
    val source: String,               // rules | gemini | ollama
    val createdAt: Long = System.currentTimeMillis(),
)

/** Persistent AI coach chat turn; [actionJson] holds an optional user-confirmable logging action. */
@Entity(tableName = "coach_messages", indices = [Index("createdAt")])
data class CoachMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isUser: Boolean,
    val text: String,
    val source: String = "",
    val actionJson: String? = null,
    val actionApplied: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Lab biomarkers and clinical vitals (BP, glucose, HbA1c, Vitamin D/B12, lipids, thyroid). */
@Entity(tableName = "biomarkers", indices = [Index("epochDay"), Index("type"), Index(value = ["source", "externalId"], unique = true)])
data class BiomarkerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val type: String,                 // blood_pressure | fasting_glucose | postmeal_glucose | hba1c | vit_d | vit_b12 | hemoglobin | ferritin | total_chol | ldl | hdl | triglycerides | tsh
    val value: Double,
    val secondaryValue: Double? = null, // diastolic BP when type == blood_pressure
    val unit: String,
    val source: String = "manual",    // manual | health_connect
    val externalId: String? = null,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

/** Opt-in menstrual cycle & symptom tracking. */
@Entity(tableName = "cycle_logs", indices = [Index("epochDay")])
data class CycleLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val flow: String = "none",        // none | spotting | light | medium | heavy
    val isPeriodStart: Boolean = false,
    val symptoms: String = "",        // comma separated
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)
