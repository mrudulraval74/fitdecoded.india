package com.fitdecoded.india

import com.fitdecoded.india.ai.NutritionLabelParser
import com.fitdecoded.india.backup.WorkoutImporter
import com.fitdecoded.india.data.db.CycleLog
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.NutritionTargets
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.domain.*
import org.junit.Assert.*
import org.junit.Test

class MarketGapV4Test {

    private fun testFoods(): List<FoodItem> =
        (FoodSeed.foods + FoodSeedExtra.foods).mapIndexed { idx, s ->
            Micronutrients.applySeedMicros(
                FoodItem(
                    id = idx + 1L,
                    name = s.name,
                    categoryId = null,
                    kcalPer100 = s.kcal,
                    proteinPer100 = s.protein,
                    carbsPer100 = s.carbs,
                    fatPer100 = s.fat,
                    fibrePer100 = s.fibre,
                    servingName = s.serving,
                    servingGrams = s.servingGrams,
                    isVegetarian = s.veg,
                    isVegan = s.vegan,
                    containsEgg = s.egg,
                    source = s.source,
                ),
            )
        }

    // ---------- Adaptive Macro Coaching + Calorie Cycling ----------
    @Test fun adaptiveCoachProposesBoundedDeficitNudge() {
        val targets = NutritionTargets(
            calories = 2400, caloriesMin = 2280, caloriesMax = 2520,
            proteinG = 160, carbsG = 260, fatG = 72, fibreG = 35, waterMl = 3000,
            maintenanceCalories = 2500,
        )
        // Observed maintenance is ~2200 kcal (losing slowly or stalling on 2400)
        val tdee = BodyTrends.Tdee(kcal = 2200, avgIntake = 2350, weeklyChangeKg = 0.20, loggedDays = 20, spanDays = 21)
        val ci = AdaptiveCoach.evaluate(
            goal = Goal.FAT_LOSS, gender = "male", currentWeightKg = 80.0,
            targets = targets, tdee = tdee, todayEpochDay = 20_100L, lastCheckInDay = 20_090L,
        )
        assertTrue(ci.canCheckIn)
        assertEquals(-250, ci.deltaKcal)
        assertEquals(2150, ci.suggestedCalories)
        assertEquals(160, ci.proteinG)
    }

    @Test fun adaptiveCoachWaitsWhenCheckedInRecently() {
        val targets = NutritionTargets(calories = 2200, caloriesMin = 2090, caloriesMax = 2310, proteinG = 150, carbsG = 230, fatG = 70, fibreG = 30, waterMl = 3000, maintenanceCalories = 2400)
        val tdee = BodyTrends.Tdee(kcal = 2000, avgIntake = 2100, weeklyChangeKg = 0.1, loggedDays = 18, spanDays = 20)
        val ci = AdaptiveCoach.evaluate(Goal.FAT_LOSS, "female", 65.0, targets, tdee, todayEpochDay = 20_100L, lastCheckInDay = 20_097L)
        assertFalse(ci.canCheckIn)
        assertEquals(3L, ci.daysSinceLast)
    }

    @Test fun calorieCyclingAndActiveBurnCreditMath() {
        assertEquals(2250, AdaptiveCoach.effectiveDailyCalories(2000, trainedToday = true, cyclingEnabled = true, cyclingBonusKcal = 250, activeKcal = null, activeCreditPct = 0))
        assertEquals(1900, AdaptiveCoach.effectiveDailyCalories(2000, trainedToday = false, cyclingEnabled = true, cyclingBonusKcal = 250, activeKcal = null, activeCreditPct = 0))
        assertEquals(2450, AdaptiveCoach.effectiveDailyCalories(2000, trainedToday = true, cyclingEnabled = true, cyclingBonusKcal = 250, activeKcal = 400.0, activeCreditPct = 50))
    }

