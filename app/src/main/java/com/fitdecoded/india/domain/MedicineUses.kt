package com.fitdecoded.india.domain

/**
 * What common medicines are usually taken for, so a medicine in the list still makes sense when the user has
 * forgotten why they take it or has lost the prescription. Covers generic names and well-known Indian brands.
 *
 * Works offline. Names must match whole words exactly: a near match is never guessed, because many medicines with
 * very different uses have similar names. One medicine can treat several conditions, so the result is only a
 * suggestion that the user can change, never a statement of why it was prescribed.
 */
object MedicineUses {
    private val STRENGTH_STUCK = Regex("""(\p{L}{3,})(\d)""")
    private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")

    /** A use, then the generic names and brands (lower case, comma separated) that share it. */
    private val USES: List<Pair<String, String>> = listOf(
        // Pain, fever, inflammation
        "Fever and mild pain" to "paracetamol, acetaminophen, dolo, crocin, calpol, pacimol, metacin",
        "Pain, swelling and fever" to "ibuprofen, brufen, combiflam, mefenamic acid, nimesulide, nise",
        "Pain and swelling, such as joint or muscle pain" to "diclofenac, voveran, aceclofenac, zerodol, hifenac, naproxen, naprosyn, etoricoxib, nucoxia, etoshine, ketorolac, ketorol, piroxicam, indomethacin, volini",
        "Period pain and cramps" to "meftal spas, drotaverine, drotin",
        "Stomach cramps and spasms" to "dicyclomine, dicycloverine, cyclopam, hyoscine, buscopan",
        "Moderate to severe pain" to "tramadol, ultracet, tapentadol, morphine",
        "Muscle stiffness and spasm" to "thiocolchicoside, chlorzoxazone, tizanidine, baclofen",
        "Nerve pain" to "pregabalin, gabapentin, gabapin",
        "Migraine" to "sumatriptan, rizatriptan, suminat, flunarizine, sibelium",
        "Gout and high uric acid" to "allopurinol, zyloric, febuxostat, febutaz",
        "Gout attacks" to "colchicine",
        "Rheumatoid arthritis, psoriasis and other immune conditions" to "methotrexate, folitrax, hydroxychloroquine, hcqs, sulfasalazine, leflunomide",
        "Osteoporosis (weak bones)" to "alendronate, alendronic acid, risedronate, ibandronic acid, zoledronic acid",

        // Stomach and digestion
        "Acidity, heartburn and stomach ulcers" to "pantoprazole, pantocid, pan, pantop, omeprazole, omez, rabeprazole, razo, esomeprazole, nexpro, lansoprazole, famotidine, famocid, ranitidine, rantac, aciloc, zinetac",
        "Acidity with bloating or nausea" to "pan d, pantocid d, pantop d, omez d, razo d",
        "Acidity and gas" to "digene, gelusil, eno, mucaine",
        "Nausea and vomiting" to "ondansetron, emeset, vomikind, ondem, metoclopramide, perinorm",
        "Nausea, bloating and slow digestion" to "domperidone, domstal, itopride, levosulpiride",
        "Loose motions (diarrhoea)" to "loperamide, racecadotril, redotil",
        "Dehydration from loose motions or vomiting" to "ors, electral",
        "Constipation" to "lactulose, duphalac, bisacodyl, dulcolax, ispaghula, isabgol, cremaffin, polyethylene glycol",
        "Worm infections" to "albendazole, zentel, bandy, mebendazole",
        "Liver and gallstone problems" to "ursodeoxycholic acid, udiliv",
        "Inflammatory bowel disease, such as ulcerative colitis" to "mesalamine, mesalazine, mesacol",

        // Heart and blood pressure
        "High blood pressure" to "telmisartan, telma, telmikind, losartan, losar, olmesartan, olmezest, valsartan, amlodipine, amlong, amlokind, stamlo, amlopres, cilnidipine, cilacar, ramipril, cardace, enalapril, envas, lisinopril, perindopril, hydrochlorothiazide, chlorthalidone, indapamide, clonidine, labetalol, prazosin, methyldopa",
        "High blood pressure, chest pain (angina) and heart rate control" to "metoprolol, metolar, met xl, atenolol, aten, bisoprolol, concor, nebivolol, nebicard, nifedipine, diltiazem, dilzem, verapamil",
        "High blood pressure and heart failure" to "carvedilol, cardivas",
        "High blood pressure, fast heartbeat, tremor, migraine prevention or anxiety symptoms" to "propranolol, ciplar, inderal",
        "Heart failure" to "sacubitril, vymada, ivabradine",
        "Swelling from extra body fluid, and heart failure" to "furosemide, lasix, torsemide, torasemide, dytor, spironolactone, aldactone",
        "Chest pain (angina)" to "isosorbide mononitrate, isosorbide dinitrate, sorbitrate, nitroglycerin, glyceryl trinitrate, nicorandil, ranolazine",
        "Irregular heartbeat" to "amiodarone, cordarone",
        "Heart failure and irregular heartbeat" to "digoxin, lanoxin",
        "High cholesterol, and lowering heart attack and stroke risk" to "atorvastatin, atorva, storvas, lipicure, tonact, rosuvastatin, rosuvas, crestor, rozavel, simvastatin, pitavastatin",
        "High cholesterol" to "ezetimibe",
        "High triglycerides (blood fats)" to "fenofibrate, lipicard",
        "Preventing blood clots, heart attack and stroke" to "ecosprin, clopidogrel, clopilet, clavix, plavix, deplatt, ticagrelor, brilinta, prasugrel",
        "Preventing blood clots and heart attack, and high cholesterol" to "ecosprin av",
        "Pain and fever, or preventing clots at a low dose" to "aspirin, disprin",
        "Preventing and treating blood clots" to "warfarin, acenocoumarol, acitrom, apixaban, eliquis, rivaroxaban, xarelto, dabigatran, pradaxa, enoxaparin, heparin",

        // Diabetes, thyroid, hormones
        "Type 2 diabetes, and sometimes PCOS" to "metformin, glycomet, glyciphage, okamet",
        "Type 2 diabetes" to "glimepiride, amaryl, glycomet gp, gliclazide, diamicron, glibenclamide, glyburide, glipizide, sitagliptin, januvia, janumet, istavel, vildagliptin, galvus, galvus met, jalra, linagliptin, trajenta, teneligliptin, saxagliptin, pioglitazone, voglibose, acarbose, gemer, gluconorm g",
        "Type 2 diabetes, heart failure and kidney disease" to "dapagliflozin, forxiga, empagliflozin, jardiance, canagliflozin",
        "Type 2 diabetes and weight management" to "semaglutide, rybelsus, ozempic, liraglutide, victoza, tirzepatide, mounjaro, dulaglutide, trulicity",
        "Weight management" to "wegovy, saxenda, orlistat",
        "Diabetes" to "insulin, glargine, lantus, basalog, aspart, novorapid, novomix, mixtard, huminsulin, lispro, humalog, degludec, tresiba, ryzodeg, actrapid",
        "Underactive thyroid (hypothyroidism)" to "levothyroxine, thyroxine, thyronorm, eltroxin, thyrox",
        "Overactive thyroid (hyperthyroidism)" to "carbimazole, neomercazole, neo mercazole, methimazole, propylthiouracil",
        "Swelling, allergy and immune conditions (a steroid)" to "prednisolone, wysolone, omnacortil, methylprednisolone, medrol, dexamethasone, deflazacort, defcort, hydrocortisone, betamethasone, betnesol",
        "Heavy, irregular or delayed periods" to "norethisterone, primolut n, regestrone",
        "Period problems and pregnancy support" to "dydrogesterone, duphaston, progesterone, susten",
        "Heavy bleeding, such as heavy periods" to "tranexamic acid, pause, trapic",
        "Ovulation problems and infertility" to "clomiphene",
        "Breast cancer, or ovulation problems and infertility" to "letrozole",
        "Breast cancer" to "tamoxifen, anastrozole",
        "High prolactin" to "cabergoline",
        "Erectile dysfunction" to "viagra, suhagra, cialis",
        "Erectile dysfunction, and high pressure in the lung arteries" to "sildenafil, tadalafil",

        // Breathing, cold, allergy
        "Allergy, such as sneezing, runny nose and itching" to "cetirizine, cetzine, okacet, alerid, levocetirizine, levocet, xyzal, loratadine, fexofenadine, allegra, chlorpheniramine, bilastine, desloratadine, hydroxyzine, atarax, avil, pheniramine",
        "Allergy and asthma" to "montelukast, montair, montek lc, montair lc, singulair",
        "Asthma and COPD, for quick relief of breathlessness" to "salbutamol, albuterol, asthalin, levosalbutamol, levolin, ipratropium, duolin",
        "Asthma and COPD, for daily prevention" to "budesonide, budecort, foracort, formoterol, seroflo, salmeterol, tiotropium, tiova, beclomethasone",
        "Asthma and COPD" to "theophylline, doxofylline, deriphyllin, acebrophylline",
        "Cough with phlegm" to "ambroxol, bromhexine, ascoril, guaifenesin, mucinac, acetylcysteine",
        "Dry cough" to "dextromethorphan",
        "Cold, blocked and runny nose" to "sinarest, cheston cold, otrivin, xylometazoline, nasivion, oxymetazoline",
        "Nose allergy" to "mometasone nasal, fluticasone nasal, flomist, nasonex",

        // Infections
        "Bacterial infections (an antibiotic)" to "amoxicillin, amoxycillin, mox, novamox, augmentin, clavam, moxikind cv, azithromycin, azithral, azee, cefixime, taxim o, zifi, cefpodoxime, cefuroxime, ceftum, cephalexin, ceftriaxone, ciprofloxacin, ciplox, cifran, levofloxacin, ofloxacin, moxifloxacin, clarithromycin, erythromycin, clindamycin, linezolid, cotrimoxazole, co trimoxazole, septran, amikacin, gentamicin",
        "Bacterial infections, and acne" to "doxycycline, minocycline",
        "Urinary tract infection" to "nitrofurantoin, niftran, fosfomycin",
        "Stomach, gum and other infections" to "metronidazole, flagyl, metrogyl, ornidazole, tinidazole",
        "Fungal infections" to "fluconazole, itraconazole, terbinafine, clotrimazole, candid, ketoconazole, luliconazole, nystatin",
        "Tuberculosis" to "rifampicin, isoniazid, pyrazinamide, ethambutol",
        "Herpes, chickenpox and shingles" to "acyclovir, aciclovir, zovirax, valacyclovir, valaciclovir",
        "Flu (influenza)" to "oseltamivir, tamiflu",
        "Malaria" to "chloroquine, lariago, artemether, lumefantrine, artesunate, primaquine",
        "Parasite infections and scabies" to "ivermectin, permethrin",
        "HIV" to "dolutegravir, efavirenz",
        "Hepatitis B or HIV" to "tenofovir, lamivudine",

        // Mind, brain, sleep
        "Depression and anxiety" to "escitalopram, nexito, sertraline, serta, fluoxetine, fludac, paroxetine, citalopram, venlafaxine, desvenlafaxine, mirtazapine, bupropion",
        "Depression, anxiety and nerve pain" to "duloxetine",
        "Depression, nerve pain and migraine prevention" to "amitriptyline, tryptomer, nortriptyline",
        "Anxiety and panic" to "alprazolam, alprax, buspirone, etizolam, lorazepam, ativan",
        "Anxiety, panic and seizures" to "clonazepam, rivotril, diazepam, valium, clobazam, frisium",
        "Trouble sleeping" to "zolpidem, melatonin",
        "Epilepsy (seizures)" to "levetiracetam, levipil, levera, phenytoin, eptoin, phenobarbitone, phenobarbital, lacosamide",
        "Epilepsy, bipolar disorder and nerve pain" to "carbamazepine, tegretol, oxcarbazepine",
        "Epilepsy and bipolar disorder" to "sodium valproate, valproate, divalproex, valparin, encorate, lamotrigine, lamictal",
        "Epilepsy and migraine prevention" to "topiramate",
        "Bipolar disorder" to "lithium",
        "Mental health conditions, such as schizophrenia or bipolar disorder" to "olanzapine, risperidone, quetiapine, aripiprazole, haloperidol, clozapine",
        "Parkinson's disease" to "levodopa, carbidopa, syndopa, pramipexole, trihexyphenidyl",
        "Memory loss (dementia)" to "donepezil, memantine, rivastigmine",
        "Dizziness and vertigo" to "betahistine, vertin, cinnarizine, stugeron, meclizine, prochlorperazine, stemetil",

        // Urinary, eye, skin
        "Enlarged prostate (trouble passing urine)" to "tamsulosin, urimax, silodosin, silodal, alfuzosin, dutasteride",
        "Enlarged prostate, or hair loss" to "finasteride",
        "Overactive bladder" to "solifenacin, tolterodine, mirabegron, oxybutynin",
        "Glaucoma (high eye pressure)" to "latanoprost, timolol, bimatoprost, brimonidine, dorzolamide, travoprost",
        "Dry eyes" to "carboxymethylcellulose, refresh tears",
        "Acne" to "adapalene, benzoyl peroxide, isotretinoin, tretinoin",
        "Skin infections" to "mupirocin, fusidic acid, soframycin, povidone iodine, betadine",
        "Hair loss, or high blood pressure as a tablet" to "minoxidil",
        "Hair loss" to "mintop, tugain",

        // Vitamins and minerals
        "Low iron (anaemia)" to "ferrous sulfate, ferrous sulphate, ferrous ascorbate, ferrous fumarate, orofer, dexorange, livogen, autrin",
        "Folate deficiency, and before or during pregnancy" to "folic acid, folvite",
        "Vitamin B12 deficiency" to "methylcobalamin, mecobalamin, cyanocobalamin, vitamin b12, nurokind",
        "Vitamin B deficiency" to "becosules, neurobion, b complex",
        "Calcium and vitamin D deficiency, bone health" to "calcium, shelcal, gemcal, calcium carbonate, calcium citrate",
        "Vitamin D deficiency" to "cholecalciferol, vitamin d, vitamin d3, calcirol, uprise d3, calcitriol",
        "Vitamin C deficiency" to "vitamin c, ascorbic acid, limcee, celin",
        "Vitamin E deficiency" to "vitamin e, evion",
        "Vitamin and mineral deficiency" to "multivitamin, zincovit, supradyn, revital",
        "Zinc deficiency, and loose motions in children" to "zinc",
    )

