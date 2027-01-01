package com.fitdecoded.india.data.repo

import com.fitdecoded.india.domain.Biomarkers
import com.fitdecoded.india.util.exact
import androidx.room.withTransaction
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.domain.HabitType
import com.fitdecoded.india.domain.Hyrox
import com.fitdecoded.india.domain.NutritionMath
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.ReadinessEngine
import com.fitdecoded.india.domain.SupplementLink
import com.fitdecoded.india.data.seed.FoodSeedSupplements
import com.fitdecoded.india.ui.screens.fuel.SUPPLEMENTS_MEAL
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.WaterLimit
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.ImageStore
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

class ValidationException(message: String) : Exception(message)

/** A dose that looks like a double tap. [logAnyway] saves it when the user confirms it's a real extra dose. */
class RepeatDoseException(name: String, val logAnyway: suspend () -> Unit) : Exception("$name is already logged. Log another dose?")

/** Doses closer together than this are treated as a double tap. */
private const val REPEAT_DOSE_MS = 10 * 60_000L
private fun isRecentDose(at: Long) = kotlin.math.abs(System.currentTimeMillis() - at) < REPEAT_DOSE_MS

private fun require(cond: Boolean, msg: String) { if (!cond) throw ValidationException(msg) }

/** Single entry point for data access. All writes validate input; multi-table writes are transactional. */
class FitRepository(val db: AppDatabase, private val images: ImageStore) {
    val profileDao = db.profileDao(); val weightDao = db.weightDao(); val healthDao = db.healthDao(); val fastingDao = db.fastingDao(); val foodDao = db.foodDao(); val mealDao = db.mealDao()
    val recipeDao = db.recipeDao(); val savedMealDao = db.savedMealDao(); val groceryDao = db.groceryDao()
    val exerciseDao = db.exerciseDao(); val planDao = db.planDao(); val sessionDao = db.sessionDao()
    val bodyDao = db.bodyDao(); val lifestyleDao = db.lifestyleDao(); val supplementDao = db.supplementDao(); val habitDao = db.habitDao()
    val medicalDao = db.medicalDao()

    // ---------- Profile & goals ----------
    val profile: Flow<UserProfile?> = profileDao.observe()
    val goal: Flow<FitnessGoal?> = profileDao.observeGoal()
    /** Calculated water targets saved before they were rounded (e.g. 2653 ml) read as the nearest 50 ml. */
    val targets: Flow<NutritionTargets?> = profileDao.observeTargets().map { t ->
        if (t == null || t.isCustom || t.waterMl % 50 == 0) t else t.copy(waterMl = ((t.waterMl + 25) / 50) * 50)
    }

    fun validateProfile(p: UserProfile) {
        require(p.name.isNotBlank(), "Please enter your name")
        require(p.heightCm in 100.0..250.0, "Height must be between 100 and 250 cm")
        require(p.startWeightKg in 25.0..300.0, "Weight must be between 25 and 300 kg")
        require(p.targetWeightKg in 25.0..300.0, "Target weight must be between 25 and 300 kg")
        val age = Dates.age(p.dateOfBirthEpochDay)
        require(age in 18..100, "FitDecoded is for adults: age must be between 18 and 100 years")
        require(p.workoutDaysPerWeek in 0..7, "Workout days must be 0–7")
    }

    private fun goalRow(goals: Set<Goal>): FitnessGoal {
        if (goals.isEmpty()) throw ValidationException("Pick at least one goal")
        return FitnessGoal(primaryGoal = GoalMix.planGoal(goals).name, secondaryGoal = GoalMix.encode(goals), startEpochDay = Dates.today())
    }

    /**
     * Onboarding: saves profile, first goal, computed targets and the starting weight in one transaction.
     * No workout plan is created here: a plan exists only once the user makes or picks one.
     */
    suspend fun completeOnboarding(
        p: UserProfile,
        goals: Set<Goal>,
        createStarterChallenge: Boolean = true,
    ) = db.withTransaction {
        validateProfile(p)
        val row = goalRow(goals)
        profileDao.upsert(p)
        profileDao.setGoal(row)
        recalculateTargets(force = true)
        if (weightDao.latest() == null) {
            val now = System.currentTimeMillis()
            weightDao.insert(WeightEntry(weightKg = p.startWeightKg, epochDay = Dates.today(), timestamp = now, notes = "Starting weight"))
        }
        if (createStarterChallenge && habitDao.activeChallenges().isEmpty()) {
            habitDao.insertChallenge(
                Challenge(
                    name = "30-day consistency challenge",
                    durationDays = 30,
                    startEpochDay = Dates.today(),
                    habits = listOf(HabitType.WORKOUT, HabitType.NUTRITION_LOGGED, HabitType.WATER_TARGET).joinToString(",") { it.name },
                )
            )
        }
    }

    /** Saves the order of the cards on Today (FIT-185). It lives on the profile so it syncs and is backed up with it. */
    suspend fun setTodayLayout(raw: String) = profileDao.setTodayLayout(raw, System.currentTimeMillis())

    /** Saves the training experience and fitness level picked in Generate with AI, so they are asked only once. */
    suspend fun setTrainingLevel(experience: String, fitnessLevel: String) =
        profileDao.setTrainingLevel(experience, fitnessLevel, System.currentTimeMillis())

    suspend fun updateProfile(p: UserProfile) { validateProfile(p); profileDao.upsert(p.copy(updatedAt = System.currentTimeMillis())); recalculateTargets(force = false) }

    suspend fun changeGoal(goals: Set<Goal>) = db.withTransaction {
        profileDao.setGoal(goalRow(goals))
        recalculateTargets(force = false)
    }

    /** Recomputes targets from the latest weight. Custom (user-edited) targets are kept unless [force]. */
    suspend fun recalculateTargets(force: Boolean): BodyCalculator.Targets? {
        val p = profileDao.get() ?: return null
        val existing = profileDao.targets()
        if (existing?.isCustom == true && !force) return null
        val t = computeTargets(p)
        profileDao.upsertTargets(NutritionTargets(
            calories = t.calories, caloriesMin = t.caloriesMin, caloriesMax = t.caloriesMax, proteinG = t.proteinG,
            carbsG = t.carbsG, fatG = t.fatG, fibreG = t.fibreG, waterMl = t.waterMl, maintenanceCalories = t.maintenance,
        ))
        return t
    }

    suspend fun computeTargets(p: UserProfile): BodyCalculator.Targets {
        val w = weightDao.latest()?.weightKg ?: p.startWeightKg
        val g = Goal.of(profileDao.currentGoal()?.primaryGoal)
        return BodyCalculator.targets(w, p.heightCm, Dates.age(p.dateOfBirthEpochDay), p.gender, ActivityLevel.of(p.activityLevel), g,
            com.fitdecoded.india.domain.HealthScreening.load(this).intake)
    }

    suspend fun saveCustomTargets(t: NutritionTargets) {
        require(t.calories in 800..6000, "Calories must be between 800 and 6000")
        require(t.proteinG in 0..400 && t.carbsG in 0..800 && t.fatG in 0..300, "Macro targets look out of range")
        require(t.waterMl in 500..WaterLimit.DAILY_ML, "Water target must be 500–${WaterLimit.DAILY_ML} ml")
        profileDao.upsertTargets(t.copy(isCustom = true, updatedAt = System.currentTimeMillis()))
    }

    /** Applies a MacroFactor-style weekly adaptive check-in update. */
    suspend fun applyAdaptiveTargets(calories: Int, proteinG: Int, carbsG: Int, fatG: Int, estimatedTdee: Int) {
        val cur = profileDao.targets() ?: return
        profileDao.upsertTargets(cur.copy(
            calories = calories,
            caloriesMin = (calories * 0.95).toInt(),
            caloriesMax = (calories * 1.05).toInt(),
            proteinG = proteinG,
            carbsG = carbsG,
            fatG = fatG,
            maintenanceCalories = estimatedTdee,
            isCustom = false,
            updatedAt = System.currentTimeMillis(),
        ))
    }

