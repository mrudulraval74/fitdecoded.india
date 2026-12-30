package com.fitdecoded.india.ui.help

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import kotlinx.coroutines.flow.first
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDBrand
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ───────────────────────────── Page tips ───────────────────────────── */

/** One short, practical tip per screen, keyed by navigation route pattern. */
val PageTips: Map<String, String> = mapOf(
    R.HOME to "Tap + in the middle of the bar to log anything, most things in one tap. The search icon jumps to any feature, and the ⋯ menu has your Activity log of everything you logged.",
    R.ARRANGE_TODAY to "Switch Today's cards on or off and put them in your order. Hold the handle to drag, or use the arrows. A running workout and doses that are due always show.",
    R.ACTIVITY_LOG to "Everything you logged, newest first. Tap an entry to open it; tap the bin or swipe to delete, with Undo.",
    R.TRAIN to "Tap the big green card to begin today's workout, or to pick your own exercises if you have no plan. Tap a day under your plan to see its exercises, and Muscle map to see what you've trained and your best lifts.",
    R.FUEL to "Log food your way: Snap a meal, Search food, Barcode or Speak a meal. In the diary, tap a meal to add food to it, swipe sideways to change the day, and use a meal's ⋯ menu for photo, barcode, quick add and copy.",
    R.HEALTH_HUB to "You › Health: the big card is your readiness from sleep, soreness and stress. Tap Take to log a dose. Medicines, Medical ID, fasting, breathing and more are in the icons below.",
    R.PROGRESS to "Log weight often: the trend line smooths daily swings. Add progress photos with + Add on the Photos card, and see or compare them in the Photos section below.",
    R.FOOD_ADD to "Search Indian and packaged foods, pick a portion, then Add. Recent and saved meals appear first so repeats take one tap.",
    R.FOOD_PHOTO to "Take a clear photo from above in good light. Check the total, tap any item to fix it, then Log: AI estimates can be off.",
    R.BARCODE to "Hold the barcode steady inside the frame. If a product isn't found, you can type its label values once and it's saved for next time.",
    R.SESSION to "Tap a set's checkbox when done: the rest timer starts on its own. Use the menu (⋮) on an exercise to swap it or change rest time.",
    R.EXERCISES to "Filter by muscle, equipment or level. Open an exercise for form cues and your history on it.",
    R.TRANSFORMATION to "Pick 30, 60, 90 or 100 days and your goal. The AI writes your workout plan with set training days and a 7-day meal plan, then the app starts a habit challenge and reminds you on training days. The roadmap shows today's session, your phase and whether your weight is on track.",
    R.PLAN_BUILDER to "Answer a few questions and the builder makes a 4, 6 or 8-week plan with deload weeks built in. You can edit any day afterwards.",
    R.PLANS to "Pick a template or make your own split. The active plan decides what Train suggests each day.",
    R.HISTORY to "Every finished workout lives here. Open one to see sets and PRs, or import a Strong / Hevy CSV.",
    R.RECORDS to "PRs update automatically when you beat your best weight, reps or estimated 1-rep max.",
    R.COACH_WORKOUT to "A ready-made session for today, based on your plan and recovery. Swap any exercise before you start.",
    R.WEIGHT to "Weigh in the morning after the bathroom for the most consistent trend. The camera button can read a scale display.",
    R.MEASUREMENTS to "Measure waist at the navel, relaxed. Waist-to-height under 0.5 is a healthy target for most adults.",
    R.PHOTOS to "Use the same spot, light and pose each time. Photos stay private on this phone with location data removed.",
    R.WATER to "Tap the quick-add buttons through the day: small sips add up.",
    R.SLEEP to "Log bedtime and wake time each morning. Watch the 14-day trend rather than a single night.",
    R.RECOVERY to "Today's readiness score and what it's based on, then a 20-second check-in that keeps it honest.",
    R.FASTING to "Pick a window like 14:10 or 16:8 and tap Start. You'll get a reminder when the fast ends.",
    R.MEAL_PLAN to "The page starts empty. Tap Generate with AI for a 7-day plan that follows your diet, allergies and targets, or add your own food.",
    R.RECIPE_LIBRARY to "Every recipe shows macros per serving. Open one for ingredients and steps.",
    R.SUPPLEMENTS to "Add what you take with stock count and expiry: you'll get a nudge before it runs out.",
    R.MEDICAL_PROFILE to "Fill in blood group, allergies and an emergency contact. Keep it current: it's what you'd show a first responder.",
    R.MEDICATIONS to "Add each medicine with its dose times to get a reminder for every dose and a refill alert. The app fills in what common medicines are for; change it if yours is for something else.",
    R.CHALLENGE_PLANS to "Choose your goal, training days and any food wishes. The AI writes a workout week and a 7-day meal plan that repeat until your challenge ends.",
    R.CHALLENGES to "Pick a 30, 60 or 100-day challenge, let the AI make its workout and meal plan, and tick it off daily to build a streak. Workouts, daily challenges and finished challenges earn XP that levels you up; every 7 active days earn a streak shield that saves your streak on a missed day.",
    R.COACH_CHAT to "Ask anything about training or food. You can also say things like \"log 2 rotis for lunch\".",
    R.CARE to "Quick first-aid steps and emergency numbers. In an emergency, call 112 first.",
    R.SETTINGS to "Every setting is on this page. Tap a section to open it: profile, language, theme and units, reminders, privacy and data, your account and Pro, and help.",
    R.AI_SETTINGS to "Allow or stop AI features. AI is set up by FitDecoded, so there is nothing to configure.",
    R.REMINDERS to "Reminders skip themselves if you've already logged that thing today.",
    R.BACKUP to "Back up to Google Drive or a file before changing phones, or sign in for cloud sync. Keep your backup password safe: it can't be recovered.",
    R.ACCOUNT to "Back up to Google Drive or a file before changing phones, or sign in for cloud sync. Keep your backup password safe: it can't be recovered.",
    R.FEATURES to "Search for any tool by name. Everything in the app is listed here.",
)

