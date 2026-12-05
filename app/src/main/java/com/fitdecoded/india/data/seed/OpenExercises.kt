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

    /** Demo photo URLs for an exercise name (empty for exercises outside the open library). */
    fun images(context: Context, name: String): List<String> {
        val key = name.lowercase()
        return load(context).firstOrNull { it.exercise.name.lowercase() == key }?.images.orEmpty()
    }
}