    // ---------- Weight ----------
    sealed interface SaveResult { data class Saved(val id: Long) : SaveResult; data class PossibleDuplicate(val existing: WeightEntry) : SaveResult
        /** More than 10% away from the nearest weigh-in within a month: likely a typing mistake. */
        data class BigChange(val existing: WeightEntry) : SaveResult }

    /** Accidental double-submits (same value within 2 minutes) and big jumps are flagged; the user may confirm to save anyway ([allowDuplicate]). */
    suspend fun addWeight(e: WeightEntry, allowDuplicate: Boolean = false): SaveResult {
        require(e.weightKg in 25.0..300.0, "Weight must be between 25 and 300 kg")
        require(e.epochDay <= Dates.today(), "Weight cannot be recorded for a future date")
        if (!allowDuplicate) {
            weightDao.findNear(e.weightKg, e.timestamp, 120_000)?.let { return SaveResult.PossibleDuplicate(it) }
            bigChange(e)?.let { return SaveResult.BigChange(it) }
        }
        val id = weightDao.insert(e)
        recalculateTargets(force = false)
        return SaveResult.Saved(id)
    }
    /** The nearest other weigh-in within a month, when [e] is more than 10% away from it. */
    suspend fun bigChange(e: WeightEntry): WeightEntry? =
        weightDao.range(e.epochDay - 30, e.epochDay + 30).filter { it.id != e.id }.minByOrNull { kotlin.math.abs(it.timestamp - e.timestamp) }
            ?.takeIf { kotlin.math.abs(it.weightKg - e.weightKg) > it.weightKg * 0.1 }

    // Targets follow the latest weight, so editing or deleting a weigh-in recalculates them too (custom targets are kept).
    suspend fun updateWeight(e: WeightEntry) { require(e.weightKg in 25.0..300.0, "Weight must be between 25 and 300 kg"); weightDao.update(e); recalculateTargets(force = false) }
    suspend fun deleteWeight(e: WeightEntry) { weightDao.delete(e); images.delete(e.photoPath); recalculateTargets(force = false) }

    // ---------- Food & meals ----------
    suspend fun saveFood(f: FoodItem): Long {
        val cleanName = f.name.trim()
        require(cleanName.isNotBlank(), "Food name is required")
        require(f.kcalPer100 in 0.0..950.0, "Calories per 100 g must be 0–950")
        require(listOf(f.proteinPer100, f.carbsPer100, f.fatPer100, f.fibrePer100).all { it in 0.0..100.0 }, "Macros per 100 g must be 0–100 g")
        require(f.proteinPer100 + f.carbsPer100 + f.fatPer100 <= 105.0, "Protein + carbs + fat cannot exceed 100 g per 100 g")
        require(f.servingGrams > 0, "Serving size must be greater than 0")
        if (f.id == 0L && f.barcode.isNullOrBlank()) {
            val dup = foodDao.byName(cleanName)
            if (dup != null) throw ValidationException("Food \"$cleanName\" already exists. Edit it from Search instead.")
        }
        val clean = f.copy(name = cleanName)
        return if (clean.id == 0L) foodDao.insertFood(clean).also { require(it != -1L, "A food with this barcode already exists") } else { foodDao.updateFood(clean); clean.id }
    }

    /**
     * Brings a food from the bundled library (or an online result) into the user's foods so it can be logged,
     * favourited and edited. Returns the existing copy when the same barcode or name is already there.
     */
    suspend fun adoptFood(f: FoodItem): FoodItem {
        f.barcode?.takeIf { it.isNotBlank() }?.let { code -> foodDao.byBarcode(code)?.let { return it } }
        foodDao.byName(f.name.trim())?.let { return it }
        val id = foodDao.insertFood(f.copy(id = 0, name = f.name.trim()))
        return (if (id != -1L) foodDao.get(id) else null)
            ?: f.barcode?.let { foodDao.byBarcode(it) } ?: foodDao.byName(f.name.trim())
            ?: throw ValidationException("Couldn't add \"${f.name}\" to your foods")
    }

    fun itemFor(food: FoodItem, grams: Double, label: String, mealId: Long = 0): MealItem {
        val m = NutritionMath.forPortion(grams, food.kcalPer100, food.proteinPer100, food.carbsPer100, food.fatPer100, food.fibrePer100)
        val k = grams / 100.0
        return MealItem(
            mealId = mealId, foodId = food.id.takeIf { it != 0L }, name = food.name, grams = grams, servingLabel = label,
            kcal = m.kcal, protein = m.protein, carbs = m.carbs, fat = m.fat, fibre = m.fibre,
            isEstimate = com.fitdecoded.india.domain.MealTextParser.isEstimatedSource(food.source),
            sodiumMg = food.sodiumMg?.times(k), sugarG = food.sugarG?.times(k), satFatG = food.satFatG?.times(k),
            calciumMg = food.calciumMg?.times(k), ironMg = food.ironMg?.times(k),
            vitB12Mcg = food.vitB12Mcg?.times(k), vitDIu = food.vitDIu?.times(k),
        )
    }

    /** Adds items to the day's meal of the given type (creating it if needed) in one transaction. */
    suspend fun addToMeal(day: Long, type: String, customName: String, items: List<MealItem>, photoPath: String? = null, aiEstimated: Boolean = false): Long = db.withTransaction {
        require(items.isNotEmpty(), "Add at least one food")
        items.forEach { require(it.grams > 0 && it.kcal >= 0, "Each item needs a positive amount"); requireSaneAmount(it) }
        val existing = mealDao.find(day, type, customName)
        val mealId = existing?.id ?: mealDao.insertMeal(Meal(epochDay = day, mealType = type, customName = customName, photoPath = photoPath, isAiEstimated = aiEstimated))
        if (existing != null && (photoPath != null || aiEstimated)) mealDao.updateMeal(existing.copy(photoPath = photoPath ?: existing.photoPath, isAiEstimated = existing.isAiEstimated || aiEstimated))
        mealDao.insertItems(items.map { it.copy(id = 0, mealId = mealId) })
        val now = System.currentTimeMillis()
        items.mapNotNull { it.foodId }.forEach { foodDao.touch(it, now) }
        if (!linkingSupplement) tickSupplementDoses(day, type, customName, items)
        mealId
    }

    // ---------- Supplements logged as food <-> supplement doses (see SupplementLink) ----------
    /** True while one side of a supplement link is writing the other, so it doesn't bounce back. */
    @Volatile private var linkingSupplement = false

    private suspend fun isSupplementFood(type: String, customName: String, item: MealItem): Boolean {
        if (type == MealType.CUSTOM.name && customName.equals(SUPPLEMENTS_MEAL, ignoreCase = true)) return true
        val catId = item.foodId?.let { foodDao.get(it)?.categoryId } ?: return false
        return foodDao.categories().firstOrNull { it.id == catId }?.name == FoodSeedSupplements.CATEGORY
    }

    /** A supplement logged as food also ticks that supplement's dose in the tracker. */
    private suspend fun tickSupplementDoses(day: Long, type: String, customName: String, items: List<MealItem>) {
        val sups = supplementDao.active().ifEmpty { return }
        items.forEach { item ->
            if (!isSupplementFood(type, customName, item)) return@forEach
            val s = sups.firstOrNull { SupplementLink.matches(it.name, item.name) } ?: return@forEach
            supplementDao.insertIntake(SupplementIntake(supplementId = s.id, epochDay = day, amount = s.servingSize))
            onSupplementStock?.invoke(s.id)
        }
    }

