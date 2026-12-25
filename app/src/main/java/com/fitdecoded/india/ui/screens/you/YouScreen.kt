package com.fitdecoded.india.ui.screens.you

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.HeroIconButton
import com.fitdecoded.india.ui.components.ProfileAvatar
import com.fitdecoded.india.ui.components.SegmentBar
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.lifestyle.HealthHubScreen
import com.fitdecoded.india.ui.screens.progress.ProgressScreen

enum class YouSection(val label: String) { PROGRESS("Progress"), HEALTH("Health") }

/**
 * The You tab: everything about your body in one place. Progress (weight, measurements, photos, reports) and
 * Health (readiness, sleep, medicines, labs) sit behind one switch under the photo header, with your profile,
 * search and settings in the header itself.
 */
@Composable
fun YouScreen(nav: (String) -> Unit, initial: YouSection = YouSection.PROGRESS) {
    val repo = LocalContext.current.container.repo
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    var section by rememberSaveable(initial) { mutableStateOf(initial) }

    val picture: @Composable () -> Unit = {
        ProfileAvatar(profile?.name, 42.dp, Modifier.clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Open profile, goals and account") { nav(R.PROFILE) })
    }
    val actions: @Composable RowScope.() -> Unit = {
        com.fitdecoded.india.ui.screens.log.JumpButton(nav, onPhoto = true)
        HeroIconButton(Icons.Default.Settings, "Settings") { nav(R.SETTINGS) }
    }
    val switch: @Composable () -> Unit = { SegmentBar(YouSection.entries, section, { it.label }, { section = it }) }
    when (section) {
        YouSection.PROGRESS -> ProgressScreen(nav, picture, actions, switch)
        YouSection.HEALTH -> HealthHubScreen(nav, picture, actions, switch)
    }
}
