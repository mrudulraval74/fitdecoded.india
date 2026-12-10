package com.fitdecoded.india.data.seed

/**
 * Starter food database. Values are per 100 g (or 100 ml) and are APPROXIMATE reference values:
 *  - "USDA FDC ref." rows are rounded from USDA FoodData Central generic entries.
 *  - "Typical recipe (estimate)" rows are home-style dishes whose real values vary with oil, ghee and recipe.
 * The source label is stored with every food and shown in the UI. Users can edit any value.
 */
data class SeedFood(
    val name: String, val category: String,
    val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double,
    val serving: String, val servingGrams: Double,
    val source: String,
    val veg: Boolean = true, val vegan: Boolean = false, val egg: Boolean = false,
)

private const val USDA = "USDA FDC ref. (approx.)"
private const val EST = "Typical recipe (estimate)"
private const val LABEL = "Varies by brand: check label"

object FoodSeed {
    val categories = listOf(
        "Grains & carbs", "Protein & pulses", "Dairy", "Fruits", "Vegetables",
        "Nuts & seeds", "Fats & oils", "Shakes & beverages", "Indian dishes", "Eggs", "Non-vegetarian",
        FoodSeedSupplements.CATEGORY,
    )

    val foods = listOf(
        // Grains & carbs
        SeedFood("Roti / Chapati (plain, whole wheat)", "Grains & carbs", 264.0, 8.7, 49.0, 3.7, 4.9, "1 roti (40 g)", 40.0, EST, vegan = true),
        SeedFood("Rice, white (cooked)", "Grains & carbs", 130.0, 2.7, 28.2, 0.3, 0.4, "1 katori (150 g)", 150.0, USDA, vegan = true),
        SeedFood("Rice, brown (cooked)", "Grains & carbs", 123.0, 2.7, 25.6, 1.0, 1.6, "1 katori (150 g)", 150.0, USDA, vegan = true),
        SeedFood("Oats, rolled (dry)", "Grains & carbs", 389.0, 16.9, 66.3, 6.9, 10.6, "½ cup (40 g)", 40.0, USDA, vegan = true),
        SeedFood("Poha (cooked, with vegetables)", "Grains & carbs", 158.0, 2.9, 26.0, 4.6, 1.6, "1 plate (150 g)", 150.0, EST, vegan = true),
        SeedFood("Upma (rava, cooked)", "Grains & carbs", 150.0, 3.5, 22.0, 5.2, 1.8, "1 plate (180 g)", 180.0, EST),
        SeedFood("Dalia / broken wheat (cooked, plain)", "Grains & carbs", 83.0, 3.1, 18.6, 0.2, 4.5, "1 bowl (200 g)", 200.0, USDA, vegan = true),
        SeedFood("Khichdi (moong dal + rice)", "Grains & carbs", 120.0, 4.5, 20.0, 2.5, 2.0, "1 bowl (250 g)", 250.0, EST),
        SeedFood("Bread, whole wheat", "Grains & carbs", 252.0, 12.5, 42.7, 3.5, 6.0, "1 slice (30 g)", 30.0, USDA, vegan = true),
        SeedFood("Idli", "Grains & carbs", 130.0, 4.0, 27.0, 0.4, 1.5, "1 idli (40 g)", 40.0, EST, vegan = true),
        SeedFood("Dosa (plain)", "Grains & carbs", 168.0, 3.9, 29.0, 3.7, 1.2, "1 dosa (80 g)", 80.0, EST, vegan = true),
        SeedFood("Paratha (plain, with oil)", "Grains & carbs", 326.0, 6.4, 45.0, 13.0, 4.0, "1 paratha (60 g)", 60.0, EST),
        SeedFood("Sweet potato (boiled)", "Grains & carbs", 76.0, 1.4, 17.7, 0.1, 2.5, "1 medium (130 g)", 130.0, USDA, vegan = true),
        SeedFood("Potato (boiled)", "Grains & carbs", 87.0, 1.9, 20.1, 0.1, 1.8, "1 medium (150 g)", 150.0, USDA, vegan = true),

        // Protein & pulses
        SeedFood("Paneer (full fat)", "Protein & pulses", 265.0, 18.3, 1.2, 20.8, 0.0, "100 g", 100.0, USDA),
        SeedFood("Tofu (firm)", "Protein & pulses", 144.0, 17.3, 2.8, 8.7, 2.3, "100 g", 100.0, USDA, vegan = true),
        SeedFood("Soy chunks (dry)", "Protein & pulses", 345.0, 52.0, 33.0, 0.5, 13.0, "30 g dry", 30.0, LABEL, vegan = true),
        SeedFood("Dal / lentils (boiled, plain)", "Protein & pulses", 116.0, 9.0, 20.1, 0.4, 7.9, "1 katori (150 g)", 150.0, USDA, vegan = true),
        SeedFood("Dal tadka (homemade)", "Protein & pulses", 120.0, 5.5, 15.0, 4.5, 3.5, "1 katori (150 g)", 150.0, EST),
        SeedFood("Rajma / kidney beans (boiled)", "Protein & pulses", 127.0, 8.7, 22.8, 0.5, 6.4, "1 katori (150 g)", 150.0, USDA, vegan = true),
        SeedFood("Chana / chickpeas (boiled)", "Protein & pulses", 164.0, 8.9, 27.4, 2.6, 7.6, "1 katori (150 g)", 150.0, USDA, vegan = true),
        SeedFood("Moong sprouts (raw)", "Protein & pulses", 30.0, 3.0, 5.9, 0.2, 1.8, "1 cup (100 g)", 100.0, USDA, vegan = true),
        SeedFood("Whey protein (generic)", FoodSeedSupplements.CATEGORY, 400.0, 78.0, 8.0, 6.0, 0.0, "1 scoop (30 g)", 30.0, LABEL),

        // Dairy
        SeedFood("Milk, whole (≈3.3% fat)", "Dairy", 61.0, 3.2, 4.8, 3.3, 0.0, "1 glass (250 ml)", 250.0, USDA),
        SeedFood("Milk, toned (3% fat)", "Dairy", 58.0, 3.1, 4.7, 3.0, 0.0, "1 glass (250 ml)", 250.0, LABEL),
        SeedFood("Milk, double toned (1.5% fat)", "Dairy", 46.0, 3.3, 4.9, 1.5, 0.0, "1 glass (250 ml)", 250.0, LABEL),
        SeedFood("Curd / dahi (whole milk)", "Dairy", 61.0, 3.5, 4.7, 3.3, 0.0, "1 katori (150 g)", 150.0, USDA),
        SeedFood("Greek yoghurt (plain, non-fat)", "Dairy", 59.0, 10.2, 3.6, 0.4, 0.0, "1 cup (170 g)", 170.0, USDA),
        SeedFood("Buttermilk / chaas (plain)", "Dairy", 40.0, 3.3, 4.8, 0.9, 0.0, "1 glass (250 ml)", 250.0, USDA),

        // Fruits
        SeedFood("Banana", "Fruits", 89.0, 1.1, 22.8, 0.3, 2.6, "1 medium (118 g)", 118.0, USDA, vegan = true),
        SeedFood("Apple", "Fruits", 52.0, 0.3, 13.8, 0.2, 2.4, "1 medium (182 g)", 182.0, USDA, vegan = true),
        SeedFood("Orange", "Fruits", 47.0, 0.9, 11.8, 0.1, 2.4, "1 medium (130 g)", 130.0, USDA, vegan = true),
        SeedFood("Papaya", "Fruits", 43.0, 0.5, 10.8, 0.3, 1.7, "1 cup (145 g)", 145.0, USDA, vegan = true),
        SeedFood("Guava", "Fruits", 68.0, 2.6, 14.3, 1.0, 5.4, "1 fruit (55 g)", 55.0, USDA, vegan = true),
        SeedFood("Mango", "Fruits", 60.0, 0.8, 15.0, 0.4, 1.6, "1 cup (165 g)", 165.0, USDA, vegan = true),
        SeedFood("Pomegranate", "Fruits", 83.0, 1.7, 18.7, 1.2, 4.0, "½ cup arils (87 g)", 87.0, USDA, vegan = true),
        SeedFood("Watermelon", "Fruits", 30.0, 0.6, 7.6, 0.2, 0.4, "1 cup (150 g)", 150.0, USDA, vegan = true),
        SeedFood("Chikoo / sapodilla", "Fruits", 83.0, 0.4, 20.0, 1.1, 5.3, "1 fruit (100 g)", 100.0, USDA, vegan = true),
        SeedFood("Grapes", "Fruits", 69.0, 0.7, 18.1, 0.2, 0.9, "1 cup (150 g)", 150.0, USDA, vegan = true),

        // Vegetables
        SeedFood("Spinach / palak", "Vegetables", 23.0, 2.9, 3.6, 0.4, 2.2, "1 cup cooked (180 g)", 180.0, USDA, vegan = true),
        SeedFood("Onion", "Vegetables", 40.0, 1.1, 9.3, 0.1, 1.7, "1 medium (110 g)", 110.0, USDA, vegan = true),
        SeedFood("Tomato", "Vegetables", 18.0, 0.9, 3.9, 0.2, 1.2, "1 medium (120 g)", 120.0, USDA, vegan = true),
        SeedFood("Cauliflower / gobi", "Vegetables", 25.0, 1.9, 5.0, 0.3, 2.0, "1 cup (100 g)", 100.0, USDA, vegan = true),
        SeedFood("Cabbage", "Vegetables", 25.0, 1.3, 5.8, 0.1, 2.5, "1 cup (90 g)", 90.0, USDA, vegan = true),
        SeedFood("Okra / bhindi", "Vegetables", 33.0, 1.9, 7.5, 0.2, 3.2, "1 cup (100 g)", 100.0, USDA, vegan = true),
        SeedFood("Brinjal / baingan", "Vegetables", 25.0, 1.0, 5.9, 0.2, 3.0, "1 cup (100 g)", 100.0, USDA, vegan = true),
        SeedFood("Carrot", "Vegetables", 41.0, 0.9, 9.6, 0.2, 2.8, "1 medium (60 g)", 60.0, USDA, vegan = true),
        SeedFood("Green peas / matar", "Vegetables", 81.0, 5.4, 14.5, 0.4, 5.7, "½ cup (80 g)", 80.0, USDA, vegan = true),
        SeedFood("Cucumber", "Vegetables", 15.0, 0.7, 3.6, 0.1, 0.5, "1 medium (200 g)", 200.0, USDA, vegan = true),
        SeedFood("Bottle gourd / lauki", "Vegetables", 14.0, 0.6, 3.4, 0.0, 0.5, "1 cup (120 g)", 120.0, USDA, vegan = true),
        SeedFood("Capsicum (green)", "Vegetables", 20.0, 0.9, 4.6, 0.2, 1.7, "1 medium (120 g)", 120.0, USDA, vegan = true),
        SeedFood("Broccoli", "Vegetables", 34.0, 2.8, 6.6, 0.4, 2.6, "1 cup (90 g)", 90.0, USDA, vegan = true),
        SeedFood("Green beans", "Vegetables", 31.0, 1.8, 7.0, 0.2, 2.7, "1 cup (100 g)", 100.0, USDA, vegan = true),
        SeedFood("Mushrooms", "Vegetables", 22.0, 3.1, 3.3, 0.3, 1.0, "1 cup (70 g)", 70.0, USDA, vegan = true),

        // Nuts & seeds
        SeedFood("Almonds", "Nuts & seeds", 579.0, 21.2, 21.6, 49.9, 12.5, "10 almonds (12 g)", 12.0, USDA, vegan = true),
        SeedFood("Walnuts", "Nuts & seeds", 654.0, 15.2, 13.7, 65.2, 6.7, "4 halves (14 g)", 14.0, USDA, vegan = true),
        SeedFood("Peanuts (raw)", "Nuts & seeds", 567.0, 25.8, 16.1, 49.2, 8.5, "1 handful (30 g)", 30.0, USDA, vegan = true),
        SeedFood("Cashews", "Nuts & seeds", 553.0, 18.2, 30.2, 43.9, 3.3, "10 cashews (15 g)", 15.0, USDA, vegan = true),
        SeedFood("Chia seeds", "Nuts & seeds", 486.0, 16.5, 42.1, 30.7, 34.4, "1 tbsp (12 g)", 12.0, USDA, vegan = true),
        SeedFood("Flax seeds", "Nuts & seeds", 534.0, 18.3, 28.9, 42.2, 27.3, "1 tbsp (10 g)", 10.0, USDA, vegan = true),
        SeedFood("Pumpkin seeds", "Nuts & seeds", 559.0, 30.2, 10.7, 49.1, 6.0, "1 tbsp (10 g)", 10.0, USDA, vegan = true),
        SeedFood("Peanut butter", "Nuts & seeds", 588.0, 25.0, 20.0, 50.0, 6.0, "1 tbsp (16 g)", 16.0, USDA, vegan = true),

        // Fats & oils
        SeedFood("Ghee", "Fats & oils", 900.0, 0.0, 0.0, 100.0, 0.0, "1 tsp (5 g)", 5.0, USDA),
        SeedFood("Cooking oil (vegetable)", "Fats & oils", 884.0, 0.0, 0.0, 100.0, 0.0, "1 tsp (5 g)", 5.0, USDA, vegan = true),
        SeedFood("Sugar", "Fats & oils", 387.0, 0.0, 100.0, 0.0, 0.0, "1 tsp (4 g)", 4.0, USDA, vegan = true),

        // Shakes & beverages
        SeedFood("Banana milkshake (whole milk, no sugar)", "Shakes & beverages", 75.0, 2.6, 12.0, 1.9, 0.8, "1 glass (300 ml)", 300.0, EST),
        SeedFood("Protein shake (1 scoop whey + 250 ml toned milk)", "Shakes & beverages", 95.0, 11.4, 5.1, 3.3, 0.0, "1 shake (280 g)", 280.0, EST),
        SeedFood("Tea with milk & sugar", "Shakes & beverages", 50.0, 1.4, 7.5, 1.5, 0.0, "1 cup (150 ml)", 150.0, EST),

        // Indian dishes
        SeedFood("Paneer bhurji (homemade)", "Indian dishes", 230.0, 13.0, 6.0, 17.0, 1.0, "1 katori (150 g)", 150.0, EST),
        SeedFood("Chole (chickpea curry)", "Indian dishes", 140.0, 6.0, 18.0, 5.0, 5.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Rajma curry", "Indian dishes", 130.0, 6.0, 17.0, 4.5, 5.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Mixed vegetable sabzi", "Indian dishes", 90.0, 2.5, 9.0, 5.0, 3.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Sambar", "Indian dishes", 65.0, 3.0, 9.0, 2.0, 2.5, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Besan chilla", "Indian dishes", 190.0, 9.0, 22.0, 7.0, 4.0, "1 chilla (70 g)", 70.0, EST, vegan = true),
        SeedFood("Sprouts chaat", "Indian dishes", 75.0, 4.5, 12.0, 1.0, 3.0, "1 bowl (150 g)", 150.0, EST, vegan = true),

        // Eggs / non-vegetarian (hidden for vegetarian/vegan users)
        SeedFood("Egg, whole (boiled)", "Eggs", 155.0, 12.6, 1.1, 10.6, 0.0, "1 large (50 g)", 50.0, USDA, veg = false, egg = true),
        SeedFood("Egg white (boiled)", "Eggs", 52.0, 10.9, 0.7, 0.2, 0.0, "1 large white (33 g)", 33.0, USDA, veg = false, egg = true),
        SeedFood("Chicken breast (cooked)", "Non-vegetarian", 165.0, 31.0, 0.0, 3.6, 0.0, "100 g", 100.0, USDA, veg = false),
        SeedFood("Fish, rohu (cooked)", "Non-vegetarian", 125.0, 20.0, 0.0, 4.5, 0.0, "100 g", 100.0, EST, veg = false),
    )
}