    /** A dose taken in the tracker also goes into the diary's Supplements meal, so whey's calories and protein count. */
    private suspend fun addSupplementFood(i: SupplementIntake) {
        val s = supplementDao.get(i.supplementId) ?: return
        val food = foodDao.byName(s.name)
            ?: foodDao.allFoods().filter { SupplementLink.matches(s.name, it.name) }.minByOrNull { it.name.length }
            ?: return
        val g = SupplementLink.gramsFor(i.amount, s.servingUnit, food.servingGrams)
        if (g <= 0) return
        val f = g / 100.0
        val serving = if (s.servingUnit.equals("g", true) || s.servingUnit.equals("ml", true)) "${i.amount.exact()} ${s.servingUnit}"
            else "${i.amount.exact()} × ${food.servingName}"
        linkingSupplement = true
        try {
            addToMeal(i.epochDay, MealType.CUSTOM.name, SUPPLEMENTS_MEAL, listOf(MealItem(mealId = 0, foodId = food.id, name = s.name, grams = g,
                servingLabel = serving, kcal = food.kcalPer100 * f, protein = food.proteinPer100 * f, carbs = food.carbsPer100 * f,
                fat = food.fatPer100 * f, fibre = food.fibrePer100 * f)))
        } finally { linkingSupplement = false }
    }

    /** Removes the diary entry that [addSupplementFood] made for this dose, if it's still there. */
    private suspend fun removeSupplementFood(i: SupplementIntake) {
        val s = supplementDao.get(i.supplementId) ?: return
        val meal = mealDao.find(i.epochDay, MealType.CUSTOM.name, SUPPLEMENTS_MEAL) ?: return
        val item = mealDao.items(meal.id).filter { SupplementLink.matches(s.name, it.name) }.maxByOrNull { it.id } ?: return
        mealDao.deleteItem(item); mealDao.deleteIfEmpty(item.mealId)
    }

    /** Removing a supplement food from the diary also un-ticks that day's latest matching dose. */
    private suspend fun untickSupplementDose(day: Long, item: MealItem) {
        val sups = supplementDao.active().ifEmpty { return }
        val s = sups.firstOrNull { SupplementLink.matches(it.name, item.name) } ?: return
        val dose = supplementDao.intakeRange(day, day).filter { it.supplementId == s.id }.maxByOrNull { it.timestamp } ?: return
        supplementDao.deleteIntake(dose)
    }

    /** Log calories/macros directly (restaurant meal, packaged food with a label) without creating a food. */
    suspend fun quickAdd(day: Long, type: String, customName: String, name: String, kcal: Double?, protein: Double, carbs: Double, fat: Double): Long {
        require(listOf(protein, carbs, fat).all { it in 0.0..500.0 }, "Macros must be 0–500 g")
        val k = kcal ?: (protein * 4 + carbs * 4 + fat * 9)
        require(k in 1.0..5000.0, "Enter calories (1–5000) or some macros")
        return addToMeal(day, type, customName, listOf(MealItem(mealId = 0, foodId = null, name = name.trim().ifBlank { "Quick add" }, grams = 100.0,
            servingLabel = "Quick add", kcal = k, protein = protein, carbs = carbs, fat = fat, fibre = 0.0)))
    }

    /** Copies one meal (same type/name) from [fromDay] into [toDay]. Returns the number of items copied. */
    suspend fun copyMeal(fromDay: Long, toDay: Long, type: String, customName: String): Int {
        val src = mealDao.find(fromDay, type, customName) ?: return 0
        val items = mealDao.items(src.id)
        if (items.isEmpty()) return 0
        addToMeal(toDay, type, customName, items)
        return items.size
    }

    /** Copies every logged meal from [fromDay] into [toDay]. Returns total items copied. */
    suspend fun copyDay(fromDay: Long, toDay: Long): Int = db.withTransaction {
        require(fromDay != toDay, "Pick a different date to copy from")
        val srcMeals = mealDao.mealsInRange(fromDay, fromDay)
        var total = 0
        for (m in srcMeals) {
            val items = mealDao.items(m.id)
            if (items.isNotEmpty()) { addToMeal(toDay, m.mealType, m.customName, items); total += items.size }
        }
        total
    }

    /** Saves a reusable meal combo from logged items. */
    suspend fun saveMealCombo(name: String, mealType: String, items: List<MealItem>): Long {
        require(name.isNotBlank(), "Combo name is required")
        require(items.isNotEmpty(), "Add at least one item")
        return savedMealDao.save(
            SavedMeal(name = name.trim(), mealType = mealType),
            items.map {
                SavedMealItem(
                    savedMealId = 0, foodId = it.foodId, name = it.name, grams = it.grams, servingLabel = it.servingLabel,
                    kcal = it.kcal, protein = it.protein, carbs = it.carbs, fat = it.fat, fibre = it.fibre,
                    sodiumMg = it.sodiumMg, sugarG = it.sugarG, satFatG = it.satFatG,
                    calciumMg = it.calciumMg, ironMg = it.ironMg, vitB12Mcg = it.vitB12Mcg, vitDIu = it.vitDIu,
                )
            },
        )
    }

    /** Logs a saved meal combo into [day]/[mealType]. */
    suspend fun logSavedMeal(savedMealId: Long, day: Long, mealType: String, customName: String = ""): Long {
        val items = savedMealDao.items(savedMealId)
        require(items.isNotEmpty(), "Saved meal has no items")
        return addToMeal(day, mealType, customName, items.map {
            MealItem(
                mealId = 0, foodId = it.foodId, name = it.name, grams = it.grams, servingLabel = it.servingLabel,
                kcal = it.kcal, protein = it.protein, carbs = it.carbs, fat = it.fat, fibre = it.fibre,
                sodiumMg = it.sodiumMg, sugarG = it.sugarG, satFatG = it.satFatG,
                calciumMg = it.calciumMg, ironMg = it.ironMg, vitB12Mcg = it.vitB12Mcg, vitDIu = it.vitDIu,
            )
        })
    }

    /** Adds items to the grocery list, merging quantities of unchecked items with matching names. */
    suspend fun addGroceryItems(entries: List<Pair<String, Double>>, category: String = "Meal plan", source: String = "meal_plan") = db.withTransaction {
        val existing = groceryDao.all().filter { !it.checked }.associateBy { it.name.lowercase() }
        for ((name, grams) in entries) {
            if (name.isBlank() || grams <= 0) continue
            val cur = existing[name.trim().lowercase()]
            if (cur != null) groceryDao.update(cur.copy(grams = cur.grams + grams))
            else groceryDao.insert(GroceryItem(name = name.trim(), grams = grams, category = category, source = source))
        }
    }

    suspend fun updateMealItem(i: MealItem) { require(i.grams > 0, "Amount must be greater than 0"); requireSaneAmount(i); mealDao.updateItem(i) }

    /** Largest amount of one food in one entry; more is a typing mistake that would spoil the day's totals. */
    private fun requireSaneAmount(i: MealItem) {
        require(i.grams <= 5000.0, "${i.name}: the amount must be 5,000 g or less")
        require(i.kcal in 0.0..5000.0, "${i.name}: one item can have up to 5,000 kcal")
        if (i.foodId == null) require(listOf(i.protein, i.carbs, i.fat).all { it in 0.0..500.0 }, "Macros must be 0–500 g")
    }
    suspend fun deleteMealItem(i: MealItem) = db.withTransaction {
        val meal = mealDao.meal(i.mealId)
        mealDao.deleteItem(i); mealDao.deleteIfEmpty(i.mealId)
        if (meal != null && isSupplementFood(meal.mealType, meal.customName, i)) untickSupplementDose(meal.epochDay, i)
    }
    suspend fun deleteMeal(m: Meal) { mealDao.deleteMeal(m); images.delete(m.photoPath) }

