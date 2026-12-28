package com.fitdecoded.india.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

/**
 * The one cloud-AI consent prompt, shown where AI is about to be used instead of sending people to Settings.
 * AI itself runs on FITDECODED's server key, so agreeing is the only step: no key or setup needed.
 */
@Composable
fun AiConsentDialog(onDismiss: () -> Unit, onAgreed: () -> Unit = {}) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    FDDialog("Turn on AI features?", onDismiss, "I agree", onConfirm = {
        scope.launch {
            c.settings.setCloudConsent(true)
            onDismiss(); onAgreed()
        }
    }) {
        Text("AI reads meal and scale photos, answers coach questions and builds plans and recipes. It's included with FITDECODED, so there's nothing to set up.\n\n" +
            "To do that, the photo (location removed) or a summary of your fitness and health data (diet, allergies, conditions, medicines, vitals, lab results) is sent to Google's Gemini AI. " +
            "Nothing is sent until you tap Analyse or Ask. You can turn this off anytime in Settings › Privacy & data › AI features.", color = FD.TextMuted)
    }
}
