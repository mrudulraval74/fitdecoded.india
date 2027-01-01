package com.fitdecoded.india.qa

import com.fitdecoded.india.FitDecodedApp
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.data.repo.ValidationException
import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment

/** A simulated phone with the real app, its database and its food library, set up for one person. */
object Phone {
    val app get() = RuntimeEnvironment.getApplication() as FitDecodedApp
    val c get() = app.container
    val repo get() = c.repo
    val today get() = Dates.today()
    const val HOUR = 3_600_000L

    fun setUp(units: String = "metric", pro: Boolean = true, diet: String = "vegetarian") = runBlocking(Dispatchers.IO) {
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().build()) }
        // The first start fills in the food and exercise lists.
        waitUntil(90_000) { app.getSharedPreferences("fd_flags", 0).getInt("food_seed_version", 0) != 0 }
        repo.completeOnboarding(
            UserProfile(
                name = "Asha", dateOfBirthEpochDay = today - 30 * 365L, gender = "female", heightCm = 162.0,
                startWeightKg = 70.0, targetWeightKg = 62.0, units = units, activityLevel = ActivityLevel.LIGHT.name,
                experience = "beginner", fitnessLevel = "beginner", trainingLocation = "gym", workoutDaysPerWeek = 4,
                preferredWorkoutMinutes = 45, equipment = "Full gym", trainingPreferences = "", dietType = diet,
            ),
            setOf(Goal.FAT_LOSS),
        )
        c.settings.acceptPolicy(true); c.settings.setTourSeen(true); c.settings.setUnitSystem(units); c.settings.setOnboarded(true)
        if (pro) c.billing.setDebugPro(true)
    }

    suspend fun waitUntil(ms: Long = 10_000, done: suspend () -> Boolean) = withTimeout(ms) { while (!done()) delay(25) }

    suspend fun refused(what: String, f: suspend () -> Any?) {
        val e = runCatching { f() }.exceptionOrNull()
        assertTrue("$what was not refused: $e", e is ValidationException)
    }
}