    suspend fun saveRecipe(r: Recipe, ingredients: List<RecipeIngredient>): Long {
        require(r.name.isNotBlank(), "Recipe name is required")
        require(r.servings > 0, "Servings must be greater than 0")
        require(ingredients.isNotEmpty(), "Add at least one ingredient")
        require(ingredients.all { it.grams > 0 }, "Ingredient amounts must be greater than 0")
        return recipeDao.save(r, ingredients)
    }

    fun recipeTotals(ingredients: List<RecipeIngredient>, servings: Double) = NutritionMath.recipe(
        ingredients.map { it.grams to NutritionMath.forPortion(it.grams, it.kcalPer100, it.proteinPer100, it.carbsPer100, it.fatPer100, it.fibrePer100) },
        servings,
    )

    /** Logs [servings] of a recipe as one meal item using per-serving nutrition (preserving ingredient micronutrients). */
    suspend fun logRecipe(recipe: Recipe, servings: Double, day: Long, mealType: String, customName: String = ""): Long {
        require(servings > 0, "Servings must be greater than 0")
        val ing = recipeDao.ingredients(recipe.id)
        val t = recipeTotals(ing, recipe.servings)
        val scalePerServing = servings / recipe.servings.coerceAtLeast(0.1)
        val foods = ing.mapNotNull { it.foodId }.distinct().associateWith { foodDao.get(it) }
        fun sumMicro(pick: (FoodItem) -> Double?): Double? {
            var any = false; var sum = 0.0
            ing.forEach { i ->
                val f = i.foodId?.let { foods[it] } ?: return@forEach
                val v = pick(f) ?: return@forEach
                any = true; sum += v * (i.grams / 100.0) * scalePerServing
            }
            return if (any) sum else null
        }
        val anyEstimate = foods.values.filterNotNull().any { com.fitdecoded.india.domain.MealTextParser.isEstimatedSource(it.source) }
        val item = MealItem(
            mealId = 0, foodId = null, name = recipe.name, grams = t.gramsPerServing * servings,
            servingLabel = "${servings.trimmed()} serving(s)", kcal = t.perServing.kcal * servings, protein = t.perServing.protein * servings,
            carbs = t.perServing.carbs * servings, fat = t.perServing.fat * servings, fibre = t.perServing.fibre * servings,
            isEstimate = anyEstimate,
            sodiumMg = sumMicro { it.sodiumMg }, sugarG = sumMicro { it.sugarG }, satFatG = sumMicro { it.satFatG },
            calciumMg = sumMicro { it.calciumMg }, ironMg = sumMicro { it.ironMg },
            vitB12Mcg = sumMicro { it.vitB12Mcg }, vitDIu = sumMicro { it.vitDIu },
        )
        return addToMeal(day, mealType, customName, listOf(item))
    }

    // ---------- Workouts ----------
    /** Fills an empty open workout with a plan day's exercises (for a workout started as "Your exercises"). */
    suspend fun loadPlanDay(sid: Long, planDayId: Long) = db.withTransaction {
        if (sessionDao.exercises(sid).isNotEmpty()) throw ValidationException("This workout already has exercises")
        val day = planDao.days(planDao.active()?.id ?: -1).firstOrNull { it.id == planDayId } ?: throw ValidationException("That plan day is gone")
        sessionDao.open()?.takeIf { it.id == sid }?.let { sessionDao.update(it.copy(name = day.name, planDayId = day.id)) }
        planDao.dayExercises(planDayId).forEachIndexed { i, pe ->
            val weId = sessionDao.insertExercise(WorkoutExercise(sessionId = sid, exerciseId = pe.exerciseId, orderIndex = i, restSeconds = pe.restSeconds))
            prefillSets(weId, pe.exerciseId, pe.sets)
        }
    }

    suspend fun startSession(name: String, planDayId: Long?): Long = db.withTransaction {
        sessionDao.open()?.let { throw ValidationException("Finish or discard your current workout first") }
        val now = System.currentTimeMillis()
        val sid = sessionDao.insert(WorkoutSession(name = name.ifBlank { "Workout" }, planDayId = planDayId, epochDay = Dates.today(), startedAt = now, lastResumedAt = now))
        if (planDayId != null) {
            planDao.dayExercises(planDayId).forEachIndexed { i, pe ->
                val weId = sessionDao.insertExercise(WorkoutExercise(sessionId = sid, exerciseId = pe.exerciseId, orderIndex = i, restSeconds = pe.restSeconds))
                prefillSets(weId, pe.exerciseId, pe.sets)
            }
        }
        sid
    }

    /** Pre-fills planned sets with the previous session's numbers so the user sees what to beat. */
    private suspend fun prefillSets(weId: Long, exerciseId: Long, count: Int) {
        val last = lastSessionSets(exerciseId)
        sessionDao.insertSets((0 until count.coerceAtLeast(1)).map { i ->
            val prev = last.getOrNull(i) ?: last.lastOrNull()
            WorkoutSet(workoutExerciseId = weId, setIndex = i, weightKg = prev?.weightKg, reps = prev?.reps, durationSec = prev?.durationSec, distanceM = prev?.distanceM)
        })
    }

    suspend fun lastSessionSets(exerciseId: Long): List<SetRow> {
        val hist = sessionDao.exerciseHistory(exerciseId).filter { !it.isWarmup }
        val lastSid = hist.lastOrNull()?.sessionId ?: return emptyList()
        return hist.filter { it.sessionId == lastSid }
    }

    suspend fun addExerciseToSession(sid: Long, exerciseId: Long) = db.withTransaction {
        val ex = exerciseDao.get(exerciseId) ?: throw ValidationException("Exercise not found")
        val current = sessionDao.exercises(sid)
        val stretchesNow = current.count { w -> exerciseDao.get(w.exerciseId)?.let(com.fitdecoded.india.domain.Stretches::isYogaOrStretch) == true }
        com.fitdecoded.india.domain.ExerciseLimits.problem(current.map { it.exerciseId }, exerciseId, ex.name, "workout",
            com.fitdecoded.india.domain.Stretches.isYogaOrStretch(ex), stretchesNow)?.let { throw ValidationException(it) }
        val order = current.size
        val weId = sessionDao.insertExercise(WorkoutExercise(sessionId = sid, exerciseId = exerciseId, orderIndex = order, restSeconds = ex.restSeconds))
        prefillSets(weId, exerciseId, ex.defaultSets)
    }

    /** Adds an exercise or stretch to a plan day by hand: never twice, and at most [com.fitdecoded.india.domain.ExerciseLimits.MAX_ITEMS]. */
    suspend fun addExerciseToPlanDay(dayId: Long, exerciseId: Long) = db.withTransaction {
        val ex = exerciseDao.get(exerciseId) ?: throw ValidationException("Exercise not found")
        val current = planDao.dayExercises(dayId)
        val stretchesNow = current.count { p -> exerciseDao.get(p.exerciseId)?.let(com.fitdecoded.india.domain.Stretches::isYogaOrStretch) == true }
        com.fitdecoded.india.domain.ExerciseLimits.problem(current.map { it.exerciseId }, exerciseId, ex.name, "day",
            com.fitdecoded.india.domain.Stretches.isYogaOrStretch(ex), stretchesNow)?.let { throw ValidationException(it) }
        planDao.insertDayExercise(com.fitdecoded.india.data.db.PlanDayExercise(
            planDayId = dayId, exerciseId = ex.id, orderIndex = current.size,
            sets = ex.defaultSets.coerceAtLeast(1), repMin = ex.repRangeMin.coerceAtLeast(1),
            repMax = ex.repRangeMax.coerceAtLeast(ex.repRangeMin.coerceAtLeast(1)), restSeconds = ex.restSeconds.coerceAtLeast(0),
        ))
    }

