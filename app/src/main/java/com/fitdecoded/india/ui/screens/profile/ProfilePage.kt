package com.fitdecoded.india.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates

private val PHOTO = 116.dp

/** Your profile, laid out like on a social app: a cover, your photo over its edge, your name, then your details. */
@Composable
fun ProfilePage(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val goal by repo.goal.collectAsStateWithLifecycle(null)
    val latest by repo.weightDao.observeLatest().collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val session by c.auth.session.collectAsStateWithLifecycle()
    val editPhoto = rememberProfilePhotoEditor()
    val p = profile ?: return
    val units = settings?.unitSystem ?: p.units

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) {
            FDHeroHeader(
                imageRes = AppR.drawable.hero_profile_identity, title = "", height = 150.dp,
                leading = { HeroIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", back) },
                actions = { HeroIconButton(Icons.Default.Settings, "Settings") { nav(R.settings()) } },
            )
            Box(Modifier.align(Alignment.BottomCenter).offset(y = PHOTO / 2).background(FD.Bg, CircleShape).padding(4.dp)) {
                ProfilePhotoButton(p.name, PHOTO, editPhoto)
            }
        }
        Spacer(Modifier.height(PHOTO / 2 + 10.dp))
        Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ProfileDetails.typed(p.name) ?: "Your profile", style = MaterialTheme.typography.headlineMedium, color = FD.Text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                goal?.let { Text(GoalMix.label(it.goals), style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted, textAlign = TextAlign.Center) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("Edit profile", { nav(R.EDIT_PROFILE) }, Modifier.weight(1f), icon = Icons.Default.Edit)
                SecondaryButton("Edit photo", editPhoto, Modifier.weight(1f), icon = Icons.Default.PhotoCamera)
            }
            ListCard(buildList {
                add { DetailRow(Icons.Default.Person, "Name", ProfileDetails.typed(p.name) ?: ProfileDetails.NOT_SET) }
                add { DetailRow(Icons.Default.Wc, "Gender", ProfileDetails.gender(p.gender) ?: ProfileDetails.NOT_SET) }
                if (c.auth.configured) add {
                    if (session == null) DetailRow(Icons.Default.Email, "Email", "Sign in to add") { nav(R.AUTH) }
                    else DetailRow(Icons.Default.Email, "Email", ProfileDetails.typed(session?.email) ?: ProfileDetails.NOT_SET)
                }
                add { DetailRow(Icons.Default.Cake, "Age", "${Dates.age(p.dateOfBirthEpochDay)} yrs") }
                add { DetailRow(Icons.Default.Height, "Height", Units.fmtHeight(p.heightCm, units)) }
                latest?.let { w -> add { DetailRow(Icons.Default.MonitorWeight, "Weight", Units.fmtWeight(w.weightKg, units)) } }
                add { DetailRow(Icons.Default.Restaurant, "Diet", DietType.of(p.dietType).label) }
                add { DetailRow(Icons.AutoMirrored.Filled.DirectionsRun, "Activity", ActivityLevel.of(p.activityLevel).label) }
            })
        }
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = FD.Icon, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (onClick != null) FD.Accent else FD.Text, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
