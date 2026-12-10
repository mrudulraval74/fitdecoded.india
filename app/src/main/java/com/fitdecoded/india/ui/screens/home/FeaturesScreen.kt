package com.fitdecoded.india.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates

private data class FeatureEntry(
    val category: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String,
)

/**
 * Searchable, categorized directory of every tool in FitDecoded so users can reach any screen
 * in one tap without hunting or endless scrolling.
 */
@Composable
fun FeaturesScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val today = remember { Dates.today() }
    val slot = remember { defaultMeal().name }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }

    val entries = remember(today, slot, c.auth.configured) {
        buildList {
            // Fuel & Nutrition
            add(FeatureEntry("Fuel", "Barcode scanner", "Live camera & Open Food Facts", Icons.Default.QrCodeScanner, R.barcode(slot, today)))
            add(FeatureEntry("Fuel", "Snap food / Label OCR", "Photo estimate or packet label", Icons.Default.PhotoCamera, R.foodPhoto(slot, today, camera = true)))
            add(FeatureEntry("Fuel", "7-day meal plan", "Diet & allergy-filtered weekly plan", Icons.Default.RestaurantMenu, R.MEAL_PLAN))
            add(FeatureEntry("Fuel", "Grocery list", "Auto checklist from planned meals", Icons.Default.ShoppingCart, R.GROCERY))
            add(FeatureEntry("Fuel", "Saved combos", "1-tap log for repeat meals", Icons.Default.Bookmark, R.SAVED_MEALS))
            add(FeatureEntry("Fuel", "Nutrition insights", "Micros + weekly TDEE check-in", Icons.Default.Insights, R.NUTRITION_INSIGHTS))
            add(FeatureEntry("Fuel", "Recipe library", "100+ Indian fitness recipes", Icons.AutoMirrored.Filled.MenuBook, R.RECIPE_LIBRARY))
            add(FeatureEntry("Fuel", "AI recipe creator", "Custom recipes for your diet", Icons.Default.AutoAwesome, R.RECIPE_AI))
            add(FeatureEntry("Fuel", "Intermittent fasting", "12h–20h timer & streaks", Icons.Default.Timer, R.FASTING))
            add(FeatureEntry("Fuel", "Macro & cycling targets", "Calories, macros & active credit", Icons.Default.Tune, R.TARGETS))

            // Train & Strength
            add(FeatureEntry("Train", "Next workout coach", "Ready-made session with swaps", Icons.Default.AutoAwesome, R.COACH_WORKOUT))
            add(FeatureEntry("Train", "AI plan builder", "4/6/8-week mesocycles & deloads", Icons.Default.Psychology, R.PLAN_BUILDER))
            add(FeatureEntry("Train", "Workout plans", "Templates & custom splits", Icons.Default.CalendarMonth, R.PLANS))
            add(FeatureEntry("Train", "Exercise library", "Filter by muscle, gear & level", Icons.AutoMirrored.Filled.List, R.exercises()))
            add(FeatureEntry("Train", "History & CSV import", "Import Strong/Hevy CSV & share", Icons.Default.History, R.HISTORY))
            add(FeatureEntry("Train", "Personal records", "Max weight, reps & RPE e1RM", Icons.Default.EmojiEvents, R.RECORDS))

            // Health, Watch & Medical
            add(FeatureEntry("Health", "Health hub", "Today, Meds & ID, Labs & Wellness", Icons.Default.Favorite, R.HEALTH_HUB))
            add(FeatureEntry("Health", "Watch & Health Connect", "Two-way sync incl. BP & glucose", Icons.Default.Watch, R.HEALTH))
            add(FeatureEntry("Health", "Breathwork & mobility", "4-7-8, box, sigh & stretch timer", Icons.Default.SelfImprovement, R.BREATHWORK))
            add(FeatureEntry("Health", "Vitals & blood labs", "13 markers: BP, HbA1c, Vit D/B12", Icons.Default.MonitorHeart, R.BIOMARKERS))
            add(FeatureEntry("Health", "Medical ID & ICE", "Blood group, conditions, drug allergies, ICE", Icons.Default.MedicalInformation, R.MEDICAL_PROFILE))
            add(FeatureEntry("Health", "Medications & schedule", "Doses, refills & timed reminders", Icons.Default.Vaccines, R.MEDICATIONS))
            add(FeatureEntry("Health", "Cycle & symptoms", "Opt-in phase & symptom insights", Icons.Default.CalendarMonth, R.CYCLE))
            add(FeatureEntry("Health", "Recovery check-in", "Soreness, fatigue & readiness", Icons.Default.Spa, R.RECOVERY))
            add(FeatureEntry("Health", "Supplements", "Stock, intake, expiry & reminders", Icons.Default.Medication, R.SUPPLEMENTS))
            add(FeatureEntry("Health", "Sleep", "Duration, quality & 14-day trend", Icons.Default.Bedtime, R.SLEEP))
            add(FeatureEntry("Health", "Water", "Daily hydration & quick add", Icons.Default.WaterDrop, R.WATER))
            add(FeatureEntry("Health", "Activity & steps", "Daily step ring & cardio log", Icons.AutoMirrored.Filled.DirectionsWalk, R.ACTIVITY))

            // Body, Coach & Care
            add(FeatureEntry("Body", "Weight & scale OCR", "EWMA trend, goal ETA & camera", Icons.Default.MonitorWeight, R.WEIGHT))
            add(FeatureEntry("Body", "Body measurements", "Waist, RFM % fat & waist/height", Icons.Default.Straighten, R.MEASUREMENTS))
            add(FeatureEntry("Body", "Progress photos", "Private EXIF-stripped timeline", Icons.Default.PhotoLibrary, R.PHOTOS))
            add(FeatureEntry("Body", "Before & after compare", "Side-by-side transformation", Icons.Default.Compare, R.COMPARE))
            add(FeatureEntry("Body", "PDF & CSV reports", "Export full date-range reports", Icons.Default.Assessment, R.REPORTS))
            add(FeatureEntry("App", "AI coach chat", "Multi-turn chat + quick logs", Icons.AutoMirrored.Filled.Chat, R.coachChat()))
            add(FeatureEntry("App", "Challenges & habits", "30/60/100-day streaks & grid", Icons.Default.CheckCircle, R.CHALLENGES))
            add(FeatureEntry("App", "Health & first aid", "Triage & emergency numbers", Icons.Default.LocalHospital, R.CARE))
            add(FeatureEntry("App", "Personal profile", "Edit height, age, units & diet", Icons.Default.Person, R.EDIT_PROFILE))
            add(FeatureEntry("App", "Fitness goals", "Multi-goal mix & history", Icons.Default.Flag, R.GOALS))
            add(FeatureEntry("App", "Settings & Units", "Metric/Imperial, theme & language", Icons.Default.Settings, R.SETTINGS))
            add(FeatureEntry("App", "AI configuration", "Gemini, Ollama or offline mode", Icons.Default.SmartToy, R.AI_SETTINGS))
            add(FeatureEntry("App", "Reminders", "Smart alerts that skip if done", Icons.Default.Notifications, R.REMINDERS))
            add(FeatureEntry("App", "Backup & restore", "Encrypted local ZIP backups", Icons.Default.Backup, R.BACKUP))
            if (c.auth.configured) add(FeatureEntry("App", "Account & cloud sync", "Encrypted Supabase sync", Icons.Default.CloudSync, R.ACCOUNT))
            add(FeatureEntry("App", "Privacy & delete data", "Privacy policy & full data wipe", Icons.Default.Shield, R.PRIVACY))
            add(FeatureEntry("App", "How to use the app", "Step-by-step guide, tour & tips", Icons.AutoMirrored.Filled.MenuBook, R.GUIDE))
            add(FeatureEntry("App", "About FitDecoded", "Developer info & app version", Icons.Default.Info, R.ABOUT))
        }
    }

    val categories = remember { listOf("All", "Fuel", "Train", "Health", "Body", "App") }
    val filtered = remember(entries, category, query) {
        val q = query.trim()
        entries.filter {
            (category == "All" || it.category == category) &&
                (q.isBlank() || it.title.contains(q, true) || it.subtitle.contains(q, true) || it.category.contains(q, true))
        }
    }

    LazyScreenScaffold("All features", back, bottomPadding = 24.dp) {
        item {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_coach_ai,
                title = "All FitDecoded tools",
                subtitle = "Workouts, nutrition, Medical ID, labs, reports & privacy",
                badge = "40+ TOOLS",
                height = 116.dp,
            )
        }
        item {
            FDSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search features (e.g. barcode, superset, HbA1c)…",
            )
        }
        item { ChoiceChips(categories, category, { it }, { category = it }, scrollable = true) }
        if (filtered.isEmpty()) {
            item {
                FDCard {
                    EmptyState(
                        Icons.Default.SearchOff,
                        "No matching features",
                        "Try another keyword or reset your filters.",
                        action = "Reset filters",
                        onAction = { query = ""; category = "All" },
                    )
                }
            }
        } else {
            items(filtered.chunked(2)) { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { item ->
                        FeatureTile(
                            title = item.title,
                            subtitle = item.subtitle,
                            icon = item.icon,
                            modifier = Modifier.weight(1f),
                            onClick = { nav(item.route) },
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun FeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FDCard(modifier = modifier.heightIn(min = 104.dp), onClick = onClick, padding = 12.dp) {
        Surface(
            color = FD.Accent.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
