package com.fitdecoded.india.ui.screens.progress

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.ai.BodyAnalysis
import com.fitdecoded.india.ai.BodyAnalysisStore
import com.fitdecoded.india.ai.PhotoTracking
import com.fitdecoded.india.ai.analyseBody
import com.fitdecoded.india.container
import com.fitdecoded.india.data.prefs.AiProvider
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import java.io.File
import kotlinx.coroutines.launch

/** One progress photo with everything tracked around it, plus optional AI body analysis. */
@Composable
fun PhotoDetailScreen(id: Long, nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val photos by c.repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    val profile by c.repo.profile.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = com.fitdecoded.india.domain.Units.weightUnit(unitSys)
    // Swiping the picture moves through photos of the same pose without leaving the screen.
    var currentId by remember(id) { mutableStateOf(id) }
    val photo = photos.firstOrNull { it.id == currentId }
    val samePose = photos.filter { it.pose == photo?.pose }.sortedWith(compareBy({ it.epochDay }, { it.timestamp }))
    val idx = samePose.indexOfFirst { it.id == currentId }
    var snapshot by remember { mutableStateOf<com.fitdecoded.india.ai.PhotoSnapshot?>(null) }
    var analysis by remember(currentId) { mutableStateOf<BodyAnalysis?>(null) }
    var availability by remember { mutableStateOf<AiService.Availability?>(null) }
    var confirmSend by remember { mutableStateOf(false) }
    var askAiConsent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (askAiConsent) AiConsentDialog({ askAiConsent = false }) { scope.launch { availability = c.ai.availability() } }
    var deleting by remember { mutableStateOf(false) }
    var analysing by remember { mutableStateOf(false) }

    LaunchedEffect(photo, profile) {
        val p = photo ?: return@LaunchedEffect
        snapshot = PhotoTracking.snapshot(p, photos, c.repo.weightDao.all(), c.repo.bodyDao.measurements(), profile?.heightCm, Analytics.MEASUREMENT_FIELDS)
        analysis = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BodyAnalysisStore.load(p) }
        availability = c.ai.availability()
    }

    ScreenScaffold(photo?.let { "${it.pose.replaceFirstChar { ch -> ch.uppercase() }} · ${Dates.fmtDay(it.epochDay)}" } ?: "Photo", back,
        actions = { if (photo != null) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete photo", tint = FD.TextMuted) } }) {
        if (photo == null) { EmptyState(Icons.Default.BrokenImage, "Photo not found", "It may have been deleted."); return@ScreenScaffold }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).swipeSideways(
            onPrevious = { if (idx > 0) currentId = samePose[idx - 1].id },
            onNext = { if (idx in 0 until samePose.lastIndex) currentId = samePose[idx + 1].id },
        )) {
            AsyncImage(File(photo.filePath), "Progress photo", Modifier.fillMaxWidth().heightIn(max = 520.dp).zoomable(currentId), contentScale = ContentScale.Fit)
        }
        Text((if (samePose.size > 1) "${idx + 1} of ${samePose.size} ${photo.pose} photos · swipe for older/newer · " else "") + "pinch or double-tap to zoom",
            style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)

        // ---------- Offline tracking snapshot ----------
        val s = snapshot
        FDCard {
            Text("TRACKED ON THIS DAY", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(10.dp))
            KpiRow(4) {
                StatTile("Weight", s?.weight?.let { com.fitdecoded.india.domain.Units.fmtWeight(it.weightKg, unitSys, withUnit = false) } ?: "–", Modifier, wUnit, sub = s?.weight?.let { if (it.epochDay == photo.epochDay) "same day" else Dates.fmtShort(it.epochDay) } ?: "no weigh-in near")
                StatTile("BMI", s?.bmi?.fmt1() ?: "–", Modifier, sub = s?.bmi?.let { BodyCalculator.bmiCategory(it) })
                StatTile("Since last ${photo.pose}", s?.daysSincePrevious?.toString() ?: "–", Modifier, "days", sub = if (s?.previous == null) "first ${photo.pose} photo" else null)
                StatTile("Weight change", s?.weightChange?.let { com.fitdecoded.india.domain.Units.fmtSignedWeight(it, unitSys).substringBefore(' ') } ?: "–", Modifier, wUnit, sub = "vs previous photo")
            }
            s?.measurement?.let { m ->
                Spacer(Modifier.height(12.dp))
                Text("Measurements (${Dates.fmtShort(m.epochDay)})", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Analytics.MEASUREMENT_FIELDS.forEach { (l, g) -> g(m)?.let { v ->
                    val ch = s.measurementChanges.firstOrNull { it.first == l }
                    val diffStr = ch?.let {
                        val d = com.fitdecoded.india.domain.Units.cmToDisplay(it.third - it.second, unitSys)
                        if (kotlin.math.abs(d) >= 0.05) "  (${if (d > 0) "+" else ""}${d.fmt1()})" else ""
                    } ?: ""
                    KeyValue(l, "${com.fitdecoded.india.domain.Units.fmtCircumference(v, unitSys)}$diffStr")
                } }
            } ?: Text("No measurements within a week of this photo. Measure on photo days to track changes together.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 10.dp))
            if (s?.previous != null) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Compare with previous ${photo.pose}", { nav(R.COMPARE) }, Modifier.fillMaxWidth(), icon = Icons.Default.Compare)
            }
        }

        // ---------- AI body analysis ----------
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = FD.Accent); Spacer(Modifier.width(8.dp))
                Text("AI BODY ANALYSIS", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f))
                analysis?.let { Badge("${(it.confidence * 100).toInt()}% confidence") }
            }
            Spacer(Modifier.height(10.dp))
            val a = analysis
            if (a != null) {
                KpiRow(2) {
                    StatTile("Est. body fat", if (a.bodyFatLow != null && a.bodyFatHigh != null) "${a.bodyFatLow.fmt0()}–${a.bodyFatHigh.fmt0()}" else "–", Modifier, "%", accent = FD.Accent)
                    StatTile("Analysed", Dates.fmtShort(Dates.dayOf(a.createdAt)), Modifier, sub = a.provider)
                }
                Spacer(Modifier.height(10.dp))
                if (a.physique.isNotBlank()) Text(a.physique, style = MaterialTheme.typography.bodyMedium)
                a.changesSincePrevious?.takeIf { it.isNotBlank() }?.let { AnalysisBlock("Changes since previous photo", listOf(it), Icons.AutoMirrored.Filled.TrendingUp) }
                if (a.muscleNotes.isNotEmpty()) AnalysisBlock("Muscle development", a.muscleNotes, Icons.Default.FitnessCenter)
                if (a.posture.isNotBlank()) AnalysisBlock("Posture", listOf(a.posture), Icons.Default.Accessibility)
                if (a.symmetry.isNotBlank()) AnalysisBlock("Symmetry", listOf(a.symmetry), Icons.Default.Balance)
                if (a.focus.isNotEmpty()) AnalysisBlock("What to focus on", a.focus, Icons.Default.Flag)
                if (a.photoQuality.isNotBlank()) AnalysisBlock("For better comparisons", listOf(a.photoQuality), Icons.Default.PhotoCamera)
                com.fitdecoded.india.ui.components.AiReportButton("body_photo",
                    listOf(a.physique, a.changesSincePrevious.orEmpty(), (a.muscleNotes + a.focus).joinToString("\n"), a.posture, a.symmetry).filter { it.isNotBlank() }.joinToString("\n"))
                Spacer(Modifier.height(10.dp))
            } else {
                Text("Get an estimated body-fat range, muscle development, posture and symmetry notes" + (if (s?.previous != null) ", plus visible changes since your previous ${photo.pose} photo." else "."),
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(10.dp))
            }
            when (val av = availability) {
                is AiService.Availability.Ready -> PrimaryButton(if (analysing) "Analysing…" else if (a == null) "Analyse this photo" else "Analyse again",
                    { confirmSend = true }, Modifier.fillMaxWidth(), enabled = !analysing, icon = Icons.Default.AutoAwesome)
                null -> {}
                is AiService.Availability.NeedsConsent -> PrimaryButton("Turn on AI to analyse", { askAiConsent = true }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
                else -> {
                    Text(when (av) { is AiService.Availability.NeedsKey -> "Add your AI key to enable photo analysis."
                        is AiService.Availability.NeedsConsent -> "Allow AI features in Profile › Settings › AI features to enable photo analysis."
                        else -> "AI is paused right now. Try again later." }, style = MaterialTheme.typography.bodySmall, color = FD.Warning)
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Set up AI", { nav(R.AI_SETTINGS) }, Modifier.fillMaxWidth(), icon = Icons.Default.Settings)
                }
            }
            Disclaimer("AI-generated visual estimates may be wrong. Photo estimates depend on lighting and pose and are not measurements or a medical assessment. This app does not replace a doctor, dietitian or qualified fitness trainer.")
        }
    }

    if (confirmSend && photo != null) {
        val prev = snapshot?.previous
        ConfirmDialog("Send photo for analysis?",
            "This ${if (prev != null) "photo and your previous ${photo.pose} photo will" else "photo will"} be sent to Google Gemini for analysis. Google's terms apply. Nothing is stored by FitDecoded outside this phone." +
                " Your name is not included, only age, height and recent weight for context.",
            "Send & analyse", {
                analysing = true
                actions.run(onFinally = { analysing = false }) {
                    val p = profile
                    val ctxText = buildString {
                        p?.let { append("age ${Dates.age(it.dateOfBirthEpochDay)}, ${it.gender ?: "gender not given"}, height ${it.heightCm.fmt0()} cm. ") }
                        snapshot?.weight?.let { append("Weight ${it.weightKg.fmt1()} kg. ") }
                        snapshot?.weightChange?.let { append("Weight change since previous photo ${it.fmt1()} kg over ${snapshot?.daysSincePrevious} days. ") }
                    }
                    val result = ai.analyseBody(photo, prev, ctxText)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BodyAnalysisStore.save(photo, result) }
                    analysis = result
                }
            }, { confirmSend = false })
    }
    if (deleting && photo != null) ConfirmDialog("Delete photo?", "The photo and its analysis are permanently removed from this phone.", "Delete",
        { actions.run("Photo deleted", onDone = back) { repo.deletePhoto(photo) } }, { deleting = false }, destructive = true)
}

@Composable
private fun AnalysisBlock(title: String, lines: List<String>, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted, modifier = Modifier.padding(start = 24.dp, top = 2.dp)) }
    }
}
