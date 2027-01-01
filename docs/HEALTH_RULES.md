# Health safety rules: sheet for the doctor's check (FIT-98)

App version 1.11.19 plus the FIT-98 changes · written 1 January 2027 · code: `domain/HealthScreening.kt`, `domain/BodyCalculator.kt`

**Status: waiting for a doctor.** No medical person has checked these rules yet. The sources named here were used to write them; they don't replace that check.

**For the doctor:** please mark every row **Right**, **Wrong** or **Change to…**, answer the questions at the end, and sign the last section. The app gives general fitness suggestions to adults (18+). It reads only what the person typed or scanned, and it isn't a diagnosis.

## 1. Readings that stop training today

The app suggests rest and shows a message. Only readings from the last 14 days count; resting heart rate and oxygen are 7-day averages.

| # | Reading | Limit | What the person is told | Doctor |
|---|---|---|---|---|
| S1 | Blood pressure | 180 or more (top) or 110 or more (bottom) | Don't train. See a doctor soon; call 112 with chest pain, breathlessness or a severe headache | |
| S2 | Fasting sugar, high | 250 mg/dL or more | No hard exercise. Check with a doctor; call 112 with vomiting, drowsiness or confusion | |
| S3 | Sugar after a meal, high | 300 mg/dL or more | Same as S2 | |
| S4 | Fasting sugar, low | Under 70 mg/dL | Have something sweet now, check again, don't train while low. Call 112 for fainting or confusion | |
| S5 | Sugar after a meal, low (**new**) | Under 70 mg/dL | Same as S4 | |
| S6 | Blood oxygen (SpO2) | Under 92% | Don't train. See a doctor; call 112 if breathless | |
| S7 | Resting heart rate | 120 or more | Rest and get it checked; call 112 with chest pain, fainting or breathlessness | |
| S8 | Haemoglobin | Under 8 g/dL | See a doctor before exercising | |

## 2. Readings that make workouts gentler or change food

| # | Reading | Limit | What changes | Doctor |
|---|---|---|---|---|
| R1 | Blood pressure | 140/90 or more | Moderate effort; treated as high blood pressure (C3) | |
| R2 | Blood pressure | 130/80 to 139/89 | Treated as high blood pressure (C3) | |
| R3 | Blood pressure, low | Under 90 (top) or under 60 (bottom) | Advice: drink water, warm up slowly, stand up gradually | |
| R4 | Sugar | Fasting 100+, after a meal 140+, or HbA1c 5.7% or more | Treated as high sugar (C4) | |
| R5 | LDL, total cholesterol or triglycerides | Above 100, 200 or 150 mg/dL | Treated as high cholesterol (C5) | |
| R6 | Haemoglobin | 8 to under 10 g/dL | Moderate effort | |
| R7 | Haemoglobin or ferritin | Under 12 g/dL or under 20 ng/mL | Iron-rich food advice | |
| R8 | TSH | Under 0.4 or over 4.5 mIU/L | Advice to ask the doctor about thyroid treatment | |
| R9 | Vitamin D / B12 | Under 30 ng/mL / under 200 pg/mL | Food and sunlight advice; ask about a supplement | |
| R10 | Resting heart rate | Over 100 | Moderate effort | |
| R11 | Blood oxygen | 92 to under 95% | Moderate effort | |
| R12 | Age 65 or more | | Moderate effort, balance work, check with a doctor | |
| R13 | BMI 35 or more | | No jumping | |
| R14 | BMI under 18.5 (**new**) | | The calorie target is never below what the body burns, even if the person picked fat loss | |

## 3. Conditions

| # | Condition | Exercise | Food and targets | Doctor |
|---|---|---|---|---|
| C1 | Heart condition, chest pain, dizziness or fainting | Doctor's OK first; moderate effort; no jumping, heavy lifts from the floor or head-down moves | No fried or salty food | |
| C2 | Pregnant or recently gave birth | Doctor's OK first; moderate effort; no jumping, crunches, heavy lifts, hanging, planks or head-down moves | No raw or undercooked food. **New:** never a calorie deficit, even if the person picked fat loss | |
| C3 | High blood pressure | Moderate effort, 10–15 reps, no holding the breath; no heavy lifts from the floor or head-down moves | No pickle, papad, namkeen or instant noodles; about 5 g of salt a day | |
| C4 | Diabetes or high sugar | Check sugar first if on insulin or tablets; carry sugar; walk 10–15 minutes after meals | No sweets, sugary tea or juice; brown rice in place of white | |
| C5 | High cholesterol | – | No fried food, cream or butter-heavy dishes | |
| C6 | Kidney disease | Doctor's OK first | No protein powder, low salt. **New:** protein target at most 0.8 g per kg a day; 1.0 g per kg if "dialysis" is written | |
| C7 | Asthma | 10-minute warm-up, keep the inhaler near, stop if wheezing | – | |
| C8 | Thyroid | Build up gradually | – | |
| C9 | PCOS / PCOD | Strength training encouraged | Fewer sweets, brown rice, protein at each meal | |
| C10 | Joint, back or bone problem | No jumping; pain-free range | – | |
| C11 | Osteoporosis | No crunches, sit-ups, loaded twisting or jumping | – | |
| C12 | Hernia | Moderate effort; no heavy lifts, crunches, squats or leg press until cleared | – | |
| C13 | Gout or high uric acid | – | No red meat, organ meat or shellfish; plenty of water | |

