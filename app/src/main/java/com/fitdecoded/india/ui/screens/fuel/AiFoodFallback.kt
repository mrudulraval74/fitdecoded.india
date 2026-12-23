package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.data.repo.ValidationException
import com.fitdecoded.india.domain.AiFoodGuess
import com.fitdecoded.india.domain.AiFoodGuesses
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.fmt0
import kotlin.math.roundToInt

/**
 * "Can't find it? Ask AI": estimates a typed food that isn't in the database, shows the numbers, and on
 * confirmation saves it as the user's own food (so it is found offline next time, and syncs) and logs one serving.
 */
@Composable
fun AiFoodFallbackCard(query: String, mealKey: String, day: Long, profile: UserProfile?, nav: (String) -> Unit, onLogged: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    val quota = remember { com.fitdecoded.india.ai.AiFoodQuota(ctx) }
    var used by remember { mutableIntStateOf(quota.usedToday()) }
    val left = com.fitdecoded.india.billing.ProPlans.aiFoodLeft(used, guard.isPro)
    var availability by remember { mutableStateOf<AiService.Availability?>(null) }
    var guess by remember(query) { mutableStateOf<AiFoodGuess?>(null) }
    var busy by remember(query) { mutableStateOf(false) }
    LaunchedEffect(Unit) { availability = c.ai.availability() }
    val q = query.trim()
    val diet = DietType.of(profile?.dietType)

    FDCard(padding = 12.dp) {
        Text("Can't find it? Ask AI", style = MaterialTheme.typography.titleSmall)
        when (availability) {
            null -> Unit
            is AiService.Availability.Ready -> {
                val g = guess
                if (g == null && left == 0) {
                    // Free limit reached for today: say so plainly, offer Pro, and remind that adding it by hand is free.
                    Text("You've used today's ${com.fitdecoded.india.billing.ProPlans.FREE_AI_FOOD_PER_DAY} free AI estimates. More tomorrow, or get unlimited with Pro. You can also add the food yourself.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Unlimited with Pro", { guard.run(com.fitdecoded.india.billing.ProPlans.Feature.AI_FOOD) {} }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
                } else if (g == null) {
                    Text("AI estimates the calories for \"$q\" and saves it as your own food, so next time it's in search." +
                        (left?.let { " $it free left today." } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton(if (busy) "Estimating…" else "Estimate \"$q\"", {
                        busy = true
                        actions.run(guardKey = "ai_food_estimate", onFinally = { busy = false }) {
                            guess = ai.estimateTypedFood(q, diet.label)
                            used = quota.recordUse()
                        }
                    }, Modifier.fillMaxWidth(), enabled = !busy && q.length >= 2, icon = Icons.Default.AutoAwesome)
                } else {
                    Text(g.name, style = MaterialTheme.typography.titleMedium)
                    Text("${g.grams.roundToInt()} g · ${g.kcal.fmt0()} kcal · P ${g.protein.fmt0()} g · C ${g.carbs.fmt0()} g · F ${g.fat.fmt0()} g",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("AI-generated estimate (${(g.confidence * 100).roundToInt()}% confidence); it may be wrong. Real values depend on ingredients, oil and portion.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    val clash = when (diet) {
                        DietType.VEGAN -> g.diet != "vegan"
                        DietType.VEGETARIAN -> g.diet == "egg" || g.diet == "nonveg"
                        DietType.EGGETARIAN -> g.diet == "nonveg"
                        else -> false
                    }
                    if (clash) Text("This may not fit your ${diet.label.lowercase()} diet.", style = MaterialTheme.typography.bodySmall, color = FD.Error)
                    com.fitdecoded.india.ui.components.AiReportButton("food_photo", "$q → ${g.name} ${g.grams.roundToInt()} g ${g.kcal.fmt0()} kcal")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Save & edit", {
                            actions.run("Saved ${g.name} to your foods", guardKey = "ai_food_save") {
                                val id = saveOrReuse(this, g)
                                guess = null
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { nav(R.foodEdit(id)) }
                            }
                        }, Modifier.weight(1f), icon = Icons.Default.Edit)
                        PrimaryButton("Save & log", {
                            actions.run("Logged ${g.name} to ${mealLabel(mealKey)}", guardKey = "ai_food_log", onDone = onLogged) {
                                val id = saveOrReuse(this, g)
                                val food = repo.foodDao.get(id) ?: throw ValidationException("Couldn't save that food")
                                val (type, custom) = parseMealKey(mealKey)
                                repo.addToMeal(day, type, custom, listOf(repo.itemFor(food, food.servingGrams, "1 × ${food.servingName}").copy(isEstimate = true)))
                            }
                        }, Modifier.weight(1f))
                    }
                }
            }
            else -> {
                Text("Allow AI features to estimate foods that aren't in the list. Or create the food yourself.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Set up AI", { nav(R.AI_SETTINGS) }, Modifier.fillMaxWidth(), icon = Icons.Default.Settings)
            }
        }
    }
}

/** Saves the estimate as a custom food, or returns the existing food's id if one with that name already exists. */
private suspend fun saveOrReuse(c: com.fitdecoded.india.AppContainer, g: AiFoodGuess): Long =
    c.repo.foodDao.byName(g.name)?.id ?: try {
        c.repo.saveFood(AiFoodGuesses.toFoodItem(g))
    } catch (e: ValidationException) {
        c.repo.foodDao.byName(g.name)?.id ?: throw e
    }
