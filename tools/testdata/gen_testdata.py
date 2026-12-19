"""Fills a seeded FitDecoded database (schema 6) with 90 days of realistic, non-repeating test data
for a vegetarian Gujarati lifter on an upper/lower split, then writes an unencrypted backup ZIP."""
import sqlite3, random, datetime as dt, hashlib, json, zipfile, sys, os, shutil
from zoneinfo import ZoneInfo

SRC, OUT_DB, OUT_ZIP = sys.argv[1], sys.argv[2], sys.argv[3]
shutil.copy(SRC, OUT_DB)
db = sqlite3.connect(OUT_DB); db.execute("PRAGMA foreign_keys=ON")
rnd = random.Random(20261219)
IST = ZoneInfo("Asia/Kolkata")
TODAY = dt.date(2026, 12, 19)
N = int(sys.argv[4]) if len(sys.argv) > 4 else 90
DAYS = [TODAY - dt.timedelta(days=i) for i in range(N - 1, -1, -1)]   # oldest first, today last
ep = lambda d: (d - dt.date(1970, 1, 1)).days
def ms(d, h, m, s=0): return int(dt.datetime(d.year, d.month, d.day, h, m, s, tzinfo=IST).timestamp() * 1000)
def ins(table, **kv):
    cur = db.execute(f"INSERT INTO {table} ({','.join(kv)}) VALUES ({','.join('?' * len(kv))})", list(kv.values()))
    return cur.lastrowid

# ---------- library lookups ----------
FOOD_COLS = "id,name,kcalPer100,proteinPer100,carbsPer100,fatPer100,fibrePer100,servingName,servingGrams,sodiumMg,sugarG,satFatG,calciumMg,ironMg,vitB12Mcg,vitDIu"
def food(name):
    r = db.execute(f"SELECT {FOOD_COLS} FROM food_items WHERE name=? AND isCustom=0", (name,)).fetchone()
    if not r: raise SystemExit(f"food not found: {name}")
    return dict(zip(FOOD_COLS.split(","), r))
def ex(name):
    r = db.execute("SELECT id,name,trackingType FROM exercises WHERE name=? AND isCustom=0", (name,)).fetchone()
    if not r: raise SystemExit(f"exercise not found: {name}")
    return r

POOLS = {
    "breakfast": ["Bataka poha (Gujarati)", "Methi thepla with curd", "Moong dal chilla", "Upma (vegetable rava)", "Idli sambar (2 idli + 1 katori sambar)",
                  "Oats porridge (with toned milk)", "Masala dosa", "Pesarattu (moong dosa)", "Dhokla (khaman)", "Handvo", "Sabudana khichdi with peanuts",
                  "Vermicelli upma (semiya)", "Adai (mixed dal dosa)", "Ragi dosa", "Rava idli with chutney", "Paneer paratha", "Uttapam (tomato onion)", "Khandvi"],
    "bread": ["Phulka (no oil)", "Rotli (Gujarati thin roti, plain)", "Rotli with ghee", "Bajra roti / rotla", "Jowar roti / bhakri", "Multigrain roti", "Methi thepla", "Bhakhri (Gujarati wheat bhakri)"],
    "rice": ["Jeera rice", "Rice, basmati (cooked)", "Gujarati khichdi (mag dal + chokha)", "Veg pulao", "Curd rice", "Vaghareli khichdi (tempered, with vegetables)", "Peas pulao (matar pulao)", "Masala khichdi (with vegetables)"],
    "dal": ["Gujarati dal (sweet & sour)", "Moong dal tadka (yellow)", "Dal fry", "Kadhi, Gujarati (sweet, with besan)", "Mag ni dal (green moong split dal)", "Dal palak",
            "Panchmel dal", "Chana dal tadka", "Sambar (with vegetables)", "Masoor dal (cooked)", "Rajma nu shaak (rajma sabzi)", "Chhole nu shaak (chole sabzi)"],
    "sabzi": ["Bhinda nu shaak (bhindi / okra sabzi)", "Ringan batata nu shaak (brinjal potato)", "Kobi vatana nu shaak (cabbage & peas)", "Flower batata nu shaak (aloo gobi, Gujarati)",
              "Dudhi chana dal nu shaak (lauki chana dal)", "Turiya nu shaak (ridge gourd / turai sabzi)", "Tindora nu shaak (tendli / ivy gourd sabzi)", "Gavar nu shaak (cluster beans sabzi)",
              "Fansi nu shaak (French beans sabzi)", "Methi batata nu shaak (fenugreek potato)", "Palak paneer", "Matar paneer", "Kadai paneer", "Mix sprouts sabzi (moong, matki, chana)",
              "Sev tameta", "Undhiyu", "Mag nu shaak (whole moong sabzi, dry)", "Tofu bhurji", "Soya chunk curry", "Chana nu shaak (kala chana sabzi)"],
    "snack": ["Dhokla (khaman)", "Khandvi", "Moong dal chilla"],
}
POOLS["snack"] = POOLS["snack"]  # extended below from the library
SNACK_NAMES = db.execute("""SELECT f.name FROM food_items f JOIN food_categories c ON c.id=f.categoryId
    WHERE c.name IN ('Fruits','Nuts & seeds','Dairy') AND f.isVegetarian=1 AND f.isCustom=0 AND f.kcalPer100 BETWEEN 30 AND 650""").fetchall()