/**
 * Slim tip card for the current screen, shown only the first time a person opens that screen.
 * Placed by AppNav above the tab bar.
 */
@Composable
fun PageTipBar(route: String?, onOpenGuide: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val tip = route?.let { PageTips[it] }
    val s = settings
    // Each tip is shown once per person: it is marked as seen the moment it appears, so it never comes
    // back on later visits, even if the user ignores it. It slides away on its own after a few seconds.
    var visible by remember(route) { mutableStateOf(false) }
    val eligible = tip != null && s != null && s.tourSeen && route !in s.dismissedTips
    val eligibleNow by rememberUpdatedState(eligible)
    LaunchedEffect(route) {
        snapshotFlow { eligibleNow }.first { it }
        delay(700)
        if (!eligibleNow) return@LaunchedEffect
        visible = true
        c.settings.dismissTip(route!!)
        delay(8000)
        visible = false
    }
    AnimatedVisibility(visible, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        Surface(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().shadow(12.dp, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp), color = FD.CardRaised,
        ) {
            Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(FD.Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Lightbulb, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tip", style = MaterialTheme.typography.labelMedium, color = FD.Accent, fontWeight = FontWeight.Bold)
                    Text(tip.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FD.Text)
                    Row {
                        TextButton({ visible = false }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text("Got it", color = FD.Accent, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(12.dp))
                        TextButton(onOpenGuide, contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text("App guide", color = FD.TextMuted)
                        }
                    }
                }
                IconButton({ visible = false }) {
                    Icon(Icons.Default.Close, "Dismiss tip", tint = FD.TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/* ───────────────────────────── First-visit tour ───────────────────────────── */

private data class TourPage(
    @DrawableRes val image: Int,
    val eyebrow: String,
    val title: String,
    val body: String,
    val points: List<Pair<ImageVector, String>>,
)

private val tourPages = listOf(
    TourPage(AppR.drawable.hero_auth_welcome, "Welcome", "Your fitness, decoded.",
        "A quick tour of the tabs, the + Log button and how plans stay safe for you. It takes under a minute, and you can replay it any time from Settings › How to use the app.",
        listOf(
            Icons.Default.Lock to "Your health data stays on this phone",
            Icons.Default.Lightbulb to "Each screen shows a short tip the first time",
            Icons.AutoMirrored.Filled.MenuBook to "Full how-to guide under Settings › Help & about",
        )),
    TourPage(AppR.drawable.hero_home_today, "Today", "Your day at a glance",
        "What to do now, calories, protein, carbs and fat, your workout, water and steps, and what's up next.",
        listOf(
            Icons.Default.Add to "The + in the middle of the bar logs anything: a meal photo, water, a dose",
            Icons.Default.LocalFireDepartment to "Your streak counts the days in a row you log a meal or workout",
            Icons.Default.WaterDrop to "Tap +250 ml on Water to log a glass; hold it for other amounts",
        )),
    TourPage(AppR.drawable.hero_train_workout, "Train", "Lift with a plan",
        "Follow a plan, log every set, and let the app track progress and PRs for you. Open it from the Train tab, Today's Up next or the + button.",
        listOf(
            Icons.Default.PlayArrow to "Start or resume a workout from the big green card",
            Icons.Default.Timer to "Rest timer starts when you tick a set",
            Icons.Default.EmojiEvents to "Records and history are one tap away on Train",
        )),
    TourPage(AppR.drawable.hero_fuel_nutrition, "Food", "Log Indian food fast",
        "Dal, roti, poha, packaged snacks: search, scan or snap and see calories and macros.",
        listOf(
            Icons.Default.Search to "Type or speak what you ate",
            Icons.Default.QrCodeScanner to "Scan a packet barcode",
            Icons.Default.PhotoCamera to "Snap your plate for an AI estimate",
        )),
    TourPage(AppR.drawable.hero_health_wellness, "Health", "Recover and stay safe",
        "Under You › Health: readiness, sleep, water, medicines and a Medical ID for emergencies.",
        listOf(
            Icons.Default.MonitorHeart to "Daily readiness from sleep & soreness",
            Icons.Default.Vaccines to "Medicine reminders and refill alerts",
            Icons.Default.MedicalInformation to "Medical ID with emergency contact",
        )),
    TourPage(AppR.drawable.hero_coach_ai, "Safe for you", "Plans that fit your health",
        "Workout suggestions, plans and meal plans are checked against the conditions, medicines and vitals you enter.",
        listOf(
            Icons.Default.MonitorHeart to "Add BP, sugar and lab results in Health › Vitals & labs",
            Icons.Default.FitnessCenter to "Unsafe moves are swapped, and a dangerous reading means a rest day",
            Icons.Default.Lock to "Your health data stays on this phone; only your consent is recorded",
        )),
    TourPage(AppR.drawable.hero_progress_transform, "Progress", "See the change",
        "Under You › Progress: weight trend, body measurements, progress photos and reports.",
        listOf(
            Icons.Default.MonitorWeight to "Smoothed weight trend & goal ETA",
            Icons.Default.PhotoLibrary to "Private before/after photo compare",
            Icons.Default.Assessment to "Export PDF or CSV reports",
        )),
    TourPage(AppR.drawable.hero_coach_ai, "Coach", "Help whenever you need it",
        "Ask the AI coach, find any feature with the search icon at the top of each tab, and open the app guide from Settings.",
        listOf(
            Icons.Default.SmartToy to "AI is included: allow it the first time you use it",
            Icons.Default.Search to "The search icon jumps to any of 50+ features",
            Icons.AutoMirrored.Filled.MenuBook to "Settings › Help & about › How to use the app",
        )),
)

/** Full-screen swipeable tour shown on first visit; also reachable from the App guide. */
@Composable
fun AppTour(onDone: () -> Unit) {
    val pager = rememberPagerState { tourPages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == tourPages.lastIndex
    androidx.activity.compose.BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onDone() }
    Box(Modifier.fillMaxSize().background(FD.Bg).clickable(enabled = false) {}) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i -> TourPageView(tourPages[i]) }
        Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp)) {
            TextButton(onDone) { Text(if (last) "" else "Skip", color = FD.OnHeader, fontWeight = FontWeight.SemiBold) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                tourPages.indices.forEach { i ->
                    val on = i == pager.currentPage
                    Box(Modifier.padding(horizontal = 3.dp).height(8.dp).width(if (on) 24.dp else 8.dp).clip(CircleShape)
                        .background(if (on) FD.Accent else FD.Border))
                }
            }
            PrimaryButton(if (last) "Let's go" else "Next", {
                if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }, Modifier.fillMaxWidth(), icon = if (last) Icons.Default.Check else Icons.Default.ArrowForward)
        }
    }
}

@Composable
private fun TourPageView(p: TourPage) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val photo = (maxHeight * 0.42f).coerceAtLeast(170.dp)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(photo)) {
            Image(painterResource(FeatureHeroes.themed(p.image)), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                alignment = if (FD.isDark) Alignment.Center else Alignment.CenterEnd)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to FD.Header.copy(alpha = 0.4f), 0.3f to Color.Transparent, 1f to FD.Header.copy(alpha = 0.92f))))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompositionLocalProvider(LocalOnPhoto provides FD.isDark) { HeroPill(p.eyebrow) }
                Text(p.title, style = MaterialTheme.typography.headlineMedium, color = FD.OnHeader,
                    modifier = Modifier.semantics { heading() })
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(bottom = 116.dp).verticalScrollSafe().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(p.body, style = MaterialTheme.typography.bodyLarge, color = FD.TextMuted)
            p.points.forEach { (icon, text) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(FD.Accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = FD.Text)
                }
            }
        }
    }
    }
}

