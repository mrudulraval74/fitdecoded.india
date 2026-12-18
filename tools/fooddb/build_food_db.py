"""Build app/src/main/assets/foodlib.db: the bundled, read-only food library searched by the app.

Usage:
  python -I build_food_db.py --indb INDB.xlsx --usda-sr <sr_legacy_csv_dir> --usda-fnd <foundation_csv_dir> \
                             [--off off_india.jsonl] --out app/src/main/assets/foodlib.db

Sources (attribution is stored with every row and in the `meta` table):
  * INDB 2024.11 - Indian Nutrient Databank, Anuvaad Solutions (open access). ~1,000 Indian recipes.
  * USDA FoodData Central - SR Legacy + Foundation Foods (public domain). Generic foods; US brands/restaurants dropped.
  * Open Food Facts - products sold in India (ODbL 1.0, (c) Open Food Facts contributors). Run fetch_off_india.py first.

Nothing is invented: rows without real energy/protein/carb/fat values, or whose values are impossible, are dropped.
Values are per 100 g (or 100 ml). Missing micronutrients stay NULL (never shown as zero).
"""
import argparse
import csv
import datetime
import json
import os
import re
import sqlite3
import sys
from collections import defaultdict

DB_VERSION = int(datetime.date.today().strftime("%Y%m%d"))

COLS = ["name", "brand", "category", "source", "barcode", "kcal", "protein", "carbs", "fat", "fibre", "sugar", "satfat",
        "sodium", "calcium", "iron", "b12", "vitd_iu", "potassium", "cholesterol", "vitc", "vita", "zinc", "magnesium",
        "folate", "phosphorus", "serving_name", "serving_g", "veg", "vegan", "egg", "rank"]

# ---------- diet classification (from names/categories; sources rarely state it) ----------
NONVEG = re.compile(r"\b(chickens?|steaks?|murg[h]?|mutton|lamb|goat|beef|pork|ham|bacon|fish|machh?(?:er|li)|prawns?|shrimps?|jhinga|crabs?|lobsters?|codfish|hens?|"
                    r"k[h]?eema|meat|turkey|duck|salami|sausages?|pepperoni|anchov\w*|tuna|salmon|sardines?|mackerel|squid|octopus|"
                    r"oysters?|clams?|mussels?|gelatin[e]?|lard|veal|venison|bison|rabbit|liver|gizzards?|seafood|surimi|"
                    r"frankfurter|bologna|pastrami|jerky|bone broth|caviar|roe|pomfret|rohu|hilsa|bangda|surmai|catfish|cod|"
                    r"tilapia|trout|halibut|haddock|pollock|herring|snail|frog|quail|pheasant|goose|emu|ostrich|elk|moose|"
                    r"boar|poultry|shellfish|meatballs?|meatloaf|hot ?dogs?|scallops?|chorizo|prosciutto|kidney(?! beans?)|tripe|nihari|paya|haleem|tandoori chicken|biryani,? (?:chicken|mutton))\b", re.I)
# Words that look like meat but aren't: plant-based "meat" (OFF files tofu and soya chunks under "Meat alternatives"),
# cauliflower steak, steak fries / steak sauce, goat milk and goat cheese.
MEAT_ALT = re.compile(r"\b(meat|chicken|mutton|keema)[- ](?:alternatives?|analogues?|substitutes?|free)\b|\b(?:mock|vegan|veg|plant[- ]based|soya?|"
                      r"vegetarian)[- ](?:meat|chicken|mutton|keema|kheema|chaap|nuggets?)\b|\b(?:cauliflower|mushroom|paneer|tofu|soya?|jackfruit)[- ]steaks?\b|"
                      r"\b(?:milk|cheese),? goat\b|\bgoat(?:'s)? (?:milk|cheese)\b|\bsteak[- ](?:fries|cut|sauce|seasoning)\b|\bsauce,? steak\b",
                      re.I)
# Whole names that are never meat although a meat word appears in them.
NOT_MEAT = re.compile(r"\bmeatless\b|v[ée]g[ée]ta(?:l|le|les|li|ux)\b|\bseitan\b|\bplant[- ]based\b|\bsubstitutes?\b|"
                      r"\banalog\w*|soy and or wheat proteins|\bsoy steak|\bsteak de soja|\bsalsicce vegetali|(?<!non-)(?<!non )\bvegetarian\b|\bvegan\b|\bmeat[- ]free\b|\bpoultry seasoning\b|"
                      r"\bseasoning, poultry\b|\bscallop squash\b|\bsquash\b.*\bscallop\b|"
                      r"\b(?:rolls?|buns?|relish)\b.*\b(?:hot ?dogs?|hamburgers?)\b|\b(?:hot ?dogs?|hamburgers?)\b.*\b(?:rolls?|buns?|relish)\b", re.I)


