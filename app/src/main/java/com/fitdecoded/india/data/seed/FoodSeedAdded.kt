package com.fitdecoded.india.data.seed

/**
 * Seed v9: foods people asked for that no earlier list or the bundled library had, mostly Indian non-veg and
 * egg dishes (Bengali, Kerala, Goan, Hyderabadi, Indo-Chinese), South Indian snacks, chaats and drinks.
 * Per 100 g / 100 ml, TYPICAL-RECIPE ESTIMATES from IFCT 2017 / USDA ingredient values: every row is labelled as
 * an estimate and can be edited. Diet flags follow the app's convention: egg dishes are veg = false, egg = true.
 */
private const val EST = "Typical recipe (estimate)"

private const val NONVEG = "Non-vegetarian"
private const val EGG = "Eggs"
private const val FAST = "Fast food"
private const val FARSAN = "Snacks & street food"
private const val SWEET = "Sweets & desserts"
private const val DRINK = "Shakes & beverages"
private const val BREAKFAST = "Breakfast"
private const val SHAAK = "Sabzi & shaak"
private const val THALI = "Thali & combos"
private const val SOUP = "Soups"
private const val BAKERY = "Bakery & biscuits"
private const val DAIRY = "Dairy"
private const val REGIONAL = "Regional meals"

