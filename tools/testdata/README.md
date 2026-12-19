# Test data for FitDecoded

Scripts that build a realistic, synthetic backup you can restore on a test phone
(Profile › Backup & restore › Choose backup file). Nothing here is real personal data;
the progress photos are drawn figures marked "TEST PHOTO".

| Script | What it does |
|---|---|
| `gen_testdata.py <seeded.db> <out.db> <out.zip> <days>` | Builds `<days>` of history ending yesterday: meals (no repeated day menus), workouts with progression, weight, sleep, water, steps, labs, medicines, supplements, fasting, measurements, and illness/injury episodes (viral fever, dengue, ankle sprain, food poisoning, flu, back strain, typhoid) for long runs. `<seeded.db>` is a fresh app database after first launch (foods and exercises seeded). 3653 days = 10 years. |
| `add_photos.py <in.zip> <out.zip>` | Adds a year of front/side progress photos (getting leaner over the year) so the progress reel has material. |
| `perf.sh <label>` | Measures cold start, time to data, scroll jank and memory on 10 heavy screens over adb. Writes `perf_<label>.tsv`. |

Example (10 years):

```
python -I gen_testdata.py seeded.db out.db FitDecoded-10years.zip 3653
python -I add_photos.py FitDecoded-10years.zip FitDecoded-10years-photos.zip
adb push FitDecoded-10years-photos.zip /sdcard/Download/
```

Results with 5 years of data (Dec 2026, mid-range phone): cold start about 270 ms on every screen,
smooth scrolling (0% janky frames) after the Weight and Workout history lists were paged.
Before paging, Weight with 5 years of weigh-ins used 323 MB and dropped 92% of frames.