    private val CALCIUM = listOf("calcium")
    private val byWords: Map<List<String>, String> =
        USES.flatMap { (use, names) -> names.split(",").map { words(it) to use } }.toMap()
    private val longest = byWords.keys.maxOf { it.size }

    /** All known names with their use, in list order (for tests: a name must appear only once). */
    internal val names: List<Pair<String, String>> get() = USES.flatMap { (use, n) -> n.split(",").map { it.trim() to use } }

    /** "Dolo-650" and "Dolo650 tablet" both become [dolo, 650, …]; "B12" and "D3" stay whole. */
    private fun words(s: String): List<String> =
        s.lowercase().replace(STRENGTH_STUCK, "$1 $2").split(NOT_WORD).filter { it.isNotEmpty() }

    /**
     * What [name] is commonly used for, or null when it isn't in the list. A combination written out in full
     * ("Telmisartan + Atorvastatin") gives the use of each part.
     */
    fun find(name: String): String? {
        val w = words(name)
        val found = LinkedHashSet<String>()
        var i = 0
        while (i < w.size) {
            // The longest name wins, so "Pan D" isn't read as "Pan".
            val n = (minOf(longest, w.size - i) downTo 1).firstOrNull { byWords.containsKey(w.subList(i, i + it)) }
            val match = n?.let { w.subList(i, i + it) }
            // "Rosuvastatin calcium" is a salt of one medicine, not a calcium supplement.
            if (match != null && !(match == CALCIUM && found.isNotEmpty())) found += byWords.getValue(match)
            i += n ?: 1
        }
        // "High blood pressure" adds nothing next to "High blood pressure and heart failure".
        return found.filter { u -> found.none { it != u && u in it } }.take(3).joinToString("; ").ifBlank { null }
    }
}
