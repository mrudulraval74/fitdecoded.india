package com.fitdecoded.india.ui.screens.train

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.ConfirmDialog
import kotlinx.coroutines.flow.first

/**
 * One workout plan at a time. Wrap anything that creates a plan: with no plan yet it runs straight away; otherwise it
 * first asks "Replace your plan?", naming the current one, and only runs if the person agrees.
 */
@Composable
fun rememberReplacePlanGuard(): (run: () -> Unit) -> Unit {
    val repo = LocalContext.current.container.repo
    val plans by repo.planDao.observePlans().collectAsStateWithLifecycle(emptyList())
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    pending?.let { go ->
        val current = plans.firstOrNull { it.isActive } ?: plans.firstOrNull()
        ConfirmDialog(
            "Replace your plan?",
            "You can have one workout plan at a time. Creating this one replaces \"${current?.name ?: "your plan"}\"" +
                (if (plans.size > 1) " and your other saved plans" else "") +
                ". Your finished workouts, records and history are kept.",
            "Replace plan",
            { pending = null; go() },
            { pending = null },
            destructive = true,
        )
    }
    return { run -> if (plans.isEmpty()) run() else pending = run }
}

/** A running transformation program keeps going with the new plan instead of pointing at the one that was replaced. */
suspend fun com.fitdecoded.india.data.prefs.SettingsStore.moveProgramTo(planId: Long) {
    val p = settings.first().transformation ?: return
    if (p.planId != planId) setProgram(p.copy(planId = planId))
}
