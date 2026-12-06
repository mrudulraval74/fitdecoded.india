package com.fitdecoded.india.data.seed

/**
 * Built-in fitness recipe library (Indian home cooking). Ingredients are foods from the food database with
 * grams for ONE serving, so nutrition is calculated from the database and the recipe can be logged.
 * Diet (vegan / vegetarian / egg / non-veg) is worked out from the ingredients, never typed by hand,
 * so filtering by the user's diet can't show the wrong food.
 */
object RecipeLibrary {
    data class LibRecipe(
        val name: String,
        val meal: String,                 // Breakfast | Lunch | Dinner | Snack | Drink
        val minutes: Int,
        val tags: List<String>,
        val ingredients: List<Pair<String, Double>>,
        val steps: List<String>,
        val tip: String = "",
    )

    val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snack", "Drink")

    private const val ROTI = "Roti / Chapati (plain, whole wheat)"
    private const val OIL = "Cooking oil (vegetable)"
    private const val ONION = "Onion"
    private const val TOMATO = "Tomato"

    private val base = listOf(
        // ---------------- Breakfast ----------------
        LibRecipe("Protein oats bowl", "Breakfast", 10, listOf("High protein", "Quick"),
            listOf("Oats, rolled (dry)" to 50.0, "Milk, toned (3% fat)" to 250.0, "Whey protein (generic)" to 30.0, "Banana" to 100.0, "Almonds" to 10.0),
            listOf("Simmer the oats in milk for 4–5 minutes, stirring.", "Take off the heat and let it cool for a minute.", "Stir in the whey until smooth (adding it off the heat stops lumps).", "Top with sliced banana and chopped almonds."),
            "Swap whey for plant protein to make it lactose-light."),
        LibRecipe("Vegan peanut butter oats", "Breakfast", 10, listOf("Vegan", "Quick"),
            listOf("Oats, rolled (dry)" to 50.0, "Soy milk (unsweetened)" to 250.0, "Peanut butter" to 20.0, "Banana" to 100.0, "Chia seeds" to 10.0),
            listOf("Cook the oats in soy milk for 4–5 minutes.", "Stir in peanut butter until creamy.", "Top with banana slices and chia seeds."),
            "Make it overnight: mix everything cold and refrigerate."),
        LibRecipe("Paneer bhurji with roti", "Breakfast", 15, listOf("High protein"),
            listOf("Paneer (low fat)" to 100.0, ONION to 40.0, TOMATO to 50.0, "Capsicum (green)" to 30.0, OIL to 5.0, ROTI to 80.0),
            listOf("Heat oil, sauté chopped onion until soft.", "Add tomato, capsicum, turmeric, chilli and salt; cook 3 minutes.", "Crumble in the paneer and cook 2 minutes more.", "Serve with two rotis."),
            "Low-fat paneer keeps the protein high and the calories in check."),
        LibRecipe("Moong dal chilla with hung curd", "Breakfast", 20, listOf("High protein", "Vegetarian"),
            listOf("Moong dal chilla" to 140.0, "Hung curd" to 80.0, "Green salad (cucumber, tomato, onion)" to 60.0),
            listOf("Soak moong dal 3–4 hours, grind with ginger, chilli and salt to a batter.", "Spread thin on a hot non-stick tawa with a few drops of oil.", "Cook both sides until golden.", "Serve with hung curd dip and salad."),
            "Add grated paneer inside for extra protein."),
        LibRecipe("Besan chilla", "Breakfast", 15, listOf("Vegan", "Quick"),
            listOf("Besan chilla" to 150.0, "Green salad (cucumber, tomato, onion)" to 80.0),
            listOf("Whisk besan with water, chopped onion, tomato, coriander, ajwain and salt.", "Pour onto a hot tawa and spread thin.", "Cook both sides with a little oil until golden."),
            "Serve with mint chutney instead of ketchup."),
        LibRecipe("Masala omelette with toast", "Breakfast", 10, listOf("High protein", "Quick"),
            listOf("Omelette (2 eggs, with oil)" to 110.0, "Egg white (boiled)" to 60.0, "Bread, whole wheat" to 60.0),
            listOf("Whisk 2 eggs plus 2 egg whites with onion, tomato, chilli and salt.", "Pour into a lightly oiled hot pan.", "Cook until set, fold and serve with toasted whole-wheat bread."),
            "Extra egg whites add protein with almost no fat."),
        LibRecipe("Egg bhurji", "Breakfast", 10, listOf("High protein", "Quick"),
            listOf("Egg bhurji" to 150.0, ROTI to 80.0),
            listOf("Sauté onion, tomato and chilli in a little oil.", "Add beaten eggs, turmeric and salt.", "Scramble on low heat until just set.", "Serve with rotis."),
            "Take it off the heat while still soft; it keeps cooking."),
        LibRecipe("Tofu bhurji", "Breakfast", 15, listOf("Vegan", "High protein"),
            listOf("Tofu bhurji" to 170.0, "Bread, whole wheat" to 60.0),
            listOf("Crumble firm tofu with your hands.", "Sauté onion, capsicum and tomato with turmeric and kala namak.", "Add tofu, cook 4 minutes, finish with coriander.", "Serve with whole-wheat toast."),
            "Kala namak gives it an eggy flavour."),
        LibRecipe("Veg poha with peanuts", "Breakfast", 15, listOf("Vegan", "Light"),
            listOf("Poha (cooked, with vegetables)" to 200.0, "Peanuts (raw)" to 15.0, "Green peas / matar" to 30.0),
            listOf("Rinse poha and drain.", "Temper mustard seeds, curry leaves and peanuts in a little oil.", "Add onion, peas, turmeric and salt; cook 3 minutes.", "Fold in poha, steam 2 minutes and finish with lemon."),
            "Add sprouts to raise the protein."),
        LibRecipe("Idli sambar", "Breakfast", 15, listOf("Vegan", "Light"),
            listOf("Idli" to 160.0, "Sambar" to 200.0),
            listOf("Steam idlis (or reheat).", "Heat sambar until bubbling.", "Serve idlis dipped in sambar."),
            "Two extra spoons of sambar add protein from the dal."),
        LibRecipe("Greek yoghurt fruit bowl", "Breakfast", 5, listOf("High protein", "Quick", "Vegetarian"),
            listOf("Greek yoghurt (plain, non-fat)" to 200.0, "Papaya" to 120.0, "Walnuts" to 10.0, "Honey" to 10.0),
            listOf("Spoon yoghurt into a bowl.", "Add chopped papaya.", "Top with walnuts and a drizzle of honey."),
            "Use any seasonal fruit."),

        // ---------------- Lunch ----------------
        LibRecipe("Rajma chawal", "Lunch", 40, listOf("Vegan", "Comfort"),
            listOf("Rajma curry" to 220.0, "Rice, brown (cooked)" to 150.0, "Green salad (cucumber, tomato, onion)" to 100.0),
            listOf("Soak rajma overnight and pressure-cook until soft.", "Cook onion, tomato, ginger-garlic and spices into a masala.", "Add rajma with some cooking water; simmer 15 minutes.", "Serve with brown rice and salad."),
            "Brown rice adds fibre and keeps you full longer."),
        LibRecipe("Chole with roti", "Lunch", 35, listOf("Vegan"),
            listOf("Chole (chickpea curry)" to 220.0, ROTI to 80.0, "Green salad (cucumber, tomato, onion)" to 80.0),
            listOf("Pressure-cook soaked chickpeas.", "Make a masala with onion, tomato and chole masala.", "Add chickpeas, mash a few, simmer 10 minutes.", "Serve with rotis and salad."),
            "Mashing some chickpeas thickens the gravy without cream."),
        LibRecipe("Dal tadka, rice and sabzi thali", "Lunch", 35, listOf("Vegetarian", "Balanced"),
            listOf("Dal tadka (homemade)" to 180.0, "Rice, white (cooked)" to 150.0, "Mixed vegetable sabzi" to 150.0, "Curd / dahi (toned milk)" to 100.0),
            listOf("Pressure-cook toor dal with turmeric.", "Temper with ghee, cumin, garlic and chilli; pour over the dal.", "Cook mixed vegetables with spices.", "Serve with rice and curd."),
            "Curd adds protein and probiotics."),
        LibRecipe("Palak paneer with roti", "Lunch", 30, listOf("Vegetarian", "High protein"),
            listOf("Palak paneer" to 200.0, ROTI to 80.0),
            listOf("Blanch spinach and blend smooth.", "Cook onion, tomato, garlic and spices.", "Add the spinach purée and paneer cubes; simmer 5 minutes.", "Serve with rotis."),
            "Use low-fat paneer to cut calories."),
        LibRecipe("Soya chunk curry with rice", "Lunch", 30, listOf("Vegan", "High protein"),
            listOf("Soya chunk curry" to 200.0, "Rice, white (cooked)" to 150.0, "Green salad (cucumber, tomato, onion)" to 80.0),
            listOf("Boil soya chunks 5 minutes, squeeze out the water.", "Cook a tomato-onion masala.", "Add chunks and water; simmer 10 minutes.", "Serve with rice."),
            "Soya is one of the richest vegetarian protein sources."),
        LibRecipe("Chicken curry with rice", "Lunch", 40, listOf("Non-veg", "High protein"),
            listOf("Chicken curry (home-style)" to 220.0, "Rice, basmati (cooked)" to 150.0, "Green salad (cucumber, tomato, onion)" to 80.0),
            listOf("Marinate chicken in curd and spices 30 minutes.", "Cook onion, tomato and ginger-garlic into a masala.", "Add chicken; cook covered until tender.", "Serve with basmati rice and salad."),
            "Skinless chicken keeps fat low."),
        LibRecipe("Grilled chicken quinoa bowl", "Lunch", 25, listOf("Non-veg", "High protein"),
            listOf("Chicken breast (cooked)" to 150.0, "Quinoa (cooked)" to 150.0, "Broccoli" to 80.0, "Cucumber" to 60.0, OIL to 5.0),
            listOf("Rub chicken with tandoori masala, lemon and salt; grill or pan-sear.", "Cook quinoa and steam broccoli.", "Slice chicken and arrange over quinoa with vegetables.", "Drizzle a little oil and lemon."),
            "Great meal-prep: keeps 3 days in the fridge."),
        LibRecipe("Fish curry with rice", "Lunch", 35, listOf("Non-veg"),
            listOf("Fish curry" to 220.0, "Rice, white (cooked)" to 150.0),
            listOf("Rub fish with turmeric and salt.", "Cook a tomato, onion and coconut or mustard gravy.", "Slide in the fish; simmer gently 8 minutes.", "Serve with rice."),
            "Rohu, surmai or salmon all work."),
        LibRecipe("Kadhi chawal", "Lunch", 30, listOf("Vegetarian", "Comfort"),
            listOf("Kadhi (Gujarati / Punjabi)" to 200.0, "Rice, white (cooked)" to 150.0, "Bhindi masala" to 100.0),
            listOf("Whisk curd with besan and water.", "Simmer with turmeric, ginger and spices for 15 minutes.", "Temper with cumin, curry leaves and chilli.", "Serve with rice and bhindi."),
            "Keep stirring while it comes to a boil so it doesn't split."),

        // ---------------- Dinner ----------------
        LibRecipe("Masala khichdi with curd", "Dinner", 25, listOf("Vegetarian", "Light"),
            listOf("Masala khichdi (with vegetables)" to 280.0, "Curd / dahi (toned milk)" to 100.0),
            listOf("Rinse rice and moong dal together.", "Sauté cumin, vegetables and spices in a little ghee.", "Add rice, dal and water; pressure-cook 3 whistles.", "Serve with curd."),
            "Easy to digest: a good late dinner."),
        LibRecipe("Tofu stir-fry with brown rice", "Dinner", 20, listOf("Vegan", "High protein"),
            listOf("Tofu (firm)" to 150.0, "Broccoli" to 80.0, "Capsicum (green)" to 50.0, "Mushrooms" to 50.0, OIL to 7.0, "Rice, brown (cooked)" to 120.0),
            listOf("Cube tofu and pan-fry until golden.", "Stir-fry vegetables on high heat 3 minutes.", "Add soy sauce, garlic and chilli; toss in the tofu.", "Serve over brown rice."),
            "Press the tofu first for a crispier result."),
        LibRecipe("Paneer tikka with salad", "Dinner", 30, listOf("Vegetarian", "High protein", "Low carb"),
            listOf("Paneer tikka" to 180.0, "Green salad (cucumber, tomato, onion)" to 120.0),
            listOf("Marinate paneer, onion and capsicum in hung curd and tikka spices.", "Thread on skewers.", "Grill, air-fry or pan-sear until charred.", "Serve with salad and mint chutney."),
            "An air fryer gives tandoor-style edges with little oil."),
        LibRecipe("Egg curry with roti", "Dinner", 25, listOf("High protein"),
            listOf("Egg curry (2 eggs)" to 220.0, ROTI to 80.0),
            listOf("Hard-boil the eggs and halve them.", "Cook an onion-tomato masala with spices.", "Add water and simmer; slide in the eggs.", "Serve with rotis."),
            "Add an extra egg white to the gravy for more protein."),
        LibRecipe("Tandoori chicken with salad", "Dinner", 40, listOf("Non-veg", "High protein", "Low carb"),
            listOf("Tandoori chicken" to 200.0, "Green salad (cucumber, tomato, onion)" to 120.0),
            listOf("Score the chicken and marinate in curd, lemon and tandoori masala (2+ hours).", "Bake at 220 °C for 25–30 minutes or air-fry.", "Rest 5 minutes, serve with salad and lemon."),
            "Overnight marinating makes it juicier."),
        LibRecipe("Lauki chana dal with roti", "Dinner", 30, listOf("Vegan", "Light"),
            listOf("Lauki chana dal" to 220.0, ROTI to 80.0),
            listOf("Soak chana dal 1 hour.", "Pressure-cook with chopped lauki and turmeric.", "Temper with cumin, garlic and tomato.", "Serve with rotis."),
            "Light on the stomach and high in fibre."),
        LibRecipe("Chicken keema with roti", "Dinner", 30, listOf("Non-veg", "High protein"),
            listOf("Chicken keema" to 180.0, "Green peas / matar" to 50.0, ROTI to 80.0),
            listOf("Sauté onion, ginger-garlic and spices.", "Add chicken mince; cook until browned.", "Add peas and tomato; simmer 10 minutes.", "Serve with rotis."),
            "Use breast mince for the leanest version."),
        LibRecipe("Prawn stir-fry", "Dinner", 20, listOf("Non-veg", "High protein", "Low carb"),
            listOf("Prawns (cooked)" to 150.0, "Capsicum (green)" to 60.0, ONION to 40.0, OIL to 7.0, "Rice, white (cooked)" to 100.0),
            listOf("Toss prawns with chilli, garlic and salt.", "Stir-fry onion and capsicum on high heat.", "Add prawns; cook 2–3 minutes until pink.", "Serve with a little rice."),
            "Don't overcook prawns: they turn rubbery."),

        // ---------------- Snacks ----------------
        LibRecipe("Sprouts chaat", "Snack", 10, listOf("Vegan", "Quick", "High protein"),
            listOf("Sprouts chaat" to 180.0),
            listOf("Steam moong sprouts 3 minutes.", "Mix with onion, tomato, cucumber, coriander and chaat masala.", "Finish with lemon juice."),
            "Steaming makes sprouts easier to digest."),
        LibRecipe("Roasted chana and buttermilk", "Snack", 2, listOf("Vegetarian", "Quick"),
            listOf("Roasted chana" to 30.0, "Buttermilk / chaas (plain)" to 250.0),
            listOf("Portion a small handful of roasted chana.", "Serve with chilled chaas spiced with cumin and salt."),
            "A filling 200-kcal snack."),
        LibRecipe("Makhana trail mix", "Snack", 10, listOf("Vegan", "Quick"),
            listOf("Makhana / fox nuts (roasted)" to 25.0, "Almonds" to 10.0, "Pumpkin seeds" to 10.0, "Raisins" to 10.0),
            listOf("Dry-roast makhana until crisp.", "Toss with almonds, pumpkin seeds and raisins.", "Season with a pinch of salt and pepper."),
            "Make a batch and store it in an airtight jar."),
        LibRecipe("Boiled egg chaat", "Snack", 10, listOf("High protein", "Quick", "Low carb"),
            listOf("Egg, whole (boiled)" to 100.0, "Egg white (boiled)" to 66.0, ONION to 20.0, TOMATO to 30.0),
            listOf("Boil eggs, peel and chop.", "Mix with onion, tomato and coriander.", "Sprinkle chaat masala and lemon."),
            "Keep a few boiled eggs in the fridge for quick protein."),
        LibRecipe("Dhokla", "Snack", 25, listOf("Light", "Steamed"),
            listOf("Dhokla (khaman)" to 120.0),
            listOf("Whisk besan with water, lemon juice, ginger, a pinch of sugar and salt; rest 10 minutes.", "Stir in fruit salt (Eno), pour into a greased tin and steam 15 minutes.", "Temper mustard seeds and curry leaves; pour over and cut."),
            "Steamed, not fried: a light Gujarati snack."),
        LibRecipe("Peanut butter banana toast", "Snack", 5, listOf("Vegan", "Pre-workout", "Quick"),
            listOf("Bread, whole wheat" to 60.0, "Peanut butter" to 16.0, "Banana" to 100.0),
            listOf("Toast the bread.", "Spread peanut butter.", "Top with banana slices."),
            "Good 45–60 minutes before training."),
        LibRecipe("Chicken tikka bites", "Snack", 30, listOf("Non-veg", "High protein", "Low carb"),
            listOf("Chicken tikka" to 150.0, "Cucumber" to 80.0),
            listOf("Marinate chicken cubes in curd and tikka spices.", "Grill or air-fry until charred.", "Serve with cucumber sticks and mint chutney."),
            "Batch-cook for the week's snacks."),

        // ---------------- Drinks ----------------
        LibRecipe("Post-workout protein shake", "Drink", 3, listOf("Post-workout", "High protein", "Quick"),
            listOf("Whey protein (generic)" to 30.0, "Milk, double toned (1.5% fat)" to 250.0, "Banana" to 100.0),
            listOf("Blend milk, banana and whey for 20 seconds.", "Drink within an hour of training."),
            "Water instead of milk saves about 120 kcal."),
        LibRecipe("Vegan protein smoothie", "Drink", 5, listOf("Vegan", "Post-workout", "High protein"),
            listOf("Plant protein powder (pea)" to 30.0, "Soy milk (unsweetened)" to 250.0, "Banana" to 100.0, "Peanut butter" to 10.0),
            listOf("Blend everything with a few ice cubes until smooth."),
            "Add a spoon of oats for longer-lasting energy."),
        LibRecipe("Sattu power drink", "Drink", 3, listOf("Vegan", "Quick", "Summer"),
            listOf("Sattu (roasted gram flour)" to 40.0, "Coconut water" to 200.0),
            listOf("Whisk sattu into chilled water or coconut water.", "Add roasted cumin, black salt and lemon.", "Stir well and drink immediately."),
            "A traditional, cheap source of plant protein."),
        LibRecipe("Masala chaas", "Drink", 3, listOf("Vegetarian", "Light"),
            listOf("Masala chaas" to 300.0),
            listOf("Blend curd with water, roasted cumin, mint, ginger and salt.", "Serve chilled."),
            "Great with lunch for digestion."),
    )

