package com.fitdecoded.india.data.seed

/**
 * Regional Indian dishes (Gujarati first, then other states) that the starter lists and the bundled INDB
 * recipe set don't cover. Values are per 100 g and are TYPICAL-RECIPE ESTIMATES: farsan, sweets and fried
 * snacks vary a lot with oil, ghee and sugar, so every row is labelled as an estimate and can be edited.
 * Names carry common local spellings in brackets so search finds them (e.g. "Bhajiya", "Bhajia", "Pakoda").
 */
private const val EST = "Typical recipe (estimate)"

object FoodSeedRegional {
    val categories = listOf("Gujarati farsan & snacks", "Gujarati meals", "Regional sweets", "Regional meals")

    private const val GF = "Gujarati farsan & snacks"
    private const val GM = "Gujarati meals"
    private const val SW = "Regional sweets"
    private const val RM = "Regional meals"

    val foods = listOf(
        // ---- Gujarati farsan & snacks ----
        SeedFood("Nylon gathiya / papdi gathiya", GF, 545.0, 14.5, 48.0, 33.0, 8.0, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Methi gota (methi na bhajiya / bhajia)", GF, 330.0, 8.0, 32.0, 19.0, 5.0, "6 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Mirchi bhajiya / mirchi vada", GF, 280.0, 6.0, 25.0, 17.5, 4.0, "1 piece (50 g)", 50.0, EST, vegan = true),
        SeedFood("Bataka bhajiya (potato bhajia / aloo pakoda)", GF, 290.0, 5.0, 31.0, 16.5, 3.0, "6 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Methi muthiya (steamed)", GF, 210.0, 6.5, 30.0, 7.0, 5.0, "5 pieces (100 g)", 100.0, EST, vegan = true),
        SeedFood("Dudhi muthiya (lauki muthia)", GF, 190.0, 5.5, 28.0, 6.0, 4.0, "5 pieces (100 g)", 100.0, EST, vegan = true),
        SeedFood("Thepla (plain / dudhi)", GF, 310.0, 8.0, 44.0, 11.5, 6.0, "1 thepla (45 g)", 45.0, EST, vegan = true),
        SeedFood("Dhebra (bajra methi)", GF, 330.0, 8.0, 42.0, 14.5, 7.0, "2 pieces (60 g)", 60.0, EST),
        SeedFood("Kutchi dabeli masala peanuts", GF, 560.0, 22.0, 20.0, 44.0, 8.0, "1 tbsp (15 g)", 15.0, EST, vegan = true),

        // ---- Gujarati meals ----
        SeedFood("Vagharelo bhaat (tempered rice)", GM, 165.0, 3.0, 27.0, 5.0, 0.8, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Bataka nu shaak (Gujarati potato sabzi)", GM, 115.0, 1.8, 15.5, 5.0, 2.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Ringan bateta nu shaak", GM, 105.0, 2.0, 12.0, 5.5, 3.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Lasaniya bateta", GM, 135.0, 2.0, 16.0, 7.0, 2.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Gujarati rotli (thin roti with ghee)", GM, 300.0, 8.5, 48.0, 8.0, 5.0, "1 rotli (25 g)", 25.0, EST),

        // ---- Regional sweets ----
        SeedFood("Son papdi", SW, 500.0, 6.5, 62.0, 25.0, 1.5, "2 pieces (40 g)", 40.0, EST),
        SeedFood("Milk barfi (khoya barfi)", SW, 400.0, 10.0, 52.0, 17.0, 0.0, "1 piece (30 g)", 30.0, EST),
        SeedFood("Sheero (suji halwa, Gujarati)", SW, 330.0, 4.0, 45.0, 15.0, 1.0, "1 katori (120 g)", 120.0, EST),
        SeedFood("Mysore pak", SW, 560.0, 6.0, 45.0, 40.0, 2.5, "1 piece (30 g)", 30.0, EST),
        SeedFood("Payasam (semiya)", SW, 160.0, 4.0, 24.0, 5.5, 0.5, "1 katori (150 g)", 150.0, EST),
        SeedFood("Thekua", SW, 470.0, 6.5, 62.0, 22.0, 3.5, "2 pieces (50 g)", 50.0, EST),
        SeedFood("Pinni (atta pinni)", SW, 500.0, 8.0, 50.0, 30.0, 4.0, "1 piece (40 g)", 40.0, EST),

        // ---- Other regional meals & street food ----
        SeedFood("Misal pav (with 2 pav)", RM, 190.0, 7.0, 25.0, 7.0, 4.5, "1 plate (300 g)", 300.0, EST),
        SeedFood("Jowar bhakri", RM, 330.0, 9.5, 68.0, 2.5, 8.0, "1 bhakri (60 g)", 60.0, EST, vegan = true),
        SeedFood("Makki ki roti", RM, 310.0, 6.5, 50.0, 9.5, 7.0, "1 roti (60 g)", 60.0, EST, vegan = true),
        SeedFood("Amritsari kulcha (stuffed)", RM, 300.0, 7.5, 42.0, 11.5, 3.0, "1 kulcha (120 g)", 120.0, EST),
        SeedFood("Macher jhol (fish curry, Bengali)", RM, 125.0, 12.0, 4.0, 7.0, 1.0, "1 katori (200 g)", 200.0, EST, veg = false),
        SeedFood("Kozhukattai (sweet)", RM, 230.0, 3.0, 42.0, 5.5, 2.5, "3 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Murukku (South Indian)", RM, 520.0, 8.5, 55.0, 30.0, 3.5, "1 bowl (40 g)", 40.0, EST, vegan = true),
    )

    /** Shipped in seed v6 only and now covered by FoodSeedMeals/FoodSeedMore under other names; removed on upgrade if unused. */
    val removedInV8 = listOf(
        "Fafda (besan sticks)",
        "Fafda jalebi (plate)",
        "Gathiya (Bhavnagari ganthiya)",
        "Tikha gathiya (masala ganthiya)",
        "Chorafali",
        "Bataka vada (batata vada)",
        "Mix bhajiya (mixed bhajia)",
        "Dal vada (Gujarati moong dal vada)",
        "Idada (white dhokla)",
        "Sev khamani",
        "Locho (Surti locho)",
        "Patra (alu vadi / patrode)",
        "Khichu (papdi no lot)",
        "Lilva kachori (tuver kachori)",
        "Ghughra (savoury, peas filling)",
        "Chevdo (Gujarati chivda / namkeen)",
        "Mathiya (mathia papad)",
        "Farsi puri",
        "Masala khakhra",
        "Sev usal",
        "Ragda pattice",
        "Dal dhokli",
        "Vaghareli khichdi",
        "Tindora nu shaak (ivy gourd)",
        "Bhinda nu shaak (bhindi sabzi)",
        "Chana nu shaak (kala chana)",
        "Val nu shaak (field beans)",
        "Bhakhri (Gujarati wheat bhakri)",
        "Aamras (keri no ras)",
        "Gujarati thali (dal, bhaat, rotli, shaak, kadhi)",
        "Basundi",
        "Doodhpak",
        "Sukhdi / gol papdi",
        "Magas (besan ladoo, Gujarati)",
        "Adadiya pak",
        "Ghari (Surti ghari)",
        "Sutarfeni",
        "Ghughra (sweet, mawa/coconut)",
        "Penda (peda)",
        "Gulab pak",
        "Shakkarpara",
        "Lapsi (sweet broken wheat)",
        "Malpua",
        "Ghevar (plain)",
        "Churma ladoo",
        "Modak (steamed, ukadiche)",
        "Puran poli (Maharashtrian)",
        "Sandesh",
        "Rasmalai",
        "Mishti doi",
        "Cham cham",
        "Imarti",
        "Petha (Agra)",
        "Sabudana vada",
        "Thalipeeth",
        "Zunka (pithla)",
        "Usal (matki)",
        "Kothimbir vadi",
        "Sol kadhi",
        "Dal baati churma (plate)",
        "Baati (with ghee)",
        "Gatte ki sabzi",
        "Ker sangri",
        "Pyaaz kachori",
        "Litti chokha (plate)",
        "Chole bhature (plate)",
        "Sarson ka saag",
        "Luchi",
        "Aloo posto",
        "Shukto",
        "Pesarattu (moong dosa)",
        "Banana chips (Kerala)",
    )
}
