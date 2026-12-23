package com.fitdecoded.india.ui.screens.you

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.ProfileAvatar
import com.fitdecoded.india.ui.components.SegmentBar
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.lifestyle.HealthHubScreen
import com.fitdecoded.india.ui.screens.progress.ProgressScreen
import com.fitdecoded.india.ui.theme.FD

enum class YouSection(val label: String) { PROGRESS("Progress"), HEALTH("Health") }

/**
 * The Progress and Health tabs (and, with [showSwitch], one page holding both): everything about your body in one place. Progress (weight, measurements, photos,
 * reports) and Health (readiness, sleep, meds, labs) sit behind one switch, with Profile and Settings
 * one tap away in the header instead of hidden behind the Home avatar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouScreen(nav: (String) -> Unit, initial: YouSection = YouSection.PROGRESS, showSwitch: Boolean = true) {
    val repo = LocalContext.current.container.repo
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    var section by rememberSaveable(initial) { mutableStateOf(initial) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                        .clickable(role = Role.Button, onClickLabel = "Open profile") { nav(R.PROFILE) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(profile?.name, 44.dp, Modifier.clip(CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(profile?.name?.takeIf { it.isNotBlank() } ?: "You", style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Profile, goals & account", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                }
                com.fitdecoded.india.ui.screens.log.JumpButton(nav)
                IconButton({ nav(R.SETTINGS) }) { Icon(Icons.Default.Settings, "Settings", tint = FD.TextMuted) }
            }
            if (showSwitch) Box(Modifier.padding(end = 8.dp)) {
                SegmentBar(YouSection.entries, section, { it.label }, { section = it })
            }
        }
        // The embedded screens draw full-bleed photo headers that pad for the status bar themselves;
        // our header already sits below it, so mark that inset as used.
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.statusBars)) {
            androidx.compose.runtime.CompositionLocalProvider(com.fitdecoded.india.ui.components.LocalHeroTitleHidden provides showSwitch) {
                when (section) {
                    YouSection.PROGRESS -> ProgressScreen(nav)
                    YouSection.HEALTH -> HealthHubScreen(nav)
                }
            }
        }
    }
}