/* ───────────────────────────── User guide document ───────────────────────────── */

private data class GuideSection(val icon: ImageVector, val title: String, val steps: List<String>, val route: String? = null)

private val guide = listOf(
    GuideSection(Icons.Default.RocketLaunch, "Getting started", listOf(
        "Sign in or create an account, then finish the 5-step setup: your stats, training, health check, food preferences and daily targets.",
        "The app works offline. Cloud sync is optional and end-to-end encrypted with your sync passphrase.",
        "Four tabs sit at the bottom, two each side of the + Log button: Today, Food, Train and You. You holds Progress, Health and your profile behind one switch.",
        "All tools lists every feature grouped like the tabs, with search: open it from All tools on Today, in + Log or on your profile. Tap the star on a tool to pin it to Today.",
    )),
    GuideSection(Icons.Default.Home, "Home", listOf(
        "The big green card is the next thing to do: log a meal, start your workout or open your daily report.",
        "The header shows calories left. Protein, carbs, fat and fibre bars sit under the cards; tap them to open Food.",
        "Cards show water and steps. Tap +250 ml on Water to log a glass, or hold it to pick another amount. Tap Edit next to Your shortcuts to choose your tools.",
    ), R.HOME),
    GuideSection(Icons.Default.FitnessCenter, "Training", listOf(
        "On Train, tap the big green card (Start or Resume) to begin the next workout in your plan. With no plan yet, tap Your exercises to pick your own, or Generate with AI.",
        "In a workout, enter weight and reps for each set and tick it. The rest timer starts automatically.",
        "Swap an exercise from its menu (⋮) if the equipment is busy.",
        "Build a plan with the AI plan builder (4/6/8 weeks with deloads) or pick a template in Workout plans.",
        "Workout history and records are under More ways to train. Muscle map shows which muscles you've trained this week.",
        "Already using Strong or Hevy? Import their CSV export from History.",
    ), R.TRAIN),
    GuideSection(Icons.Default.Restaurant, "Food & nutrition", listOf(
        "On Food, tap Search food or Speak a meal, e.g. \"2 roti and dal\".",
        "Tap Barcode to scan a packet, or Snap a meal to photograph your plate.",
        "Photo analysis uses AI. Always check items and portions before saving.",
        "Use the arrows next to Food diary to log or review other days.",
        "Saved combos log repeat meals in one tap. Meal plan starts empty: generate a 7-day plan with AI and it follows your diet and allergies.",
        "Nutrition insights shows micronutrients and a weekly check-in that adjusts your calorie target from real weight change.",
    ), R.FUEL),
    GuideSection(Icons.Default.MonitorHeart, "Health & wellness", listOf(
        "You › Health shows a readiness score from sleep, soreness and stress. Train lighter when it's low.",
        "Medicines and Medical ID: add medicines with dose times for reminders and refill alerts, and fill in your Medical ID.",
        "More health tools: log sleep, water, supplements, breathwork, fasting and (optionally) cycle tracking.",
        "Connect a watch through Health Connect in the Health screen to sync steps, heart rate, sleep and more.",
        "First aid (the Care button) lists emergency steps and numbers. In an emergency call 112 first.",
    ), R.HEALTH_HUB),
    GuideSection(Icons.AutoMirrored.Filled.ShowChart, "Progress", listOf(
        "Log weight from the + button, Progress or Weight. The camera button can read a digital scale display.",
        "The trend line smooths out daily water swings and estimates when you'll reach your goal.",
        "Add measurements (waist, hips, etc.) and progress photos. Compare any two photos side by side.",
        "Reports exports a PDF or CSV for any date range, e.g. to share with a coach or doctor.",
    ), R.PROGRESS),
    GuideSection(Icons.Default.SmartToy, "AI coach", listOf(
        "AI is included, with no key or setup needed. Allow it the first time you use an AI feature, or in Settings › Privacy & data › AI features, where you can also turn it off.",
        "Coach chat answers training and diet questions and can log things for you (\"log 300 ml water\").",
        "If Gemini is busy, the app retries automatically. If it still fails, try again in a minute or log manually.",
    ), R.AI_SETTINGS),
    GuideSection(Icons.Default.Settings, "Settings, backup & privacy", listOf(
        "Tap your picture on Today or You, then Settings. Everything is on that one page: profile, language, theme, units, reminders, app lock, AI, your account and Pro. Sign out is in the same menu under your picture.",
        "Backup & sync has everything for keeping a copy of your data: Google Drive backup, an encrypted backup file and, if you sign in, cloud sync. Keep the password safe: it cannot be recovered.",
        "Privacy lets you read the policy and delete all your data.",
        "Settings › Help & about has this guide, the app tour and the app version.",
    ), R.settings()),
)

