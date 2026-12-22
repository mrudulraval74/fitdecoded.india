package com.fitdecoded.india.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

/** State of the two required agreements (privacy policy, health data on this phone). */
class PolicyChecks {
    var policy by mutableStateOf(false)
    var health by mutableStateOf(false)
    val ready get() = policy && health
}

/**
 * The two agreements every user gives before using the app: the privacy policy (with a link to read it) and storing
 * health data on this phone for personalised suggestions. Saving them (settings.acceptPolicy) also records them in
 * the server's consent ledger, without any health data.
 */
@Composable
fun PolicyConsentChecks(checks: PolicyChecks) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ConsentRow(checks.policy, { checks.policy = it }, "I've read and agree to the Privacy policy.")
        TextButton({ ctx.startActivity(Intent(ctx, com.fitdecoded.india.PrivacyPolicyActivity::class.java)) }, contentPadding = PaddingValues(start = 48.dp)) {
            Text("Read the Privacy policy", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
        }
        ConsentRow(checks.health, { checks.health = it },
            "I agree that FitDecoded stores my health details (conditions, medicines, vitals, food and workouts) on this phone and uses them to tailor and safety-check my workouts and meals.")
        Text("Your health data stays on this phone. If you turn on cloud sync, it's encrypted on your phone first, so we can't read it. Our server keeps only your account, purchases and a record of what you agreed to.",
            style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(start = 48.dp))
    }
}

@Composable
private fun ConsentRow(checked: Boolean, onChange: (Boolean) -> Unit, text: String) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Checkbox(checked, onChange, colors = CheckboxDefaults.colors(checkedColor = FD.Accent))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
    }
}

/**
 * Full-screen notice shown to existing users when the privacy policy changed ([com.fitdecoded.india.data.prefs.Policy.VERSION])
 * or they haven't agreed to it on this phone yet. The app can't be used until they agree.
 */
@Composable
fun PolicyUpdateScreen() {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val checks = remember { PolicyChecks() }
    var busy by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler {}
    Box(Modifier.fillMaxSize().background(FD.Bg).clickable(enabled = false) {}) {
        Column(Modifier.fillMaxSize().verticalScrollSafe().systemBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Default.Lock, null, tint = FD.Accent, modifier = Modifier.size(36.dp))
            Text("We've updated our Privacy policy", style = MaterialTheme.typography.headlineSmall)
            Text("What's new: we now keep a record of the consents you give or withdraw (just the yes/no and the date, never your health data), " +
                "and workouts and meal plans are safety-checked against the conditions, medicines and vitals you enter. That check runs only on your phone.",
                style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
            PolicyConsentChecks(checks)
            PrimaryButton("Agree and continue", {
                busy = true
                scope.launch { c.settings.acceptPolicy(healthData = true); busy = false }
            }, Modifier.fillMaxWidth(), enabled = checks.ready && !busy)
            Text("If you don't agree, you can uninstall the app, which removes all its data from this phone, or write to support@veriqontechnologies.in.",
                style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        }
    }
}
