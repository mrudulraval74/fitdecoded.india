"""Grow an existing foodlib.db with more foods, without the INDB / SR Legacy downloads a full rebuild needs.

Usage:
  python -I tools/fooddb/add_extra_foods.py --db app/src/main/assets/foodlib.db \
      [--fndds <survey_food_csv dir>] [--off-world off_world.jsonl] [--max-off 50000]

Adds:
  * USDA FNDDS survey foods (public domain): ~5,400 everyday mixed dishes as eaten ("Chicken curry", "Pasta with
    tomato sauce"), from FoodData_Central_survey_food_csv_*.zip.
  * The most-scanned Open Food Facts products outside India (ODbL 1.0), picked by fetch_off_world.py.
Names already in the library are skipped. Existing rows keep their values; the whole file is rewritten with
build_food_db.write_db, so search ranking and the FTS index stay as a full build makes them. Bumps the version.
"""
import argparse
import os
import sqlite3
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_food_db as b  # noqa: E402

RANK_FNDDS, RANK_OFF_WORLD = 2, 3


def existing(db_path: str) -> tuple[list[dict], dict]:
    db = sqlite3.connect(db_path)
    db.row_factory = sqlite3.Row
    rows = [{c: r[c] for c in b.COLS} for r in db.execute(f"SELECT {','.join(b.COLS)} FROM foods")]
    meta = dict(db.execute("SELECT key, value FROM meta").fetchall())
    db.close()
    return rows, meta


def load_fndds(d: str) -> list[dict]:
    cats = {r["wweia_food_category"]: r["wweia_food_category_description"] for r in b._read(os.path.join(d, "wweia_food_category.csv"))}
    foods = {r["fdc_id"]: r for r in b._read(os.path.join(d, "food.csv"))}
    wanted = {nid for ids in b.USDA_IDS.values() for nid in ids}
    # FNDDS food_nutrient.csv uses the old nutrient numbers (208 = energy); map them to FDC ids (1008).
    nbr = {r["nutrient_nbr"]: r["id"] for r in b._read(os.path.join(d, "nutrient.csv")) if r["nutrient_nbr"]}
    nut: dict = {}
    for r in b._read(os.path.join(d, "food_nutrient.csv")):
        nid = r["nutrient_id"] if r["nutrient_id"] in wanted else nbr.get(r["nutrient_id"])
        if r["fdc_id"] in foods and nid in wanted and r["amount"] != "":
            nut.setdefault(r["fdc_id"], {})[nid] = float(r["amount"])
    portions = {}
    for r in b._read(os.path.join(d, "food_portion.csv")):
        try:
            gw = float(r["gram_weight"] or 0)
        except ValueError:
            continue
        desc = (r["portion_description"] or "").strip()
        if r["fdc_id"] not in foods or not (1 <= gw <= 2000) or not desc or "not specified" in desc.lower():
            continue
        # Prefer an everyday portion (30-400 g) over "1 miniature" or "1 fl oz"; then the first one listed.
        key = (0 if 30 <= gw <= 400 else 1, int(r["seq_num"] or 99))
        if r["fdc_id"] not in portions or key < portions[r["fdc_id"]][0]:
            portions[r["fdc_id"]] = (key, desc, gw)
    out = []
    for fid, food in foods.items():
        name = b.tidy(food["description"])
        cat = cats.get(food["food_category_id"], "")
        if cat.lower().startswith(("baby food", "infant formula", "human milk")) or name.lower().startswith("baby toddler") \
                or b.US_BRANDS.search(name) or "baby food" in name.lower() or "infant formula" in name.lower() or name.lower().startswith("milk, human"):
            continue
        n = nut.get(fid, {})

        def g(key):
            for nid in b.USDA_IDS[key]:
                if nid in n:
                    return round(n[nid], 3)
            return None
        kcal, p, c, f = g("kcal"), g("protein"), g("carbs"), g("fat")
        if not b.plausible(kcal, p, c, f):
            continue
        serving_name, grams = "100 g", 100.0
        if fid in portions:
            _, desc, gw = portions[fid]
            serving_name, grams = b.nice_serving(desc, gw), round(gw, 1)
        v, vg, e = b.diet(f"{name} {cat}", plant_only=None)
        out.append(dict(name=name, brand=None, category=cat or "Mixed dishes (USDA)", source="USDA FNDDS survey food",
                        barcode=None, kcal=kcal, protein=p, carbs=c, fat=f, fibre=g("fibre"), sugar=g("sugar"),
                        satfat=g("satfat"), sodium=g("sodium"), calcium=g("calcium"), iron=g("iron"), b12=g("b12"),
                        vitd_iu=g("vitd_iu"), potassium=g("potassium"), cholesterol=g("cholesterol"), vitc=g("vitc"),
                        vita=g("vita"), zinc=g("zinc"), magnesium=g("magnesium"), folate=g("folate"),
                        phosphorus=g("phosphorus"), serving_name=serving_name, serving_g=grams, veg=v, vegan=vg, egg=e,
                        rank=RANK_FNDDS))
    return out


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--db", required=True)
    ap.add_argument("--fndds")
    ap.add_argument("--off-world")
    ap.add_argument("--max-off", type=int, default=50000)
    a = ap.parse_args()
    rows, meta = existing(a.db)
    names = {(r["name"].lower(), (r["brand"] or "").lower()) for r in rows}
    plain = {r["name"].lower() for r in rows}
    codes = {r["barcode"] for r in rows if r["barcode"]}
    counts = {k[6:]: int(v) for k, v in meta.items() if k.startswith("count_")}
    if a.fndds:
        got = [r for r in load_fndds(a.fndds) if r["name"].lower() not in plain]
        plain |= {r["name"].lower() for r in got}
        rows += got
        counts["usda_fndds"] = len(got)
        print(f"fndds: {len(got)} foods added", flush=True)
    if a.off_world:
        got = []
        for r in b.load_off(a.off_world):   # keeps the file's order: most scanned first
            key = (r["name"].lower(), (r["brand"] or "").lower())
            if key in names or (r["barcode"] and r["barcode"] in codes):
                continue
            names.add(key)
            if r["barcode"]:
                codes.add(r["barcode"])
            r["rank"] = RANK_OFF_WORLD
            got.append(r)
            if len(got) >= a.max_off:
                break
        rows += got
        counts["off_world"] = len(got)
        print(f"off world: {len(got)} foods added", flush=True)
    b.write_db(rows, a.db, counts)
    print(f"total {len(rows)} foods -> {a.db} ({os.path.getsize(a.db) / 1e6:.1f} MB), version {b.DB_VERSION}")


if __name__ == "__main__":
    main()