@Composable
fun UserGuideScreen(go: (String) -> Unit, back: () -> Unit, onReplayTour: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val snack = LocalSnackbar.current
    var open by remember { mutableStateOf(setOf(0)) }
    ScreenScaffold("How to use FitDecoded", back) {
        FDHeroBanner(imageRes = AppR.drawable.hero_onboarding_setup, title = "App guide",
            subtitle = "Everything you can do, step by step", badge = "Help", height = 170.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Replay tour", onReplayTour, Modifier.weight(1f), icon = Icons.Default.PlayArrow)
            SecondaryButton("Reset tips", {
                scope.launch { c.settings.resetTips(); snack.showSnackbar("Page tips will show again on each screen") }
            }, Modifier.weight(1f), icon = Icons.Default.Lightbulb)
        }
        androidx.compose.material3.TextButton({ TourRequests.slides.value = true }) { Text("See the feature slides", color = FD.Accent) }
        // A hidden First week card can be brought back here while it is still running (FIT-184).
        val ctx = LocalContext.current
        val fwVersion by com.fitdecoded.india.ui.screens.home.FirstWeekPrefs.changes.collectAsState()
        val canBringBack = remember(fwVersion) { com.fitdecoded.india.ui.screens.home.FirstWeekPrefs.canBringBack(ctx, com.fitdecoded.india.util.Dates.today()) }
        if (canBringBack) SecondaryButton("Show the First week card on Today", {
            com.fitdecoded.india.ui.screens.home.FirstWeekPrefs.setHidden(ctx, false)
            scope.launch { snack.showSnackbar("First week card is back on Today") }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.Flag)
        guide.forEachIndexed { i, sec ->
            val expanded = i in open
            FDCard(onClick = { open = if (expanded) open - i else open + i }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(FD.Accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Icon(sec.icon, null, tint = FD.Accent)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(sec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = FD.Text,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Collapse" else "Expand", tint = FD.TextMuted)
                }
                if (expanded) {
                    Spacer(Modifier.height(12.dp))
                    sec.steps.forEachIndexed { n, step ->
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.sizeIn(minWidth = 22.dp, minHeight = 22.dp).clip(CircleShape).background(FD.CardRaised), contentAlignment = Alignment.Center) {
                                Text("${n + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FD.Accent)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(step, style = MaterialTheme.typography.bodyMedium, color = FD.Text, modifier = Modifier.weight(1f))
                        }
                    }
                    sec.route?.let { r ->
                        TextButton({ go(r) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text("Open ${sec.title.substringBefore(" &")}", color = FD.Accent, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(4.dp)); Icon(Icons.Default.ArrowForward, null, tint = FD.Accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Disclaimer("FitDecoded gives general fitness information and estimates. It is not medical advice. Talk to a doctor before big diet or training changes, especially with a medical condition.")
    }
}