def meat_in(text: str, name: str | None = None) -> bool:
    """A meat word in [text], unless [name] (default: the text) says it isn't meat ("meatless", "végétal").
    Pass the product name for Open Food Facts: their categories say "Plant-based foods" for rice dishes too."""
    return not NOT_MEAT.search(name if name is not None else text) and bool(NONVEG.search(MEAT_ALT.sub(" ", text)))


EGG = re.compile(r"\b(eggs?|omelet+e?|quiche|frittata|anda|ande|egg-?white|yolk|mayonnaise|meringue)\b", re.I)
NOT_EGG = re.compile(r"\b(eggplant|eggless|egg-?free|without egg|no egg)\b", re.I)
DAIRY_ETC = re.compile(r"\b(milk|butter(?!nut)|ghee|cheese|paneer|curd|dahi|yog(?:h)?urt|cream|whey|casein|honey|khoya|mawa|"
                       r"lassi|raita|kheer|malai|kulfi|shrikhand|rabri|basundi|chhena|rasgulla|rasmalai|sandesh|custard|"
                       r"ice cream|chocolate|caramel|toffee|milkshake|latte|cappuccino|paneer|chaas|buttermilk|mozzarella|"
                       r"lactose|ricotta|kefir|gulab jamun|barfi|burfi|peda|penda|halwa|ladoo|laddu)\b", re.I)


def diet(text: str, plant_only: bool | None = None, tags: str = "", name: str | None = None) -> tuple[int, int, int]:
    """(veg, vegan, egg) using the app's convention: egg foods are not vegetarian; containsEgg marks them.
    Open Food Facts label / ingredient tags win over words in the name ("Chicken flavour noodles" are often veg)."""
    tagset = {x.strip() for x in (tags or "").split(",")}
    vegan_label = "en:vegan" in tagset and "en:non-vegan" not in tagset
    veg_label = vegan_label or "en:vegetarian" in tagset
    has_meat = "en:non-vegetarian" in tagset or (not veg_label and meat_in(text, name))
    has_egg = not vegan_label and bool(EGG.search(text)) and not NOT_EGG.search(text)
    if has_meat:
        return 0, 0, int(has_egg)
    if has_egg:
        return 0, 0, 1
    if vegan_label:
        return 1, 1, 0
    vegan = int(plant_only is True and not DAIRY_ETC.search(text) and "en:non-vegan" not in tagset)
    return 1, vegan, 0


def clean_num(v, lo=0.0, hi=None):
    try:
        x = float(v)
    except (TypeError, ValueError):
        return None
    if x != x or x < lo:
        return None
    if hi is not None and x > hi:
        return None
    return round(x, 3)


def plausible(kcal, p, c, f) -> bool:
    if None in (kcal, p, c, f) or kcal > 902 or p > 100 or c > 100 or f > 100 or p + c + f > 105:
        return False
    calc = 4 * p + 4 * c + 9 * f
    # Allow alcohol, polyols and rounding; reject labels where energy and macros clearly disagree.
    return not (abs(calc - kcal) > 80 and abs(calc - kcal) > 0.35 * max(kcal, calc))


def tidy(s: str) -> str:
    """Collapse whitespace and drop characters lost in the export's encoding."""
    return re.sub(r"\s+", " ", str(s).replace("\ufffd", "")).strip()


def simple(s: str) -> str:
    return re.sub(r"[^a-z0-9]", "", s.lower().replace("'s", ""))


def off_serving(label: str, grams: float) -> str:
    """'2 pieces (11 g)' stays as is; a bare '30 g' or empty label becomes '1 serving (30 g)'."""
    label = tidy(label)
    if not label or re.fullmatch(r"[\d.,]+\s*(g|gm|gms|grams?|ml)", label, re.I):
        return nice_serving("1 serving", grams)
    if re.search(r"\d\s*(g|gm|gms|grams?|ml)\b", label, re.I):
        return label[:48]
    return nice_serving(label, grams)