    // ---------- Micronutrients ----------
    @Test fun micronutrientMissingRemainsNullAndNeverZero() {
        val unknownFood = MealItem(mealId = 1, foodId = null, name = "Unknown snack", grams = 100.0, servingLabel = "100 g", kcal = 200.0, protein = 5.0, carbs = 20.0, fat = 10.0, fibre = 2.0)
        val summary = Micronutrients.summarize(listOf(unknownFood), days = 1)
        assertTrue(summary.all { it.total == null })
    }

    @Test fun micronutrientBackfillPopulatesStaples() {
        val paneers = testFoods().filter { it.name.contains("Paneer", ignoreCase = true) }
        assertTrue(paneers.isNotEmpty())
        assertTrue(paneers.any { it.calciumMg != null && it.calciumMg!! > 100.0 })
    }

    // ---------- FSSAI / Nutrition Label OCR Parser ----------
    @Test fun parsesFssaiNutritionLabelWithKjAndSalt() {
        val ocr = """
            NUTRITION INFORMATION
            Serving size: 30 g
            Per 100g:
            Energy: 1800 kJ / 430 kcal
            Protein: 18.5 g
            Total Carbohydrate: 52.0 g
            Total Sugars: 6.4 g
            Dietary Fibre: 8.2 g
            Total Fat: 14.0 g
            Saturated Fat: 4.5 g
            Sodium: 420 mg
        """.trimIndent()
        val parsed = NutritionLabelParser.parse(ocr)
        assertFalse(parsed.perServing)
        assertEquals(30.0, parsed.servingGrams!!, 0.1)
        assertEquals(430.0, parsed.kcal!!, 0.1)
        assertEquals(18.5, parsed.protein!!, 0.1)
        assertEquals(52.0, parsed.carbs!!, 0.1)
        assertEquals(6.4, parsed.sugar!!, 0.1)
        assertEquals(8.2, parsed.fibre!!, 0.1)
        assertEquals(14.0, parsed.fat!!, 0.1)
        assertEquals(4.5, parsed.satFat!!, 0.1)
        assertEquals(420.0, parsed.sodiumMg!!, 0.1)
    }

    @Test fun parsesPerServingLabelWithKjOnlyAndSaltGrams() {
        val ocr = """
            Nutrition Facts per serving (40 g)
            Energy 627 kJ
            Proteins 6.0 g
            Salt 0.5 g
        """.trimIndent()
        val parsed = NutritionLabelParser.parse(ocr)
        assertTrue(parsed.perServing)
        assertEquals(150.0, parsed.kcal!!, 2.0)
        assertEquals(6.0, parsed.protein!!, 0.1)
        assertEquals(200.0, parsed.sodiumMg!!, 1.0)
    }

    // ---------- Natural-Language Meal Parser ----------
    @Test fun naturalLanguageParserMatchesIndianAndWeightedItems() {
        val foods = testFoods()
        val res = MealTextParser.parse("2 roti, 100g paneer, 3 eggs", foods)
        assertEquals(3, res.matched.size)
        assertTrue(res.unmatched.isEmpty())
        assertTrue(res.matched.any { it.food.name.contains("Paneer", ignoreCase = true) && kotlin.math.abs(it.grams - 100.0) < 1.0 })
    }

    // ---------- Meal Planner Preferences & Weekly Grocery ----------
    @Test fun allergyFilteringExcludesDairyAndGluten() {
        val foods = testFoods().associateBy { it.name.lowercase() }
        val strict = MealPlanner.plan(
            foods = foods,
            fits = { f -> f.isVegetarian && !f.containsEgg && MealPlanner.fitsPreferences(f, allergies = "dairy, gluten") },
            targetKcal = 1800,
            seed = 0,
            targetProteinG = 90,
        )
        val allNames = strict.flatMap { it.items }.map { it.food.name.lowercase() }
        assertTrue(allNames.none { "paneer" in it || "curd" in it || "milk" in it || "roti" in it || "bread" in it })
    }

    @Test fun weeklyPlanAggregatesGroceryList() {
        val foods = testFoods().associateBy { it.name.lowercase() }
        val week = MealPlanner.planWeek(foods, { f -> f.isVegetarian }, 2000, startSeed = 1)
        assertEquals(7, week.size)
        val grocery = MealPlanner.groceryList(week)
        assertTrue(grocery.isNotEmpty())
        assertTrue(grocery.all { it.grams > 0 })
    }

