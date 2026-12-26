package com.fitdecoded.india.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.runtime.Composable

/** Page for an item that no longer exists, for example one opened from an old reminder. Without it the page was blank, with no way back. */
@Composable
fun MissingItemScreen(title: String, back: () -> Unit) = ScreenScaffold(title, back) {
    EmptyState(Icons.Default.SearchOff, "$title not found", "It may have been deleted.")
}