def nice_serving(desc: str, grams: float) -> str:
    desc = re.sub(r"\s+", " ", desc).strip(" ,")
    g = f"{grams:.0f}" if grams >= 10 else f"{grams:.1f}"
    return f"{desc[:40]} ({g} g)" if desc else f"{g} g"


# ---------- INDB ----------
INDB_MAX_FAT = 40.0
INDB_FATTY_OK = re.compile(r"mayonnaise|dressing|butter|ghee|oil|baghar|tadka|nut|almond|cashew|walnut|chikki|coconut|"
                           r"chocolate|cream|sesame|\btil\b", re.I)


def load_indb(path: str) -> list[dict]:
    import pandas as pd
    df = pd.read_excel(path)
    out = []
    for _, r in df.iterrows():
        name = str(r["food_name"]).strip()
        kcal, p, c, f = (clean_num(r[k]) for k in ("energy_kcal", "protein_g", "carb_g", "fat_g"))
        if not name or not plausible(kcal, p, c, f):
            continue
        # INDB counts all deep-frying oil as eaten for fried dishes (e.g. onion pakoda 72 g fat/100 g), which is
        # impossible; drop those rather than ship wrong numbers. Genuinely fatty foods (oils, nuts...) stay.
        if f > INDB_MAX_FAT and not INDB_FATTY_OK.search(name):
            continue
        unit = str(r.get("servings_unit") or "").strip()
        us_kcal = clean_num(r.get("unit_serving_energy_kcal"))
        grams = round(us_kcal / kcal * 100, 1) if us_kcal and kcal and kcal > 0 else None
        if not grams or not (5 <= grams <= 500):
            grams, unit = 100.0, ""
        vd = sum(x for x in (clean_num(r.get("vitd2_ug")), clean_num(r.get("vitd3_ug"))) if x) or None
        v, vg, e = diet(name, plant_only=None)
        out.append(dict(
            name=name, brand=None, category="Indian recipes (INDB)", source="INDB 2024.11 recipe (estimate)", barcode=None,
            kcal=kcal, protein=p, carbs=c, fat=f, fibre=clean_num(r["fibre_g"]), sugar=clean_num(r["freesugar_g"]),
            satfat=(clean_num(r["sfa_mg"]) or 0) / 1000 if clean_num(r["sfa_mg"]) is not None else None,
            sodium=clean_num(r["sodium_mg"]), calcium=clean_num(r["calcium_mg"]), iron=clean_num(r["iron_mg"]), b12=None,
            vitd_iu=round(vd * 40, 1) if vd else None, potassium=clean_num(r["potassium_mg"]),
            cholesterol=clean_num(r["cholesterol_mg"]), vitc=clean_num(r["vitc_mg"]), vita=clean_num(r["vita_ug"]),
            zinc=clean_num(r["zinc_mg"]), magnesium=clean_num(r["magnesium_mg"]), folate=clean_num(r["folate_ug"]),
            phosphorus=clean_num(r["phosphorus_mg"]),
            serving_name=nice_serving(f"1 {unit}" if unit else "", grams) if unit else "100 g", serving_g=grams,
            veg=v, vegan=vg, egg=e, rank=0))
    return out


# ---------- USDA ----------
USDA_IDS = {"kcal": ["1008", "2047", "2048"], "protein": ["1003"], "carbs": ["1005"], "fat": ["1004"], "fibre": ["1079"],
            "sugar": ["2000"], "satfat": ["1258"], "sodium": ["1093"], "calcium": ["1087"], "iron": ["1089"],
            "b12": ["1178"], "vitd_iu": ["1110"], "potassium": ["1092"], "cholesterol": ["1253"], "vitc": ["1162"],
            "vita": ["1106"], "zinc": ["1095"], "magnesium": ["1090"], "folate": ["1177"], "phosphorus": ["1091"]}
USDA_SKIP_CATS = {"Fast Foods", "Restaurant Foods", "American Indian/Alaska Native Foods", "Baby Foods"}
USDA_MEAT_CATS = {"Poultry Products", "Beef Products", "Pork Products", "Lamb, Veal, and Game Products",
                  "Finfish and Shellfish Products", "Sausages and Luncheon Meats"}
USDA_PLANT_CATS = {"Vegetables and Vegetable Products", "Fruits and Fruit Juices", "Legumes and Legume Products",
                   "Nut and Seed Products", "Cereal Grains and Pasta", "Spices and Herbs"}