    suspend fun moveExercise(sid: Long, weId: Long, delta: Int) = db.withTransaction {
        val list = sessionDao.exercises(sid).toMutableList()
        val i = list.indexOfFirst { it.id == weId }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        java.util.Collections.swap(list, i, j)
        sessionDao.updateExercises(list.mapIndexed { idx, e -> e.copy(orderIndex = idx) })
    }

    /** Swaps an exercise mid-session while keeping set slots (uncompleted sets are pre-filled from the new exercise's history). */
    suspend fun swapSessionExercise(we: WorkoutExercise, newExerciseId: Long) = db.withTransaction {
        val newEx = exerciseDao.get(newExerciseId) ?: throw ValidationException("Exercise not found")
        sessionDao.updateExercise(we.copy(exerciseId = newExerciseId, restSeconds = newEx.restSeconds))
        val last = lastSessionSets(newExerciseId)
        val currentSets = sessionDao.sets(we.id)
        currentSets.forEachIndexed { idx, set ->
            if (!set.completed) {
                val prev = last.getOrNull(idx) ?: last.lastOrNull()
                sessionDao.updateSet(set.copy(weightKg = prev?.weightKg, reps = prev?.reps, durationSec = prev?.durationSec, distanceM = prev?.distanceM))
            }
        }
    }

    /** Links or unlinks an exercise with the next exercise in the session as a superset group. */
    suspend fun toggleSupersetWithNext(sid: Long, weId: Long) = db.withTransaction {
        val list = sessionDao.exercises(sid)
        val idx = list.indexOfFirst { it.id == weId }
        if (idx < 0 || idx >= list.lastIndex) return@withTransaction
        val a = list[idx]; val b = list[idx + 1]
        if (a.supersetGroup != null && a.supersetGroup == b.supersetGroup) {
            val g = a.supersetGroup
            sessionDao.updateExercise(b.copy(supersetGroup = null))
            if (list.count { it.supersetGroup == g && it.id != b.id } <= 1) sessionDao.updateExercise(a.copy(supersetGroup = null))
        } else {
            val g = a.supersetGroup ?: b.supersetGroup ?: ((list.mapNotNull { it.supersetGroup }.maxOrNull() ?: 0) + 1)
            sessionDao.updateExercise(a.copy(supersetGroup = g))
            sessionDao.updateExercise(b.copy(supersetGroup = g))
        }
    }

    suspend fun addSet(weId: Long) {
        val sets = sessionDao.sets(weId)
        if (sets.size >= com.fitdecoded.india.domain.ExerciseLimits.MAX_SETS)
            throw ValidationException("An exercise can have up to ${com.fitdecoded.india.domain.ExerciseLimits.MAX_SETS} sets")
        val prev = sets.lastOrNull()
        sessionDao.insertSet(WorkoutSet(workoutExerciseId = weId, setIndex = sets.size, weightKg = prev?.weightKg, reps = prev?.reps, durationSec = prev?.durationSec, distanceM = prev?.distanceM))
    }

    /** Limits for one set, the same during a workout and when a finished one is edited. */
    private fun requireValidSet(s: WorkoutSet) {
        s.weightKg?.let { require(it in 0.0..1000.0, "Weight must be 0–1000 kg") }
        s.reps?.let { require(it in 0..1000, "Reps must be 0–1000") }
        s.durationSec?.let { require(it in 0..86_400, "Duration looks out of range") }
        s.distanceM?.let { require(it in 0.0..500_000.0, "Distance looks out of range") }
    }

    suspend fun updateSet(s: WorkoutSet) {
        requireValidSet(s)
        sessionDao.updateSet(s)
    }

    /**
     * Changes one set from its latest saved values, in one transaction, so typing a weight and ticking the set at
     * the same moment can't undo each other. Nothing is written when [change] changes nothing.
     */
    suspend fun editSet(id: Long, change: (WorkoutSet) -> WorkoutSet) = db.withTransaction {
        val saved = sessionDao.set(id) ?: return@withTransaction
        val updated = change(saved)
        if (updated != saved) updateSet(updated)
    }

    suspend fun pauseSession(s: WorkoutSession) {
        if (s.status != "in_progress") return
        val now = System.currentTimeMillis()
        sessionDao.update(s.copy(status = "paused", accumulatedActiveMs = s.accumulatedActiveMs + (now - (s.lastResumedAt ?: now)), lastResumedAt = null))
    }

    suspend fun resumeSession(s: WorkoutSession) {
        if (s.status != "paused") return
        sessionDao.update(s.copy(status = "in_progress", lastResumedAt = System.currentTimeMillis()))
    }

    fun activeMs(s: WorkoutSession, now: Long = System.currentTimeMillis()): Long =
        s.accumulatedActiveMs + if (s.status == "in_progress") now - (s.lastResumedAt ?: now) else 0

    /** Completes a session: drops empty or unlogged sets, stamps duration, and recomputes PRs for affected exercises. Returns new PR count. */
    suspend fun finishSession(sid: Long, notes: String, effort: Int?, name: String? = null): Int = db.withTransaction {
        val s = sessionDao.get(sid) ?: throw ValidationException("Session not found")
        val exercises = sessionDao.exercises(sid)
        var anyCompleted = false
        for (we in exercises) {
            val sets = sessionDao.sets(we.id)
            val validDone = sets.filter { it.completed && hasRecordedSetData(it) }
            sets.filter { it !in validDone }.forEach { sessionDao.deleteSet(it) }
            if (validDone.isEmpty()) sessionDao.deleteExercise(we) else anyCompleted = true
        }
        if (!anyCompleted) throw ValidationException("Complete at least one set before finishing (or discard the workout)")
        val now = System.currentTimeMillis()
        val chosen = name?.trim()?.takeIf { it.isNotBlank() } ?: s.name
        val finalName = if (com.fitdecoded.india.domain.WorkoutNaming.isGeneric(chosen)) {
            val muscles = sessionDao.exercises(sid).mapNotNull { exerciseDao.get(it.exerciseId)?.primaryMuscle }
            com.fitdecoded.india.domain.WorkoutNaming.suggest(muscles)
        } else chosen
        sessionDao.update(s.copy(name = finalName, status = "completed", endedAt = now, accumulatedActiveMs = activeMs(s, now), lastResumedAt = null, notes = notes, perceivedEffort = effort))
        var newPrs = 0
        for (exId in exercises.map { it.exerciseId }.distinct()) {
            val before = sessionDao.records(exId).associateBy { it.recordType }
            val after = TrainingMath.personalRecords(exId, sessionDao.exerciseHistory(exId))
            // Only beating an earlier best counts: the first time an exercise is done sets the starting point, so one
            // set no longer announces "4 new personal records".
            newPrs += after.count { r -> before[r.recordType]?.let { old -> r.sessionId == sid && com.fitdecoded.india.domain.Hyrox.isImprovement(r.recordType, old.value, r.value) } == true }
            sessionDao.replaceRecords(exId, after)
        }
        newPrs
    }

    suspend fun discardSession(sid: Long) { sessionDao.get(sid)?.let { sessionDao.delete(it) } }

    // ---------- HYROX race simulation ----------
    /** Adds the HYROX run and station exercises if they are missing; returns their ids by name. */
    private suspend fun ensureHyroxExercises(): Map<String, Long> =
        Hyrox.exercises().associate { e -> e.name to (exerciseDao.byName(e.name)?.id ?: exerciseDao.insert(e)) }

