"""Add a year of dummy progress photos (drawn mannequin silhouettes, clearly marked TEST) to a FitDecoded backup zip.

usage: python -I add_photos.py <in.zip> <out.zip>
Front photos every ~14 days and side photos every ~28 days from 2 Jan of this year to today.
The figure slowly gets leaner (waist, belly) and broader (shoulders, arms) so the reel has something to show.
"""
import sys, io, json, zipfile, hashlib, sqlite3, tempfile, os, random, uuid, datetime as dt, math
from PIL import Image, ImageDraw, ImageFilter, ImageFont

src, dst = sys.argv[1], sys.argv[2]
TODAY = dt.date(2026, 12, 20)
START = dt.date(2026, 1, 2)
W, H = 1200, 1600
SKIN = (196, 148, 112)
SHADOW = (150, 104, 76)
SHORTS = (34, 40, 52)
rng = random.Random(2026)

def backdrop(light):
    img = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(img)
    for y in range(H):
        t = y / H
        base = 215 - 60 * t if y < H * 0.82 else 150 - 30 * (t - 0.82) / 0.18
        v = int(base * light)
        d.line([(0, y), (W, y)], fill=(v, int(v * 0.98), int(v * 0.95)))
    return img

def font(size):
    for f in ("C:/Windows/Fonts/segoeuib.ttf", "C:/Windows/Fonts/arialbd.ttf"):
        if os.path.exists(f): return ImageFont.truetype(f, size)
    return ImageFont.load_default()

def label(img, day, pose):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([30, 30, 470, 110], 20, fill=(0, 0, 0))
    d.text((52, 44), f"TEST PHOTO · {pose.upper()}", font=font(36), fill=(182, 255, 77))
    d.text((W - 330, H - 80), day.strftime("%d %b %Y"), font=font(40), fill=(255, 255, 255))

def front(p, light, dx):
    img = backdrop(light)
    fig = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(fig)
    cx = W // 2 + dx
    sh = 230 + 25 * p          # half shoulder width
    waist = 175 - 38 * p       # half waist width
    hip = 180 - 18 * p
    arm = 52 + 10 * p          # arm thickness
    top = 420
    # legs
    for s in (-1, 1):
        d.polygon([(cx + s * 20, 1020), (cx + s * (hip - 5), 1020), (cx + s * (hip - 45), 1480), (cx + s * 45, 1480)], fill=SKIN)
    # arms (slightly away from the body)
    for s in (-1, 1):
        d.line([(cx + s * (sh - 20), top + 40), (cx + s * (sh + 25), top + 330), (cx + s * (sh + 15), top + 560)], fill=SKIN, width=int(arm), joint="curve")
        d.ellipse([cx + s * (sh - 20) - arm, top - 10, cx + s * (sh - 20) + arm, top + 2 * arm - 10], fill=SKIN)  # deltoid
    # torso: shoulders -> waist -> hips
    d.polygon([(cx - sh, top + 20), (cx + sh, top + 20), (cx + waist + 10, top + 380), (cx + hip, 1030), (cx - hip, 1030), (cx - waist - 10, top + 380)], fill=SKIN)
    # belly: shrinks over the year
    b = 120 * (1 - p)
    if b > 4: d.ellipse([cx - waist - b * 0.35, top + 300, cx + waist + b * 0.35, top + 560 + b * 0.4], fill=SKIN)
    # chest line and (later) abs
    d.arc([cx - sh + 40, top + 80, cx - 10, top + 230], 20, 160, fill=SHADOW, width=5)
    d.arc([cx + 10, top + 80, cx + sh - 40, top + 230], 20, 160, fill=SHADOW, width=5)
    if p > 0.45:
        a = int(150 * min(1, (p - 0.45) / 0.4))
        for r in range(3):
            y = top + 290 + r * 85
            for s in (-1, 1):
                d.rounded_rectangle([cx + (8 if s > 0 else -70), y, cx + (70 if s > 0 else -8), y + 70], 18, outline=SHADOW + (a,), width=4)
        d.line([(cx, top + 270), (cx, top + 560)], fill=SHADOW + (a,), width=4)
    d.ellipse([cx - 8, top + 520, cx + 8, top + 536], fill=SHADOW)  # navel
    # shorts, neck, head
    d.rounded_rectangle([cx - hip - 8, 960, cx + hip + 8, 1180], 30, fill=SHORTS)
    d.rectangle([cx - 45, top - 70, cx + 45, top + 30], fill=SKIN)
    d.ellipse([cx - 95, top - 290, cx + 95, top - 50], fill=SKIN)
    d.ellipse([cx - 100, top - 300, cx + 100, top - 170], fill=(30, 24, 22))  # hair
    fig = fig.filter(ImageFilter.GaussianBlur(2))
    img.paste(fig, (0, 0), fig)
    return img