    /** One-serving nutrition from the food database. Missing foods are skipped (they're checked in tests). */
    data class Nutrition(val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double)

    /** Every library recipe; new batches are appended so existing indices (used in links) never change. */
    val all: List<LibRecipe> by lazy { base + RecipeLibraryExtra.recipes }

    enum class Diet(val label: String) { VEGAN("Vegan"), VEGETARIAN("Vegetarian"), EGG("Contains egg"), NON_VEG("Non-veg") }

    /** [isVeg], [isVegan], [hasEgg] are per ingredient from the food database. */
    fun dietOf(flags: List<Triple<Boolean, Boolean, Boolean>>): Diet = when {
        flags.any { !it.first && !it.third } -> Diet.NON_VEG    // meat or fish
        flags.any { it.third } -> Diet.EGG
        flags.all { it.second } -> Diet.VEGAN
        else -> Diet.VEGETARIAN
    }

    /** Whether a recipe of [diet] fits the user's diet type (same rules as foods). */
    fun fits(diet: Diet, userDiet: com.fitdecoded.india.domain.DietType): Boolean = when (userDiet) {
        com.fitdecoded.india.domain.DietType.VEGAN -> diet == Diet.VEGAN
        com.fitdecoded.india.domain.DietType.VEGETARIAN -> diet == Diet.VEGAN || diet == Diet.VEGETARIAN
        com.fitdecoded.india.domain.DietType.EGGETARIAN -> diet != Diet.NON_VEG
        else -> true
    }

    fun youtubeUrl(r: LibRecipe): String =
        "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode("${r.name} healthy recipe", "UTF-8")
}
