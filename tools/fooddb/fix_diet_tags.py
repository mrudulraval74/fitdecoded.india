"""Re-tag veg / vegan / egg in an existing foodlib.db without downloading the sources again.

Usage:
  python -I tools/fooddb/fix_diet_tags.py app/src/main/assets/foodlib.db

Uses the same rules as build_food_db.py, so a full rebuild gives the same tags. The Open Food Facts label tags
aren't stored in the library, so OFF rows are only corrected where the name alone is clear:
  * a meat word in the name (e.g. "Chickens Breast", "Pulled Steak") -> non-veg;
  * tofu, tempeh, soya chunks and mock meat that the "Meat alternatives" category marked non-veg, and goat cheese
    or goat milk -> veg.
Bumps the library version (user_version, meta and foodlib.version) so installed apps re-copy it.
"""
import datetime
import os
import re
import sqlite3
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_food_db import EGG, MEAT_ALT, NONVEG, NOT_EGG, diet, usda_diet  # noqa: E402

PLANT_PROTEIN = re.compile(r"tofu|tempeh|textured soy|soy[- ]?chunks|soy and or wheat proteins|meat analogues|"
                           r"meat alternatives|vegetarian nuggets", re.I)
VEGAN_PLANT_PROTEIN = re.compile(r"tofu|tempeh|textured soy|soy[- ]?chunks|soy and or wheat proteins", re.I)


def main(path: str) -> None:
    db = sqlite3.connect(path)
    rows = db.execute("SELECT id, name, category, source, veg, vegan, egg FROM foods").fetchall()
    changes = []
    for fid, name, cat, source, veg, vegan, egg in rows:
        cat = cat or ""
        if source.startswith("USDA"):
            new = usda_diet(name, cat)
        elif source.startswith("INDB"):
            new = diet(name)
        else:
            new = (veg, vegan, egg)
            has_egg = bool(EGG.search(name)) and not NOT_EGG.search(name)
            if veg and NONVEG.search(MEAT_ALT.sub(" ", name)):
                new = (0, 0, int(has_egg))
            elif not veg and (PLANT_PROTEIN.search(cat) or MEAT_ALT.search(name)) and not NONVEG.search(MEAT_ALT.sub(" ", name)) \
                    and not has_egg:
                new = (1, int(bool(VEGAN_PLANT_PROTEIN.search(cat))), 0)
        if tuple(new) != (veg, vegan, egg):
            changes.append((*new, fid, name, cat, (veg, vegan, egg)))
    for v, vg, e, fid, *_ in changes:
        db.execute("UPDATE foods SET veg = ?, vegan = ?, egg = ? WHERE id = ?", (v, vg, e, fid))

    version = max(int(datetime.date.today().strftime("%Y%m%d")), db.execute("PRAGMA user_version").fetchone()[0] + 1)
    db.execute(f"PRAGMA user_version = {version}")
    db.execute("INSERT OR REPLACE INTO meta VALUES ('version', ?)", (str(version),))
    db.execute("INSERT OR REPLACE INTO meta VALUES ('diet_fixed', ?)", (datetime.date.today().isoformat(),))
    db.commit()
    db.execute("VACUUM")
    db.close()
    with open(os.path.join(os.path.dirname(path), "foodlib.version"), "w") as fh:
        fh.write(str(version))
    for v, vg, e, fid, name, cat, old in changes[:40]:
        print(f"{old} -> {(v, vg, e)}  {name}  [{cat}]")
    print(f"{len(changes)} foods re-tagged; library version {version}")


if __name__ == "__main__":
    main(sys.argv[1])