    /** Starts the race clock: one exercise row per segment, each with one set holding the segment's target. */
    suspend fun startHyroxSession(): Long = db.withTransaction {
        sessionDao.open()?.let { throw ValidationException("Finish or discard your current workout first") }
        val ids = ensureHyroxExercises()
        val now = System.currentTimeMillis()
        val sid = sessionDao.insert(WorkoutSession(name = Hyrox.SESSION_NAME, epochDay = Dates.today(), startedAt = now, lastResumedAt = now))
        Hyrox.SEGMENTS.forEachIndexed { i, st ->
            val exId = ids[st.exerciseName] ?: throw ValidationException("HYROX exercises are missing")
            val weId = sessionDao.insertExercise(WorkoutExercise(sessionId = sid, exerciseId = exId, orderIndex = i, restSeconds = 0))
            sessionDao.insertSet(WorkoutSet(workoutExerciseId = weId, setIndex = 0, distanceM = st.distanceM, reps = st.reps))
        }
        sid
    }

    /** The race's segment sets in order (one per segment). */
    suspend fun hyroxSegmentSets(sid: Long): List<WorkoutSet> =
        sessionDao.exercises(sid).mapNotNull { sessionDao.sets(it.id).firstOrNull() }

    /** Ends the current segment: its split is the race time so far minus the splits already logged. */
    suspend fun hyroxLap(sid: Long) = db.withTransaction {
        val s = sessionDao.get(sid) ?: throw ValidationException("Race not found")
        if (s.status != "in_progress") throw ValidationException("Resume the race first")
        val sets = hyroxSegmentSets(sid)
        val next = sets.firstOrNull { !it.completed } ?: return@withTransaction
        val logged = sets.filter { it.completed }.sumOf { it.durationSec ?: 0 }
        val now = System.currentTimeMillis()
        val split = Hyrox.splitSeconds((activeMs(s, now) / 1000).toInt(), logged)
        sessionDao.updateSet(next.copy(durationSec = split, completed = true, completedAt = now))
    }

    /** Re-opens the last finished segment; its time flows back into the running segment. */
    suspend fun hyroxUndoLap(sid: Long) = db.withTransaction {
        val last = hyroxSegmentSets(sid).lastOrNull { it.completed } ?: return@withTransaction
        sessionDao.updateSet(last.copy(durationSec = null, completed = false, completedAt = null))
    }

    /** Corrects one logged split by hand. */
    suspend fun hyroxSetSplit(set: WorkoutSet, seconds: Int) {
        if (seconds !in 1..86_400) throw ValidationException("Enter a time like 4:05")
        sessionDao.updateSet(set.copy(durationSec = seconds, completed = true, completedAt = set.completedAt ?: System.currentTimeMillis()))
    }

    /** Past HYROX races, newest first. */
    suspend fun hyroxRaces(): List<Hyrox.Race> =
        sessionDao.observeCompleted().first().filter { Hyrox.isHyroxSession(it.name) }
            .map { Hyrox.race(it.id, it.startedAt, sessionDao.sessionSets(it.id)) }

    /** Deleting a completed workout recomputes PRs from the remaining history so records stay truthful. */
    suspend fun deleteCompletedSession(sid: Long) = db.withTransaction {
        val exIds = sessionDao.exercises(sid).map { it.exerciseId }.distinct()
        sessionDao.get(sid)?.let { sessionDao.delete(it) }
        exIds.forEach { sessionDao.replaceRecords(it, TrainingMath.personalRecords(it, sessionDao.exerciseHistory(it))) }
    }

    private suspend fun refreshRecords(exerciseId: Long) =
        sessionDao.replaceRecords(exerciseId, TrainingMath.personalRecords(exerciseId, sessionDao.exerciseHistory(exerciseId)))

    /** Edits one set of a finished workout and recalculates that exercise's personal records. */
    suspend fun updateCompletedSet(we: WorkoutExercise, set: WorkoutSet) = db.withTransaction {
        requireValidSet(set)
        sessionDao.updateSet(set.copy(completed = true, completedAt = set.completedAt ?: System.currentTimeMillis()))
        refreshRecords(we.exerciseId)
    }

    /** Adds a set to an exercise of a finished workout, copying the last set's values as a starting point. */
    suspend fun addCompletedSet(we: WorkoutExercise) = db.withTransaction {
        val existing = sessionDao.sets(we.id)
        val last = existing.lastOrNull()
        sessionDao.insertSets(listOf(WorkoutSet(
            workoutExerciseId = we.id, setIndex = (existing.maxOfOrNull { it.setIndex } ?: -1) + 1,
            weightKg = last?.weightKg, reps = last?.reps, durationSec = last?.durationSec, distanceM = last?.distanceM,
            completed = true, completedAt = System.currentTimeMillis(),
        )))
        refreshRecords(we.exerciseId)
    }

    /** Deletes one set of a finished workout. Removing the last set removes the exercise from the workout. */
    suspend fun deleteCompletedSet(we: WorkoutExercise, set: WorkoutSet) = db.withTransaction {
        sessionDao.deleteSet(set)
        if (sessionDao.sets(we.id).isEmpty()) sessionDao.deleteExercise(we)
        refreshRecords(we.exerciseId)
    }

    /** Removes an exercise (and its sets) from a finished workout. */
    suspend fun deleteCompletedExercise(we: WorkoutExercise) = db.withTransaction {
        sessionDao.deleteExercise(we)
        refreshRecords(we.exerciseId)
    }

    suspend fun saveExercise(e: Exercise): Long {
        val clean = e.copy(
            name = e.name.trim(),
            description = e.description.trim(),
            equipment = e.equipment.trim().ifBlank { "Bodyweight" },
            instructions = e.instructions.trim(),
            safetyTips = e.safetyTips.trim(),
        )
        require(clean.name.isNotBlank(), "Exercise name is required")
        require(clean.repRangeMin in 1..clean.repRangeMax.coerceAtLeast(1), "Rep range minimum must be ≤ maximum")
        require(clean.defaultSets in 1..20, "Sets must be 1–20")
        if (clean.trackingType in setOf("duration", "distance_duration")) require(clean.repRangeMax <= 14_400, "Time must be 14,400 or less")
        else require(clean.repRangeMax <= 1000, "Reps must be 1,000 or less")
        require(clean.restSeconds in 0..900, "Rest must be 0–900 seconds (15 minutes)")
        return if (clean.id == 0L) {
            if (exerciseDao.byName(clean.name) != null) throw ValidationException("An exercise with this name already exists")
            exerciseDao.insert(clean).also { require(it != -1L, "An exercise with this name already exists") }
        } else {
            exerciseDao.update(clean)
            clean.id
        }
    }

    suspend fun deleteExercise(e: Exercise) {
        require(e.isCustom, "Built-in exercises can't be deleted")
        require(exerciseDao.usageCount(e.id) == 0, "This exercise is used in your workout history, so it can't be deleted")
        exerciseDao.delete(e)
    }

    // ---------- Body ----------
    suspend fun saveMeasurement(m: BodyMeasurement) {
        val values = listOf(m.chest, m.waist, m.abdomen, m.shoulders, m.leftArm, m.rightArm, m.leftForearm, m.rightForearm, m.leftThigh, m.rightThigh, m.leftCalf, m.rightCalf)
        require(values.any { it != null }, "Enter at least one measurement")
        require(values.filterNotNull().all { it in 5.0..250.0 }, "Measurements must be between 5 and 250 cm")
        if (m.id == 0L) bodyDao.insertMeasurement(m) else bodyDao.updateMeasurement(m)
        habitDao.upsertLog(HabitLog(epochDay = m.epochDay, habit = "MEASUREMENT", done = true))
    }

    suspend fun deletePhoto(p: ProgressPhoto) { bodyDao.deletePhoto(p); images.delete(p.filePath) }

