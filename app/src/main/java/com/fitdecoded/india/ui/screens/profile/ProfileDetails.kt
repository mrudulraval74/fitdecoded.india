package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Phrases

/** Who the profile belongs to, as shown in Settings, Edit profile and the account menu. */
object ProfileDetails {
    const val NOT_SET = "Not set"

    /** "Female" for the saved "female"; null when the user hasn't given one. */
    fun gender(saved: String?): String? = saved?.trim()?.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() }

    /** Name, gender and email on one line, without the ones that are missing. Null when there is nothing to show. */
    fun summary(name: String?, gender: String?, email: String?): String? =
        listOfNotNull(typed(name), gender(gender), typed(email)).joinToString(" · ").ifEmpty { null }

    /** Something the user typed, marked so it is never translated; null when blank. */
    fun typed(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }?.let(Phrases::keep)
}