US_BRANDS = re.compile(r"\b(pillsbury|kellogg'?s?|kraft|general mills|mcdonald'?s|burger king|wendy'?s|subway|kfc|pizza hut|"
                       r"domino'?s|taco bell|denny'?s|applebee'?s|cracker barrel|quaker|post|nabisco|keebler|oscar mayer|"
                       r"hormel|campbell'?s|pepperidge|sara lee|heinz|hunt'?s|banquet|stouffer'?s|lean cuisine|"
                       r"healthy choice|morningstar|boca|gardenburger|weight watchers|archway|mission|old el paso|"
                       r"betty crocker|duncan hines|jell-o|kraft|ocean spray|tropicana|minute maid|gatorade|snapple|"
                       r"hershey'?s|mars|nestle|ben & jerry|breyers|dreyer|kashi|malt-o-meal|ralston|nature valley|"
                       r"hostess|little debbie|entenmann|thomas'?|arnold|martha white|jimmy dean|tyson|perdue|"
                       r"smart balance|i can't believe|carl'?s|chick-fil-a|popeyes|arby'?s|sonic|jack in the box|"
                       r"dairy queen|olive garden|on the border|t\.g\.i\.|chi-chi'?s|papa john'?s|little caesars|"
                       r"lunchables|kid cuisine|eggo|pop-tarts|cheerios|wheaties|chex|kix|trix|lucky charms|"
                       r"cap'n crunch|life|frosted|special k|rice krispies|corn pops|honey bunches|grape-nuts|"
                       r"fiber one|total|raisin bran|silk|so delicious|tofutti|lightlife|yves|amy'?s|annie'?s|"
                       r"ensure|slim-fast|abbott|mead johnson|gerber|beech-nut|earth'?s best|similac|enfamil)\b", re.I)


def _read(path):
    with open(path, encoding="utf-8", newline="") as f:
        yield from csv.DictReader(f)


def load_usda(sr_dir: str, fnd_dir: str) -> list[dict]:
    out = []
    seen = set()
    for d, label, only_type in ((fnd_dir, "USDA FDC Foundation", "foundation_food"), (sr_dir, "USDA FDC SR Legacy", None)):
        if not d:
            continue
        cats = {r["id"]: r["description"] for r in _read(os.path.join(d, "food_category.csv"))}
        units = {r["id"]: r["name"] for r in _read(os.path.join(d, "measure_unit.csv"))}
        foods = {r["fdc_id"]: r for r in _read(os.path.join(d, "food.csv")) if only_type is None or r["data_type"] == only_type}
        wanted = {nid for ids in USDA_IDS.values() for nid in ids}
        nut = defaultdict(dict)
        for r in _read(os.path.join(d, "food_nutrient.csv")):
            if r["fdc_id"] in foods and r["nutrient_id"] in wanted and r["amount"] != "":
                nut[r["fdc_id"]][r["nutrient_id"]] = float(r["amount"])
        portions = {}
        for r in _read(os.path.join(d, "food_portion.csv")):
            if r["fdc_id"] not in foods or not r["gram_weight"]:
                continue
            seq = int(r["seq_num"] or 99)
            if r["fdc_id"] not in portions or seq < portions[r["fdc_id"]][0]:
                portions[r["fdc_id"]] = (seq, r)
        for fid, food in foods.items():
            name = food["description"].strip()
            cat = cats.get(food["food_category_id"], "")
            if cat in USDA_SKIP_CATS or US_BRANDS.search(name) or name.lower() in seen:
                continue
            n = nut[fid]
            def g(key):
                for nid in USDA_IDS[key]:
                    if nid in n:
                        return round(n[nid], 3)
                return None
            kcal, p, c, f = g("kcal"), g("protein"), g("carbs"), g("fat")
            if kcal is None and None not in (p, c, f):
                kcal = round(4 * p + 4 * c + 9 * f, 1)
            if not plausible(kcal, p, c, f):
                continue
            serving_name, grams = "100 g", 100.0
            if fid in portions:
                r = portions[fid][1]
                gw = float(r["gram_weight"])
                amt = r["amount"].rstrip("0").rstrip(".") if r["amount"] else "1"
                unit = units.get(r["measure_unit_id"], "")
                desc = " ".join(x for x in (amt, "" if unit in ("undetermined", "") else unit, r["modifier"], r["portion_description"]) if x)
                if 1 <= gw <= 2000:
                    serving_name, grams = nice_serving(desc, gw), round(gw, 1)
            v, vg, e = usda_diet(name, cat)
            seen.add(name.lower())
            out.append(dict(name=name, brand=None, category=cat or "Generic foods (USDA)", source=label, barcode=None,
                            kcal=kcal, protein=p, carbs=c, fat=f, fibre=g("fibre"), sugar=g("sugar"), satfat=g("satfat"),
                            sodium=g("sodium"), calcium=g("calcium"), iron=g("iron"), b12=g("b12"), vitd_iu=g("vitd_iu"),
                            potassium=g("potassium"), cholesterol=g("cholesterol"), vitc=g("vitc"), vita=g("vita"),
                            zinc=g("zinc"), magnesium=g("magnesium"), folate=g("folate"), phosphorus=g("phosphorus"),
                            serving_name=serving_name, serving_g=grams, veg=v, vegan=vg, egg=e, rank=2))
    return out