    // ---------- Lifestyle ----------
    /** Logs [ml] of water and returns the entry's id. Refuses it, in the user's [units], when the day would pass [WaterLimit.DAILY_ML]. */
    suspend fun addWater(ml: Int, day: Long = Dates.today(), units: String? = null): Long {
        require(ml in 1..5000, "Amount must be 1–5000 ml")
        // One transaction, so quick taps can't all read the old total and slip past the limit together.
        return db.withTransaction {
            WaterLimit.refusal(lifestyleDao.waterTotal(day), ml, units)?.let { throw ValidationException(it) }
            lifestyleDao.insertWater(WaterEntry(epochDay = day, amountMl = ml))
        }
    }

    suspend fun saveSleep(s: SleepEntry) {
        require(s.sleepEnd > s.sleepStart, "Wake-up time must be after sleep time")
        require(s.sleepEnd - s.sleepStart <= 20 * 3_600_000L, "Sleep longer than 20 hours looks like an error")
        require(s.quality in 1..5, "Quality must be 1–5")
        require(s.sleepEnd <= System.currentTimeMillis() + 60_000L, "That wake-up time hasn't happened yet")
        val sameDay = lifestyleDao.sleepRange(s.epochDay, s.epochDay)
        if (s.id == 0L) {
            val existing = sameDay.firstOrNull()
            if (existing != null) lifestyleDao.updateSleep(s.copy(id = existing.id))
            else lifestyleDao.insertSleep(s)
        } else {
            // Only a move to another day is refused, so days that already have two entries can still be corrected.
            require(sameDay.isEmpty() || sameDay.any { it.id == s.id }, "Sleep is already logged for that day. Edit or delete that entry instead")
            lifestyleDao.updateSleep(s)
        }
    }

    suspend fun saveRecovery(r: RecoveryEntry) {
        require(listOf(r.soreness, r.fatigue, r.energy, r.motivation, r.overall).all { it in 1..5 }, "Ratings must be 1–5")
        // One check-in a day: saving again updates it.
        val today = lifestyleDao.recoveryRange(r.epochDay, r.epochDay).maxByOrNull { it.timestamp }
        if (r.id == 0L && today != null) lifestyleDao.updateRecovery(r.copy(id = today.id)) else lifestyleDao.insertRecovery(r)
    }

    suspend fun saveActivity(a: ActivityEntry) {
        require(a.steps != null || a.durationMin != null || a.distanceKm != null, "Enter steps, duration or distance")
        a.steps?.let { require(it in 0..150_000, "Steps must be 0–150,000") }
        a.durationMin?.let { require(it in 0..1440, "Duration must be 0–1440 minutes") }
        a.distanceKm?.let { require(it in 0.0..500.0, "Distance must be 0–500 km") }
        a.activeKcal?.let { require(it in 0.0..10_000.0, "Active calories must be 0–10,000") }
        val logged = lifestyleDao.activityRange(a.epochDay, a.epochDay).filter { it.source == "manual" }
        require(a.steps == null || logged.sumOf { it.steps ?: 0 } + a.steps <= 150_000, "That would pass 150,000 steps for the day")
        require(a.durationMin == null || logged.sumOf { it.durationMin ?: 0 } + a.durationMin <= 1440, "That would pass 24 hours of activity for the day")
        lifestyleDao.insertActivity(a)
    }

    // ---------- Supplements ----------
    /** Called with a supplement's ID after its stock changed (a dose or a new pack), for the reorder notification. */
    @Volatile var onSupplementStock: ((Long) -> Unit)? = null

    /** [haveNow] is the amount the user has when adding a supplement; it becomes the first stock entry. */
    suspend fun saveSupplement(s: Supplement, haveNow: Double? = null): Long = db.withTransaction {
        require(s.name.isNotBlank(), "Supplement name is required")
        require(s.servingSize > 0, "Serving size must be greater than 0")
        if (supplementDao.all().any { it.id != s.id && it.name.trim().equals(s.name.trim(), ignoreCase = true) })
            throw ValidationException("${s.name.trim()} is already in your supplements")
        val id = if (s.id == 0L) supplementDao.insert(s) else { supplementDao.update(s); s.id }
        if (haveNow != null && haveNow > 0)
            supplementDao.insertPurchase(SupplementPurchase(supplementId = id, purchaseEpochDay = Dates.today(), cost = null, quantity = haveNow, expiryEpochDay = null))
        id
    }

    /** Sets the amount left to what the user counted, by adding an entry for the difference (which can be negative). */
    suspend fun setSupplementLeft(id: Long, left: Double) {
        require(left >= 0, "Amount left can't be negative")
        db.withTransaction {
            val today = Dates.today()
            val now = supplementDao.stock().firstOrNull { it.supplementId == id }?.left
            // Today's doses count from the first entry on, so they are added back to leave exactly what was counted.
            val change = if (now == null) left + supplementDao.intakeRange(today, today).filter { it.supplementId == id }.sumOf { it.amount } else left - now
            if (now == null || kotlin.math.abs(change) >= 0.005)
                supplementDao.insertPurchase(SupplementPurchase(supplementId = id, purchaseEpochDay = today, cost = null, quantity = change, expiryEpochDay = null))
        }
        onSupplementStock?.invoke(id)
    }
    suspend fun addPurchase(p: SupplementPurchase) {
        require(p.quantity > 0, "Quantity must be greater than 0")
        p.cost?.let { require(it >= 0, "Cost can't be negative") }
        p.expiryEpochDay?.let { require(it >= p.purchaseEpochDay, "Expiry must be after the purchase date") }
        supplementDao.insertPurchase(p)
        onSupplementStock?.invoke(p.supplementId)
    }
    /**
     * Logs a dose and adds it to the diary's Supplements meal. Returns the dose with its ID, for Undo.
     * Throws [RepeatDoseException] when one was logged minutes ago, unless the user asked for it [again].
     */
    suspend fun logIntake(i: SupplementIntake, again: Boolean = false): SupplementIntake = db.withTransaction {
        require(i.amount > 0, "Amount must be greater than 0")
        if (!again) {
            val last = supplementDao.intakeRange(i.epochDay, i.epochDay).filter { it.supplementId == i.supplementId }.maxOfOrNull { it.timestamp }
            if (last != null && isRecentDose(last)) throw RepeatDoseException(supplementDao.get(i.supplementId)?.name ?: "Supplement") { logIntake(i, again = true) }
        }
        val saved = i.copy(id = supplementDao.insertIntake(i))
        addSupplementFood(saved)
        saved
    }.also { onSupplementStock?.invoke(it.supplementId) }

    /** Removes a dose and the diary entry it made. */
    suspend fun deleteIntake(i: SupplementIntake) = db.withTransaction {
        supplementDao.deleteIntake(i)
        removeSupplementFood(i)
    }

    suspend fun deleteSupplement(s: Supplement) = db.withTransaction {
        medicalDao.deleteSchedulesFor("supplement", s.id)
        supplementDao.delete(s)
    }

    // ---------- Medical Profile, Medications & Schedules ----------
    val medicalProfile: Flow<MedicalProfile?> = medicalDao.observeProfile()
    val medications: Flow<List<Medication>> = medicalDao.observeMedications()
    val itemSchedules: Flow<List<ItemSchedule>> = medicalDao.observeAllSchedules()

