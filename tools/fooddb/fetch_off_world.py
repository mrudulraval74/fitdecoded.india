"""Pick the most-scanned Open Food Facts products from outside India, in English-speaking markets, for add_off_world.py.

Usage:  python -I fetch_off_world.py <out.jsonl> [count, default 70000] [local .csv.gz]
Streams the full CSV export (about 1.6 GB compressed, nothing large is stored) and keeps products that
  * aren't tagged as sold in India (those are already in the library),
  * are sold in an English-speaking, Gulf or nearby Asian country (where Indians live and shop, and where
    product names are in English),
  * have an English-script name and energy, protein, carbs and fat per 100 g,
then writes the <count> most scanned (unique_scans_n), most popular first. Output lines are shaped like
fetch_off_india.py's, so build_food_db.load_off reads them.
Data (c) Open Food Facts contributors, ODbL 1.0 - https://world.openfoodfacts.org
"""
import csv
import gzip
import heapq
import io
import json
import os
import re
import sys
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from fetch_off_india import NUTRIENT_SUFFIX, TOP, UA, URL  # noqa: E402

LATIN = re.compile(r"^[\x20-\x7e\u00c0-\u017f\u2019\u2018\u2013\u2014]+$")
COUNTRIES = {"en:united-kingdom", "en:united-states", "en:canada", "en:australia", "en:new-zealand", "en:ireland",
             "en:united-arab-emirates", "en:saudi-arabia", "en:qatar", "en:kuwait", "en:oman", "en:bahrain",
             "en:singapore", "en:malaysia", "en:sri-lanka", "en:nepal", "en:bangladesh", "en:pakistan",
             "en:south-africa", "en:kenya", "en:mauritius", "en:hong-kong", "en:thailand", "en:philippines"}
NEEDED = ("energy-kcal_100g", "proteins_100g", "carbohydrates_100g", "fat_100g")


def main(out: str, count: int, local: str | None) -> None:
    csv.field_size_limit(1 << 27)
    raw = open(local, "rb") if local else urllib.request.urlopen(urllib.request.Request(URL, headers={"User-Agent": UA}), timeout=600)
    text = io.TextIOWrapper(gzip.GzipFile(fileobj=raw), encoding="utf-8", errors="replace", newline="")
    reader = csv.reader(text, delimiter="\t", quoting=csv.QUOTE_NONE)
    header = next(reader)
    idx = {h: i for i, h in enumerate(header)}
    ctry, scans = idx["countries_tags"], idx["unique_scans_n"]
    name_i, name_en_i = idx["product_name"], idx.get("product_name_en")
    need = [idx[k] for k in NEEDED]
    nutr = [(h, i) for h, i in idx.items() if h.endswith(NUTRIENT_SUFFIX)]
    heap: list[tuple[int, int, str]] = []
    rows = 0
    for r in reader:
        rows += 1
        if rows % 500_000 == 0:
            print(f"{rows} rows scanned, {len(heap)} kept, lowest scans {heap[0][0] if heap else 0}", flush=True)
        if len(r) != len(header) or "en:india" in r[ctry] or not all(r[i] for i in need):
            continue
        if not COUNTRIES.intersection(r[ctry].split(",")):
            continue
        name = (r[name_en_i] if name_en_i is not None and r[name_en_i] else r[name_i]).strip()
        if len(name) < 3 or not LATIN.match(name):
            continue
        try:
            s = int(float(r[scans] or 0))
        except ValueError:
            s = 0
        if len(heap) >= count and s <= heap[0][0]:
            continue
        p = {k: r[idx[k]] for k in TOP if k in idx and r[idx[k]]}
        p["product_name"] = name
        n = {}
        for h, i in nutr:
            if r[i]:
                try:
                    n[h] = float(r[i])
                except ValueError:
                    pass
        p["nutriments"] = n
        item = (s, rows, json.dumps(p, ensure_ascii=False))
        if len(heap) < count:
            heapq.heappush(heap, item)
        else:
            heapq.heapreplace(heap, item)
    with open(out, "w", encoding="utf-8") as f:
        for _, _, line in sorted(heap, reverse=True):
            f.write(line + "\n")
    print("done", rows, "rows scanned,", len(heap), "products kept")


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 70000, sys.argv[3] if len(sys.argv) > 3 else None)
