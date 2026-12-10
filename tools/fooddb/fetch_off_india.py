"""Extract every Open Food Facts product sold in India from the full CSV export, for build_food_db.py.

Usage:  python -I fetch_off_india.py <out.jsonl> [local .csv.gz]
Streams https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz (about 1 GB compressed)
and keeps only rows whose countries include India, so nothing large is stored and the rate-limited search
API isn't hammered. Output: one JSON object per line, shaped like the API's product objects.
Data (c) Open Food Facts contributors, ODbL 1.0 - https://world.openfoodfacts.org
"""
import csv
import gzip
import io
import json
import sys
import urllib.request

URL = "https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz"
UA = "FoodDbBuilder/1.0 (offline dataset build)"
TOP = ["code", "product_name", "generic_name", "brands", "categories_tags", "categories_en", "serving_size",
       "serving_quantity", "ingredients_analysis_tags", "labels_tags", "food_groups_en", "quantity"]
NUTRIENT_SUFFIX = "_100g"


def main(out: str, local: str | None) -> None:
    csv.field_size_limit(1 << 27)
    raw = open(local, "rb") if local else urllib.request.urlopen(urllib.request.Request(URL, headers={"User-Agent": UA}), timeout=300)
    text = io.TextIOWrapper(gzip.GzipFile(fileobj=raw), encoding="utf-8", errors="replace", newline="")
    reader = csv.reader(text, delimiter="\t", quoting=csv.QUOTE_NONE)
    header = next(reader)
    idx = {h: i for i, h in enumerate(header)}
    ctry = idx["countries_tags"]
    nutr = [(h, i) for h, i in idx.items() if h.endswith(NUTRIENT_SUFFIX)]
    rows = kept = 0
    with open(out, "w", encoding="utf-8") as f:
        for r in reader:
            rows += 1
            if rows % 500_000 == 0:
                print(f"{rows} rows scanned, {kept} Indian products", flush=True)
            if len(r) != len(header) or "en:india" not in r[ctry]:
                continue
            p = {k: r[idx[k]] for k in TOP if k in idx and r[idx[k]]}
            n = {}
            for h, i in nutr:
                v = r[i]
                if v:
                    try:
                        n[h] = float(v)
                    except ValueError:
                        pass
            p["nutriments"] = n
            f.write(json.dumps(p, ensure_ascii=False) + "\n")
            kept += 1
    print("done", rows, "rows scanned,", kept, "Indian products")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