SNACKS = [n for (n,) in SNACK_NAMES if not any(w in n.lower() for w in ("ice cream", "condensed", "khoa", "butter", "ghee", "cheese spread", "cream"))]
WHEY = db.execute("SELECT name FROM food_items WHERE name LIKE '%whey%' AND isCustom=0 ORDER BY length(name) LIMIT 1").fetchone()
WHEY = WHEY[0] if WHEY else None
CHAIS = ["Tea, Gujarati (milk, more sugar)", "Tea with milk & sugar", "Tea, plain milk tea (no sugar)"]
CHAI = CHAIS[0]
CURD = "Curd, low-fat"
PROTEIN_SNACKS = ["Paneer tikka", "Mixed sprouts salad", "Sprouts chaat", "Amul protein lassi / buttermilk"]
for n in CHAIS + [CURD, "Buttermilk / chaas (plain)", "Milk, skimmed"] + PROTEIN_SNACKS: food(n)
FIXED = set(CHAIS + [CURD, "Buttermilk / chaas (plain)", "Milk, skimmed"])
SNACKS = [n for n in SNACKS if n not in FIXED]
SALAD = db.execute("SELECT f.name FROM food_items f JOIN food_categories c ON c.id=f.categoryId WHERE c.name='Salads & raita' AND f.isVegetarian=1 AND f.isCustom=0").fetchall()
SALAD = [n for (n,) in SALAD]
for k, v in POOLS.items(): [food(n) for n in v]

def add_meal(d, mtype, h, m, items):
    mid = ins("meals", epochDay=ep(d), mealType=mtype, customName="", timestamp=ms(d, h, m), photoPath=None, isAiEstimated=0, notes="")
    for name, mult in items:
        f = food(name); g = round(f["servingGrams"] * mult, 1); k = g / 100.0
        def per(col): return None if f[col] is None else round(f[col] * k, 2)
        count = mult if mult != int(mult) else int(mult)
        ins("meal_items", mealId=mid, foodId=f["id"], name=f["name"], grams=g, servingLabel=f"{count} × {f['servingName']}",
            kcal=round(f["kcalPer100"] * k, 1), protein=round(f["proteinPer100"] * k, 1), carbs=round(f["carbsPer100"] * k, 1),
            fat=round(f["fatPer100"] * k, 1), fibre=round(f["fibrePer100"] * k, 1), isEstimate=0,
            sodiumMg=per("sodiumMg"), sugarG=per("sugarG"), satFatG=per("satFatG"), calciumMg=per("calciumMg"), ironMg=per("ironMg"),
            vitB12Mcg=per("vitB12Mcg"), vitDIu=per("vitDIu"))
    return mid

# ---------- profile, goals, targets ----------
ins("user_profile", id=1, name="Aarav Mehta", dateOfBirthEpochDay=ep(dt.date(2001, 6, 14)), gender="male", heightCm=177.0, startWeightKg=79.4,
    targetWeightKg=75.0, units="metric", activityLevel="MODERATE", experience="intermediate", fitnessLevel="average", trainingLocation="gym",
    workoutDaysPerWeek=4, preferredWorkoutMinutes=60, equipment="Full gym", trainingPreferences="Upper / lower split", dietType="VEGETARIAN",
    customDiet="", allergies="", intolerances="", foodsToAvoid="", mealPreferences="Gujarati home food", createdAt=ms(DAYS[0], 8, 5), updatedAt=ms(DAYS[0], 8, 5))
ins("fitness_goals", primaryGoal="MUSCLE_GAIN", secondaryGoal="RECOMPOSITION", startEpochDay=ep(DAYS[0]), active=1)
ins("nutrition_targets", id=1, calories=2350, caloriesMin=2200, caloriesMax=2500, proteinG=150, carbsG=270, fatG=72, fibreG=30, waterMl=3200,
    maintenanceCalories=2600, isCustom=0, updatedAt=ms(DAYS[0], 8, 6), trainingDayBonusKcal=0)

# ---------- workout plan (Mon/Tue/Thu/Sat) ----------
PLAN = {
    "Upper A": (1, [("Barbell Bench Press", 4, 6, 8, 150, 60.0, 2.5), ("Barbell Row", 4, 6, 10, 120, 55.0, 2.5), ("Overhead Press", 3, 6, 8, 120, 35.0, 1.25),
                    ("Lat Pulldown", 3, 8, 12, 90, 50.0, 2.5), ("Dumbbell Curl", 3, 10, 12, 60, 12.0, 1.0), ("Triceps Pushdown", 3, 10, 12, 60, 22.5, 1.25)]),
    "Lower A": (2, [("Barbell Squat", 4, 5, 8, 180, 70.0, 2.5), ("Romanian Deadlift", 3, 8, 10, 150, 65.0, 2.5), ("Leg Press", 3, 10, 12, 120, 120.0, 5.0),
                    ("Lying Leg Curl", 3, 10, 12, 75, 30.0, 1.25), ("Standing Calf Raise", 4, 12, 15, 60, 50.0, 2.5), ("Plank", 3, 0, 0, 60, None, 0)]),
    "Upper B": (4, [("Incline Dumbbell Press", 4, 8, 10, 120, 20.0, 1.0), ("Pull-up", 4, 5, 10, 120, None, 0), ("Seated Cable Row", 3, 8, 12, 90, 50.0, 2.5),
                    ("Lateral Raise", 4, 12, 15, 60, 7.5, 0.5), ("Hammer Curl", 3, 10, 12, 60, 12.0, 1.0), ("Skull Crusher", 3, 8, 12, 75, 20.0, 1.25)]),
    "Lower B": (6, [("Deadlift", 3, 4, 6, 180, 90.0, 5.0), ("Walking Lunge", 3, 10, 12, 90, 12.0, 1.0), ("Leg Extension", 3, 12, 15, 75, 35.0, 2.5),
                    ("Seated Leg Curl", 3, 10, 12, 75, 30.0, 1.25), ("Hip Thrust", 3, 8, 12, 90, 60.0, 2.5), ("Hanging Leg Raise", 3, 10, 15, 60, None, 0)]),
}
plan_id = ins("workout_plans", name="Upper / lower · 4 days", splitType="custom", daysPerWeek=4, isActive=1, createdAt=ms(DAYS[0], 8, 20))
day_ids = {}
for oi, (dname, (wd, exs)) in enumerate(PLAN.items()):
    did = ins("plan_days", planId=plan_id, name=dname, orderIndex=oi, weekdays=str(wd), isRestDay=0); day_ids[dname] = did
    for i, (en, sets, rmin, rmax, rest, *_ ) in enumerate(exs):
        e = ex(en)
        ins("plan_day_exercises", planDayId=did, exerciseId=e[0], orderIndex=i, sets=sets, repMin=rmin or 30, repMax=rmax or 60, restSeconds=rest)