    @Test fun regionalAliasesHouseholdUnitsAndMicronutrientLabelsWork() {
        val foods = testFoods()
        val queries = MealTextParser.expandSearchQueries("suji")
        assertTrue(queries.contains("rava"))
        assertTrue(MealTextParser.expandSearchQueries("batata").contains("potato"))
        assertTrue(MealTextParser.expandSearchQueries("taak").contains("chaas"))

        val parsed = MealTextParser.parse("1 glass chaas, 2 tsp ghee, 100g batata", foods)
        assertEquals(3, parsed.matched.size)
        val ghee = parsed.matched.first { it.food.name.contains("ghee", true) }
        assertEquals(10.0, ghee.grams, 0.1) // 2 × 5g tsp

        assertEquals("Estimated", MealTextParser.nutritionTier("Open Food Facts (community data, verify with label)"))
        assertEquals("Custom", MealTextParser.nutritionTier("User"))
        assertEquals("Verified", MealTextParser.nutritionTier("IFCT 2017"))

        val dual = NutritionLabelParser.parse(
            """
            Nutrition Facts   Per Serve (30 g)   Per 100 g
            Energy 140 kcal 466 kcal
            Protein 6.0 g 20.0 g
            Calcium 120 mg
            Iron 3.2 mg
            Vitamin B12 1.5 mcg
            Vitamin D 200 IU
            """.trimIndent(),
        )
        assertTrue(dual.perServing)
        assertEquals(140.0, dual.kcal!!, 0.1)
        assertEquals(120.0, dual.calciumMg!!, 0.1)
        assertEquals(3.2, dual.ironMg!!, 0.1)
        assertEquals(1.5, dual.vitB12Mcg!!, 0.1)
        assertEquals(200.0, dual.vitDIu!!, 0.1)
    }

    // ---------- Training Math RPE, Set Types & Workout CSV Importer ----------
    @Test fun rpeAdjusted1RmAndSetTypeCycling() {
        val atRpe8 = TrainingMath.estimated1rmWithRpe(100.0, 5, 8.0)!!
        val raw5 = TrainingMath.estimated1rm(100.0, 5)!!
        assertTrue(atRpe8 > raw5) // 5 reps @ RPE 8 ≈ 7 rep capacity -> higher e1RM
        assertEquals(TrainingMath.SET_WARMUP, TrainingMath.nextSetType(TrainingMath.SET_NORMAL))
        assertEquals(TrainingMath.SET_DROPSET, TrainingMath.nextSetType(TrainingMath.SET_WARMUP))
        assertEquals(TrainingMath.SET_FAILURE, TrainingMath.nextSetType(TrainingMath.SET_DROPSET))
        assertEquals(TrainingMath.SET_NORMAL, TrainingMath.nextSetType(TrainingMath.SET_FAILURE))
    }

