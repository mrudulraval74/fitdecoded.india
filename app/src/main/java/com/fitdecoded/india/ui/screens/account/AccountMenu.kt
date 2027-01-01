package com.fitdecoded.india.ui.screens.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.AppContainer
import com.fitdecoded.india.auth.CloudSync
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Phrases
import com.fitdecoded.india.ui.i18n.tr
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.profile.ProfileDetails
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** What signing out now would leave behind, from least to most serious. */
enum class SignOutRisk {
    /** Everything on this phone is in the cloud too. */
    NONE,
    /** Sync is off, so this phone may hold the only copy. */
    NO_CLOUD_COPY,
    /** Recent changes haven't been uploaded yet. */
    NOT_UPLOADED,
    /** The phone and cloud copies differ and haven't been combined. */
    NOT_COMBINED;

    companion object {
        fun of(state: CloudSync.State, pending: Boolean): SignOutRisk = when {
            state == CloudSync.State.OFF -> NO_CLOUD_COPY
            state == CloudSync.State.CONFLICT || state == CloudSync.State.UPDATE_AVAILABLE -> NOT_COMBINED
            // "Pending" is already cleared while an upload is still running.
            pending || state == CloudSync.State.SYNCING -> NOT_UPLOADED
            else -> NONE
        }
    }
}

private fun AppContainer.signOutRisk() = SignOutRisk.of(sync.status.value.state, sync.pending.value)

/**
 * Asks before signing out. Signing out never deletes data from the phone, but it stops sync and forgets the sync
 * passphrase, so changes that aren't in the cloud yet are pointed out first, with a way to save them.
 */
@Composable
fun SignOutDialog(nav: (String) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    // Fixed while the dialog is open, so the buttons don't change under the finger when a background sync ends.
    var risk by remember { mutableStateOf(c.signOutRisk()) }
    var busy by remember { mutableStateOf(false) }
    var syncFailed by remember { mutableStateOf(false) }

    suspend fun AppContainer.leave() {
        withContext(NonCancellable) { sync.reset(); auth.signOut() }
    }
    fun signOut(accepted: SignOutRisk) {
        // Something changed since the dialog opened: show the new warning instead of signing out.
        val now = c.signOutRisk()
        if (now > accepted) { risk = now; return }
        busy = true
        actions.run("Signed out", onDone = onDismiss, onFinally = { busy = false }, guardKey = "sign_out") { leave() }
    }
    fun syncThenSignOut() {
        busy = true; syncFailed = false
        actions.run(onFinally = { busy = false }, guardKey = "sign_out") {
            sync.syncNow()
            val now = signOutRisk()
            if (now == SignOutRisk.NONE) { leave(); onDismiss() }
            else {
                risk = now
                syncFailed = now == SignOutRisk.NOT_UPLOADED
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = FD.Panel,
        title = {
            Text(when (risk) {
                SignOutRisk.NOT_COMBINED -> "Combine your data first"
                SignOutRisk.NOT_UPLOADED -> "Not everything is synced yet"
                else -> "Sign out?"
            })
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Inside the dialog: a message on the page would be dimmed behind it.
                if (syncFailed) Text("Couldn't sync yet, so you're still signed in. Check your internet and try again.", color = FD.Error)
                Text(when (risk) {
                    SignOutRisk.NONE -> "Your data is synced and also stays on this phone. You'll need your sync passphrase to turn sync on again."
                    SignOutRisk.NO_CLOUD_COPY -> "Cloud sync is off, so your latest data is only on this phone. It stays here for when you sign in again, but don't uninstall the app without a backup."
                    SignOutRisk.NOT_UPLOADED -> "Your latest changes are only on this phone. Sync them before you sign out, so you can see them on another phone too. You'll need your sync passphrase to turn sync on again."
                    SignOutRisk.NOT_COMBINED -> "The data on this phone and in the cloud is different and hasn't been combined. Do that before you sign out. If you sign out now, both copies stay as they are, and you'll need your sync passphrase to combine them later."
                }, color = FD.TextMuted)
            }
        },
        confirmButton = {
            when (risk) {
                SignOutRisk.NONE, SignOutRisk.NO_CLOUD_COPY -> DialogAction("Sign out", !busy) { signOut(risk) }
                SignOutRisk.NOT_UPLOADED -> DialogAction("Sync and sign out", !busy) { syncThenSignOut() }
                SignOutRisk.NOT_COMBINED -> DialogAction("Open cloud sync", !busy) { onDismiss(); nav(R.ACCOUNT) }
            }
        },
        dismissButton = {
            if (risk >= SignOutRisk.NOT_UPLOADED) TextButton({ signOut(risk) }, enabled = !busy) { Text("Sign out anyway", color = FD.Error) }
            TextButton(onDismiss, enabled = !busy) { Text("Cancel", color = FD.TextMuted) }
        },
    )
}

@Composable
private fun DialogAction(label: String, enabled: Boolean, onClick: () -> Unit) =
    TextButton(onClick, enabled = enabled) { Text(label, color = FD.Accent, fontWeight = FontWeight.Bold) }

/**
 * Your picture in the header of Today and You. A tap opens a short account menu: who is signed in, Settings,
 * cloud sync and Sign out. Builds without accounts have nothing to show there, so they open Settings directly.
 */
@Composable
fun ProfileMenuButton(name: String?, gender: String?, nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val session by c.auth.session.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    val hasMenu = c.auth.configured && session != null

    ProfileAvatar(name, 42.dp, Modifier.clip(CircleShape)
        .clickable(role = Role.Button, onClickLabel = if (hasMenu) "Open account menu" else "Open profile and settings") {
            if (hasMenu) open = true else nav(R.settings())
        })

    if (open) FDBottomSheet({ open = false }) {
        fun go(route: String) { open = false; nav(route) }
        Row(Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Open your profile") { go(R.PROFILE) },
            verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(name, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (!name.isNullOrBlank()) Text(Phrases.keep(name), style = MaterialTheme.typography.titleLarge)
                ProfileDetails.gender(gender)?.let { Text(tr(it), style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted) }
                session?.email?.let { Text(Phrases.keep(it), style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted) }
                SyncStatusLine(modifier = Modifier.padding(top = 4.dp))
            }
            Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint, modifier = Modifier.padding(end = 13.dp))
        }
        Column {
            FoldRows(listOf(
                { ListRow(Icons.Default.Settings, "Settings", "Profile, goals, units, reminders and privacy") { go(R.settings()) } },
                { ListRow(Icons.Default.CloudSync, "Account and cloud sync", "Sync, backup and delete account") { go(R.ACCOUNT) } },
                { ListRow(Icons.AutoMirrored.Filled.Logout, "Sign out", tint = FD.Error, trailing = {}) { open = false; signingOut = true } },
            ))
        }
    }
    if (signingOut) SignOutDialog(nav) { signingOut = false }
}