# ---------- daily logs ----------
weight = 79.4
loads = {en: w for (_, exs) in PLAN.values() for (en, _, _, _, _, w, _) in exs if w}
pullup_reps, hlr_reps, plank_sec = 6, 10, 45
recent_bf, used_day_signatures, session_rows = [], set(), {}
sup = {}
sup["whey"] = ins("supplements", name="Whey protein (chocolate)", brand="MuscleBlaze Biozyme", category="whey", servingSize=33.0, servingUnit="g", userDirectedDose="1 scoop after training", reorderThreshold=300.0, isActive=1)
sup["creatine"] = ins("supplements", name="Creatine monohydrate", brand="Avvatar", category="creatine", servingSize=5.0, servingUnit="g", userDirectedDose="5 g daily", reorderThreshold=40.0, isActive=1)
sup["vitd"] = ins("supplements", name="Vitamin D3 60,000 IU", brand="Uprise-D3", category="vitamins", servingSize=1.0, servingUnit="capsule", userDirectedDose="1 capsule weekly (Sunday) for 8 weeks", reorderThreshold=1.0, isActive=1)
ins("supplement_purchases", supplementId=sup["whey"], purchaseEpochDay=ep(DAYS[0]), cost=4999.0, quantity=2000.0, expiryEpochDay=ep(DAYS[0]) + 420)
ins("supplement_purchases", supplementId=sup["whey"], purchaseEpochDay=ep(DAYS[52]), cost=5249.0, quantity=2000.0, expiryEpochDay=ep(DAYS[52]) + 450)
ins("supplement_purchases", supplementId=sup["creatine"], purchaseEpochDay=ep(DAYS[0]), cost=899.0, quantity=250.0, expiryEpochDay=ep(DAYS[0]) + 700)
ins("supplement_purchases", supplementId=sup["creatine"], purchaseEpochDay=ep(DAYS[45]), cost=949.0, quantity=250.0, expiryEpochDay=ep(DAYS[45]) + 700)
ins("supplement_purchases", supplementId=sup["vitd"], purchaseEpochDay=ep(DAYS[12]), cost=135.0, quantity=8.0, expiryEpochDay=ep(DAYS[12]) + 540)
ins("item_schedules", itemType="supplement", itemId=sup["creatine"], label="Creatine", hour=8, minute=30, daysMask="1,2,3,4,5,6,7", enabled=1)
ins("item_schedules", itemType="supplement", itemId=sup["vitd"], label="Vitamin D3", hour=10, minute=0, daysMask="7", enabled=1)

med_cet = ins("medications", name="Cetirizine", dosage="10 mg", form="tablet", instructions="At night when sneezing / runny nose", prescribedBy="Dr. Hetal Shah",
              unitLabel="tablet", dosePerTake=1.0, stockCount=7.0, refillThreshold=3.0, isAsNeeded=1, isActive=1, notes="Seasonal dust allergy")
med_pan = ins("medications", name="Pantoprazole", dosage="40 mg", form="tablet", instructions="Before breakfast, empty stomach, 14-day course", prescribedBy="Dr. Hetal Shah",
              unitLabel="tablet", dosePerTake=1.0, stockCount=0.0, refillThreshold=0.0, isAsNeeded=0, isActive=0, notes="Acidity, course finished")
pan_sched = ins("item_schedules", itemType="medication", itemId=med_pan, label="Before breakfast", hour=7, minute=15, daysMask="1,2,3,4,5,6,7", enabled=0)
PAN_DAYS = set(range(30, 44))                               # day indexes of the 14-day course
CET_DAYS = {9, 10, 23, 47, 48, 61, 77, 86}                  # dusty days

ins("medical_profile", id=1, bloodGroup="B+", conditions="Mild allergic rhinitis (dust)", drugAllergies="None known", pastSurgeries="None",
    vaccinations="COVID-19 (2 doses + booster), Tetanus booster 2024, Hepatitis B", doctorName="Dr. Hetal Shah (family physician, Navrangpura)",
    doctorPhone="+91 98765 43211", emergencyContactName="Rajesh Mehta", emergencyContactRelation="Father", emergencyContactPhone="+91 98765 43210",
    insuranceInfo="Family floater health insurance · sum insured ₹5 lakh · policy via father's employer", notes="Wears contact lenses. No regular medicines.", updatedAt=ms(DAYS[2], 21, 10))

