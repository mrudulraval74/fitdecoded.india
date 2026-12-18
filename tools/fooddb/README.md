# Food library build

`app/src/main/assets/foodlib.db.gzip` is the compressed offline food library searched in **Add food** (109,167 foods as of 2026-12-18).
It's a gzip-compressed, read-only SQLite file with an FTS4 search index. The app expands it to its private database folder on first search; all rows remain available offline. A food is copied into
the user's foods only when they pick it.

| Source | Foods | Licence | Notes |
|---|---|---|---|
| [INDB 2024.11](https://www.anuvaad.org.in/indian-nutrient-databank/), Anuvaad Solutions | 875 | Open access, credit required | Indian home recipes. 115 deep-fried rows dropped: INDB counts all the frying oil, giving impossible values (>40 g fat/100 g). |
| [USDA FoodData Central](https://fdc.nal.usda.gov/download-datasets) SR Legacy + Foundation | 6,717 | Public domain | Generic foods. Fast food, restaurant, baby foods and US brands dropped. |
| [Open Food Facts](https://world.openfoodfacts.org) products sold in India | 9,509 | **ODbL 1.0** | 26,645 Indian products exist, but most have no nutrition values or no name. |
| [USDA FNDDS](https://fdc.nal.usda.gov/download-datasets) survey foods | 5,066 | Public domain | Everyday mixed dishes as eaten (curries, sandwiches, pasta). Baby foods dropped. Added with `add_extra_foods.py`. |
| Open Food Facts, most-scanned products in English-speaking, Gulf and nearby Asian markets | 87,000 | **ODbL 1.0** | Picked by `fetch_off_world.py` (needs English name, energy and all three macros). Added with `add_extra_foods.py`. |

Hand-written dishes (about 1,800, including fafda, gathiya, patra, khichu, ghughra) live in the seed lists, e.g.
`app/.../data/seed/FoodSeedMore.kt` and `FoodSeedRegional.kt`, not in this library. They're labelled as recipe estimates.

## Rebuild

```sh
# 1. Downloads (use an empty folder)
curl -L -C - -o products.csv.gz https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz   # ~1.6 GB
curl -L -o INDB.xlsx https://www.anuvaad.org.in/wp-content/uploads/2020/07/Anuvaad_INDB_2024.11.xlsx
curl -L -o sr.zip  https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
curl -L -o fnd.zip https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_foundation_food_csv_2026-10-29.zip   # check for a newer one

# 2. Keep only Indian Open Food Facts products
python -I tools/fooddb/fetch_off_india.py off_india.jsonl products.csv.gz

# 3. Build (needs pandas + openpyxl). Also writes foodlib.version; a new version makes installed apps re-copy the library.
python -I tools/fooddb/build_food_db.py --indb INDB.xlsx --usda-sr <sr dir> --usda-fnd <foundation dir> \
    --off off_india.jsonl --out tools/fooddb/foodlib.db
# 4. Compress the finished file into the Android assets and remove the temporary raw copy.
python -I tools/fooddb/compress_food_db.py tools/fooddb/foodlib.db app/src/main/assets/foodlib.db.gzip --remove-source
```

## Growing the library without a full rebuild

```sh
curl -L -o fndds.zip https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_survey_food_csv_2024-10-31.zip && unzip fndds.zip
python -I tools/fooddb/fetch_off_world.py off_world.jsonl 130000         # streams the OFF export, keeps the top 130k
python -I tools/fooddb/add_extra_foods.py --db tools/fooddb/foodlib.db \
    --fndds FoodData_Central_survey_food_csv_2024-10-31 --off-world off_world.jsonl --max-off 87000
python -I tools/fooddb/fix_diet_tags.py tools/fooddb/foodlib.db   # re-tags veg / non-veg, bumps the version
python -I tools/fooddb/compress_food_db.py tools/fooddb/foodlib.db app/src/main/assets/foodlib.db.gzip --remove-source
```

## Veg / non-veg tags

Every food carries `veg`, `vegan` and `egg`; the app shows them as the Indian green / red mark. Sources rarely state
diet, so `build_food_db.diet()` reads names and categories (meat, fish and egg words, with exceptions such as
"meatless", "eggplant", goat milk and plant-based "chicken"). Open Food Facts label and ingredient tags win over
words in the name, so "chicken flavour" noodles labelled vegetarian stay veg. Egg foods count as non-veg (red).

## Licence obligations

- **Open Food Facts (ODbL):** the app must credit Open Food Facts (it does, under the library results). The
  derived database (`foodlib.db.gzip`) must be made available under ODbL to anyone who asks. Shipping the file in the
  APK and noting that it's ODbL is the usual way to meet this.
- **INDB:** cite Anuvaad Solutions / the INDB paper (Current Developments in Nutrition, 2024). No formal licence
  file was found; confirm reuse terms with Anuvaad before a commercial release.
- Every food keeps its source label in the app. INDB and Open Food Facts rows show as "Estimated".