def usda_diet(name: str, cat: str) -> tuple[int, int, int]:
    """By name, with the category deciding only meat and plant-only: the "Egg" in "Dairy and Egg Products"
    must not mark milk, paneer or cheese as egg / non-veg."""
    if cat in USDA_MEAT_CATS:
        return 0, 0, int(bool(EGG.search(name)))
    return diet(name, plant_only=cat in USDA_PLANT_CATS)


# ---------- Open Food Facts ----------
def load_off(path: str) -> list[dict]:
    out, codes, keys = [], set(), set()
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            p = json.loads(line)
            n = p.get("nutriments") or {}
            name = tidy(p.get("product_name_en") or p.get("product_name") or "")
            code = re.sub(r"\D", "", str(p.get("code") or ""))
            brand = tidy((p.get("brands") or "").split(",")[0]) or None
            # Unusable names: missing, a barcode, or just the brand ("Amul") with no product.
            if len(name) < 2 or not re.search(r"[^\W\d_]", name) or (brand and simple(name) == simple(brand)) or (code and code in codes):
                continue
            kcal = clean_num(n.get("energy-kcal_100g"))
            if kcal is None and clean_num(n.get("energy_100g")) is not None:
                kcal = round(clean_num(n.get("energy_100g")) / 4.184, 1)
            prot, carb, fat = (clean_num(n.get(k)) for k in ("proteins_100g", "carbohydrates_100g", "fat_100g"))
            if not plausible(kcal, prot, carb, fat) or kcal == 0 and prot == 0 and carb == 0 and fat == 0:
                continue
            key = (name.lower(), (brand or "").lower())
            if key in keys:
                continue

            def mg(k, hi):   # OFF stores minerals in g/100 g
                v = clean_num(n.get(k))
                return round(v * 1000, 2) if v is not None and v * 1000 <= hi else None

            def ug(k, hi):
                v = clean_num(n.get(k))
                return round(v * 1_000_000, 2) if v is not None and v * 1_000_000 <= hi else None

            sodium = mg("sodium_100g", 40_000)
            if sodium is None and clean_num(n.get("salt_100g")) is not None:
                sodium = round(clean_num(n.get("salt_100g")) * 400, 1) if clean_num(n.get("salt_100g")) <= 100 else None
            vd = ug("vitamin-d_100g", 2_500)
            sq = clean_num(p.get("serving_quantity"), lo=1, hi=2000)
            ss = re.sub(r"\s+", " ", str(p.get("serving_size") or "")).strip()
            cats = (p.get("categories_en") or "").split(",")
            category = cats[-1].strip() if cats and cats[-1].strip() else (p.get("food_groups_en") or "Packaged foods").split(",")[-1].strip()
            v, vg, e = diet(f"{name} {p.get('categories_en', '')} {p.get('generic_name', '')}", plant_only=None,
                            tags=f"{p.get('ingredients_analysis_tags', '')},{p.get('labels_tags', '')}", name=name)
            codes.add(code)
            keys.add(key)
            out.append(dict(
                name=name[:120], brand=brand[:60] if brand else None, category=category[:60] or "Packaged foods",
                source="Open Food Facts (community data, check label)", barcode=code if 8 <= len(code) <= 14 else None,
                kcal=kcal, protein=prot, carbs=carb, fat=fat, fibre=clean_num(n.get("fiber_100g"), hi=100),
                sugar=clean_num(n.get("sugars_100g"), hi=100), satfat=clean_num(n.get("saturated-fat_100g"), hi=100),
                sodium=sodium, calcium=mg("calcium_100g", 5_000), iron=mg("iron_100g", 500), b12=ug("vitamin-b12_100g", 1_000),
                vitd_iu=round(vd * 40, 1) if vd is not None else None, potassium=mg("potassium_100g", 15_000),
                cholesterol=mg("cholesterol_100g", 5_000), vitc=mg("vitamin-c_100g", 5_000), vita=ug("vitamin-a_100g", 30_000),
                zinc=mg("zinc_100g", 500), magnesium=mg("magnesium_100g", 3_000), folate=ug("vitamin-b9_100g", 5_000),
                phosphorus=mg("phosphorus_100g", 5_000),
                serving_name=off_serving(ss, sq) if sq else "100 g",
                serving_g=sq or 100.0, veg=v, vegan=vg, egg=e, rank=1))
    return out