LAB1, LAB2 = 6, 80
for idx, vals in ((LAB1, dict(vit_d=17.8, vit_b12=186.0, hemoglobin=14.2, ferritin=58.0, fasting_glucose=91.0, hba1c=5.3, total_chol=176.0, ldl=104.0, hdl=44.0, triglycerides=131.0, tsh=2.1)),
                  (LAB2, dict(vit_d=34.6, vit_b12=338.0, hemoglobin=14.7, ferritin=66.0, fasting_glucose=87.0, hba1c=5.2, total_chol=168.0, ldl=96.0, hdl=47.0, triglycerides=118.0, tsh=2.4))):
    units = dict(vit_d="ng/mL", vit_b12="pg/mL", hemoglobin="g/dL", ferritin="ng/mL", fasting_glucose="mg/dL", hba1c="%", total_chol="mg/dL", ldl="mg/dL", hdl="mg/dL", triglycerides="mg/dL", tsh="mIU/L")
    for t, v in vals.items():
        ins("biomarkers", epochDay=ep(DAYS[idx]), type=t, value=v, secondaryValue=None, unit=units[t], source="manual", externalId=None,
            notes="Thyrocare health package" if idx == LAB1 else "Follow-up after D3 & B12", timestamp=ms(DAYS[idx], 9, 40))

# ---------- illness & injury episodes (long runs only) ----------
P650 = ("Paracetamol", "650 mg", "tablet", "tablet", "After food, up to 3 times a day for fever or pain", "Dr. Hetal Shah")
ORS_ = ("ORS (Electral)", "1 sachet in 1 L water", "other", "sachet", "Sip through the day", "Dr. Hetal Shah")
EPISODES = [] if N <= 90 else [
    # start, kind, title, sick days, recovery days, kg lost per sick day, skip in recovery, note, [(med, times, days)], {day offset: labs}
    (dt.date(2022, 1, 24), "illness", "Viral fever", 4, 4, 0.2, None, "Viral fever 101–102°F, body ache", [(P650, [(9, 0), (15, 0), (21, 0)], 4)], {}),
    (dt.date(2023, 9, 12), "illness", "Dengue", 9, 14, 0.33, None, "Dengue (NS1 positive). Admitted 2 nights for platelet monitoring, lowest 48,000",
     [(("Paracetamol", "650 mg", "tablet", "tablet", "Every 6–8 h for fever. No ibuprofen or aspirin in dengue", "Dr. Hetal Shah"), [(8, 0), (14, 0), (20, 0)], 7), (ORS_, [(10, 0), (16, 0)], 9)],
     {3: dict(hemoglobin=16.1), 21: dict(hemoglobin=14.3)}),
    (dt.date(2024, 3, 8), "injury", "Right ankle sprain (grade 1)", 2, 21, 0.0, "lower", "Rolled ankle playing box cricket. RICE and crepe bandage",
     [(("Diclofenac gel", "1%", "cream", "application", "Thin layer on the ankle 3 times a day", "Dr. Kunal Mehta (orthopaedic)"), [(9, 0), (15, 0), (21, 30)], 10)], {}),
    (dt.date(2024, 7, 2), "illness", "Food poisoning", 3, 3, 0.35, None, "Street pani puri in the monsoon. Vomiting and loose motions",
     [(("Ondansetron", "4 mg", "tablet", "tablet", "For nausea, when needed", "Dr. Hetal Shah"), [(10, 0), (18, 0)], 2), (ORS_, [(9, 0), (13, 0), (19, 0)], 3)], {}),
    (dt.date(2025, 1, 15), "illness", "Seasonal flu", 5, 5, 0.15, None, "Flu: sore throat, cough, mild fever",
     [(P650, [(9, 0), (21, 0)], 3), (("Ambroxol cough syrup", "10 ml", "syrup", "ml", "3 times a day after food", "Dr. Hetal Shah"), [(9, 0), (14, 0), (21, 0)], 5)], {}),
    (dt.date(2025, 8, 20), "injury", "Lower back strain", 1, 14, 0.0, "lower", "Tweaked lower back on a deadlift. Physio twice a week",
     [(("Etoricoxib", "90 mg", "tablet", "tablet", "Once a day after dinner", "Dr. Kunal Mehta (orthopaedic)"), [(21, 0)], 5)], {}),
    (dt.date(2026, 5, 6), "illness", "Typhoid", 10, 14, 0.3, None, "Typhoid (Widal and blood culture positive). Antibiotics for 7 days",
     [(("Azithromycin", "500 mg", "tablet", "tablet", "Once a day, 1 hour before food, for 7 days", "Dr. Hetal Shah"), [(8, 0)], 7), (P650, [(9, 0), (21, 0)], 5)],
     {4: dict(hemoglobin=13.1), 24: dict(hemoglobin=14.2)}),
]
SICK = {}
for epi in EPISODES:
    i0 = (epi[0] - DAYS[0]).days
    for k in range(epi[3] + epi[4]):
        if 0 <= i0 + k < N: SICK[i0 + k] = (epi, "sick" if k < epi[3] else "recover", k)
if EPISODES:
    db.execute("UPDATE medical_profile SET notes=?, pastSurgeries=? WHERE id=1", (
        "Wears contact lenses. Past: dengue Sep 2023 (2 nights admitted), typhoid May 2026, both fully recovered. "
        "Right ankle sprain Mar 2024, lower back strain Aug 2025 (physio).", "None"))