    /** Saves the Medical ID. A condition can change what is safe to eat, so the calculated targets follow it. */
    suspend fun saveMedicalProfile(p: MedicalProfile) { medicalDao.upsertProfile(
        p.copy(
            id = 1,
            bloodGroup = p.bloodGroup.trim(),
            conditions = p.conditions.trim(),
            drugAllergies = p.drugAllergies.trim(),
            pastSurgeries = p.pastSurgeries.trim(),
            vaccinations = p.vaccinations.trim(),
            doctorName = p.doctorName.trim(),
            doctorPhone = p.doctorPhone.trim(),
            emergencyContactName = p.emergencyContactName.trim(),
            emergencyContactRelation = p.emergencyContactRelation.trim(),
            emergencyContactPhone = p.emergencyContactPhone.trim(),
            insuranceInfo = p.insuranceInfo.trim(),
            notes = p.notes.trim(),
            updatedAt = System.currentTimeMillis(),
        ),
    ); recalculateTargets(force = false) }

    suspend fun saveMedication(m: Medication): Long {
        require(m.name.isNotBlank(), "Medication name is required")
        require(m.dosePerTake > 0, "Dose amount must be greater than 0")
        m.stockCount?.let { require(it >= 0, "Stock cannot be negative") }
        val clean = m.copy(
            name = m.name.trim(),
            dosage = m.dosage.trim(),
            instructions = m.instructions.trim(),
            prescribedBy = m.prescribedBy.trim(),
            unitLabel = m.unitLabel.trim().ifBlank { "dose" },
            notes = m.notes.trim(),
            usedFor = m.usedFor.trim(),
        )
        return if (clean.id == 0L) medicalDao.insertMedication(clean) else { medicalDao.updateMedication(clean); clean.id }
    }

    suspend fun deleteMedication(m: Medication) = db.withTransaction {
        medicalDao.deleteSchedulesFor("medication", m.id)
        medicalDao.deleteMedication(m)
    }

    /**
     * Logs a dose as taken or skipped and takes it off the stock. Throws [RepeatDoseException] when this scheduled dose is
     * already taken, or any dose was logged minutes ago, unless the user asked for it [again].
     */
    suspend fun logMedicationIntake(
        medicationId: Long,
        status: String = "taken",
        scheduleId: Long? = null,
        epochDay: Long = Dates.today(),
        again: Boolean = false,
    ): Unit = db.withTransaction {
        val med = medicalDao.getMedication(medicationId) ?: return@withTransaction
        if (status == "taken" && !again) {
            val taken = medicalDao.intakeRange(epochDay, epochDay).filter { it.medicationId == medicationId && it.status == "taken" }
            val sameSlot = scheduleId != null && taken.any { it.scheduleId == scheduleId }
            // Two different scheduled doses may be ticked one after the other, for example when catching up in the evening.
            val justTaken = taken.any { isRecentDose(it.timestamp) && (scheduleId == null || it.scheduleId == null) }
            if (sameSlot || justTaken) throw RepeatDoseException(med.name) { logMedicationIntake(medicationId, status, scheduleId, epochDay, again = true) }
        }
        val doseDesc = listOfNotNull(
            med.dosage.takeIf { it.isNotBlank() },
            "${med.dosePerTake.exact()} ${med.unitLabel}",
        ).joinToString(" · ")
        medicalDao.insertIntake(
            MedicationIntake(
                medicationId = med.id,
                epochDay = epochDay,
                scheduleId = scheduleId,
                status = status,
                doseLabel = doseDesc,
            ),
        )
        if (status == "taken" && med.stockCount != null) {
            medicalDao.updateMedication(med.copy(stockCount = (med.stockCount - med.dosePerTake).coerceAtLeast(0.0)))
        }
    }

    /** Removes a dose and, if it was taken, puts it back in the stock. */
    suspend fun deleteMedicationIntake(i: MedicationIntake) = db.withTransaction { medicalDao.deleteIntake(i); moveStock(i, +1) }

    /** Undo for [deleteMedicationIntake]. */
    suspend fun restoreMedicationIntake(i: MedicationIntake) = db.withTransaction { medicalDao.insertIntake(i); moveStock(i, -1) }

    private suspend fun moveStock(i: MedicationIntake, sign: Int) {
        val med = medicalDao.getMedication(i.medicationId) ?: return
        val stock = med.stockCount ?: return
        if (i.status == "taken") medicalDao.updateMedication(med.copy(stockCount = (stock + sign * med.dosePerTake).coerceAtLeast(0.0)))
    }

    /** Saves lab results or vitals typed or scanned by the user: all of them, or none if one can't be right. */
    suspend fun saveBiomarkers(list: List<BiomarkerEntry>) = db.withTransaction {
        list.forEach { b -> Biomarkers.problem(b.type, b.value, b.secondaryValue)?.let { throw ValidationException(it) } }
        list.forEach { habitDao.upsertBiomarker(it) }
    }

    suspend fun saveItemSchedule(s: ItemSchedule): Long {
        require(s.itemType == "medication" || s.itemType == "supplement", "Invalid schedule type")
        require(s.hour in 0..23 && s.minute in 0..59, "Invalid reminder time")
        val clean = s.copy(
            label = s.label.trim(),
            daysMask = s.daysMask.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.distinct().sorted().joinToString(",").ifBlank { "1,2,3,4,5,6,7" },
        )
        return if (clean.id == 0L) medicalDao.insertSchedule(clean) else { medicalDao.updateSchedule(clean); clean.id }
    }

    suspend fun deleteItemSchedule(s: ItemSchedule) = medicalDao.deleteSchedule(s)

    suspend fun computeReadinessToday(today: Long = Dates.today()): ReadinessEngine.Readiness {
        val sleep = lifestyleDao.sleepRange(today, today).firstOrNull()
        val recovery = lifestyleDao.recoveryRange(today, today).firstOrNull()
        val watchMetrics = healthDao.range(today - 27, today)
        val rhrSeries = watchMetrics.filter { it.type == "resting_hr" }
        val hrvSeries = watchMetrics.filter { it.type == "hrv_ms" }
        val sets28 = sessionDao.completedSets(today - 27, today)
        val load28 = TrainingMath.volume(sets28)
        val load7 = TrainingMath.volume(sets28.filter { it.epochDay >= today - 6 })
        return ReadinessEngine.compute(
            sleepHours = sleep?.let { (it.sleepEnd - it.sleepStart) / 3_600_000.0 },
            sleepQuality = sleep?.quality,
            restingHrToday = rhrSeries.firstOrNull { it.epochDay == today }?.value,
            restingHrBaseline = rhrSeries.filter { it.epochDay < today }.takeIf { it.size >= 3 }?.map { it.value }?.average(),
            hrvToday = hrvSeries.firstOrNull { it.epochDay == today }?.value,
            hrvBaseline = hrvSeries.filter { it.epochDay < today }.takeIf { it.size >= 3 }?.map { it.value }?.average(),
            subjectiveOverall = recovery?.overall,
            subjectiveSoreness = recovery?.soreness,
            subjectiveFatigue = recovery?.fatigue,
            load7d = load7,
            load28d = load28,
        )
    }

    // ---------- Challenges & habits ----------
    suspend fun startChallenge(c: Challenge) {
        require(c.name.isNotBlank(), "Challenge name is required")
        require(c.durationDays in 1..365, "Duration must be 1–365 days")
        require(c.habits.isNotBlank(), "Pick at least one habit to track")
        habitDao.insertChallenge(c)
    }

    suspend fun setHabit(day: Long, habit: String, done: Boolean) = habitDao.upsertLog(HabitLog(epochDay = day, habit = habit, done = done))
}

internal fun hasRecordedSetData(s: WorkoutSet): Boolean =
    (s.weightKg ?: 0.0) > 0.0 || (s.reps ?: 0) > 0 || (s.durationSec ?: 0) > 0 || (s.distanceM ?: 0.0) > 0.0

/** All goals the user selected (several are allowed). */
val FitnessGoal.goals: Set<Goal> get() = GoalMix.selected(primaryGoal, secondaryGoal)
