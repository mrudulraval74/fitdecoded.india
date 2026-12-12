package com.fitdecoded.india.ui.screens.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD

/** True while the user has FITDECODED Pro. */
@Composable
fun rememberIsPro(): Boolean {
    val pro by LocalContext.current.container.billing.isPro.collectAsStateWithLifecycle()
    return pro
}

/** Runs Pro-only actions (share, import, ...) or, for free users, opens the paywall for that feature. */
class ProGuard internal constructor(val isPro: Boolean, private val showPaywall: (ProPlans.Feature) -> Unit) {
    fun run(feature: ProPlans.Feature, action: () -> Unit) { if (isPro) action() else showPaywall(feature) }
}

/** A [ProGuard] for this screen. The paywall opens over the current screen, so no navigation is needed. */
@Composable
fun rememberProGuard(): ProGuard {
    val isPro = rememberIsPro()
    var locked by remember { mutableStateOf<ProPlans.Feature?>(null) }
    locked?.let { f ->
        Dialog({ locked = null }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = FD.Bg) { PaywallScreen({ locked = null }, lockedFeature = f) }
        }
    }
    return ProGuard(isPro) { locked = it }
}

/** Small lime "PRO" pill, shown on buttons that lead to a Pro feature. */
@Composable
fun ProBadge(modifier: Modifier = Modifier) {
    Text("PRO", modifier = modifier.clip(RoundedCornerShape(6.dp)).background(FD.Warning).padding(horizontal = 5.dp, vertical = 1.dp),
        color = FD.Bg, fontSize = 9.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
}

/** Stands in for a Pro part of a free screen: what it is, and a tap to see Pro. */
@Composable
fun ProLockedCard(feature: ProPlans.Feature, guard: ProGuard, modifier: Modifier = Modifier, title: String = feature.title, text: String = feature.blurb) {
    FDCard(modifier, onClick = { guard.run(feature) {} }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Lock, null, tint = FD.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    ProBadge()
                }
                Text(text, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
    }
}