    @Test fun importsStrongAndHevyCsvWorkouts() {
        val strongCsv = """
            Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
            2026-03-01 07:30:00,"Push Day",55m,Barbell Bench Press,W,40,8,,,,"Warmup",
            2026-03-01 07:30:00,"Push Day",55m,Barbell Bench Press,1,80,6,,,,"Felt strong",8.5
            2026-03-01 07:30:00,"Push Day",55m,Barbell Bench Press,F,70,10,,,,,""
        """.trimIndent()
        val parsedStrong = WorkoutImporter.parseCsv(strongCsv)
        assertEquals(1, parsedStrong.size)
        assertEquals("Push Day", parsedStrong.first().name)
        assertEquals(3, parsedStrong.first().sets.size)
        assertEquals(TrainingMath.SET_WARMUP, parsedStrong.first().sets[0].setType)
        assertEquals(8.5, parsedStrong.first().sets[1].rpe!!, 0.01)
        assertEquals(TrainingMath.SET_FAILURE, parsedStrong.first().sets[2].setType)

        val hevyCsv = """
            title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe
            "Pull A",2026-03-02 08:00:00,2026-03-02 08:50:00,,Lat Pulldown,1,,0,normal,60,10,,,8
            "Pull A",2026-03-02 08:00:00,2026-03-02 08:50:00,,Barbell Row,1,,0,dropset,70,8,,,9
        """.trimIndent()
        val parsedHevy = WorkoutImporter.parseCsv(hevyCsv)
        assertEquals(1, parsedHevy.size)
        assertEquals(1, parsedHevy.first().sets[0].supersetGroup)
        assertEquals(TrainingMath.SET_DROPSET, parsedHevy.first().sets[1].setType)

        assertTrue(WorkoutImporter.needsUnitConfirmation(strongCsv))
        assertFalse(WorkoutImporter.needsUnitConfirmation(hevyCsv))

        val lbCsv = """
            Date,Workout Name,Exercise Name,Weight (lb),Reps,Distance (mi)
            2026-03-03 07:00:00,"Run & Lift",Running,,,2.0
            2026-03-03 07:00:00,"Run & Lift",Bench Press,100,8,
        """.trimIndent()
        assertFalse(WorkoutImporter.needsUnitConfirmation(lbCsv))
        val parsedLb = WorkoutImporter.parseCsv(lbCsv)
        assertEquals(1, parsedLb.size)
        assertEquals(3218.688, parsedLb.first().sets[0].distanceM!!, 1.0)
        assertEquals(45.359, parsedLb.first().sets[1].weightKg!!, 0.05)
    }

    // ---------- Readiness, Cycle, Biomarkers, Units ----------
    @Test fun readinessReflectsSleepHrvAndAcwr() {
        val empty = ReadinessEngine.compute()
        assertNull(empty.score)

        val fresh = ReadinessEngine.compute(
            sleepHours = 8.2, sleepQuality = 5,
            hrvToday = 72.0, hrvBaseline = 60.0,
            subjectiveOverall = 5, subjectiveSoreness = 1, subjectiveFatigue = 1,
            load7d = 10_000.0, load28d = 40_000.0,
        )
        assertTrue(fresh.score!! >= 80)
        assertEquals(1.0, fresh.acuteChronicRatio!!, 0.05)

        val fatigued = ReadinessEngine.compute(
            sleepHours = 4.5, sleepQuality = 1,
            restingHrToday = 72.0, restingHrBaseline = 56.0,
            subjectiveOverall = 2, subjectiveSoreness = 4, subjectiveFatigue = 5,
            load7d = 18_000.0, load28d = 40_000.0,
        )
        assertTrue(fatigued.score!! < 50)
    }

    @Test fun cycleTrackerDetectsPeriodStartsAndPhases() {
        val logs = listOf(
            CycleLog(epochDay = 20_000L, flow = "medium", isPeriodStart = true),
            CycleLog(epochDay = 20_028L, flow = "heavy", isPeriodStart = true),
        )
        val summary = CycleTracker.summarize(logs, today = 20_038L) // Day 11 of second cycle
        assertEquals(28, summary.avgCycleLength)
        assertEquals(11, summary.currentCycleDay)
        assertEquals(CycleTracker.Phase.FOLLICULAR, summary.phase)
        assertEquals(18L, summary.daysUntilNext)
    }

    @Test fun biomarkersClassifyBloodPressureAndUnitsConvertRoundTrip() {
        val bpSpec = Biomarkers.byKey("blood_pressure")!!
        assertEquals("In typical range", Biomarkers.status(bpSpec, 116.0, 74.0))
        assertEquals("High (stage 2 range)", Biomarkers.status(bpSpec, 145.0, 92.0))

        val backToKg = Units.displayToKg(Units.kgToDisplay(75.0, "imperial"), "imperial")
        assertEquals(75.0, backToKg, 0.01)
        assertEquals("5'9\"", Units.fmtHeight(175.26, "imperial"))
        assertEquals("175 cm", Units.fmtHeight(175.0, "metric"))
    }
}
