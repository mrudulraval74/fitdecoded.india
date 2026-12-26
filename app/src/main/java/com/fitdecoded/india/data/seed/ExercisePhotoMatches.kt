package com.fitdecoded.india.data.seed

/**
 * Links our own exercises to the photos of the same movement in the open library, which often has it under
 * another name ("Push-up" is "Pushups" there). Every pair was compared by eye with the written steps.
 * Only add a pair when the photos really show the movement: a wrong picture is worse than none.
 */
object ExercisePhotoMatches {
    /**
     * @param library name in the open library.
     * @param note shown under the photos when they differ in a detail, such as the weight used.
     * @param swap true when the library's first photo shows the end of the movement.
     * @param only use just this photo (0 or 1), when the other one shows something else.
     */
    data class Match(val library: String, val note: String = "", val swap: Boolean = false, val only: Int? = null) {
        fun pick(photos: List<String>): List<String> = when {
            only != null -> listOfNotNull(photos.getOrNull(only))
            swap -> photos.reversed()
            else -> photos
        }
    }

    private const val KETTLEBELLS = "The photos show kettlebells instead of dumbbells."
    private const val TREADMILL = "The photos show the same walk on a treadmill."

    private val matches: Map<String, Match> = mapOf(
        // Chest
        "Barbell Bench Press" to Match("Barbell Bench Press - Medium Grip"),
        "Dumbbell Flat Press" to Match("Dumbbell Bench Press", swap = true),
        "Push-up" to Match("Pushups"),
        "Cable Chest Fly" to Match("Cable Crossover"),
        "Pec Deck Machine" to Match("Butterfly", swap = true),
        "Chest Dip" to Match("Dips - Chest Version"),
        "Incline Barbell Bench Press" to Match("Barbell Incline Bench Press - Medium Grip"),
        "Decline Bench Press" to Match("Decline Barbell Bench Press", swap = true),
        "Dumbbell Pullover" to Match("Bent-Arm Dumbbell Pullover"),
        "Machine Chest Press" to Match("Machine Bench Press"),
        // Back
        "Deadlift" to Match("Barbell Deadlift"),
        "Pull-up" to Match("Pullups"),
        "Lat Pulldown" to Match("Wide-Grip Lat Pulldown"),
        "Barbell Row" to Match("Bent Over Barbell Row"),
        "Seated Cable Row" to Match("Seated Cable Rows"),
        "T-Bar Row" to Match("T-Bar Row with Handle"),
        "Back Extension" to Match("Hyperextensions (Back Extensions)"),
        "Chest-supported Dumbbell Row" to Match("Dumbbell Incline Row"),
        "Rack Pull" to Match("Rack Pulls"),
        "Superman Hold" to Match("Superman"),
        // Shoulders
        "Overhead Press" to Match("Standing Military Press"),
        "Seated Dumbbell Shoulder Press" to Match("Seated Dumbbell Press", swap = true),
        "Lateral Raise" to Match("Side Lateral Raise"),
        "Rear Delt Fly" to Match("Seated Bent-Over Rear Delt Raise", "The photos show the same movement sitting down."),
        "Arnold Press" to Match("Arnold Dumbbell Press"),
        "Cable Lateral Raise" to Match("Standing Low-Pulley Deltoid Raise", swap = true),
        "Front Raise" to Match("Front Dumbbell Raise"),
        "Upright Row" to Match("Upright Barbell Row", swap = true),
        "Machine Shoulder Press" to Match("Machine Shoulder (Military) Press"),
        // Arms
        "Dumbbell Curl" to Match("Dumbbell Bicep Curl"),
        "Hammer Curl" to Match("Hammer Curls"),
        "Cable Curl" to Match("Standing Biceps Cable Curl"),
        "Concentration Curl" to Match("Concentration Curls"),
        "Close-grip Bench Press" to Match("Close-Grip Barbell Bench Press", swap = true),
        "Overhead Triceps Extension" to Match("Standing Dumbbell Triceps Extension"),
        "Kettlebell Overhead Triceps Extension" to Match("Standing Dumbbell Triceps Extension", "The photos show a dumbbell instead of a kettlebell."),
        "Skull Crusher" to Match("EZ-Bar Skullcrusher"),
        "Bench Dip" to Match("Bench Dips"),
        "Diamond Push-up" to Match("Push-Ups - Close Triceps Position"),
        "Rope Triceps Pushdown" to Match("Triceps Pushdown - Rope Attachment"),
        "Dumbbell Kickback" to Match("Tricep Dumbbell Kickback", swap = true),
        "Triceps Dip (Parallel Bars)" to Match("Dips - Triceps Version", swap = true),
        "Wrist Curl" to Match("Palms-Up Dumbbell Wrist Curl Over A Bench"),
        "Reverse Curl" to Match("Reverse Barbell Curl"),
        "Plate Pinch Hold" to Match("Plate Pinch"),
        "Dead Hang" to Match("Pullups", only = 0),
        // Abs
        "Crunch" to Match("Crunches"),
        "Bicycle Crunch" to Match("Air Bike"),
        "Mountain Climber" to Match("Mountain Climbers"),
        "Leg Raise" to Match("Flat Bench Lying Leg Raise", "The photos show the same movement on a bench."),
        "Ab Wheel Rollout" to Match("Ab Roller"),
        // Legs and glutes
        "Barbell Back Squat" to Match("Barbell Squat"),
        "Front Squat" to Match("Front Barbell Squat"),
        "Sumo Squat" to Match("Plie Dumbbell Squat"),
        "Jump Squat" to Match("Freehand Jump Squat"),
        "Bulgarian Split Squat" to Match("Split Squat with Dumbbells"),
        "Walking Lunge" to Match("Dumbbell Lunges"),
        "Reverse Lunge" to Match("Dumbbell Rear Lunge"),
        "Leg Extension" to Match("Leg Extensions"),
        "Lying Leg Curl" to Match("Lying Leg Curls"),
        "Nordic Hamstring Curl" to Match("Floor Glute-Ham Raise"),
        "Single-leg Romanian Deadlift" to Match("Kettlebell One-Legged Deadlift", "The photos show a kettlebell instead of a dumbbell."),
        "Hip Thrust" to Match("Barbell Hip Thrust"),
        "Glute Bridge" to Match("Butt Lift (Bridge)"),
        "Cable Kickback" to Match("One-Legged Cable Kickback"),
        "Step-up" to Match("Dumbbell Step Ups", swap = true),
        "Donkey Kick" to Match("Glute Kickback"),
        "Hip Abduction Machine" to Match("Thigh Abductor"),
        "Standing Calf Raise" to Match("Standing Calf Raises"),
        // Full body
        "Thruster" to Match("Kettlebell Thruster", KETTLEBELLS),
        "Turkish Get-up" to Match("Kettlebell Turkish Get-Up (Lunge style)", "The photos show the first part, up to sitting. Follow the steps below to stand up."),
        "Box Jump" to Match("Front Box Jump"),
        "Battle Ropes" to Match("Battling Ropes"),
        // Cardio
        "Treadmill Run" to Match("Running, Treadmill"),
        "Incline Treadmill Walk" to Match("Walking, Treadmill"),
        "Brisk Walk" to Match("Walking, Treadmill", TREADMILL),
        "Walking (Outdoor)" to Match("Walking, Treadmill", TREADMILL),
        "Outdoor Running" to Match("Trail Running/Walking"),
        "Stationary Cycling" to Match("Bicycling, Stationary"),
        "Rowing Machine" to Match("Rowing, Stationary"),
        "Skipping Rope" to Match("Rope Jumping"),
        "Stair Climber" to Match("Stairmaster"),
        "Elliptical Cross-Trainer" to Match("Elliptical Trainer"),
        // Yoga and stretches
        "Cat-Cow Stretch" to Match("Cat Stretch", "The photos show the cat half. For the cow, drop the belly and lift the head."),
        "Cross-Body Shoulder Stretch" to Match("Shoulder Stretch"),
        "Overhead Triceps Stretch" to Match("Triceps Stretch"),
        "Seated Hamstring Stretch" to Match("Seated Floor Hamstring Stretch"),
        "Figure-Four Glute Stretch" to Match("Ankle On The Knee"),
        "Half-Kneeling Hip Flexor Stretch" to Match("Kneeling Hip Flexor"),
        "Low Lunge (Anjaneyasana)" to Match("Kneeling Hip Flexor", "The photos show the lunge without raised arms."),
        "Wall Calf Stretch" to Match("Calf Stretch Hands Against Wall"),
        "Bridge Pose (Setu Bandhasana)" to Match("Pelvic Tilt Into Bridge"),
        "Knees-to-Chest Stretch" to Match("Hug Knees To Chest"),
        "Neck & Upper Trap Stretch" to Match("Side Neck Stretch"),
        "Standing Forward Fold (Uttanasana)" to Match("Standing Toe Touches"),
        // HYROX
        "HYROX Run 1 km" to Match("Trail Running/Walking"),
        "HYROX Sled Push 50 m" to Match("Sled Push"),
        "HYROX Sled Pull 50 m" to Match("Sled Row", "The photos show straps instead of a long rope."),
        "HYROX Row 1000 m" to Match("Rowing, Stationary"),
        "HYROX Farmers Carry 200 m" to Match("Farmer's Walk", "The photos show loaded handles instead of kettlebells."),
        "HYROX Sandbag Lunges 100 m" to Match("Barbell Walking Lunge", "The photos show a barbell instead of a sandbag."),
    ).mapKeys { it.key.lowercase() }

    val names: Set<String> get() = matches.keys

    fun find(name: String): Match? = matches[name.trim().lowercase()]
}
