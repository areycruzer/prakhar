package org.prakhar.field

import android.content.Context
import org.prakhar.field.sports.sports
import java.util.UUID

/** The device owner's preferences are separate from the coach's roster and examples. */
internal data class PersonalProfile(
    val id: String,
    val name: String,
    val goal: String,
    val sportIds: Set<String>
) {
    val disciplines get() = sports.filter { it.id in sportIds }

    companion object {
        private const val PREFERENCES = "personal-profile"

        fun load(context: Context): PersonalProfile? {
            val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            val id = prefs.getString("id", null) ?: return null
            val selected = prefs.getStringSet("sports", emptySet()).orEmpty()
            val known = sports.mapNotNullTo(linkedSetOf()) { it.id.takeIf(selected::contains) }
            if (known.isEmpty()) return null
            return PersonalProfile(id, prefs.getString("name", "").orEmpty(),
                prefs.getString("goal", "").orEmpty(), known)
        }

        @Synchronized
        fun save(context: Context, name: String, goal: String, selected: Set<String>): PersonalProfile {
            val ids = sports.mapNotNullTo(linkedSetOf()) { it.id.takeIf(selected::contains) }
            require(name.isNotBlank() && ids.isNotEmpty())
            val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            val id = prefs.getString("id", null) ?: UUID.randomUUID().toString()
            val profile = PersonalProfile(id, name.trim(), goal.trim(), ids)
            prefs.edit().putString("id", id).putString("name", profile.name)
                .putString("goal", profile.goal).putStringSet("sports", ids).apply()
            return profile
        }
    }
}
