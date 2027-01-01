package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.ai.RecipeAi
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Recipe
import com.fitdecoded.india.data.db.RecipeIngredient
import com.fitdecoded.india.data.seed.RecipeLibrary
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.launch

/** Ask the AI for a new recipe; it only uses foods that fit the user's diet, and the app checks every ingredient again. */
@Composable
fun AiRecipeScreen(
    back: () -> Unit,
    needsConsent: suspend (AiService) -> Boolean = { it.availability() is AiService.Availability.NeedsConsent },
) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val profile by c.repo.profile.collectAsStateWithLifecycle(null)
    val diet = DietType.of(profile?.dietType)
    var request by remember { mutableStateOf("") }
    var meal by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<RecipeAi.Generated?>(null) }
    var servings by remember { mutableDoubleStateOf(1.0) }
    var logMeal by remember(result) { mutableStateOf(when (result?.meal) { "Breakfast" -> MealType.BREAKFAST; "Dinner" -> MealType.DINNER; "Snack", "Drink" -> MealType.EVENING_SNACK; else -> MealType.LUNCH }) }

    fun generate() {
        actions.run(guardKey = "gen_ai_recipe") {
            val safeFoods = repo.foodDao.allFoods().filter {
                com.fitdecoded.india.domain.MealPlanner.fitsPreferences(
                    it,
                    profile?.allergies.orEmpty(),
                    profile?.intolerances.orEmpty(),
                    profile?.foodsToAvoid.orEmpty(),
                )
            }
            result = ai.generateRecipe(request, meal, diet, safeFoods)
            servings = 1.0
        }
    }

    // With AI off, ask for consent here instead of failing with a message that points to Settings.
    val scope = rememberCoroutineScope()
    var askAiConsent by remember { mutableStateOf(false) }
    fun create() {
        scope.launch { if (needsConsent(c.ai)) askAiConsent = true else generate() }
    }
    if (askAiConsent) AiConsentDialog({ askAiConsent = false }) { generate() }

    ScreenScaffold("Create a recipe with AI", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_coach_ai,
            title = "Cook from what you have",
            subtitle = "Every recipe fits your ${diet.label.lowercase()} diet and targets",
            badge = "AI recipe",
            height = 104.dp,
        )
        val hintExample = when (diet) {
            DietType.VEGAN -> "high-protein tofu dinner under 500 kcal"
            DietType.VEGETARIAN -> "high-protein paneer dinner under 500 kcal"
            DietType.EGGETARIAN -> "high-protein egg bhurji breakfast under 450 kcal"
            else -> "high-protein chicken or paneer dinner under 500 kcal"
        }
        TextInput(request, { request = it }, "What would you like? e.g. $hintExample", singleLine = false)
        ChoiceChips(listOf<String?>(null) + RecipeLibrary.MEALS, meal, { it ?: "Any meal" }, { meal = it }, scrollable = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("High protein", "Quick 10 min", "Low calorie", "Post-workout").forEach { idea ->
                AssistChip({ request = (request.trim() + " " + idea.lowercase()).trim() }, label = { Text(idea, style = MaterialTheme.typography.labelSmall) })
            }
        }
        PrimaryButton(if (result == null) "Create recipe" else "Create another", { create() }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)

        val r = result ?: return@ScreenScaffold
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = MaterialTheme.typography.titleLarge)
                    Text("${r.meal} · ${r.minutes} min · AI recipe", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    com.fitdecoded.india.ui.components.AiReportButton("recipes", r.name + "\n" + r.items.joinToString { it.first.name } + "\n" + r.steps.joinToString("\n"))
                }
                Surface(color = FD.Accent.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
                    Text(r.diet.label, style = MaterialTheme.typography.labelSmall, color = FD.Accent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            KpiRow(2) {
                StatTile("Calories", (r.total { it.kcalPer100 } * servings).fmt0(), Modifier, "kcal", accent = FD.Accent)
                StatTile("Protein", (r.total { it.proteinPer100 } * servings).fmt0(), Modifier, "g", accent = FD.Accent)
            }
            Spacer(Modifier.height(8.dp))
            KpiRow(3) {
                StatTile("Carbs", (r.total { it.carbsPer100 } * servings).fmt0(), Modifier, "g")
                StatTile("Fat", (r.total { it.fatPer100 } * servings).fmt0(), Modifier, "g")
                StatTile("Fibre", (r.total { it.fibrePer100 } * servings).fmt0(), Modifier, "g")
            }
        }
        SecondaryButton("Watch a similar recipe on YouTube", {
            openUrl(ctx, "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode("${r.name} recipe", "UTF-8"))
        }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayCircle)
        SectionTitle("Ingredients (${servings.trimmed()} serving${if (servings == 1.0) "" else "s"})")
        FDCard {
            r.items.forEach { (f, g) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("• ${f.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${(g * servings).trimmed()} g", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                }
            }
        }
        SectionTitle("Method")
        FDCard { r.steps.forEachIndexed { i, s -> Row(Modifier.padding(vertical = 3.dp)) { Text("${i + 1}.", color = FD.Accent, modifier = Modifier.width(24.dp)); Text(s) } } }
        if (r.tip.isNotBlank()) Disclaimer("Tip: ${r.tip}")
        SectionTitle("Log it")
        ChoiceChips(listOf(0.5, 1.0, 1.5, 2.0), servings, { "${it.trimmed()} serving${if (it == 1.0) "" else "s"}" }, { servings = it })
        ChoiceChips(MealType.entries.filter { it != MealType.CUSTOM }, logMeal, { it.label }, { logMeal = it }, scrollable = true)
        PrimaryButton("Add to today's ${logMeal.label.lowercase()}", {
            actions.run("Added to ${logMeal.label}", guardKey = "log_ai_recipe") {
                repo.addToMeal(Dates.today(), logMeal.name, "", r.items.map { (f, g) -> repo.itemFor(f, g * servings, "${(g * servings).trimmed()} g") })
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        SecondaryButton("Save to my recipes", {
            actions.run("Saved to your recipes") {
                repo.saveRecipe(Recipe(name = r.name, servings = 1.0, instructions = r.steps.joinToString("\n")),
                    r.items.map { (f, g) -> RecipeIngredient(recipeId = 0, foodId = f.id, name = f.name, grams = g, kcalPer100 = f.kcalPer100,
                        proteinPer100 = f.proteinPer100, carbsPer100 = f.carbsPer100, fatPer100 = f.fatPer100, fibrePer100 = f.fibrePer100) })
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.BookmarkAdd)
        Disclaimer("AI-generated recipe; steps or nutrition may be wrong. Nutrition uses your food database and is still approximate. Check ingredients, allergies and cooking safety before use.")
    }
}