def side(p, light, dx):
    img = backdrop(light)
    fig = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(fig)
    cx = W // 2 + dx
    top = 420
    belly = 120 - 85 * p
    chest = 95 + 20 * p
    d.polygon([(cx - 70, 1020), (cx + 60, 1020), (cx + 40, 1480), (cx - 40, 1480)], fill=SKIN)           # leg
    d.polygon([(cx - 90, top + 20), (cx + chest, top + 120), (cx + 70 + belly * 0.4, top + 380), (cx + 60 + belly, top + 500),
               (cx + 80, 1030), (cx - 110, 1030), (cx - 130, top + 450), (cx - 110, top + 200)], fill=SKIN)  # torso
    d.line([(cx - 10, top + 40), (cx + 20, top + 330), (cx + 5, top + 560)], fill=SHADOW, width=int(58 + 10 * p), joint="curve")  # arm
    d.rounded_rectangle([cx - 125, 960, cx + 95, 1180], 30, fill=SHORTS)
    d.rectangle([cx - 50, top - 70, cx + 30, top + 40], fill=SKIN)
    d.ellipse([cx - 110, top - 290, cx + 80, top - 50], fill=SKIN)
    d.ellipse([cx - 120, top - 300, cx + 60, top - 160], fill=(30, 24, 22))
    fig = fig.filter(ImageFilter.GaussianBlur(2))
    img.paste(fig, (0, 0), fig)
    return img

# Build the schedule.
shots = []
day, k = START, 0
while day <= TODAY:
    shots.append((day, "front"))
    if k % 2 == 0: shots.append((day, "side"))
    k += 1
    day += dt.timedelta(days=14 + rng.choice([-1, 0, 0, 1]))
if shots[-1][0] != TODAY:
    shots += [(TODAY, "front"), (TODAY, "side")]

zin = zipfile.ZipFile(src)
manifest = json.loads(zin.read("manifest.json"))
root = manifest["imagesRoot"]
tmp = tempfile.mkdtemp()
dbp = os.path.join(tmp, "fd.db")
open(dbp, "wb").write(zin.read("db/fitdecoded.db"))
db = sqlite3.connect(dbp)
db.execute("DELETE FROM progress_photos")
span = (TODAY - START).days
images = {}
for d_, pose in shots:
    p = (d_ - START).days / span
    p = p + rng.uniform(-0.03, 0.03)                     # a bad-light day now and then
    img = (front if pose == "front" else side)(max(0, min(1, p)), rng.uniform(0.9, 1.06), rng.randint(-25, 25))
    label(img, d_, pose)
    name = f"progress/{uuid.UUID(int=rng.getrandbits(128))}.jpg"
    buf = io.BytesIO(); img.save(buf, "JPEG", quality=86)
    images[name] = buf.getvalue()
    epoch = (d_ - dt.date(1970, 1, 1)).days
    ts = int(dt.datetime(d_.year, d_.month, d_.day, 7, 30, tzinfo=dt.timezone(dt.timedelta(hours=5, minutes=30))).timestamp() * 1000)
    db.execute("INSERT INTO progress_photos(epochDay,pose,filePath,notes,timestamp) VALUES (?,?,?,?,?)",
               (epoch, pose, f"{root}/{name}", "Morning, fasted, same spot by the window" if rng.random() < 0.3 else "", ts))
db.commit()
assert db.execute("pragma integrity_check").fetchone()[0] == "ok"
db.execute("VACUUM"); db.close()
raw = open(dbp, "rb").read()
manifest["dbSha256"] = hashlib.sha256(raw).hexdigest()
manifest["imageCount"] = len(images)
with zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("manifest.json", json.dumps(manifest, indent=2))
    z.writestr("db/fitdecoded.db", raw)
    for n, b in images.items(): z.writestr("images/" + n, b)
    for e in zin.namelist():
        if e.startswith("images/") and e[7:] not in images: z.writestr(e, zin.read(e))
print(f"{len(shots)} photos ({sum(1 for s in shots if s[1]=='front')} front, {sum(1 for s in shots if s[1]=='side')} side) -> {dst} {os.path.getsize(dst)//1024} KB")
os.makedirs(os.path.join(os.path.dirname(dst) or ".", "photo_preview"), exist_ok=True)
for n in (list(images)[0], list(images)[-2]):
    open(os.path.join(os.path.dirname(dst) or ".", "photo_preview", n.split("/")[-1]), "wb").write(images[n])
