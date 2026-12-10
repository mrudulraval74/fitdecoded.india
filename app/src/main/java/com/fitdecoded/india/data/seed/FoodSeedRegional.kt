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
        SeedFood("Fafda (besan sticks)", GF, 520.0, 14.0, 50.0, 29.0, 8.0, "5 sticks (50 g)", 50.0, EST, vegan = true),
        SeedFood("Fafda jalebi (plate)", GF, 470.0, 7.5, 61.0, 22.0, 4.0, "1 plate (150 g)", 150.0, EST),
        SeedFood("Gathiya (Bhavnagari ganthiya)", GF, 540.0, 15.0, 47.0, 32.0, 8.5, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Nylon gathiya / papdi gathiya", GF, 545.0, 14.5, 48.0, 33.0, 8.0, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Tikha gathiya (masala ganthiya)", GF, 540.0, 15.0, 47.0, 32.0, 8.5, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Chorafali", GF, 500.0, 13.0, 52.0, 26.0, 7.0, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Methi gota (methi na bhajiya / bhajia)", GF, 330.0, 8.0, 32.0, 19.0, 5.0, "6 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Bataka vada (batata vada)", GF, 260.0, 4.5, 30.0, 13.5, 2.8, "1 vada (60 g)", 60.0, EST, vegan = true),
        SeedFood("Mirchi bhajiya / mirchi vada", GF, 280.0, 6.0, 25.0, 17.5, 4.0, "1 piece (50 g)", 50.0, EST, vegan = true),
        SeedFood("Bataka bhajiya (potato bhajia / aloo pakoda)", GF, 290.0, 5.0, 31.0, 16.5, 3.0, "6 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Mix bhajiya (mixed bhajia)", GF, 300.0, 6.5, 29.0, 18.0, 3.8, "6 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Dal vada (Gujarati moong dal vada)", GF, 300.0, 11.0, 28.0, 16.5, 5.0, "4 vadas (80 g)", 80.0, EST, vegan = true),
        SeedFood("Idada (white dhokla)", GF, 150.0, 4.5, 26.0, 3.0, 1.5, "3 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Sev khamani", GF, 220.0, 8.0, 25.0, 10.0, 3.0, "1 plate (120 g)", 120.0, EST, vegan = true),
        SeedFood("Locho (Surti locho)", GF, 190.0, 7.5, 22.0, 8.0, 3.5, "1 plate (150 g)", 150.0, EST),
        SeedFood("Patra (alu vadi / patrode)", GF, 210.0, 6.0, 26.0, 9.0, 5.0, "4 pieces (100 g)", 100.0, EST, vegan = true),
        SeedFood("Methi muthiya (steamed)", GF, 210.0, 6.5, 30.0, 7.0, 5.0, "5 pieces (100 g)", 100.0, EST, vegan = true),
        SeedFood("Dudhi muthiya (lauki muthia)", GF, 190.0, 5.5, 28.0, 6.0, 4.0, "5 pieces (100 g)", 100.0, EST, vegan = true),
        SeedFood("Khichu (papdi no lot)", GF, 140.0, 2.5, 26.0, 3.0, 1.0, "1 bowl (150 g)", 150.0, EST, vegan = true),
        SeedFood("Lilva kachori (tuver kachori)", GF, 380.0, 8.0, 40.0, 21.0, 6.0, "2 kachori (70 g)", 70.0, EST, vegan = true),
        SeedFood("Ghughra (savoury, peas filling)", GF, 360.0, 7.0, 40.0, 19.0, 4.5, "2 pieces (70 g)", 70.0, EST, vegan = true),
        SeedFood("Chevdo (Gujarati chivda / namkeen)", GF, 480.0, 10.0, 50.0, 27.0, 5.0, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Mathiya (mathia papad)", GF, 430.0, 14.0, 58.0, 16.0, 9.0, "2 pieces (30 g)", 30.0, EST, vegan = true),
        SeedFood("Farsi puri", GF, 500.0, 8.0, 55.0, 28.0, 2.5, "3 puris (45 g)", 45.0, EST, vegan = true),
        SeedFood("Masala khakhra", GF, 420.0, 12.0, 62.0, 14.0, 9.0, "2 khakhra (40 g)", 40.0, EST, vegan = true),
        SeedFood("Thepla (plain / dudhi)", GF, 310.0, 8.0, 44.0, 11.5, 6.0, "1 thepla (45 g)", 45.0, EST, vegan = true),
        SeedFood("Dhebra (bajra methi)", GF, 330.0, 8.0, 42.0, 14.5, 7.0, "2 pieces (60 g)", 60.0, EST),
        SeedFood("Sev usal", GF, 190.0, 7.5, 21.0, 8.5, 5.0, "1 plate (250 g)", 250.0, EST, vegan = true),
        SeedFood("Ragda pattice", GF, 175.0, 5.5, 25.0, 6.0, 4.5, "1 plate (250 g)", 250.0, EST, vegan = true),
        SeedFood("Kutchi dabeli masala peanuts", GF, 560.0, 22.0, 20.0, 44.0, 8.0, "1 tbsp (15 g)", 15.0, EST, vegan = true),

        // ---- Gujarati meals ----
        SeedFood("Dal dhokli", GM, 140.0, 5.5, 20.0, 4.2, 3.0, "1 bowl (250 g)", 250.0, EST, vegan = true),
        SeedFood("Vagharelo bhaat (tempered rice)", GM, 165.0, 3.0, 27.0, 5.0, 0.8, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Vaghareli khichdi", GM, 140.0, 4.8, 21.0, 4.0, 2.5, "1 bowl (250 g)", 250.0, EST),
        SeedFood("Bataka nu shaak (Gujarati potato sabzi)", GM, 115.0, 1.8, 15.5, 5.0, 2.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Ringan bateta nu shaak", GM, 105.0, 2.0, 12.0, 5.5, 3.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Tindora nu shaak (ivy gourd)", GM, 85.0, 1.8, 7.5, 5.5, 3.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Bhinda nu shaak (bhindi sabzi)", GM, 110.0, 2.5, 9.5, 7.0, 4.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Chana nu shaak (kala chana)", GM, 150.0, 7.5, 20.0, 4.5, 6.5, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Val nu shaak (field beans)", GM, 135.0, 7.0, 18.0, 4.0, 6.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Lasaniya bateta", GM, 135.0, 2.0, 16.0, 7.0, 2.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Bhakhri (Gujarati wheat bhakri)", GM, 380.0, 9.0, 55.0, 13.5, 6.0, "1 bhakhri (50 g)", 50.0, EST, vegan = true),
        SeedFood("Gujarati rotli (thin roti with ghee)", GM, 300.0, 8.5, 48.0, 8.0, 5.0, "1 rotli (25 g)", 25.0, EST),
        SeedFood("Aamras (keri no ras)", GM, 95.0, 0.8, 22.5, 0.4, 1.6, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Gujarati thali (dal, bhaat, rotli, shaak, kadhi)", GM, 150.0, 4.5, 21.0, 5.5, 2.5, "1 thali (600 g)", 600.0, EST),

        // ---- Regional sweets ----
        SeedFood("Basundi", SW, 210.0, 6.0, 25.0, 9.5, 0.2, "1 katori (100 g)", 100.0, EST),
        SeedFood("Doodhpak", SW, 175.0, 5.0, 24.0, 6.5, 0.2, "1 katori (150 g)", 150.0, EST),
        SeedFood("Sukhdi / gol papdi", SW, 470.0, 7.0, 60.0, 22.5, 4.5, "1 piece (40 g)", 40.0, EST),
        SeedFood("Magas (besan ladoo, Gujarati)", SW, 500.0, 9.0, 52.0, 28.5, 3.5, "1 piece (40 g)", 40.0, EST),
        SeedFood("Adadiya pak", SW, 480.0, 11.0, 46.0, 28.0, 4.0, "1 piece (40 g)", 40.0, EST),
        SeedFood("Ghari (Surti ghari)", SW, 520.0, 8.0, 45.0, 34.0, 2.0, "1 ghari (60 g)", 60.0, EST),
        SeedFood("Sutarfeni", SW, 500.0, 5.5, 62.0, 25.5, 1.0, "1 piece (40 g)", 40.0, EST),
        SeedFood("Ghughra (sweet, mawa/coconut)", SW, 450.0, 6.0, 52.0, 24.0, 2.5, "2 pieces (60 g)", 60.0, EST),
        SeedFood("Son papdi", SW, 500.0, 6.5, 62.0, 25.0, 1.5, "2 pieces (40 g)", 40.0, EST),
        SeedFood("Milk barfi (khoya barfi)", SW, 400.0, 10.0, 52.0, 17.0, 0.0, "1 piece (30 g)", 30.0, EST),
        SeedFood("Penda (peda)", SW, 380.0, 9.5, 55.0, 13.5, 0.0, "2 pieces (40 g)", 40.0, EST),
        SeedFood("Gulab pak", SW, 450.0, 9.0, 55.0, 21.5, 0.5, "1 piece (40 g)", 40.0, EST),
        SeedFood("Shakkarpara", SW, 480.0, 6.0, 64.0, 22.0, 1.5, "1 bowl (40 g)", 40.0, EST),
        SeedFood("Lapsi (sweet broken wheat)", SW, 290.0, 5.0, 42.0, 11.5, 4.0, "1 katori (120 g)", 120.0, EST),
        SeedFood("Sheero (suji halwa, Gujarati)", SW, 330.0, 4.0, 45.0, 15.0, 1.0, "1 katori (120 g)", 120.0, EST),
        SeedFood("Malpua", SW, 380.0, 6.0, 50.0, 17.5, 1.0, "2 pieces (80 g)", 80.0, EST),
        SeedFood("Ghevar (plain)", SW, 470.0, 5.0, 52.0, 27.0, 1.0, "1 piece (80 g)", 80.0, EST),
        SeedFood("Churma ladoo", SW, 490.0, 7.5, 58.0, 25.5, 4.0, "1 ladoo (50 g)", 50.0, EST),
        SeedFood("Modak (steamed, ukadiche)", SW, 250.0, 3.5, 40.0, 8.5, 3.0, "2 modak (80 g)", 80.0, EST),
        SeedFood("Puran poli (Maharashtrian)", SW, 300.0, 7.5, 52.0, 7.0, 5.0, "1 poli (90 g)", 90.0, EST),
        SeedFood("Sandesh", SW, 320.0, 11.0, 42.0, 12.0, 0.0, "2 pieces (50 g)", 50.0, EST),
        SeedFood("Rasmalai", SW, 220.0, 7.0, 25.0, 10.0, 0.0, "2 pieces (100 g)", 100.0, EST),
        SeedFood("Mishti doi", SW, 150.0, 4.0, 22.0, 5.0, 0.0, "1 cup (100 g)", 100.0, EST),
        SeedFood("Cham cham", SW, 300.0, 7.0, 50.0, 8.0, 0.0, "1 piece (50 g)", 50.0, EST),
        SeedFood("Mysore pak", SW, 560.0, 6.0, 45.0, 40.0, 2.5, "1 piece (30 g)", 30.0, EST),
        SeedFood("Payasam (semiya)", SW, 160.0, 4.0, 24.0, 5.5, 0.5, "1 katori (150 g)", 150.0, EST),
        SeedFood("Thekua", SW, 470.0, 6.5, 62.0, 22.0, 3.5, "2 pieces (50 g)", 50.0, EST),
        SeedFood("Pinni (atta pinni)", SW, 500.0, 8.0, 50.0, 30.0, 4.0, "1 piece (40 g)", 40.0, EST),
        SeedFood("Imarti", SW, 410.0, 4.5, 63.0, 15.5, 1.0, "1 piece (50 g)", 50.0, EST),
        SeedFood("Petha (Agra)", SW, 330.0, 0.5, 82.0, 0.2, 0.8, "2 pieces (40 g)", 40.0, EST, vegan = true),

        // ---- Other regional meals & street food ----
        SeedFood("Misal pav (with 2 pav)", RM, 190.0, 7.0, 25.0, 7.0, 4.5, "1 plate (300 g)", 300.0, EST),
        SeedFood("Sabudana vada", RM, 320.0, 4.0, 40.0, 16.0, 2.0, "2 vadas (80 g)", 80.0, EST, vegan = true),
        SeedFood("Thalipeeth", RM, 260.0, 8.5, 35.0, 9.5, 6.0, "1 thalipeeth (80 g)", 80.0, EST, vegan = true),
        SeedFood("Zunka (pithla)", RM, 175.0, 7.5, 15.0, 9.5, 4.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Jowar bhakri", RM, 330.0, 9.5, 68.0, 2.5, 8.0, "1 bhakri (60 g)", 60.0, EST, vegan = true),
        SeedFood("Usal (matki)", RM, 140.0, 7.5, 18.0, 4.5, 5.5, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Kothimbir vadi", RM, 270.0, 8.0, 27.0, 14.5, 5.0, "4 pieces (80 g)", 80.0, EST, vegan = true),
        SeedFood("Sol kadhi", RM, 70.0, 0.8, 4.5, 5.5, 0.5, "1 glass (200 ml)", 200.0, EST, vegan = true),
        SeedFood("Dal baati churma (plate)", RM, 400.0, 9.5, 48.0, 19.0, 5.5, "1 plate (350 g)", 350.0, EST),
        SeedFood("Baati (with ghee)", RM, 420.0, 9.0, 52.0, 19.5, 5.5, "1 baati (70 g)", 70.0, EST),
        SeedFood("Gatte ki sabzi", RM, 170.0, 6.5, 14.0, 10.0, 3.0, "1 katori (150 g)", 150.0, EST),
        SeedFood("Ker sangri", RM, 190.0, 5.0, 16.0, 12.0, 9.0, "1 katori (100 g)", 100.0, EST, vegan = true),
        SeedFood("Pyaaz kachori", RM, 420.0, 7.5, 44.0, 24.0, 4.0, "1 kachori (80 g)", 80.0, EST, vegan = true),
        SeedFood("Litti chokha (plate)", RM, 210.0, 7.0, 30.0, 7.0, 5.5, "1 plate (300 g)", 300.0, EST),
        SeedFood("Chole bhature (plate)", RM, 290.0, 8.0, 34.0, 13.5, 6.0, "1 plate (300 g)", 300.0, EST),
        SeedFood("Sarson ka saag", RM, 95.0, 3.5, 7.0, 6.0, 3.5, "1 katori (150 g)", 150.0, EST),
        SeedFood("Makki ki roti", RM, 310.0, 6.5, 50.0, 9.5, 7.0, "1 roti (60 g)", 60.0, EST, vegan = true),
        SeedFood("Amritsari kulcha (stuffed)", RM, 300.0, 7.5, 42.0, 11.5, 3.0, "1 kulcha (120 g)", 120.0, EST),
        SeedFood("Luchi", RM, 410.0, 7.0, 45.0, 22.5, 1.8, "3 luchis (60 g)", 60.0, EST, vegan = true),
        SeedFood("Aloo posto", RM, 160.0, 3.5, 15.0, 10.0, 3.0, "1 katori (150 g)", 150.0, EST, vegan = true),
        SeedFood("Shukto", RM, 95.0, 2.5, 9.0, 5.5, 3.0, "1 katori (150 g)", 150.0, EST),
        SeedFood("Macher jhol (fish curry, Bengali)", RM, 125.0, 12.0, 4.0, 7.0, 1.0, "1 katori (200 g)", 200.0, EST, veg = false),
        SeedFood("Pesarattu (moong dosa)", RM, 175.0, 9.0, 24.0, 5.0, 4.5, "1 dosa (100 g)", 100.0, EST, vegan = true),
        SeedFood("Kozhukattai (sweet)", RM, 230.0, 3.0, 42.0, 5.5, 2.5, "3 pieces (90 g)", 90.0, EST, vegan = true),
        SeedFood("Murukku (South Indian)", RM, 520.0, 8.5, 55.0, 30.0, 3.5, "1 bowl (40 g)", 40.0, EST, vegan = true),
        SeedFood("Banana chips (Kerala)", RM, 520.0, 2.3, 58.0, 33.0, 4.0, "1 bowl (30 g)", 30.0, EST, vegan = true),
    )
}
