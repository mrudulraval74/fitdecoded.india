package com.fitdecoded.india.data.seed

/**
 * Gym and nutrition supplements, logged like foods so their calories and protein count toward the day.
 * Values are per 100 g (or per 100 capsules' weight) and are TYPICAL LABEL values: brands differ, so every
 * row is marked "check label" and the user can edit it. Zero-calorie items (creatine, BCAA, glutamine,
 * multivitamin) still appear in the meal log so the user has a record of taking them.
 */
private const val LABEL = "Varies by brand: check label"

object FoodSeedSupplements {
    const val CATEGORY = "Supplements"

    /** Built-in foods from the older seed lists that now sit in [CATEGORY]; existing installs move them there on upgrade. */
    val movedFromOtherCategories = listOf("Whey protein (generic)", "Plant protein powder (pea)", "Protein bar (generic)")

    val foods = listOf(
        SeedFood("Whey protein isolate", CATEGORY, 370.0, 88.0, 3.0, 1.0, 0.0, "1 scoop (30 g)", 30.0, LABEL),
        SeedFood("Casein protein", CATEGORY, 360.0, 80.0, 6.0, 2.0, 0.0, "1 scoop (33 g)", 33.0, LABEL),
        SeedFood("Soy protein isolate", CATEGORY, 335.0, 88.0, 0.0, 3.4, 0.0, "1 scoop (30 g)", 30.0, LABEL, vegan = true),
        SeedFood("Mass gainer", CATEGORY, 380.0, 15.0, 75.0, 3.0, 1.0, "1 serving (100 g)", 100.0, LABEL),
        SeedFood("Creatine monohydrate", CATEGORY, 0.0, 0.0, 0.0, 0.0, 0.0, "1 scoop (5 g)", 5.0, LABEL, vegan = true),
        SeedFood("BCAA powder", CATEGORY, 0.0, 0.0, 0.0, 0.0, 0.0, "1 scoop (7 g)", 7.0, LABEL, vegan = true),
        SeedFood("EAA powder", CATEGORY, 0.0, 0.0, 0.0, 0.0, 0.0, "1 scoop (10 g)", 10.0, LABEL, vegan = true),
        SeedFood("L-Glutamine", CATEGORY, 0.0, 0.0, 0.0, 0.0, 0.0, "1 scoop (5 g)", 5.0, LABEL, vegan = true),
        SeedFood("Pre-workout (generic)", CATEGORY, 80.0, 0.0, 20.0, 0.0, 0.0, "1 scoop (10 g)", 10.0, LABEL, vegan = true),
        SeedFood("Electrolyte drink powder", CATEGORY, 350.0, 0.0, 88.0, 0.0, 0.0, "1 sachet (10 g)", 10.0, LABEL, vegan = true),
        SeedFood("Collagen peptides", CATEGORY, 360.0, 90.0, 0.0, 0.0, 0.0, "1 scoop (10 g)", 10.0, LABEL, veg = false),
        SeedFood("Fish oil / omega-3 capsule", CATEGORY, 900.0, 0.0, 0.0, 100.0, 0.0, "1 capsule (1 g)", 1.0, LABEL, veg = false),
        SeedFood("Multivitamin tablet", CATEGORY, 0.0, 0.0, 0.0, 0.0, 0.0, "1 tablet (1.5 g)", 1.5, LABEL),
    )

    /** True for a custom meal name that is about supplements, so its Add screen opens on the Supplements tab. */
    fun isSupplementMealName(name: String): Boolean = name.contains("supplement", ignoreCase = true)
}
