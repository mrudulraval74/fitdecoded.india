package com.fitdecoded.india

import com.fitdecoded.india.data.db.FastingSession
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.BodyTrends
import com.fitdecoded.india.domain.BodyTrends.Point
import com.fitdecoded.india.domain.Fasting
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.TrainingMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class NewFeaturesTest {
    // ---------- Plate calculator ----------
    @Test fun platesForCommonLoads() {
        assertEquals(listOf(20.0) to 60.0, TrainingMath.plates(60.0))
        assertEquals(listOf(25.0, 10.0, 1.25) to 92.5, TrainingMath.plates(92.5))
        assertEquals(emptyList<Double>() to 20.0, TrainingMath.plates(20.0))
    }

    @Test fun platesRoundDownWhenNotLoadable() {
        val (p, achieved) = TrainingMath.plates(61.0)
        assertEquals(listOf(20.0), p); assertEquals(60.0, achieved, 1e-9)
    }

    // ---------- Fasting ----------
    private val utc = ZoneOffset.UTC
    private fun fast(day: Long, hours: Double, target: Int = 16): FastingSession {
        val end = day * 86_400_000L + 12 * 3_600_000L
        return FastingSession(startAt = end - (hours * 3_600_000).toLong(), endAt = end, targetHours = target)
    }

    @Test fun streakCountsConsecutiveGoalDays() {
        val today = 20_000L
        val done = listOf(fast(today, 16.5), fast(today - 1, 17.0), fast(today - 2, 16.0), fast(today - 4, 18.0))
        assertEquals(3, Fasting.streak(done, utc, today))
    }

    @Test fun missedGoalBreaksStreakButYesterdayStillCounts() {
        val today = 20_000L
        assertEquals(1, Fasting.streak(listOf(fast(today - 1, 16.0), fast(today - 2, 10.0)), utc, today))
        assertEquals(0, Fasting.streak(listOf(fast(today - 3, 16.0)), utc, today))
    }

    @Test fun clockFormats() {
        assertEquals("16:00:00", Fasting.clock(16 * 3_600_000L))
        assertEquals("0:00:00", Fasting.clock(-5))
    }

    // ---------- Weight trend ----------
    @Test fun trendSmoothsDailyNoise() {
        val pts = (0L until 28L).map { Point(it, 80.0 + if (it % 2 == 0L) 1.0 else -1.0) }
        val tr = BodyTrends.trend(pts)
        assertTrue(tr.last().kg in 79.5..80.8)
    }

    @Test fun weeklyRateAndEta() {
        val pts = (0L until 28L).map { Point(it, 80.0 - it * 0.5 / 7) }  // −0.5 kg/week
        val tr = BodyTrends.trend(pts, alpha = 1.0)                       // no smoothing: exact line
        val rate = BodyTrends.weeklyRate(tr)!!
        assertEquals(-0.5, rate, 0.01)
        val eta = BodyTrends.etaDay(tr.last().kg, tr.last().kg - 2.0, rate, 100)!!
        assertEquals(128L, eta)                                            // 2 kg at 0.5/wk = 4 weeks
        assertNull(BodyTrends.etaDay(80.0, 85.0, rate, 100))              // heading the wrong way
    }

    @Test fun weeklyRateNeedsAWeek() {
        assertNull(BodyTrends.weeklyRate(listOf(Point(0, 80.0), Point(3, 79.0))))
    }

    @Test fun adaptiveTdeeFromEnergyBalance() {
        // Eats 2000 kcal/day and loses 0.5 kg/week ⇒ maintenance ≈ 2000 + 0.5×7700/7 ≈ 2550.
        val from = 1000L; val to = 1027L
        val kcal = (from..to).associateWith { 2000.0 }
        val w = (from - 14..to).map { Point(it, 80.0 - (it - from) * 0.5 / 7) }
        val t = BodyTrends.adaptiveTdee(kcal, w, from, to)
        assertNotNull(t); assertTrue("was ${t!!.kcal}", t.kcal in 2450..2650)
    }

    @Test fun adaptiveTdeeNeedsEnoughLogging() {
        val kcal = (1000L..1005L).associateWith { 2000.0 }
        assertNull(BodyTrends.adaptiveTdee(kcal, listOf(Point(1000, 80.0), Point(1027, 79.0)), 1000, 1027))
    }

    // ---------- Body fat (RFM) ----------
    @Test fun relativeFatMass() {
        assertEquals(64 - 20 * (175.0 / 85.0), BodyCalculator.relativeFatMass(175.0, 85.0, "male")!!, 1e-9)
        assertEquals(64 - 20 * (160.0 / 75.0) + 12, BodyCalculator.relativeFatMass(160.0, 75.0, "female")!!, 1e-9)
        assertNull(BodyCalculator.relativeFatMass(175.0, 85.0, null))
    }

    // ---------- Food database & meal plans ----------
    private fun allFoods(): Map<String, FoodItem> = (FoodSeed.foods + FoodSeedExtra.foods).mapIndexed { i, f ->
        FoodItem(id = i + 1L, name = f.name, categoryId = null, kcalPer100 = f.kcal, proteinPer100 = f.protein, carbsPer100 = f.carbs,
            fatPer100 = f.fat, fibrePer100 = f.fibre, servingName = f.serving, servingGrams = f.servingGrams,
            isVegetarian = f.veg, isVegan = f.vegan, containsEgg = f.egg, source = f.source)
    }.associateBy { it.name.lowercase() }

    @Test fun seedFoodsAreUniqueAndPlausible() {
        val all = FoodSeed.foods + FoodSeedExtra.foods
        assertEquals("duplicate names", all.size, all.map { it.name.lowercase() }.toSet().size)
        all.forEach { f ->
            assertTrue(f.name, f.kcal in 0.0..950.0 && f.servingGrams > 0)
            assertTrue(f.name, f.protein + f.carbs + f.fat <= 105.0)
            // Energy from macros should roughly match the stated calories.
            val fromMacros = f.protein * 4 + f.carbs * 4 + f.fat * 9
            assertTrue("${f.name}: $fromMacros vs ${f.kcal}", f.kcal < 50 || kotlin.math.abs(fromMacros - f.kcal) / f.kcal < 0.25)
            assertTrue(f.name, !f.vegan || f.veg)
        }
        assertTrue(all.size >= 250)
    }

    @Test fun everyTemplateFoodExists() {
        val foods = allFoods()
        MealPlanner.TEMPLATES.values.flatten().flatten().forEach { (name, _) -> assertNotNull(name, foods[name.lowercase()]) }
    }

    @Test fun planHitsCalorieTargetForEachDiet() {
        val foods = allFoods()
        val diets = mapOf<String, (FoodItem) -> Boolean>(
            "vegan" to { it.isVegan }, "vegetarian" to { it.isVegetarian && !it.containsEgg }, "any" to { true })
        diets.forEach { (diet, fits) ->
            repeat(10) { seed ->
                val plan = MealPlanner.plan(foods, fits, 2200, seed)
                assertEquals("$diet has all meals", 5, plan.size)
                plan.flatMap { it.items }.forEach { assertTrue("$diet: ${it.food.name}", fits(it.food)) }
                val kcal = plan.sumOf { it.kcal }
                assertTrue("$diet seed $seed: $kcal", kcal in 2200 * 0.85..2200 * 1.15)
            }
        }
        assertTrue(MealPlanner.plan(foods, { true }, 2200, 1).any { it.type == MealType.LUNCH })
    }
}