def write_db(rows: list[dict], out: str, counts: dict) -> None:
    if os.path.exists(out):
        os.remove(out)
    os.makedirs(os.path.dirname(out) or ".", exist_ok=True)
    db = sqlite3.connect(out)
    db.executescript("""
        PRAGMA page_size = 4096;
        CREATE TABLE foods (id INTEGER PRIMARY KEY, name TEXT NOT NULL, brand TEXT, category TEXT, source TEXT NOT NULL,
            barcode TEXT, kcal REAL NOT NULL, protein REAL NOT NULL, carbs REAL NOT NULL, fat REAL NOT NULL, fibre REAL,
            sugar REAL, satfat REAL, sodium REAL, calcium REAL, iron REAL, b12 REAL, vitd_iu REAL, potassium REAL,
            cholesterol REAL, vitc REAL, vita REAL, zinc REAL, magnesium REAL, folate REAL, phosphorus REAL,
            serving_name TEXT NOT NULL, serving_g REAL NOT NULL, veg INTEGER NOT NULL, vegan INTEGER NOT NULL,
            egg INTEGER NOT NULL, rank INTEGER NOT NULL);
        CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
    """)
    rows.sort(key=lambda r: (r["rank"], r["name"].lower()))
    db.executemany(f"INSERT INTO foods ({','.join(COLS)}) VALUES ({','.join('?' * len(COLS))})",
                   [tuple(r[c] for c in COLS) for r in rows])
    db.executescript("""
        CREATE INDEX foods_barcode ON foods(barcode);
        CREATE VIRTUAL TABLE foods_fts USING fts4(content="foods", name, brand, category);
        INSERT INTO foods_fts(docid, name, brand, category) SELECT id, name, COALESCE(brand, ''), COALESCE(category, '') FROM foods;
        INSERT INTO foods_fts(foods_fts) VALUES ('optimize');
    """)
    meta = {"version": str(DB_VERSION), "built": datetime.date.today().isoformat(), "total": str(len(rows)),
            **{f"count_{k}": str(v) for k, v in counts.items()},
            "attribution": "INDB 2024.11, Anuvaad Solutions (open access); USDA FoodData Central (public domain); "
                           "Open Food Facts contributors, Open Database License (ODbL) 1.0 - openfoodfacts.org"}
    db.executemany("INSERT INTO meta VALUES (?, ?)", meta.items())
    db.execute(f"PRAGMA user_version = {DB_VERSION}")
    db.commit()
    db.execute("VACUUM")
    db.close()
    # The app re-copies the library only when this number changes (FoodLibrary.VERSION_ASSET).
    with open(os.path.join(os.path.dirname(out) or ".", "foodlib.version"), "w", encoding="ascii") as v:
        v.write(str(DB_VERSION))


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--indb")
    ap.add_argument("--usda-sr")
    ap.add_argument("--usda-fnd")
    ap.add_argument("--off")
    ap.add_argument("--out", required=True)
    a = ap.parse_args()
    rows, counts = [], {}
    for key, fn, arg in (("indb", load_indb, (a.indb,)), ("usda", load_usda, (a.usda_sr, a.usda_fnd)), ("off", load_off, (a.off,))):
        if not any(arg):
            continue
        got = fn(*arg)
        counts[key] = len(got)
        rows += got
        print(f"{key}: {len(got)} foods", flush=True)
    write_db(rows, a.out, counts)
    print(f"total {len(rows)} foods -> {a.out} ({os.path.getsize(a.out) / 1e6:.1f} MB), version {DB_VERSION}")


if __name__ == "__main__":
    sys.exit(main())
