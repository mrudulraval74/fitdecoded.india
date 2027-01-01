package com.fitdecoded.india.owner

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.fitdecoded.india.ui.i18n.Phrases
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.PrimaryButton
import com.fitdecoded.india.ui.components.fieldColors
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

/** Settings card where a gym member enters the referral code their gym gave them. */
@Composable
fun GymReferralCard() {
    val c = LocalContext.current.container
    if (!c.owner.configured) return
    val state by c.owner.state.collectAsStateWithLifecycle()
    if (!state.referralsEnabled && state.gym == null) return

    FDCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FitnessCenter, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Gym referral code", style = MaterialTheme.typography.titleSmall)
                Text(state.gym?.let { "This phone is linked to ${Phrases.keep(it.name)} (${Phrases.keep(it.code)})" } ?: "Did a gym suggest FitDecoded? Enter their code.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        if (state.gym == null) {
            Spacer(Modifier.height(8.dp))
            GymCodeEntry()
        }
    }
}

/**
 * Code box with live feedback ("✓ This phone is linked to MP Fitness"). Used in onboarding and Settings. Hidden once linked, and
 * replaced by a note once the code window (N days after install, set by the owner) has closed.
 */
@Composable
fun GymCodeEntry(onLinked: (String) -> Unit = {}) {
    val c = LocalContext.current.container
    val state by c.owner.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var linked by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val gym = state.gym
    if (gym != null || linked != null) {
        // The link belongs to this install, not the account (FIT-51), so a second account on the phone sees it too.
        Text("✓ This phone is linked to ${Phrases.keep((gym?.name ?: linked).toString())}", style = MaterialTheme.typography.bodyMedium, color = FD.Accent)
        return
    }
    val until = state.referralOpenUntil
    if (until != null && until < System.currentTimeMillis()) {
        Text("Gym codes can only be added in the first weeks after installing, and that time has passed. Ask FitDecoded support if your gym should be linked.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(code, { code = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(16); error = null }, Modifier.fillMaxWidth(),
            label = { Text("Gym code") }, singleLine = true, colors = fieldColors(), isError = error != null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
        PrimaryButton(if (busy) "Checking…" else "Apply code", {
            busy = true; error = null
            scope.launch {
                try { val name = c.owner.claimReferral(code); linked = name; onLinked(name) }
                catch (e: Exception) { error = e.message ?: "Couldn't apply the code." }
                busy = false
            }
        }, Modifier.fillMaxWidth(), enabled = !busy && code.length >= 4)
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Error) }
        until?.let {
            val days = ((it - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
            Text("You can add a code for $days more day${if (days == 1L) "" else "s"}.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        }
        Text("Only an anonymous install ID (and your account, if signed in) is shared with the FitDecoded server, never your health data.",
            style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    }
}

/** Owner announcement (home screen) and "update available" hint, both set from the owner console. */
@Composable
fun OwnerNotices() {
    val ctx = LocalContext.current
    val c = ctx.container
    if (!c.owner.configured) return
    val state by c.owner.state.collectAsStateWithLifecycle()
    var dismissed by rememberSaveable { mutableStateOf(false) }
    val a = state.announcement
    if (a != null && !dismissed) {
        FDCard(padding = 12.dp, onClick = a.url?.let { u -> { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } } }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Campaign, null, tint = FD.Accent); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    if (a.title.isNotBlank()) Text(a.title, style = MaterialTheme.typography.titleSmall)
                    if (a.message.isNotBlank()) Text(a.message, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                TextButton({ dismissed = true }) { Text("Hide") }
            }
        }
    }
    if (state.latestVersionCode > BuildConfig.VERSION_CODE && state.minVersionCode <= BuildConfig.VERSION_CODE) {
        FDCard(padding = 12.dp, onClick = { openStore(ctx) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, null, tint = FD.Accent); Spacer(Modifier.width(10.dp))
                Text("A new version of FitDecoded is available. Tap to update.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Blocking dialog when the owner requires a newer version. */
@Composable
fun ForceUpdateDialog() {
    val ctx = LocalContext.current
    val c = ctx.container
    if (!c.owner.configured) return
    val state by c.owner.state.collectAsStateWithLifecycle()
    if (state.minVersionCode <= BuildConfig.VERSION_CODE) return
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Update needed") },
        text = { Text("This version of FitDecoded is no longer supported. Please update to keep using the app. Your data stays on your phone.") },
        confirmButton = { TextButton({ openStore(ctx) }) { Text("Update") } },
    )
}

private fun openStore(ctx: android.content.Context) {
    val pkg = ctx.packageName
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
