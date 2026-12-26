package com.fitdecoded.india

import com.fitdecoded.india.data.seed.ExerciseSeed
import com.fitdecoded.india.data.seed.ExerciseSeedExtra
import com.fitdecoded.india.data.seed.OpenExercises
import com.fitdecoded.india.data.seed.Seeder
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.ui.screens.train.youtubeTutorialUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLibraryTest {
    private val open = OpenExercises.parse(java.io.File("src/main/assets/${OpenExercises.ASSET}").readText())
    private val all = Seeder.builtInExercises(open.map { it.exercise })

    @Test fun namesAreUnique() {
        assertEquals("duplicate exercise names", all.size, all.map { it.name.lowercase() }.toSet().size)
        assertTrue(all.size >= 900)
    }

    @Test fun openLibraryIsLargeWithCardioAndDemoPhotos() {
        assertTrue(open.size >= 850)
        assertTrue(all.count { it.primaryMuscle == "Cardio" } >= 40)
        assertTrue(open.count { it.images.size == 2 } >= 800)
        open.flatMap { it.images }.forEach { assertTrue(it, it.startsWith("https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/") && it.endsWith(".jpg")) }
    }

    @Test fun planBuilderStillPrefersCuratedExercisesWithTheFullLibrary() {
        val lib = all.mapIndexed { i, e -> e.copy(id = i + 1L) }
        val c = PlanBuilder.Choices(setOf(Goal.MUSCLE_GAIN), "intermediate", 4, 60, "gym", emptySet())
        val plan = PlanBuilder.rulesPlan(c, lib)
        assertEquals(4, plan.days.size)
        val items = plan.days.flatMap { it.items }
        assertTrue(items.none { it.exercise.trackingType == "distance_duration" })
        assertTrue(items.count { it.exercise.name.lowercase() in Seeder.curatedNames } * 10 >= items.size * 8)
        assertTrue(PlanBuilder.aiCandidates(lib).size <= 260)
    }

    @Test fun everyExerciseIsWellFormed() {
        val tracking = setOf("weight_reps", "bodyweight_reps", "duration", "distance_duration")
        all.forEach { e ->
            assertTrue(e.name, e.primaryMuscle in MUSCLE_GROUPS)
            e.secondaryMuscles.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { assertTrue("${e.name}: $it", it in MUSCLE_GROUPS) }
            assertTrue(e.name, e.difficulty in setOf("beginner", "intermediate", "advanced"))
            assertTrue(e.name, e.trackingType in tracking)
            assertTrue(e.name, e.repRangeMin in 1..e.repRangeMax && e.defaultSets > 0 && e.restSeconds >= 0)
            assertTrue(e.name, e.instructions.isNotBlank() && e.safetyTips.isNotBlank() && e.description.isNotBlank())
        }
    }

    @Test fun everyListedStretchIsInTheLibraryAndTimed() {
        val S = com.fitdecoded.india.domain.Stretches
        val byName = all.associateBy { it.name }
        (S.STRETCHES + S.FLOWS + S.LIBRARY_STRETCHES + S.LIBRARY_MOBILITY).forEach { n -> assertTrue("missing $n", n in byName) }
        (S.STRETCHES + S.LIBRARY_STRETCHES - S.WARMUPS.toSet()).forEach { n -> assertEquals(n, "duration", byName.getValue(n).trackingType) }
    }

    @Test fun cooldownsUseLibraryStretchesToo() {
        val S = com.fitdecoded.india.domain.Stretches
        val lib = all.mapIndexed { i, e -> e.copy(id = i + 1L) }
        val worked = lib.filter { it.name in setOf("Barbell Curl", "Hammer Curl", "Wrist Curl") }
        val picks = S.forWorkout(worked, lib, 4)
        assertEquals(4, picks.size)
        assertTrue(picks.toString(), picks.all { S.isYogaOrStretch(it) && it.name !in S.LIBRARY_MOBILITY })
        // Library stretches never land in a strength slot of a built plan.
        val plan = PlanBuilder.rulesPlan(PlanBuilder.Choices(setOf(Goal.MUSCLE_GAIN), "intermediate", 4, 60, "gym", emptySet()), lib)
        plan.days.forEach { d -> assertTrue(d.items.drop(1).dropLast(3).none { S.isYogaOrStretch(it.exercise) }) }
    }

    @Test fun youtubeLinkIsAnEncodedSearch() {
        assertEquals("https://www.youtube.com/results?search_query=Farmer%27s+Walk+exercise+proper+form+tutorial", youtubeTutorialUrl("Farmer's Walk"))
    }

    /** Exercises that still show written steps only. Remove a name here when it gets a real picture or clip; never add one for a new exercise without a reason. */
    private val withoutPhotos = setOf(
        "Kettlebell Swing", "Burpee", "Pike Push-up", "Side Plank",
        "Hollow Body Hold", "Wall Sit", "Kettlebell Deadlift", "Clamshell",
        "Single-leg Calf Raise", "Jumping Jacks", "High Knees", "Bear Crawl",
        "Suryanamaskar (Sun Salutation)", "Outdoor Cycling", "Swimming (Freestyle)", "Hiking",
        "Sprint Intervals", "HIIT Circuit", "Tabata Intervals", "Shadow Boxing",
        "Zumba / Dance Workout", "Aerobics (Step)", "Badminton", "Football",
        "Cricket (Practice / Match)", "Tennis", "Basketball", "Kabaddi",
        "Yoga Flow", "Doorway Chest Stretch", "Standing Quadriceps Stretch", "Cobra Pose (Bhujangasana)",
        "Downward Dog (Adho Mukha Svanasana)", "Kneeling Lat Stretch", "Wall Biceps Stretch", "Wrist Flexor Stretch",
        "Seated Spinal Twist (Ardha Matsyendrasana)", "Butterfly Stretch (Baddha Konasana)", "Warrior II (Virabhadrasana II)", "Triangle Pose (Trikonasana)",
        "Thread the Needle", "Happy Baby (Ananda Balasana)", "Tree Pose (Vrikshasana)", "Shavasana (Relaxation Pose)",
        "Kettlebell Halo", "Kettlebell Halo with Overhead Extension", "HYROX SkiErg 1000 m", "HYROX Burpee Broad Jumps 80 m",
        "HYROX Wall Balls 100 reps",
    )

    @Test fun everyExerciseHasRealPhotosExceptTheKnownOnes() {
        val everything = all + com.fitdecoded.india.domain.Hyrox.exercises()
        val missing = everything.map { it.name }.filter { OpenExercises.photos(open, it).urls.isEmpty() }.toSet()
        assertEquals("no photos and not listed", emptySet<String>(), missing - withoutPhotos)
        assertEquals("listed but has photos now", emptySet<String>(), withoutPhotos - missing)
    }

    @Test fun photoMatchesPointToRealExercisesAndPhotos() {
        val matches = com.fitdecoded.india.data.seed.ExercisePhotoMatches
        val ours = (all + com.fitdecoded.india.domain.Hyrox.exercises()).map { it.name.lowercase() }.toSet()
        val library = open.associateBy { it.exercise.name }
        matches.names.forEach { n ->
            assertTrue("unknown exercise $n", n in ours)
            assertTrue("$n has its own photos", library.values.none { it.exercise.name.lowercase() == n && it.images.isNotEmpty() })
            val m = matches.find(n)!!
            assertEquals("$n -> ${m.library}", 2, library[m.library]?.images?.size)
        }
    }

    @Test fun photosStartWithTheStartPosition() {
        val swapped = OpenExercises.photos(open, "Upright Row").urls
        assertEquals(listOf("1.jpg", "0.jpg"), swapped.map { it.substringAfterLast('/') })
        assertEquals(1, OpenExercises.photos(open, "Dead Hang").urls.size)
        assertEquals(listOf("0.jpg", "1.jpg"), OpenExercises.photos(open, " push-UP ").urls.map { it.substringAfterLast('/') })
        assertTrue(OpenExercises.photos(open, "My own exercise").urls.isEmpty())
    }
}
