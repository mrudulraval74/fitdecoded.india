package com.fitdecoded.india.data.seed

import android.content.Context
import com.fitdecoded.india.data.db.Exercise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The large open exercise library (about 870 exercises with step-by-step instructions and two demo photos
 * each), bundled as assets/exercises_open.json. Source: free-exercise-db by yuhonas
 * (github.com/yuhonas/free-exercise-db), released into the public domain under The Unlicense.
 * Demo photos are loaded on demand from that project's GitHub repository.
 * The origin of the photos is not proven, see docs/IMAGE_CREDITS.md.
 */
object OpenExercises {
    const val ASSET = "exercises_open.json"
    private const val IMAGE_BASE = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/"

    data class Entry(val exercise: Exercise, val images: List<String>)

    /** Parses the asset JSON. Pure Kotlin, so it is unit tested against the real file. */
    fun parse(json: String): List<Entry> = Json.parseToJsonElement(json).jsonArray.map { el ->
        val o = el.jsonObject
        fun s(k: String) = o[k]?.jsonPrimitive?.content.orEmpty()
        fun i(k: String) = o[k]?.jsonPrimitive?.int ?: 0
        Entry(
            Exercise(
                name = s("n"), description = s("desc"), primaryMuscle = s("m"), secondaryMuscles = s("s"),
                equipment = s("e"), difficulty = s("d"),
                instructions = (o["steps"] as? JsonArray).orEmpty().joinToString("\n") { it.jsonPrimitive.content },
                safetyTips = s("safe"), defaultSets = i("sets"), repRangeMin = i("min"), repRangeMax = i("max"),
                restSeconds = i("rest"), trackingType = s("t"),
            ),
            (o["img"] as? JsonArray).orEmpty().map { IMAGE_BASE + it.jsonPrimitive.content },
        )
    }

    @Volatile private var cache: List<Entry>? = null

    fun load(context: Context): List<Entry> = cache ?: runCatching {
        parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })
    }.getOrDefault(emptyList()).also { cache = it }

    fun exercises(context: Context): List<Exercise> = load(context).map { it.exercise }

    /** Real-person photos of one exercise, first the start and then the finish. [note] says how they differ from it, if they do. */
    data class Photos(val urls: List<String>, val note: String = "")

    /** Demo photos for an exercise name: its own, or those of the same movement under the library's name. Empty when there are none. */
    fun photos(library: List<Entry>, name: String): Photos {
        fun own(n: String) = library.firstOrNull { it.exercise.name.equals(n.trim(), ignoreCase = true) }?.images.orEmpty()
        own(name).takeIf { it.isNotEmpty() }?.let { return Photos(it) }
        val match = ExercisePhotoMatches.find(name) ?: return Photos(emptyList())
        return Photos(match.pick(own(match.library)), match.note)
    }

    fun photos(context: Context, name: String): Photos = photos(load(context), name)
}
