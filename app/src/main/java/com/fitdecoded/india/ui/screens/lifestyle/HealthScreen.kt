package com.fitdecoded.india.ui.screens.lifestyle

import com.fitdecoded.india.ui.i18n.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.HealthMetric
import com.fitdecoded.india.health.HealthConnectSync
import com.fitdecoded.india.health.MetricCheck
import com.fitdecoded.india.health.WatchData
import com.fitdecoded.india.health.WatchMetric
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1

/** Watch & health hub: Health Connect connection, two-way sync, imported watch metrics, and vitals link. */
@Composable
fun HealthScreen(back: () -> Unit, nav: ((String) -> Unit)? = null) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val hc = remember { HealthConnectSync(ctx.applicationContext, c.repo) }
    val today = Dates.today()
    val metrics by c.repo.healthDao.observeRange(today - 29, today).collectAsStateWithLifecycle(emptyList())
    val biomarkers by c.repo.habitDao.observeBiomarkers().collectAsStateWithLifecycle(emptyList())
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val stepGoal = settings?.stepGoal ?: 8000
    var granted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var syncing by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<HealthConnectSync.Result?>(null) }
    var checks by remember { mutableStateOf<Map<WatchMetric, MetricCheck>>(emptyMap()) }
    val sdk = remember { hc.status() }

    fun runSync() {
        syncing = true
        actions.run(onFinally = { syncing = false }) {
            c.settings.setHealthConnect(true)
            val r = HealthConnectSync(appContext, repo).sync(30); lastResult = r
            checks = hc.inspect()
            actions.toast("Synced: ${r.imported} imported · ${r.exported} sent to Health Connect")
        }
    }
    val permLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { g ->
        granted = g
        if (g.any { it in hc.permissions }) runSync() else actions.toast("No permissions granted. You can allow them any time.")
    }
    // Checked each time the page is shown, so coming back from the watch app or Health Connect updates it.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            granted = runCatching { hc.granted() }.getOrDefault(emptySet())
            runCatching {
                checks = hc.inspect()
                val day = Dates.today()
                val have = c.repo.healthDao.range(day - 29, day).filter { it.source == "health_connect" }.map { it.type }.toSet()
                // Data is there but not here yet (older than the regular 3-day sync): fetch the full 30 days.
                if (c.settings.current().healthConnectEnabled && checks.any { (m, k) -> k.state == MetricCheck.State.FOUND && m.key !in have }) hc.sync(30)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }

    ScreenScaffold("Watch & health", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Connect your watch",
            subtitle = "Steps, heart rate, sleep and vitals sync on their own",
            badge = "Watch",
            height = 104.dp,
        )
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Watch, null, tint = FD.Accent, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Health Connect", style = MaterialTheme.typography.titleMedium)
                    val n = granted.count { it in hc.permissions }
                    Text(when {
                        sdk == HealthConnectClient.SDK_UNAVAILABLE -> "Not supported on this phone"
                        sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "Needs install / update from Play Store"
                        n == 0 -> "Not connected"
                        else -> "Connected · $n of ${hc.permissions.size} data types allowed"
                    }, style = MaterialTheme.typography.bodySmall, color = if (n > 0) FD.Accent else FD.TextMuted)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Your watch app (Samsung Health, Fitbit / Pixel Watch, Zepp, Mi Fitness, Noise, Garmin Connect…) shares data with Health Connect. " +
                "FitDecoded reads it from there and writes your weight, workouts, sleep, water and meals back. Sync runs by itself: when you open the app, " +
                "every minute while it's open, seconds after you log something, and every 15 minutes in the background. Edits and deletions carry over too.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(12.dp))
            when (sdk) {
                HealthConnectClient.SDK_AVAILABLE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (granted.count { it in hc.permissions } < hc.permissions.size)
                        PrimaryButton(if (granted.isEmpty()) "Connect" else "Allow more", { permLauncher.launch(hc.permissions) }, Modifier.weight(1f), icon = Icons.Default.Link)
                    SecondaryButton(if (syncing) "Syncing…" else "Sync now", { runSync() }, Modifier.weight(1f), enabled = !syncing && granted.isNotEmpty(), icon = Icons.Default.Sync)
                }
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> PrimaryButton("Get Health Connect", {
                    openUrl(ctx, "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
                }, Modifier.fillMaxWidth(), icon = Icons.Default.Download)
                else -> {}
            }
            if (sdk == HealthConnectClient.SDK_AVAILABLE && granted.isNotEmpty() && granted.count { it in hc.permissions } < hc.permissions.size)
                Text("Tap Allow more and turn everything on, including \"Access data in the background\", so watch data keeps flowing in while the app is closed.",
                    style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(top = 8.dp))
            lastResult?.skipped?.takeIf { it.isNotEmpty() }?.let { Text("Not allowed: ${it.joinToString()}", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp)) }
            lastResult?.failed?.takeIf { it.isNotEmpty() }?.let { Text("Didn't sync this time: ${it.joinToString()}. Tap Sync now to try again.", style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(top = 8.dp)) }
        }

        fun latest(type: String): HealthMetric? = metrics.filter { it.type == type }.maxByOrNull { it.epochDay }
        fun dayLabel(m: HealthMetric?) = m?.let { if (it.epochDay == today) "today" else Dates.relative(it.epochDay).lowercase() }
        /** The day a value is from or, when the box is empty, the reason. */
        fun note(m: WatchMetric, v: HealthMetric?) = dayLabel(v) ?: WatchData.emptyNote(checks[m])
        SectionTitle("Latest from your watch")
        if (metrics.isEmpty()) {
            FDCard { EmptyState(Icons.Default.Watch, "No watch data yet", "Connect Health Connect and sync. Make sure your watch app is set to share with Health Connect.") }
            MissingDataCard(checks, ctx)
        } else {
            KpiRow(8) {
                latest("steps").let { StatTile("Steps", it?.value?.let { v -> "%,d".format(v.toLong()) } ?: "–", Modifier, sub = note(WatchMetric.STEPS, it), accent = FD.Accent) }
                latest("distance_km").let { StatTile("Distance", it?.value?.fmt1() ?: "–", Modifier, "km", sub = note(WatchMetric.DISTANCE, it)) }
                latest("active_kcal").let { StatTile("Active energy", it?.value?.fmt0() ?: "–", Modifier, "kcal", sub = note(WatchMetric.ACTIVE_ENERGY, it)) }
                latest("resting_hr").let { StatTile("Resting HR", it?.value?.fmt0() ?: "–", Modifier, "bpm", sub = note(WatchMetric.RESTING_HR, it)) }
                latest("avg_hr").let { m -> StatTile("Heart rate", m?.value?.fmt0() ?: "–", Modifier, "bpm avg",
                    sub = m?.let { x -> "${metrics.firstOrNull { it.type == "min_hr" && it.epochDay == x.epochDay }?.value?.fmt0() ?: "–"}–${metrics.firstOrNull { it.type == "max_hr" && it.epochDay == x.epochDay }?.value?.fmt0() ?: "–"} · ${dayLabel(x)}" } ?: note(WatchMetric.HEART_RATE, null)) }
                latest("hrv_ms").let { StatTile("HRV", it?.value?.fmt0() ?: "–", Modifier, "ms", sub = note(WatchMetric.HRV, it)) }
                latest("spo2").let { StatTile("Blood oxygen", it?.value?.fmt0() ?: "–", Modifier, "%", sub = note(WatchMetric.BLOOD_OXYGEN, it)) }
                latest("sleep_min").let { StatTile("Sleep", it?.value?.let { v -> "${(v / 60).toInt()}h ${(v % 60).toInt()}m" } ?: "–", Modifier, sub = note(WatchMetric.SLEEP, it)) }
            }
            MissingDataCard(checks, ctx)
            fun series(type: String) = metrics.filter { it.type == type }.sortedBy { it.epochDay }
            series("steps").takeIf { it.isNotEmpty() }?.let { s ->
                SectionTitle("Steps · 30 days")
                FDCard { BarChart(s.takeLast(14).map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), it.value) }, height = 150.dp, target = stepGoal.toDouble()) }
            }
            series("resting_hr").takeIf { it.size >= 2 }?.let { s ->
                SectionTitle("Resting heart rate")
                FDCard {
                    LineChart(s.map { ChartPoint(it.epochDay.toDouble(), it.value, Dates.fmtShort(it.epochDay)) }, height = 150.dp, color = FD.Error, unit = "bpm", description = "Resting heart rate trend")
                    Text("A falling resting heart rate over weeks usually means improving fitness; a sudden rise can signal fatigue, illness or poor sleep.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                }
            }
            series("sleep_min").takeIf { it.isNotEmpty() }?.let { s ->
                SectionTitle("Sleep")
                FDCard { BarChart(s.takeLast(14).map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), it.value / 60, FD.Fibre) }, height = 140.dp, target = 7.5, valueFormat = { "%.1f".format(it) }) }
            }
        }
        val latestBp = biomarkers.firstOrNull { it.type == "blood_pressure" }
        val latestBg = biomarkers.firstOrNull { it.type == "fasting_glucose" || it.type == "postmeal_glucose" }
        if (latestBp != null || latestBg != null || nav != null) {
            SectionTitle("Vitals & lab biomarkers")
            FDCard(onClick = { nav?.invoke(R.BIOMARKERS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            listOfNotNull(
                                latestBp?.let { "BP ${it.value.fmt0()}/${(it.secondaryValue ?: 0.0).fmt0()} mmHg" },
                                latestBg?.let { "Glucose ${it.value.fmt0()} mg/dL" },
                            ).joinToString(" · ").ifBlank { "Track Blood Pressure, Glucose, HbA1c, Vitamin D, B12 & lipids" },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text("Health Connect BP & blood glucose sync into Vitals & lab biomarkers.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    if (nav != null) Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                }
            }
        }
        Disclaimer("FitDecoded only reads the data types you allow, syncs while the app is open, and never shares health data with anyone else. Manage access any time in Health Connect.")
    }
}

/** Shown when Health Connect has nothing for some boxes: says which, where data does come from, and what to do. */
@Composable
private fun MissingDataCard(checks: Map<WatchMetric, MetricCheck>, ctx: android.content.Context) {
    val missing = WatchData.missing(checks)
    if (missing.isEmpty()) return
    FDCard {
        Text("Why some boxes are empty", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text("No app has put ${WatchData.joinWords(missing.map { it.label }, "or")} into Health Connect in the last 30 days, so there is nothing to show yet.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        val from = WatchData.sourceNames(checks.values)
        if (from.isNotEmpty()) Text(
            if (WatchData.onlyPhone(checks.values)) "What you see now was counted by this phone, not by a watch." else "Data is arriving from $from.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp))
        listOf(
            "1. In your watch app's settings, find Health Connect and allow everything. In Zepp: Profile › 3rd-party account linking › Health Connect.",
            "2. For your watch, turn on all-day heart rate, blood oxygen and sleep tracking.",
            "3. Sync the watch in its app, then come back here.",
        ).forEach { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
        Text("Some watch apps don't share every type. If a box stays empty after this, your watch app isn't sending it.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(12.dp))
        SecondaryButton("Open Health Connect", {
            runCatching { ctx.startActivity(HealthConnectClient.getHealthConnectManageDataIntent(ctx)) }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.OpenInNew)
    }
}