SICK_BF = ["Toast / rusk", "Idli", "Khakhra (plain)", "Sabudana khichdi (farali)", "Moong dal soup / dal ka pani"]
SICK_LUNCH = ["Khichdi with ghee", "Mag ni dal ni khichdi (yellow)", "Curd rice", "Gujarati khichdi (mag dal + chokha)", "Rasam rice"]
SICK_SNACK = ["Coconut water", "ORS / electrolyte solution", "Banana", "Apple", "Pomegranate", "Papaya", "Kiwi"]
SICK_DINNER = ["Osaman (dal water soup)", "Moong dal (yellow, cooked)", "Rasam", "Khichdi with ghee", "Curd rice"]
for n in SICK_BF + SICK_LUNCH + SICK_SNACK + SICK_DINNER: food(n)

ins("challenges", name="60-day consistency", durationDays=60, startEpochDay=ep(DAYS[35]), habits="WORKOUT,NUTRITION_LOGGED,WATER_TARGET", isActive=1)

for di, d in enumerate(DAYS):
    E = ep(d); wd = d.isoweekday(); rng = random.Random(E)
    deload = 56 <= di <= 62                                      # week 9: lighter week
    epi, phase, kday = SICK.get(di, (None, None, 0))
    if phase == "sick": weight -= epi[5]
    # Weight: morning weigh-in on ~80% of days, slow recomposition trend with water noise.
    weight += (-0.035 if N <= 90 else (76.0 + 1.2 * __import__("math").sin(di / 58) - weight) * 0.02) + rng.uniform(-0.02, 0.02)
    if rng.random() < 0.8:
        w = round(weight + rng.gauss(0, 0.28) + (0.35 if wd == 1 else 0), 1)
        ins("weight_entries", weightKg=w, epochDay=E, timestamp=ms(d, 7, rng.randint(0, 40)), notes="", photoPath=None, source="manual")

    # Sleep for the night ending this morning.
    bed_m = rng.randint(-45, 75); bed = dt.datetime(d.year, d.month, d.day, 23, 0, tzinfo=IST) - dt.timedelta(days=1) + dt.timedelta(minutes=bed_m)
    wake = dt.datetime(d.year, d.month, d.day, 6, 30, tzinfo=IST) + dt.timedelta(minutes=rng.randint(0, 75) + (60 if wd == 7 else 0))
    if phase == "sick":
        bed = dt.datetime(d.year, d.month, d.day, 21, 30, tzinfo=IST) - dt.timedelta(days=1) + dt.timedelta(minutes=rng.randint(0, 60))
        wake = dt.datetime(d.year, d.month, d.day, 8, 0, tzinfo=IST) + dt.timedelta(minutes=rng.randint(0, 90))
    hrs = (wake - bed).seconds / 3600
    q = max(1, min(5, round(2 + (hrs - 6) * 1.1 + rng.uniform(-0.8, 0.8)))) if phase != "sick" else rng.randint(1, 2)
    ins("sleep_entries", epochDay=E, sleepStart=int(bed.timestamp() * 1000), sleepEnd=int(wake.timestamp() * 1000), quality=q,
        notes=rng.choice(["Fever, woke up sweating", "Body ache, broken sleep", "Up twice at night", epi[2]]) if phase == "sick" and epi[1] == "illness"
        else ("Pain when turning over" if phase == "sick" else rng.choice(["", "", "", "Woke up once", "Late dinner", "Phone till late", "Deep sleep", "Hot night, fan on"])))

    if phase == "sick" and epi[1] == "illness":
        while True:
            used = set()
            def pick(pool):
                v = rng.choice([x for x in pool if x not in used]); used.add(v); return v
            bf = pick(SICK_BF); lu = pick(SICK_LUNCH); sn1 = pick(SICK_SNACK); sn2 = pick(SICK_SNACK); dn = pick(SICK_DINNER)
            sig = ("sick", bf, lu, sn1, sn2, dn, round(rng.random(), 3))
            if sig not in used_day_signatures: used_day_signatures.add(sig); break
        trained = False; ev = []
        if kday > 0 or rng.random() < 0.5: add_meal(d, "BREAKFAST", 9, rng.randint(0, 50), [(bf, rng.choice([0.5, 1]))])
        add_meal(d, "LUNCH", 13, rng.randint(15, 59), [(lu, rng.choice([0.5, 0.75, 1]))])
        add_meal(d, "EVENING_SNACK", 17, rng.randint(0, 50), [(sn1, 1), (sn2, rng.choice([0.5, 1]))])
        add_meal(d, "DINNER", 20, rng.randint(0, 40), [(dn, rng.choice([0.75, 1]))] + ([("Khakhra (plain)", 1)] if dn not in ("Khichdi with ghee", "Curd rice") else []))
    else:
        # Meals: unique combination every day, no food twice in a day, no breakfast repeated within 5 days.
        while True:
            bf_choices = [b for b in POOLS["breakfast"] if b not in recent_bf[-5:]]
            bf = rng.choice(bf_choices)
            used = {bf}
            def pick(pool):
                v = rng.choice([x for x in pool if x not in used]); used.add(v); return v
            bread = pick(POOLS["bread"]); dal = pick(POOLS["dal"]); s1 = pick(POOLS["sabzi"]); s2 = pick(POOLS["sabzi"])
            rice = pick(POOLS["rice"]); snack1 = pick(SNACKS); snack2 = pick(PROTEIN_SNACKS if rng.random() < 0.55 else SNACKS)
            bread2 = pick(POOLS["bread"])
            sig = (bf, bread, dal, s1, s2, rice, snack1, snack2)
            if sig not in used_day_signatures: used_day_signatures.add(sig); break
        recent_bf.append(bf)
        trained = wd in (1, 2, 4, 6) and rng.random() < 0.9
        bfi = [(bf, rng.choice([1, 1, 1.5]))] + ([(rng.choice(CHAIS), 1)] if rng.random() < 0.7 else [])
        add_meal(d, "BREAKFAST", 8, rng.randint(0, 50), bfi)
        if rng.random() < 0.6: add_meal(d, "MORNING_SNACK", 11, rng.randint(0, 45), [(snack1, rng.choice([1, 1.5]))])
        lunch = [(bread, rng.choice([2, 3, 3, 4])), (dal, 1), (s1, 1), (rice, rng.choice([0.5, 1]))]
        if SALAD and rng.random() < 0.5: lunch.append((rng.choice([x for x in SALAD if x not in used]), 1))
        if rng.random() < 0.6: lunch.append(("Buttermilk / chaas (plain)", 1))
        add_meal(d, "LUNCH", 13, rng.randint(0, 50), lunch)
        ev = [(snack2, 1)]
        if trained or rng.random() < 0.35: ev.append((WHEY, 1))
        add_meal(d, "EVENING_SNACK", 17, rng.randint(10, 55), ev)
        dinner = [(bread2, rng.choice([2, 3])), (s2, rng.choice([1, 1.5]))]
        if rng.random() < 0.6: dinner.append((CURD, 1))
        if rng.random() < 0.5: dinner.append(("Milk, skimmed", 1))
        add_meal(d, "DINNER", 20, rng.randint(15, 59), dinner)

    if phase == "sick": trained = False
    elif phase == "recover":
        if epi[6] == "lower" and wd in (2, 6): trained = False                      # injured: upper body only
        elif epi[1] == "illness" and kday - epi[3] < 6: trained = trained and rng.random() < 0.4
    # Water: 6–10 drinks at increasing times (more when ill).
    t = 7 * 60 + rng.randint(0, 30)
    for _ in range(rng.randint(10, 14) if phase == "sick" and epi[1] == "illness" else rng.randint(6, 10)):
        ins("water_entries", epochDay=E, amountMl=rng.choice([200, 250, 250, 300, 500]), timestamp=ms(d, t // 60, t % 60))
        t += rng.randint(70, 140)
        if t > 22 * 60: break

    # Steps (manual daily total) and occasional cardio.
    steps = rng.randint(900, 3000) if phase == "sick" else rng.randint(3000, 7000) if phase == "recover" else rng.randint(6500, 12500) if trained else rng.randint(4200, 9800)
    ins("activity_entries", epochDay=E, type="steps", steps=steps, distanceKm=round(steps * 0.00075, 2), durationMin=None, activeKcal=None,
        source="manual", externalId=None, notes="", timestamp=ms(d, 22, rng.randint(0, 30)))
    if wd in (3, 7) and rng.random() < 0.75 and phase is None:
        typ = rng.choice(["walking", "cycling", "running"]); mins = rng.randint(25, 55)
        km = round(mins * {"walking": 0.09, "cycling": 0.32, "running": 0.16}[typ] * rng.uniform(0.9, 1.1), 2)
        ins("activity_entries", epochDay=E, type=typ, steps=None, distanceKm=km, durationMin=mins, activeKcal=round(mins * {"walking": 4.5, "cycling": 7.5, "running": 10.5}[typ]),
            source="manual", externalId=None, notes=rng.choice(["", "Evening walk at the lake", "Riverfront", "With friends", ""]), timestamp=ms(d, 18, rng.randint(0, 59)))

    # Recovery check-in on most days.
    if phase == "sick":
        ins("recovery_entries", epochDay=E, soreness=rng.randint(3, 5), fatigue=rng.randint(4, 5), energy=1, motivation=rng.randint(1, 2), overall=1,
            soreMuscles="Ankle" if "ankle" in epi[2] else "Lower back" if "back" in epi[2] else "", isRestDay=1, notes=epi[7] if kday == 0 else epi[2], timestamp=ms(d, 9, 30))
    elif rng.random() < 0.85:
        sore = rng.randint(1, 3) + (1 if wd in (3, 7) else 0)
        energy = max(1, min(5, q + rng.randint(-1, 1))); fat = max(1, min(5, 6 - energy + rng.randint(-1, 0)))
        ins("recovery_entries", epochDay=E, soreness=sore, fatigue=fat, energy=energy, motivation=max(1, min(5, energy + rng.randint(-1, 1))),
            overall=max(1, min(5, round((energy + (6 - sore) + q) / 3))), soreMuscles=rng.choice(["", "Quads", "Chest, triceps", "Hamstrings", "Lats", ""]) if sore >= 3 else "",
            isRestDay=0 if trained else 1, notes="", timestamp=ms(d, 7, 50))

    # Supplements.
    if phase != "sick": ins("supplement_intake", supplementId=sup["creatine"], epochDay=E, amount=5.0, timestamp=ms(d, 8, 30 + rng.randint(0, 20)))
    if any(n == WHEY for n, _ in ev): ins("supplement_intake", supplementId=sup["whey"], epochDay=E, amount=33.0, timestamp=ms(d, 17, 40))
    if wd == 7 and 12 <= di <= 68: ins("supplement_intake", supplementId=sup["vitd"], epochDay=E, amount=1.0, timestamp=ms(d, 10, 5))

    # Medicines.
    if di in PAN_DAYS:
        ins("medication_intake", medicationId=med_pan, epochDay=E, scheduleId=pan_sched, status="skipped" if di == 37 else "taken", doseLabel="1 tablet", timestamp=ms(d, 7, 15 + rng.randint(0, 10)))
    if di in CET_DAYS:
        ins("medication_intake", medicationId=med_cet, epochDay=E, scheduleId=None, status="taken", doseLabel="1 tablet", timestamp=ms(d, 22, rng.randint(0, 40)))

    # Blood pressure once a week.
    if wd == 7:
        sys_ = rng.randint(112, 126); dia = rng.randint(72, 82)
        ins("biomarkers", epochDay=E, type="blood_pressure", value=float(sys_), secondaryValue=float(dia), unit="mmHg", source="manual", externalId=None, notes="Home BP monitor", timestamp=ms(d, 8, 0))

    # Workout on plan days.
    if trained:
        deload = deload or phase == "recover"
        dname = next(n for n, (w_, _) in PLAN.items() if w_ == wd)
        start = ms(d, 18, 30 + rng.randint(0, 25)); total_sets = 0; tcur = start
        sid = ins("workout_sessions", name=dname, planDayId=day_ids[dname], epochDay=E, startedAt=start, endedAt=None, status="completed",
                  accumulatedActiveMs=0, lastResumedAt=None, notes=f"Back after {epi[2].lower()}, kept it light" if phase == "recover" else "Deload week, kept it light" if deload else rng.choice(["", "", "Felt strong", "Short on time", "Gym was crowded", "Good pump"]),
                  perceivedEffort=6 if deload else rng.randint(7, 9))
        for oi, (en, sets, rmin, rmax, rest, w0, inc) in enumerate(PLAN[dname][1]):
            e = ex(en)
            weid = ins("workout_exercises", sessionId=sid, exerciseId=e[0], orderIndex=oi, restSeconds=rest, notes="", supersetGroup=None)
            si = 0
            if oi == 0 and loads.get(en):                                # warm-up set on the first lift
                tcur += 90_000
                ins("workout_sets", workoutExerciseId=weid, setIndex=si, weightKg=round(loads[en] * 0.5 / 2.5) * 2.5, reps=10, durationSec=None, distanceM=None,
                    isWarmup=1, completed=1, completedAt=tcur, setType="warmup", rpe=None); si += 1
            all_top = True
            for s in range(sets - (1 if deload else 0)):
                tcur += (rest + rng.randint(20, 60)) * 1000
                if e[2] == "duration":
                    dur = plank_sec + rng.choice([0, 0, 5, -5]) - 5 * s
                    ins("workout_sets", workoutExerciseId=weid, setIndex=si, weightKg=None, reps=None, durationSec=max(30, dur), distanceM=None, isWarmup=0, completed=1, completedAt=tcur, setType="normal", rpe=None)
                elif loads.get(en) is None:                               # bodyweight reps
                    base = pullup_reps if en == "Pull-up" else hlr_reps
                    ins("workout_sets", workoutExerciseId=weid, setIndex=si, weightKg=None, reps=max(3, base - s + rng.choice([0, 0, 1, -1])), durationSec=None, distanceM=None, isWarmup=0, completed=1, completedAt=tcur, setType="normal", rpe=None)
                else:
                    wkg = loads[en] * (0.85 if deload else 1)
                    wkg = round(wkg / (inc if inc >= 1 else 0.5)) * (inc if inc >= 1 else 0.5)
                    reps = max(rmin - 1, rmax - s - rng.choice([0, 0, 1, 2]))
                    if reps < rmax: all_top = False
                    ins("workout_sets", workoutExerciseId=weid, setIndex=si, weightKg=float(wkg), reps=reps, durationSec=None, distanceM=None, isWarmup=0, completed=1, completedAt=tcur,
                        setType="normal", rpe=round(rng.choice([7, 7.5, 8, 8.5, 9]), 1))
                    session_rows.setdefault(e[0], []).append((sid, start, float(wkg), reps))
                total_sets += 1; si += 1
            if not deload and loads.get(en) and (all_top or rng.random() < 0.45):
                cap = next(w for (n_, _, _, _, _, w, _) in PLAN[dname][1] if n_ == en) * 1.7
                if loads[en] + inc <= cap: loads[en] += inc                # double progression, with the odd stall, up to a realistic ceiling
        if not deload:
            if rng.random() < 0.3: pullup_reps = min(12, pullup_reps + 1)
            if rng.random() < 0.3: hlr_reps = min(18, hlr_reps + 1)
            if rng.random() < 0.3: plank_sec = min(90, plank_sec + 5)
        end = tcur + 120_000
        db.execute("UPDATE workout_sessions SET endedAt=?, accumulatedActiveMs=? WHERE id=?", (end, end - start - rng.randint(60_000, 240_000), sid))

    # Body measurements every 14 days.
    if di % 14 == 3:
        k = di / (N - 1)
        ins("body_measurements", epochDay=E, chest=round(98.0 + 1.6 * k + rng.uniform(-0.3, 0.3), 1), waist=round(86.5 - 2.8 * k + rng.uniform(-0.3, 0.3), 1),
            abdomen=round(89.0 - 3.0 * k + rng.uniform(-0.3, 0.3), 1), shoulders=round(117.0 + 1.5 * k, 1), leftArm=round(33.4 + 1.1 * k, 1), rightArm=round(33.7 + 1.1 * k, 1),
            leftForearm=round(28.0 + 0.4 * k, 1), rightForearm=round(28.3 + 0.4 * k, 1), leftThigh=round(56.0 + 1.0 * k, 1), rightThigh=round(56.4 + 1.0 * k, 1),
            leftCalf=round(36.5 + 0.3 * k, 1), rightCalf=round(36.7 + 0.3 * k, 1), notes="Morning, before breakfast", timestamp=ms(d, 7, 20))

med_ids = {}
for epi in EPISODES:
    i0 = (epi[0] - DAYS[0]).days
    for (m, times, ndays) in epi[8]:
        if m[0] not in med_ids:
            med_ids[m[0]] = ins("medications", name=m[0], dosage=m[1], form=m[2], instructions=m[4], prescribedBy=m[5], unitLabel=m[3], dosePerTake=1.0,
                                stockCount=None, refillThreshold=0.0, isAsNeeded=1 if m[0] in ("Paracetamol", "Ondansetron") else 0,
                                isActive=1 if m[0] == "Paracetamol" else 0, notes=f"First used for {epi[2].lower()}")
        for k in range(ndays):
            for (h, mi) in times:
                dd = DAYS[0] + dt.timedelta(days=i0 + k)
                if dd > TODAY: continue
                r_ = random.Random(i0 * 100 + k * 10 + h)
                ins("medication_intake", medicationId=med_ids[m[0]], epochDay=ep(dd), scheduleId=None, status="skipped" if r_.random() < 0.06 else "taken",
                    doseLabel=f"1 {m[3]}" if m[3] != "ml" else "10 ml", timestamp=ms(dd, h, mi + r_.randint(0, 15)))
    for off, vals in epi[9].items():
        dd = DAYS[0] + dt.timedelta(days=i0 + off)
        for t_, v in vals.items():
            ins("biomarkers", epochDay=ep(dd), type=t_, value=v, secondaryValue=None, unit="g/dL", source="manual", externalId=None,
                notes=f"CBC during {epi[2].lower()}" if off < epi[3] else f"CBC after {epi[2].lower()}", timestamp=ms(dd, 9, 15))

# Ekadashi-style fasts (16 h) twice a month.
for di in (8, 22, 38, 53, 68, 83):
    d = DAYS[di]; st = dt.datetime(d.year, d.month, d.day, 20, 30, tzinfo=IST) - dt.timedelta(days=1)
    ins("fasting_sessions", startAt=int(st.timestamp() * 1000), endAt=int((st + dt.timedelta(hours=16, minutes=random.Random(di).randint(-20, 40))).timestamp() * 1000), targetHours=16, notes="Ekadashi")

# Personal records, computed the same way the app does (TrainingMath.personalRecords).
for exid, rows in session_rows.items():
    def rec(t, r, v): ins("personal_records", exerciseId=exid, recordType=t, value=v, weightKg=r[2], reps=r[3], sessionId=r[0], achievedAt=r[1])
    rec("max_weight", max(rows, key=lambda r: (r[2], -r[1])), max(r[2] for r in rows))
    rec("max_reps", max(rows, key=lambda r: (r[3], -r[1])), float(max(r[3] for r in rows)))
    e1 = [(r, r[2] * (1 + r[3] / 30.0) if r[3] > 1 else r[2]) for r in rows if 1 <= r[3] <= 12]
    if e1: best = max(e1, key=lambda x: (x[1], -x[0][1])); rec("est_1rm", best[0], round(best[1], 2))
    vol = {}
    for r in rows: vol[r[0]] = vol.get(r[0], 0) + r[2] * r[3]
    sid = max(vol, key=vol.get); rec("max_volume", next(r for r in rows if r[0] == sid), vol[sid])

# A couple of saved combos and a home recipe.
cm = ins("saved_meals", name="Usual breakfast: poha + chai", mealType="BREAKFAST", createdAt=ms(DAYS[20], 9, 0))
for name, mult in [("Bataka poha (Gujarati)", 1)] + ([(CHAI, 1)] if CHAI else []):
    f = food(name); g = f["servingGrams"] * mult; k = g / 100
    ins("saved_meal_items", savedMealId=cm, foodId=f["id"], name=f["name"], grams=g, servingLabel=f"1 × {f['servingName']}", kcal=round(f["kcalPer100"] * k, 1),
        protein=round(f["proteinPer100"] * k, 1), carbs=round(f["carbsPer100"] * k, 1), fat=round(f["fatPer100"] * k, 1), fibre=round(f["fibrePer100"] * k, 1))
rid = ins("recipes", name="High-protein paneer bhurji", servings=2.0, instructions="Crumble paneer, temper jeera, onion, tomato, capsicum; add paneer and spices; finish with coriander.", isFavourite=1, createdAt=ms(DAYS[30], 20, 0))
for name, g in [("Paneer", 200.0), ("Onion", 80.0), ("Tomato", 100.0)]:
    r = db.execute("SELECT id,name,kcalPer100,proteinPer100,carbsPer100,fatPer100,fibrePer100 FROM food_items WHERE name LIKE ? AND isCustom=0 ORDER BY length(name) LIMIT 1", (name + "%",)).fetchone()
    if r: ins("recipe_ingredients", recipeId=rid, foodId=r[0], name=r[1], grams=g, kcalPer100=r[2], proteinPer100=r[3], carbsPer100=r[4], fatPer100=r[5], fibrePer100=r[6])

db.commit()
db.execute("PRAGMA wal_checkpoint(FULL)"); db.execute("VACUUM"); db.close()
os.path.exists(OUT_DB + "-wal") and os.remove(OUT_DB + "-wal")

raw = open(OUT_DB, "rb").read()
manifest = dict(app="FitDecoded", appVersion="1.10.3", schemaVersion=6, createdAt=ms(TODAY, 23, 50), imagesRoot="/data/user/0/com.fitdecoded.india/files/images",
                dbSha256=hashlib.sha256(raw).hexdigest(), imageCount=0)
with zipfile.ZipFile(OUT_ZIP, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("manifest.json", json.dumps(manifest, indent=2)); z.writestr("db/fitdecoded.db", raw)
print("written", OUT_ZIP, len(raw), "bytes db")