## 4. Medicines

| # | Medicine | What the person is told | Doctor |
|---|---|---|---|
| M1 | Beta blockers (metoprolol, atenolol, propranolol, bisoprolol, nebivolol, carvedilol, labetalol) | Judge effort by feel, not heart rate | |
| M2 | Insulin, glimepiride, gliclazide, glibenclamide, glipizide | Sugar can fall during exercise; check first and carry sugar | |
| M3 | Blood thinners (warfarin, acenocoumarol, apixaban, rivaroxaban, dabigatran, clopidogrel, ticagrelor, prasugrel) | No contact sports or fall risks; report heavy bruising | |
| M4 | Warfarin, acenocoumarol | Keep green leafy vegetables steady from week to week | |

Brand names (for example Glycomet GP or Ecosprin) are **not** recognised, only the salt names above.

## 5. Ten example patients

Each one is an automated test (`HealthPatientsTest`). Please say if you'd advise something different.

| # | Patient | What the app does | Doctor |
|---|---|---|---|
| 1 | Woman, 30, BMI 24, healthy, fat loss | Normal plan, 15% under maintenance, 2 g protein per kg | |
| 2 | Woman, 30, pregnant, picked fat loss | Maintenance calories, moderate exercise, doctor's OK | |
| 3 | Woman, 55, kidney disease, 70 kg, muscle gain | 56 g protein a day, no protein powder | |
| 4 | On dialysis, 70 kg | 70 g protein a day | |
| 5 | Woman, 22, BMI 18, picked fat loss | Maintenance calories | |
| 6 | 52, blood pressure 182/104 | Rest today, see a doctor, when to call 112 | |
| 7 | 45, on insulin, sugar 58 after a meal | Eat something sweet, rest, when to call 112 | |
| 8 | 66, stent, metoprolol and clopidogrel | Doctor's OK, moderate effort, no jumping or deadlifts, beta-blocker and bleeding advice | |
| 9 | 62, gout and osteoporosis | No mutton or shellfish; no crunches or jumping | |
| 10 | Oxygen 91%, or resting heart rate 120 | Rest today, when to call 112 | |

## 6. Questions for the doctor

1. Is 180/110 the right stop limit, or should it be lower for someone with a heart condition?
2. People on insulin or sulfonylureas are often told to eat first when sugar is under 90 mg/dL. Should the app stop them at 90 in place of 70?
3. Is 14 days the right age for a reading to be ignored as "today's" warning?
4. Is 0.8 g of protein per kg right for every kidney patient? Frail older adults may need more.
5. Should breastfeeding women eat above maintenance? How long after birth should the rule last?
6. Should a fasting sugar of 100–125 (not yet diabetes) already remove all sweets?
7. Which common conditions or medicines are missing? Not covered today: epilepsy, liver disease, stroke, cancer treatment, eating disorders, steroids, water tablets (diuretics) and SGLT2 tablets.
8. Is any message unclear, or missing "call 112"?

## 7. Google Play and "medical device"

- Play asks every app that isn't a medical device to say so in the store description, in set words, and to tell people to ask a health professional. The listing text is corrected under FIT-163.
- The app tracks, reminds and filters. It doesn't diagnose, and it shouldn't claim to treat anything. The app's pages say so on setup, plans, vitals, medicines and first aid.
- Whether Indian device rules (CDSCO) apply to these features is a question for a lawyer or regulatory adviser; it hasn't been answered here.

## Sources

- Protein in kidney disease: [KDIGO 2024, summary by NephJC](https://www.nephjc.com/news/kdigo-ckd-part2) (0.8 g/kg a day for G3–G5, not over 1.3). The dialysis figure is from KDOQI 2020 and wasn't re-read for this sheet.
- Sugar before exercise: [Indian Health Service, physical activity](https://www.ihs.gov/diabetes/clinician-resources/soc/physical-activity1/) (best range 90–250 mg/dL; avoid hard exercise above 300).
- Google Play: [Health content and services](https://support.google.com/googleplay/android-developer/answer/16679511?hl=en).
- The other limits come from the published guidance named in the code (ACC/AHA, ADA, ACSM) and weren't re-read for this sheet.

## Doctor's sign-off

| | |
|---|---|
| Name and registration number | |
| Date | |
| Result | ☐ All right ☐ Right after the changes marked above |
