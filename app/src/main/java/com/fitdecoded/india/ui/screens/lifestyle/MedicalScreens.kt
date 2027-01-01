package com.fitdecoded.india.ui.screens.lifestyle

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fitdecoded.india.util.exact
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.domain.MedicineUses
import com.fitdecoded.india.notify.MedReminders
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.care.dial
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

val BLOOD_GROUPS = listOf("O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-", "Unknown")

val MED_FORMS = listOf(
    "tablet" to "Tablet",
    "capsule" to "Capsule",
    "syrup" to "Syrup",
    "drops" to "Drops",
    "inhaler" to "Inhaler",
    "injection" to "Injection",
    "cream" to "Cream",
    "other" to "Other",
)

private val FORM_DEFAULT_UNITS = mapOf(
    "tablet" to "tablet",
    "capsule" to "capsule",
    "syrup" to "ml",
    "drops" to "drop",
    "inhaler" to "puff",
    "injection" to "dose",
    "cream" to "app",
    "other" to "dose",
)

data class DueDoseEntry(
    val schedule: ItemSchedule,
    val itemType: String,
    val itemId: Long,
    val title: String,
    val subtitle: String,
    val dosage: String,
    val takenAtMs: Long?,
    val skipped: Boolean,
)

fun formatScheduleTime(hour: Int, minute: Int): String = "%02d:%02d".format(Locale.US, hour, minute)

/**
 * Builds today's chronological schedule combining active medications and supplements that have
 * enabled [ItemSchedule] entries matching [dayOfWeek] (ISO 1..7).
 */
internal fun buildTodayDoseList(
    dayOfWeek: Int,
    schedules: List<ItemSchedule>,
    meds: List<Medication>,
    sups: List<Supplement>,
    medIntakeToday: List<MedicationIntake>,
    supIntakeToday: List<SupplementIntake>,
): List<DueDoseEntry> {
    val activeMeds = meds.filter { it.isActive }.associateBy { it.id }
    val activeSups = sups.filter { it.isActive }.associateBy { it.id }
    val supTakesByItem = supIntakeToday.groupBy { it.supplementId }.mapValues { (_, list) -> list.sortedBy { it.timestamp } }
    val supCursor = mutableMapOf<Long, Int>()

    return schedules
        .filter { it.enabled && dayOfWeek in MedReminders.parseDaysMask(it.daysMask) }
        .sortedWith(compareBy({ it.hour * 60 + it.minute }, { it.id }))
        .mapNotNull { sched ->
            when (sched.itemType) {
                "medication" -> {
                    val m = activeMeds[sched.itemId] ?: return@mapNotNull null
                    val match = medIntakeToday.filter { it.scheduleId == sched.id }.maxByOrNull { it.timestamp }
                    DueDoseEntry(
                        schedule = sched,
                        itemType = "medication",
                        itemId = m.id,
                        title = m.name,
                        subtitle = listOfNotNull(sched.label.takeIf { it.isNotBlank() }, m.instructions.takeIf { it.isNotBlank() }).joinToString(" · "),
                        dosage = m.dosage.ifBlank { "${m.dosePerTake.exact()} ${m.unitLabel}" },
                        takenAtMs = match?.takeIf { it.status == "taken" }?.timestamp,
                        skipped = match?.status == "skipped",
                    )
                }
                "supplement" -> {
                    val sup = activeSups[sched.itemId] ?: return@mapNotNull null
                    val idx = supCursor.getOrDefault(sup.id, 0)
                    supCursor[sup.id] = idx + 1
                    val takes = supTakesByItem[sup.id].orEmpty()
                    val taken = takes.getOrNull(idx)
                    DueDoseEntry(
                        schedule = sched,
                        itemType = "supplement",
                        itemId = sup.id,
                        title = sup.name,
                        subtitle = listOfNotNull(sched.label.takeIf { it.isNotBlank() }, sup.userDirectedDose.takeIf { it.isNotBlank() }).joinToString(" · "),
                        dosage = "${sup.servingSize.exact()} ${sup.servingUnit}",
                        takenAtMs = taken?.timestamp,
                        skipped = false,
                    )
                }
                else -> null
            }
        }
}