object FoodSeedAdded {
    val foods = listOf(
        // ---- Non-veg: Bengali, Kerala, Goan, Hyderabadi, Mughlai ----
        SeedFood("Chicken rezala (Bengali white curry)", NONVEG, 200.0, 16.0, 5.0, 13.0, 0.5, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Mutton rezala", NONVEG, 230.0, 15.0, 5.0, 17.0, 0.5, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Chicken chaap (Kolkata Mughlai)", NONVEG, 240.0, 18.0, 5.0, 16.5, 0.5, "1 piece with gravy (150 g)", 150.0, EST, veg = false),
        SeedFood("Fish chop (Bengali, fried)", NONVEG, 240.0, 12.0, 20.0, 12.5, 1.0, "1 piece (70 g)", 70.0, EST, veg = false),
        SeedFood("Mutton cutlet (fried)", NONVEG, 260.0, 14.0, 18.0, 15.0, 1.0, "1 piece (70 g)", 70.0, EST, veg = false),
        SeedFood("Karimeen pollichathu (pearl spot fish)", NONVEG, 190.0, 18.0, 4.0, 11.0, 0.5, "1 fish (150 g)", 150.0, EST, veg = false),
        SeedFood("Chemmeen curry (Kerala prawn curry)", NONVEG, 140.0, 14.0, 4.0, 7.5, 1.0, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Fish moilee / molee (coconut milk)", NONVEG, 150.0, 13.0, 4.0, 9.0, 0.8, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Nadan chicken curry (Kerala)", NONVEG, 175.0, 15.0, 4.0, 11.0, 1.0, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Chicken cafreal (Goan)", NONVEG, 190.0, 22.0, 3.0, 10.0, 0.8, "1 portion (150 g)", 150.0, EST, veg = false),
        SeedFood("Sorpotel (Goan pork)", NONVEG, 260.0, 16.0, 4.0, 20.0, 1.0, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Kadai mutton", NONVEG, 215.0, 16.0, 5.0, 14.5, 1.2, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Mutton handi", NONVEG, 225.0, 15.0, 5.0, 16.0, 1.0, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Chicken changezi", NONVEG, 230.0, 17.0, 5.0, 16.0, 0.8, "1 katori (150 g)", 150.0, EST, veg = false),
        SeedFood("Tangdi kabab (chicken drumstick)", NONVEG, 210.0, 24.0, 3.0, 11.5, 0.3, "2 pieces (150 g)", 150.0, EST, veg = false),
        SeedFood("Fish kebab / fish tikka kebab", NONVEG, 175.0, 20.0, 5.0, 8.0, 0.5, "4 pieces (120 g)", 120.0, EST, veg = false),
        SeedFood("Tandoori prawns", NONVEG, 150.0, 22.0, 4.0, 5.0, 0.5, "6 pieces (120 g)", 120.0, EST, veg = false),
        SeedFood("Chicken pakora (fried)", NONVEG, 260.0, 18.0, 12.0, 15.5, 1.0, "6 pieces (100 g)", 100.0, EST, veg = false),
        SeedFood("Fish pakora (fried)", NONVEG, 240.0, 17.0, 12.0, 14.0, 1.0, "6 pieces (100 g)", 100.0, EST, veg = false),
        SeedFood("Fish fingers (fried)", NONVEG, 260.0, 13.0, 20.0, 14.0, 1.0, "5 pieces (100 g)", 100.0, EST, veg = false),
        SeedFood("Quail fry (bater)", NONVEG, 230.0, 22.0, 4.0, 14.0, 0.3, "1 bird (120 g)", 120.0, EST, veg = false),
        SeedFood("Chicken bone broth (clear soup)", SOUP, 15.0, 2.5, 0.5, 0.4, 0.0, "1 cup (240 ml)", 240.0, EST, veg = false),
        SeedFood("Chicken mandi (rice with chicken)", NONVEG, 185.0, 10.0, 21.0, 7.0, 0.6, "1 plate (400 g)", 400.0, EST, veg = false),
        SeedFood("Chicken kabsa", NONVEG, 175.0, 9.5, 21.0, 6.0, 0.8, "1 plate (350 g)", 350.0, EST, veg = false),
        SeedFood("Al faham chicken (grilled)", NONVEG, 200.0, 24.0, 2.0, 11.0, 0.3, "Quarter chicken (180 g)", 180.0, EST, veg = false),

        // ---- Non-veg: Indo-Chinese and fast food ----
        SeedFood("Chicken majestic (Hyderabadi)", NONVEG, 255.0, 19.0, 10.0, 15.5, 0.6, "1 plate (150 g)", 150.0, EST, veg = false),
        SeedFood("Apollo fish (Hyderabadi)", NONVEG, 230.0, 17.0, 10.0, 13.5, 0.6, "1 plate (150 g)", 150.0, EST, veg = false),
        SeedFood("Chicken 555", NONVEG, 260.0, 18.0, 12.0, 15.5, 0.6, "1 plate (150 g)", 150.0, EST, veg = false),
        SeedFood("Honey chilli chicken", NONVEG, 245.0, 15.0, 20.0, 11.5, 0.8, "1 plate (150 g)", 150.0, EST, veg = false),
        SeedFood("Garlic chicken (Indo-Chinese)", NONVEG, 200.0, 17.0, 8.0, 11.0, 0.6, "1 plate (150 g)", 150.0, EST, veg = false),
        SeedFood("Chicken schezwan noodles", NONVEG, 175.0, 8.0, 22.0, 6.0, 1.2, "1 plate (300 g)", 300.0, EST, veg = false),
        SeedFood("Chicken triple schezwan rice", NONVEG, 185.0, 7.0, 25.0, 6.5, 1.0, "1 plate (400 g)", 400.0, EST, veg = false),
        SeedFood("Chicken satay with peanut sauce", NONVEG, 230.0, 22.0, 6.0, 13.0, 0.8, "4 skewers (120 g)", 120.0, EST, veg = false),
        SeedFood("Chicken teriyaki", NONVEG, 170.0, 20.0, 9.0, 6.0, 0.3, "1 portion (150 g)", 150.0, EST, veg = false),
        SeedFood("Chicken stroganoff", NONVEG, 165.0, 14.0, 5.0, 10.0, 0.5, "1 portion (200 g)", 200.0, EST, veg = false),
        SeedFood("Chicken shawarma roll", FAST, 230.0, 12.0, 22.0, 10.5, 1.5, "1 roll (220 g)", 220.0, EST, veg = false),
        SeedFood("Chicken wrap (grilled)", FAST, 210.0, 13.0, 22.0, 7.5, 2.0, "1 wrap (200 g)", 200.0, EST, veg = false),
        SeedFood("Chicken samosa (keema)", FARSAN, 290.0, 11.0, 26.0, 16.0, 1.5, "1 piece (60 g)", 60.0, EST, veg = false),
        SeedFood("Chicken lasagna", FAST, 150.0, 10.0, 13.0, 6.5, 1.0, "1 piece (250 g)", 250.0, EST, veg = false),
        SeedFood("Tuna sandwich", FAST, 230.0, 13.0, 24.0, 9.0, 2.0, "1 sandwich (150 g)", 150.0, EST, veg = false),

        // ---- Egg dishes ----
        SeedFood("Mughlai paratha (egg stuffed)", EGG, 290.0, 10.0, 28.0, 15.5, 1.5, "1 piece (180 g)", 180.0, EST, veg = false, egg = true),
        SeedFood("Egg chop / dimer chop (Bengali)", EGG, 240.0, 9.0, 18.0, 14.5, 1.5, "1 piece (90 g)", 90.0, EST, veg = false, egg = true),
        SeedFood("Egg pakora (anda pakoda)", EGG, 220.0, 10.0, 12.0, 14.5, 1.0, "2 pieces (100 g)", 100.0, EST, veg = false, egg = true),
        SeedFood("Egg korma / egg kurma", EGG, 160.0, 8.0, 6.0, 11.5, 1.0, "1 katori with 2 eggs (180 g)", 180.0, EST, veg = false, egg = true),
        SeedFood("Egg manchurian", EGG, 200.0, 9.0, 13.0, 12.5, 1.0, "1 plate (150 g)", 150.0, EST, veg = false, egg = true),
        SeedFood("Egg chilla (besan and egg)", EGG, 190.0, 11.0, 12.0, 11.0, 2.5, "1 chilla (100 g)", 100.0, EST, veg = false, egg = true),
        SeedFood("Omelette sandwich", EGG, 230.0, 10.5, 23.0, 10.5, 1.8, "1 sandwich (150 g)", 150.0, EST, veg = false, egg = true),
        SeedFood("Bombay toast / masala French toast (egg)", EGG, 240.0, 9.5, 24.0, 12.0, 1.5, "2 slices (110 g)", 110.0, EST, veg = false, egg = true),
        SeedFood("Instant noodles with egg (egg Maggi)", EGG, 190.0, 7.0, 22.0, 8.0, 1.0, "1 bowl (250 g)", 250.0, EST, veg = false, egg = true),
        SeedFood("Egg pasta (red sauce)", EGG, 160.0, 7.0, 22.0, 5.0, 1.5, "1 plate (250 g)", 250.0, EST, veg = false, egg = true),
        SeedFood("Egg thali (egg curry, rice, roti, salad)", THALI, 145.0, 6.0, 19.0, 5.0, 1.8, "1 thali (500 g)", 500.0, EST, veg = false, egg = true),
        SeedFood("Mutton thali (mutton curry, rice, roti, salad)", THALI, 160.0, 8.0, 18.0, 6.5, 1.5, "1 thali (550 g)", 550.0, EST, veg = false),
        SeedFood("Achappam (rose cookies)", SWEET, 480.0, 6.0, 55.0, 26.0, 2.0, "3 pieces (30 g)", 30.0, EST, veg = false, egg = true),

        // ---- Veg snacks, chaat and South Indian ----
        SeedFood("Unniyappam", SWEET, 300.0, 4.0, 50.0, 9.5, 2.5, "3 pieces (75 g)", 75.0, EST),
        SeedFood("Pazham pori (banana fritter)", FARSAN, 250.0, 3.0, 40.0, 9.0, 2.5, "1 piece (70 g)", 70.0, EST, vegan = true),
        SeedFood("Parippu vada (Kerala dal vada)", FARSAN, 330.0, 13.0, 32.0, 17.0, 7.0, "1 piece (40 g)", 40.0, EST, vegan = true),
        SeedFood("Kappa puzhukku (tapioca mash with coconut)", REGIONAL, 170.0, 1.5, 32.0, 4.5, 2.5, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Kosambari (moong dal salad)", SHAAK, 95.0, 5.5, 13.0, 2.5, 3.5, "1 katori (100 g)", 100.0, EST, vegan = true),
        SeedFood("Ennegai (stuffed brinjal curry)", SHAAK, 140.0, 3.0, 10.0, 10.0, 4.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Majjige huli (buttermilk curry)", SHAAK, 85.0, 3.0, 6.0, 5.5, 1.0, "1 katori (150 g)", 150.0, EST),
        SeedFood("Jowar upma", BREAKFAST, 140.0, 4.0, 22.0, 4.0, 3.0, "1 plate (200 g)", 200.0, EST, vegan = true),
        SeedFood("Radhaballavi (dal-stuffed puri)", REGIONAL, 330.0, 8.0, 40.0, 15.5, 4.0, "2 pieces (80 g)", 80.0, EST, vegan = true),
        SeedFood("Chana chaat", FARSAN, 140.0, 6.5, 21.0, 3.5, 5.5, "1 bowl (150 g)", 150.0, EST, vegan = true),
        SeedFood("Tokri chaat", FARSAN, 260.0, 6.0, 32.0, 12.0, 3.5, "1 tokri (200 g)", 200.0, EST),
        SeedFood("Veg lasagna", FAST, 140.0, 6.5, 15.0, 6.0, 1.5, "1 piece (250 g)", 250.0, EST),
        SeedFood("Tom yum soup (veg)", SOUP, 35.0, 1.5, 4.0, 1.5, 0.8, "1 bowl (250 ml)", 250.0, EST),
        SeedFood("Greek yogurt (plain)", DAIRY, 75.0, 9.0, 4.0, 2.5, 0.0, "1 cup (150 g)", 150.0, EST),
        SeedFood("Osmania biscuit", BAKERY, 480.0, 7.0, 65.0, 21.0, 1.5, "2 biscuits (25 g)", 25.0, EST),
        SeedFood("Ice cream sundae", SWEET, 210.0, 3.5, 30.0, 8.5, 0.5, "1 cup (150 g)", 150.0, EST),

        // ---- Drinks ----
        SeedFood("Irani chai", DRINK, 75.0, 2.5, 10.0, 3.0, 0.0, "1 cup (150 ml)", 150.0, EST),
        SeedFood("Noon chai (Kashmiri pink tea)", DRINK, 65.0, 2.5, 6.0, 3.5, 0.0, "1 cup (200 ml)", 200.0, EST),
        SeedFood("Kahwa (Kashmiri green tea, almonds)", DRINK, 30.0, 0.5, 5.0, 1.0, 0.2, "1 cup (150 ml)", 150.0, EST, vegan = true),
        SeedFood("Butter tea (Ladakhi gur gur chai)", DRINK, 60.0, 0.5, 1.0, 6.0, 0.0, "1 cup (200 ml)", 200.0, EST),
        SeedFood("Cold brew coffee (black)", DRINK, 2.0, 0.2, 0.3, 0.0, 0.0, "1 glass (300 ml)", 300.0, EST, vegan = true),
        SeedFood("Ragi ambali (fermented ragi drink)", DRINK, 45.0, 1.6, 8.0, 0.8, 1.0, "1 glass (250 ml)", 250.0, EST),
        SeedFood("Sattu sharbat (salted)", DRINK, 45.0, 2.5, 7.0, 0.6, 1.8, "1 glass (250 ml)", 250.0, EST, vegan = true),
        SeedFood("Bael sharbat", DRINK, 60.0, 0.6, 14.0, 0.1, 1.5, "1 glass (250 ml)", 250.0, EST, vegan = true),
    )
}