/** Logs one dose from [buildTodayDoseList] as taken: the "Take" button on Today and Health. */
internal suspend fun takeDose(repo: com.fitdecoded.india.data.repo.FitRepository, dose: DueDoseEntry, supplements: List<com.fitdecoded.india.data.db.Supplement>, today: Long) {
    if (dose.itemType == "medication") repo.logMedicationIntake(dose.itemId, "taken", dose.schedule.id, today)
    else supplements.firstOrNull { it.id == dose.itemId }?.let { s ->
        repo.logIntake(com.fitdecoded.india.data.db.SupplementIntake(supplementId = s.id, epochDay = today, amount = s.servingSize))
    }
}

/** Compact Medical ID / ICE preview card reused across Care, Medical Profile, and Medications screens. */
@Composable
fun MedicalIdSummaryCard(
    profile: MedicalProfile?,
    foodAllergies: String = "",
    onEdit: (() -> Unit)? = null,
    compactActionLabel: String = "Edit Medical ID",
) {
    val ctx = LocalContext.current
    val hasAny = profile != null && listOf(
        profile.bloodGroup,
        profile.conditions,
        profile.drugAllergies,
        profile.emergencyContactName,
        profile.emergencyContactPhone,
        profile.doctorName,
    ).any { it.isNotBlank() }

    FDCard(onClick = onEdit, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MedicalInformation, null, tint = FD.Accent)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Medical ID & emergency (ICE)", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (hasAny) "Blood group, allergies, conditions & ICE contact" else "Store blood group, medical conditions, drug allergies & ICE",
                    style = MaterialTheme.typography.bodySmall,
                    color = FD.TextMuted,
                )
            }
            if (profile?.bloodGroup?.isNotBlank() == true) {
                Badge(profile.bloodGroup, FD.Error)
                if (onEdit != null) Spacer(Modifier.width(6.dp))
            }
            if (onEdit != null) Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
        }
        val mp = if (hasAny) profile else null
        if (mp != null) {
            Spacer(Modifier.height(10.dp))
            if (mp.drugAllergies.isNotBlank()) {
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(bottom = 4.dp)) {
                    Icon(Icons.Default.Warning, null, tint = FD.Error, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Drug allergies: ${mp.drugAllergies}", style = MaterialTheme.typography.bodySmall, color = FD.Error)
                }
            }
            if (foodAllergies.isNotBlank()) {
                Text("Food allergies: $foodAllergies", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
            }
            if (mp.conditions.isNotBlank()) {
                Text("Conditions: ${mp.conditions}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            if (mp.emergencyContactPhone.isNotBlank() || mp.doctorPhone.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mp.emergencyContactPhone.isNotBlank()) {
                        SecondaryButton(
                            "Call ICE" + if (mp.emergencyContactName.isNotBlank()) " (${mp.emergencyContactName})" else "",
                            { dial(ctx, mp.emergencyContactPhone) },
                            Modifier.weight(1f),
                            icon = Icons.Default.Call,
                            color = FD.Error,
                        )
                    }
                    if (mp.doctorPhone.isNotBlank()) {
                        SecondaryButton(
                            "Call Doctor",
                            { dial(ctx, mp.doctorPhone) },
                            Modifier.weight(1f),
                            icon = Icons.Default.LocalHospital,
                        )
                    }
                }
            }
        } else if (onEdit != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onEdit, contentPadding = PaddingValues(0.dp)) {
                Text(compactActionLabel, color = FD.Accent)
            }
        }
    }
}

/** Personal Medical ID, conditions, allergies, vaccinations, doctor & ICE contact form. */
@Composable
fun MedicalProfileScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val saved by repo.medicalProfile.collectAsStateWithLifecycle(null)
    val userProfile by repo.profile.collectAsStateWithLifecycle(null)

    var bloodGroup by remember(saved?.updatedAt) { mutableStateOf(saved?.bloodGroup ?: "") }
    var conditions by remember(saved?.updatedAt) { mutableStateOf(saved?.conditions ?: "") }
    var drugAllergies by remember(saved?.updatedAt) { mutableStateOf(saved?.drugAllergies ?: "") }
    var foodAllergies by remember(userProfile?.updatedAt) { mutableStateOf(userProfile?.allergies ?: "") }
    var pastSurgeries by remember(saved?.updatedAt) { mutableStateOf(saved?.pastSurgeries ?: "") }
    var vaccinations by remember(saved?.updatedAt) { mutableStateOf(saved?.vaccinations ?: "") }
    var doctorName by remember(saved?.updatedAt) { mutableStateOf(saved?.doctorName ?: "") }
    var doctorPhone by remember(saved?.updatedAt) { mutableStateOf(saved?.doctorPhone ?: "") }
    var iceName by remember(saved?.updatedAt) { mutableStateOf(saved?.emergencyContactName ?: "") }
    var iceRelation by remember(saved?.updatedAt) { mutableStateOf(saved?.emergencyContactRelation ?: "") }
    var icePhone by remember(saved?.updatedAt) { mutableStateOf(saved?.emergencyContactPhone ?: "") }
    var insurance by remember(saved?.updatedAt) { mutableStateOf(saved?.insuranceInfo ?: "") }
    var notes by remember(saved?.updatedAt) { mutableStateOf(saved?.notes ?: "") }

    val preview = MedicalProfile(
        bloodGroup = bloodGroup.trim(),
        conditions = conditions.trim(),
        drugAllergies = drugAllergies.trim(),
        emergencyContactName = iceName.trim(),
        emergencyContactRelation = iceRelation.trim(),
        emergencyContactPhone = icePhone.trim(),
        doctorName = doctorName.trim(),
        doctorPhone = doctorPhone.trim(),
    )

    ScreenScaffold("Medical info & ICE", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Your emergency info",
            subtitle = "Blood group, allergies and ICE contacts, saved offline",
            badge = "Medical ID",
            height = 104.dp,
        )
        Disclaimer("Stored privately on this phone (included only in encrypted backups you create). General personal record — not clinical medical advice.")
        MedicalIdSummaryCard(preview, foodAllergies.trim(), onEdit = null)

        SectionTitle("Blood group & clinical history")
        FDCard {
            Text("Blood group", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(BLOOD_GROUPS, bloodGroup.takeIf { it.isNotBlank() }, { it }, { bloodGroup = it })
            Spacer(Modifier.height(10.dp))
            TextInput(conditions, { conditions = it }, "Medical conditions (e.g. Asthma, Hypothyroidism)", singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TextInput(drugAllergies, { drugAllergies = it }, "Medicine / drug allergies (e.g. Penicillin, Sulfa)", singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TextInput(foodAllergies, { foodAllergies = it }, "Food allergies (synced with Nutrition)", singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TextInput(vaccinations, { vaccinations = it }, "Vaccinations (e.g. Tetanus 2024, Flu 2025)", singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            TextInput(pastSurgeries, { pastSurgeries = it }, "Past surgeries / hospitalizations / injuries", singleLine = false, minLines = 2)
        }

        SectionTitle("Emergency contact (ICE) & doctor")
        FDCard {
            TextInput(iceName, { iceName = it }, "Emergency contact name")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(iceRelation, { iceRelation = it }, "Relation (e.g. Spouse)", Modifier.weight(1f))
                TextInput(icePhone, { icePhone = it }, "ICE phone", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = FD.Border)
            Spacer(Modifier.height(10.dp))
            TextInput(doctorName, { doctorName = it }, "Primary doctor / clinic name")
            Spacer(Modifier.height(8.dp))
            TextInput(doctorPhone, { doctorPhone = it }, "Doctor / clinic phone")
        }

        SectionTitle("Insurance & additional notes")
        FDCard {
            TextInput(insurance, { insurance = it }, "Health insurance provider / policy ID (optional)")
            Spacer(Modifier.height(8.dp))
            TextInput(notes, { notes = it }, "Extra notes (implants, glasses power, instructions)", singleLine = false, minLines = 2)
        }

        PrimaryButton(
            "Save medical info",
            {
                actions.run("Medical info saved", guardKey = "save_med_profile", onDone = back) {
                    userProfile?.let { p ->
                        val cleanFood = foodAllergies.trim()
                        if (p.allergies != cleanFood) repo.updateProfile(p.copy(allergies = cleanFood))
                    }
                    repo.saveMedicalProfile(
                        MedicalProfile(
                            bloodGroup = bloodGroup,
                            conditions = conditions,
                            drugAllergies = drugAllergies,
                            pastSurgeries = pastSurgeries,
                            vaccinations = vaccinations,
                            doctorName = doctorName,
                            doctorPhone = doctorPhone,
                            emergencyContactName = iceName,
                            emergencyContactRelation = iceRelation,
                            emergencyContactPhone = icePhone,
                            insuranceInfo = insurance,
                            notes = notes,
                        ),
                    )
                }
            },
            Modifier.fillMaxWidth(),
            icon = Icons.Default.Save,
        )
    }
}

/** Hub for Today's Medication & Supplement Schedule plus full Medication list & stock tracking. */
@Composable
fun MedicationsScreen(nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    val today = rememberToday()
    val dow = remember(today) { Dates.date(today).dayOfWeek.value }

    val medProfile by repo.medicalProfile.collectAsStateWithLifecycle(null)
    val userProfile by repo.profile.collectAsStateWithLifecycle(null)
    val meds by repo.medications.collectAsStateWithLifecycle(emptyList())
    val sups by repo.supplementDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val schedules by repo.itemSchedules.collectAsStateWithLifecycle(emptyList())
    val medIntakeToday by repo.medicalDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())
    val supIntakeToday by repo.supplementDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())

    var adding by remember { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(Reminders.canNotify(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    val dueToday = remember(dow, schedules, meds, sups, medIntakeToday, supIntakeToday) {
        buildTodayDoseList(dow, schedules, meds, sups, medIntakeToday, supIntakeToday)
    }

    ScreenScaffold("Medications & schedule", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = if (dueToday.isEmpty()) "Nothing due today" else "${dueToday.size} due today",
            subtitle = "Dose reminders, a taken log and refill alerts",
            badge = "Medicines",
            height = 104.dp,
        )
        PrimaryButton("Add medicine", { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        Disclaimer("FitDecoded never prescribes medications or dosages. Record only prescriptions & instructions from your clinician, and double-check labels before every dose.")
        MedicalIdSummaryCard(medProfile, userProfile?.allergies.orEmpty(), onEdit = { nav(R.MEDICAL_PROFILE) })

        if (!canNotify && schedules.any { it.enabled }) {
            FDCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.NotificationsOff, null, tint = FD.Warning)
                    Spacer(Modifier.width(10.dp))
                    Text("Notifications are disabled, so scheduled dose alerts won't appear.", style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.weight(1f))
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Allow notifications", { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, Modifier.fillMaxWidth())
                }
            }
        }

        ExactAlarmCard(needed = schedules.any { it.enabled })

        SectionTitle("Today's schedule", action = "Supplements", onAction = { nav(R.SUPPLEMENTS) })
        if (dueToday.isEmpty()) {
            FDCard(padding = 14.dp) {
                Text("No scheduled doses for today yet.", style = MaterialTheme.typography.titleSmall)
                Text("Open any medication or supplement and tap + Add reminder to build your morning/evening routine.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
            }
        } else {
            dueToday.forEach { d ->
                FDCard(
                    onClick = {
                        if (d.itemType == "medication") nav(R.medication(d.itemId)) else nav(R.supplement(d.itemId))
                    },
                    padding = 12.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (d.takenAtMs != null) FD.Accent.copy(alpha = 0.16f) else FD.BgSecondary)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                formatScheduleTime(d.schedule.hour, d.schedule.minute),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (d.takenAtMs != null) FD.Accent else FD.Text,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Badge(if (d.itemType == "medication") "Med" else "Supp", if (d.itemType == "medication") FD.Accent2 else FD.Accent)
                            }
                            val detail = listOfNotNull(d.dosage.takeIf { it.isNotBlank() }, d.subtitle.takeIf { it.isNotBlank() }).joinToString(" · ")
                            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 2)
                        }
                        when {
                            d.takenAtMs != null -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(Dates.fmtTime(d.takenAtMs), style = MaterialTheme.typography.labelSmall, color = FD.Accent)
                                }
                            }
                            d.skipped -> Text("Skipped", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                            else -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (d.itemType == "medication") {
                                        IconButton({
                                            actions.run("Marked skipped") { repo.logMedicationIntake(d.itemId, "skipped", d.schedule.id, today) }
                                        }) { Icon(Icons.Default.Close, "Skip dose", tint = FD.TextFaint) }
                                    }
                                    PrimaryButton("Take", {
                                        actions.run("Logged ${d.title}") {
                                            takeDose(repo, d, sups, today)
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }

        SectionTitle("Medications (${meds.size})")
        if (meds.isEmpty()) {
            EmptyState(Icons.Default.Vaccines, "No medications added", "Tap + Add med to track prescriptions, dosage, refill stock & timed reminders.")
        }
        meds.forEach { m ->
            val medSchedules = schedules.filter { it.itemType == "medication" && it.itemId == m.id }
            val takesToday = medIntakeToday.count { it.medicationId == m.id && it.status == "taken" }
            val lowStock = m.stockCount != null && m.stockCount <= m.refillThreshold
            val scheduleText = when {
                m.isAsNeeded -> "As needed"
                medSchedules.isEmpty() -> "No reminders set · tap to add"
                else -> medSchedules.filter { it.enabled }.joinToString(", ") { formatScheduleTime(it.hour, it.minute) }
                    .ifBlank { "Reminders paused" }
            }
            FDCard(onClick = { nav(R.medication(m.id)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(m.name + if (m.dosage.isNotBlank()) " · ${m.dosage}" else "", style = MaterialTheme.typography.titleSmall)
                            if (!m.isActive) Badge("Paused", FD.TextMuted)
                            else if (lowStock) Badge("Refill soon", FD.Warning)
                        }
                        val line1 = listOfNotNull(
                            MED_FORMS.toMap()[m.form] ?: m.form,
                            m.instructions.takeIf { it.isNotBlank() },
                            m.stockCount?.let { "Stock ${it.exact()} ${m.unitLabel}" },
                        ).joinToString(" · ")
                        Text(line1, style = MaterialTheme.typography.bodySmall, color = if (lowStock) FD.Warning else FD.TextMuted)
                        m.useLine()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Text) }
                        Text("$scheduleText · taken today: $takesToday", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    if (m.isActive) {
                        PrimaryButton("Take", {
                            actions.run("Logged ${m.name}") { repo.logMedicationIntake(m.id, "taken", null, today) }
                        })
                    }
                }
            }
        }
    }

    if (adding) {
        var createdId by remember { mutableStateOf<Long?>(null) }
        MedicationDialog(null, { adding = false }) { m ->
            actions.run("Added ${m.name}", onDone = {
                adding = false
                createdId?.let { nav(R.medication(it)) }
            }) {
                createdId = repo.saveMedication(m)
                MedReminders.syncAll(ctx)
            }
        }
    }
}

@Composable
fun MedicationDialog(existing: Medication?, onDismiss: () -> Unit, onSave: (Medication) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var dosage by remember { mutableStateOf(existing?.dosage ?: "") }
    var form by remember { mutableStateOf(existing?.form ?: "tablet") }
    var unitLabel by remember { mutableStateOf(existing?.unitLabel ?: FORM_DEFAULT_UNITS[form] ?: "tablet") }
    var dosePerTake by remember { mutableStateOf(existing?.dosePerTake?.exact() ?: "1") }
    var instructions by remember { mutableStateOf(existing?.instructions ?: "") }
    var prescribedBy by remember { mutableStateOf(existing?.prescribedBy ?: "") }
    var stockStr by remember { mutableStateOf(existing?.stockCount?.exact() ?: "") }
    var refillStr by remember { mutableStateOf(existing?.refillThreshold?.exact() ?: "5") }
    var isAsNeeded by remember { mutableStateOf(existing?.isAsNeeded ?: false) }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var usedFor by remember { mutableStateOf(existing?.usedFor ?: "") }
    var useIsCommon by remember { mutableStateOf(existing?.usedForIsCommon ?: false) }
    // The name decides the suggestion, but never replaces what the user typed or what a prescription said.
    fun suggestUse(fallback: String = "") {
        if (usedFor.isNotBlank() && !useIsCommon) return
        usedFor = MedicineUses.find(name) ?: fallback
        useIsCommon = usedFor.isNotBlank()
    }
    val ctx = LocalContext.current
    val actions = rememberActions()
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf(false) }

    FDBottomSheet(
        onDismiss = onDismiss,
        title = if (existing == null) "Add medication" else "Edit medication",
    ) {
        Column(Modifier.weight(1f, fill = false).heightIn(max = 480.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (existing == null) {
                ScanFromPhotoButtons("Fill from strip / prescription", scanning, { uri ->
                    scanning = true
                    actions.run(guardKey = "scan_medication", onFinally = { scanning = false }) {
                        val r = com.fitdecoded.india.ai.DocumentScan.readMedication(ctx.container.ai, uri)
                        name = r.name; if (r.dosage.isNotBlank()) dosage = r.dosage
                        form = r.form; unitLabel = FORM_DEFAULT_UNITS[r.form] ?: "dose"
                        if (r.instructions.isNotBlank()) instructions = r.instructions
                        if (r.prescribedBy.isNotBlank()) prescribedBy = r.prescribedBy
                        if (r.writtenUse.isNotBlank()) { usedFor = r.writtenUse; useIsCommon = false } else suggestUse(r.commonUse)
                        scanned = true
                    }
                }, busyLabel = "Reading medicine…")
                if (scanned) Text("Filled from the photo. Check the name and strength against the pack before saving.",
                    style = MaterialTheme.typography.bodySmall, color = FD.Accent)
            }
            TextInput(name, { name = it; suggestUse() }, "Medication name (e.g. Metformin)")
            TextInput(usedFor, { usedFor = it; useIsCommon = false }, "Used for (e.g. High blood pressure)", singleLine = false,
                supportingText = if (useIsCommon) "Common use, filled in for you. Change it if you take it for something else."
                    else "Helps if you forget why you take it or lose the prescription.")
            TextInput(dosage, { dosage = it }, "Strength / dose (e.g. 500 mg, 50 mcg)")
            Text("Form", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            ChoiceChips(MED_FORMS.map { it.first }, form, { k -> MED_FORMS.toMap()[k] ?: k }, { newForm ->
                val oldDefault = FORM_DEFAULT_UNITS[form]
                form = newForm
                if (unitLabel == oldDefault || unitLabel.isBlank()) unitLabel = FORM_DEFAULT_UNITS[newForm] ?: "dose"
            }, scrollable = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(dosePerTake, { dosePerTake = it }, "Qty / dose", Modifier.weight(1f))
                TextInput(unitLabel, { unitLabel = it }, "Unit", Modifier.weight(1f))
            }
            TextInput(instructions, { instructions = it }, "Timing rule (e.g. After breakfast, With food)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(stockStr, { stockStr = it }, "Current stock", Modifier.weight(1f), unitLabel)
                NumberField(refillStr, { refillStr = it }, "Refill alert at", Modifier.weight(1f), unitLabel)
            }
            TextInput(prescribedBy, { prescribedBy = it }, "Prescribed by (doctor, optional)")
            FDSwitchRow("As needed only", isAsNeeded, { isAsNeeded = it })
            if (existing != null) {
                FDSwitchRow("Currently taking (active)", isActive, { isActive = it })
            }
            TextInput(notes, { notes = it }, "Notes (optional)", singleLine = false, minLines = 2)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton(
                "Save",
                {
                    onSave(
                        (existing ?: Medication(name = "")).copy(
                            name = name.trim(),
                            dosage = dosage.trim(),
                            form = form,
                            unitLabel = unitLabel.trim().ifBlank { "dose" },
                            dosePerTake = dosePerTake.toDoubleOrNull() ?: 1.0,
                            instructions = instructions.trim(),
                            prescribedBy = prescribedBy.trim(),
                            stockCount = stockStr.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
                            refillThreshold = refillStr.toDoubleOrNull() ?: 5.0,
                            isAsNeeded = isAsNeeded,
                            isActive = isActive,
                            notes = notes.trim(),
                            usedFor = usedFor.trim(),
                            usedForIsCommon = useIsCommon,
                        ),
                    )
                },
                Modifier.weight(1f),
                enabled = name.isNotBlank(),
            )
        }
    }
}

@Composable
fun MedicationDetailScreen(id: Long, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val today = rememberToday()
    var med by remember { mutableStateOf<Medication?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, refresh) { med = repo.medicalDao.getMedication(id); missing = med == null }

    val intake by repo.medicalDao.observeMedicationIntake(id).collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }
    var refilling by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val m = med ?: run { if (missing) MissingItemScreen("Medicine", back); return }
    val lowStock = m.stockCount != null && m.stockCount <= m.refillThreshold

    ScreenScaffold(m.name, back, actions = {
        IconButton({ editing = true }) { Icon(Icons.Default.Edit, "Edit") }
        IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete") }
    }) {
        FDCard {
            KpiRow(2) {
                StatTile("Dose", m.dosage.ifBlank { "${m.dosePerTake.exact()} ${m.unitLabel}" }, Modifier, sub = MED_FORMS.toMap()[m.form] ?: m.form)
                StatTile(
                    "Stock left",
                    m.stockCount?.exact() ?: "–",
                    Modifier,
                    if (m.stockCount != null) m.unitLabel else "",
                    accent = if (lowStock) FD.Warning else FD.Text,
                )
            }
            m.useLine()?.let { use ->
                Text(use, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                if (m.usedFor.isBlank() || m.usedForIsCommon) Text(
                    "This is the common use, not from your prescription. Tap Edit if you take it for something else, and ask your doctor or pharmacist if you're not sure.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted,
                )
            }
            if (m.instructions.isNotBlank()) Text("Instructions: ${m.instructions}", style = MaterialTheme.typography.bodySmall, color = FD.Accent, modifier = Modifier.padding(top = 8.dp))
            if (m.prescribedBy.isNotBlank()) Text("Prescribed by: ${m.prescribedBy}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 2.dp))
            if (m.notes.isNotBlank()) Text("Notes: ${m.notes}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 2.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Take dose", {
                actions.run("Logged ${m.name}", onDone = { refresh++ }) { repo.logMedicationIntake(m.id, "taken", null, today) }
            }, Modifier.weight(1f), icon = Icons.Default.Check)
            SecondaryButton("+ Refill", { refilling = true }, Modifier.weight(1f), icon = Icons.Default.AddCircleOutline)
        }

        ItemSchedulesSection(
            itemType = "medication",
            itemId = m.id,
            emptyHint = if (m.isAsNeeded) "Marked as needed. Add a timed reminder anytime if you move to a daily schedule." else "Add one or more daily/weekday reminder times for this medication.",
        )

        SectionTitle("Recent dose history")
        if (intake.isEmpty()) Text("No doses logged yet.", color = FD.TextFaint)
        intake.take(25).forEach { i ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${Dates.fmtDow(i.epochDay)} ${Dates.fmtTime(i.timestamp)}", Modifier.weight(1f), color = FD.TextMuted)
                Text(if (i.status == "skipped") "Skipped" else "Taken ${i.doseLabel}".trim(), color = if (i.status == "skipped") FD.TextFaint else FD.Accent, style = MaterialTheme.typography.bodySmall)
                ConfirmDeleteButton("this dose", { actions.run(onDone = { refresh++ }) { repo.deleteMedicationIntake(i) }; actions.undoable("Dose removed") { repo.restoreMedicationIntake(i); refresh++ } }, icon = Icons.Default.Close)
            }
        }
    }

    if (editing) {
        MedicationDialog(m, { editing = false }) { updated ->
            actions.run("Saved", onDone = { editing = false; refresh++ }) {
                repo.saveMedication(updated)
                MedReminders.syncAll(ctx)
            }
        }
    }
    if (deleting) {
        ConfirmDialog(
            "Delete ${m.name}?",
            "Its dose history and scheduled reminders will also be removed.",
            "Delete",
            {
                actions.run("Deleted", onDone = back) {
                    val existingScheds = repo.medicalDao.enabledSchedules().filter { it.itemType == "medication" && it.itemId == m.id }
                    existingScheds.forEach { MedReminders.cancel(ctx, it.id) }
                    repo.deleteMedication(m)
                }
            },
            { deleting = false },
            destructive = true,
        )
    }
    if (refilling) {
        var qtyStr by remember { mutableStateOf("30") }
        AlertDialog(
            onDismissRequest = { refilling = false },
            containerColor = FD.Panel,
            title = { Text("Add refill stock") },
            text = { NumberField(qtyStr, { qtyStr = it }, "Quantity to add", Modifier.fillMaxWidth(), m.unitLabel) },
            confirmButton = {
                val qty = qtyStr.toDoubleOrNull()
                TextButton(
                    {
                        if (qty != null && qty > 0) {
                            actions.run("Stock updated", onDone = { refilling = false; refresh++ }) {
                                repo.saveMedication(m.copy(stockCount = (m.stockCount ?: 0.0) + qty))
                            }
                        }
                    },
                    enabled = qty != null && qty > 0,
                ) { Text("Add", color = FD.Accent) }
            },
            dismissButton = { TextButton({ refilling = false }) { Text("Cancel") } },
        )
    }
}

/**
 * Reusable per-item dose reminder list + creation/edit dialog shared between
 * [MedicationDetailScreen] and [SupplementDetailScreen].
 */
@Composable
fun ItemSchedulesSection(
    itemType: String,
    itemId: Long,
    emptyHint: String,
) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val schedules by repo.medicalDao.observeSchedulesFor(itemType, itemId).collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<ItemSchedule?>(null) }
    var adding by remember { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(Reminders.canNotify(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    SectionTitle("Dose reminders (${schedules.size})", action = "+ Add", onAction = { adding = true })
    if (!canNotify && schedules.any { it.enabled } && Build.VERSION.SDK_INT >= 33) {
        FDCard(padding = 12.dp) {
            Text("Enable notifications so dose alerts fire on time.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
            Spacer(Modifier.height(6.dp))
            PrimaryButton("Allow notifications", { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, Modifier.fillMaxWidth())
        }
    }
    ExactAlarmCard(needed = schedules.any { it.enabled })
    if (schedules.isEmpty()) {
        FDCard(onClick = { adding = true }, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AlarmAdd, null, tint = FD.Accent)
                Spacer(Modifier.width(10.dp))
                Text(emptyHint, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.weight(1f))
            }
        }
    } else {
        schedules.forEach { s ->
            FDCard(onClick = { editing = s }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(formatScheduleTime(s.hour, s.minute), style = MaterialTheme.typography.titleMedium, color = if (s.enabled) FD.Accent else FD.TextMuted)
                            if (s.label.isNotBlank()) Text(s.label, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(MedReminders.formatDaysMask(s.daysMask), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    Switch(
                        s.enabled,
                        { on ->
                            if (on && !canNotify && Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            actions.run {
                                repo.saveItemSchedule(s.copy(enabled = on))
                                if (!on) MedReminders.cancel(ctx, s.id)
                                MedReminders.syncAll(ctx)
                            }
                        },
                        Modifier.semantics { contentDescription = com.fitdecoded.india.ui.i18n.Translator.lookup("Reminder at ${formatScheduleTime(s.hour, s.minute)}") },
                        colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent),
                    )
                    ConfirmDeleteButton("this reminder", {
                        actions.run("Reminder removed") {
                            MedReminders.cancel(ctx, s.id)
                            repo.deleteItemSchedule(s)
                        }
                    })
                }
            }
        }
    }

    if (adding || editing != null) {
        ScheduleDialog(
            existing = editing,
            itemType = itemType,
            itemId = itemId,
            onDismiss = { adding = false; editing = null },
        ) { saved ->
            if (saved.enabled && !canNotify && Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            actions.run("Reminder saved", onDone = { adding = false; editing = null }) {
                repo.saveItemSchedule(saved)
                MedReminders.syncAll(ctx)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleDialog(
    existing: ItemSchedule?,
    itemType: String,
    itemId: Long,
    onDismiss: () -> Unit,
    onSave: (ItemSchedule) -> Unit,
) {
    var seedHour by remember { mutableIntStateOf(existing?.hour ?: 8) }
    var seedMinute by remember { mutableIntStateOf(existing?.minute ?: 30) }
    var clockKey by remember { mutableIntStateOf(0) }
    val st = key(clockKey) { rememberTimePickerState(seedHour, seedMinute, true) }
    var label by remember { mutableStateOf(existing?.label ?: "") }
    var selectedDays by remember { mutableStateOf(MedReminders.parseDaysMask(existing?.daysMask ?: "1,2,3,4,5,6,7")) }
    val presets = remember(itemType) {
        if (itemType == "medication") listOf("Before breakfast", "After breakfast", "With lunch", "After dinner", "Before bed")
        else listOf("Morning", "Pre-workout", "Post-workout", "With dinner", "Before bed")
    }

    FDBottomSheet(
        onDismiss = onDismiss,
        title = if (existing == null) "Add dose reminder" else "Edit reminder",
    ) {
        Column(Modifier.weight(1f, fill = false).heightIn(max = 500.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("Morning 8:00", 8, 0), Triple("Lunch 13:00", 13, 0), Triple("Night 21:00", 21, 0)).forEach { (lbl, h, m) ->
                    FDChip(lbl, st.hour == h && st.minute == m) {
                        seedHour = h; seedMinute = m; clockKey++
                    }
                }
            }
            TimePicker(st)
            TextInput(label, { label = it }, "Label (optional, e.g. After food)")
            ChoiceChips(presets, label.takeIf { it in presets }, { it }, { label = it }, scrollable = true)
            Text("Repeat days", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { day ->
                    val active = day in selectedDays
                    val short = DayOfWeek.of(day).getDisplayName(TextStyle.NARROW, Locale.getDefault())
                    Box(
                        Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) FD.Accent else FD.BgSecondary)
                            .clickable {
                                selectedDays = if (active) {
                                    if (selectedDays.size > 1) selectedDays - day else selectedDays
                                } else selectedDays + day
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(short, color = if (active) FD.OnAccent else FD.TextMuted, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton(
                "Save",
                {
                    onSave(
                        (existing ?: ItemSchedule(itemType = itemType, itemId = itemId, hour = st.hour, minute = st.minute)).copy(
                            hour = st.hour,
                            minute = st.minute,
                            label = label.trim(),
                            daysMask = selectedDays.sorted().joinToString(",").ifBlank { "1,2,3,4,5,6,7" },
                            enabled = existing?.enabled ?: true,
                        ),
                    )
                },
                Modifier.weight(1f),
            )
        }
    }
}
