package com.fitdecoded.india.domain

/**
 * Offline first-aid and minor-illness guide: what to do now, what to avoid, and the warning signs that
 * mean "see a doctor" or "call an ambulance". General first-aid information, not a diagnosis or a
 * substitute for medical care. Works without internet. Pure Kotlin (unit tested).
 */
object CareGuide {
    enum class Group(val label: String) {
        EMERGENCY("Emergency first aid"), INJURY("Injuries & first aid"), ILLNESS("Common illness"), TRAINING("Training & body aches"),
    }

    data class Topic(
        val id: String, val title: String, val group: Group, val keywords: List<String>, val summary: String,
        val steps: List<String>, val avoid: List<String>, val doctor: List<String>,
    ) {
        val emergency get() = group == Group.EMERGENCY
    }

    data class Helpline(val name: String, val number: String, val note: String)

    /** India helplines. 112 works from any phone, even without a SIM in many cases. */
    val HELPLINES = listOf(
        Helpline("Emergency", "112", "Police, fire and ambulance, all of India"),
        Helpline("Ambulance", "108", "Free emergency ambulance in most states"),
        Helpline("Tele-MANAS", "14416", "Free 24×7 mental-health support"),
    )

    private fun t(id: String, title: String, g: Group, kw: String, summary: String, steps: List<String>, avoid: List<String>, doctor: List<String>) =
        Topic(id, title, g, kw.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }, summary, steps, avoid, doctor)

    private val E = Group.EMERGENCY; private val I = Group.INJURY; private val L = Group.ILLNESS; private val T = Group.TRAINING

    val topics: List<Topic> = listOf(
        // EMERGENCY
        t("cpr", "Not breathing / unconscious (CPR)", E, "cpr, unconscious, not breathing, collapse, cardiac arrest, no pulse, fainted not waking",
            "If someone is unresponsive and not breathing normally, call 112 and start chest compressions immediately.",
            listOf("Check for danger, then tap the shoulders and shout. If no response and no normal breathing, call 112 (put the phone on speaker).",
                "Kneel beside them. Place the heel of one hand in the centre of the chest, the other hand on top.",
                "Push hard and fast: about 5–6 cm deep, 100–120 times a minute (to the beat of \"Stayin' Alive\"). Let the chest rise fully between pushes.",
                "If trained, give 2 rescue breaths after every 30 compressions; if not, keep doing compressions only.",
                "Use an AED (defibrillator) as soon as one arrives and follow its voice prompts.",
                "Don't stop until help takes over, they start breathing normally, or you're physically unable to continue."),
            listOf("Don't waste time checking for a pulse if you're not trained.", "Don't give food or water."),
            listOf("Always: this is an emergency. Call 112 / 108 first.")),
        t("choking", "Choking", E, "choking, food stuck, can't breathe, cannot breathe, unable to breathe, throat blocked, heimlich, trouble breathing, difficulty breathing, hard to breathe, saans nahi, saans nahin",
            "If they can cough strongly, let them cough. If they can't speak, breathe or cough, act fast.",
            listOf("Ask \"Are you choking?\" If they can cough, encourage coughing.",
                "If not: lean them forward and give up to 5 firm back blows between the shoulder blades with the heel of your hand.",
                "Then up to 5 abdominal thrusts: stand behind, fist just above the navel, other hand over it, pull sharply in and up.",
                "Alternate 5 back blows and 5 thrusts. Call 112 if it doesn't clear.",
                "If they become unresponsive, start CPR.",
                "Infants under 1 year: 5 back blows face-down along your forearm, then 5 chest thrusts with two fingers. No abdominal thrusts."),
            listOf("Don't put fingers blindly into the mouth.", "Don't give water while they're choking."),
            listOf("Anyone who needed abdominal thrusts should be checked by a doctor afterwards.")),
        t("heart", "Chest pain / possible heart attack", E, "chest pain, chest pains, pain in my chest, pain in the chest, pain in chest, chest hurts, chest is hurting, chest hurting, heart attack, chest pressure, pressure in my chest, chest tightness, chest feels tight, chest is tight, tight chest, tightness in my chest, tightness in chest, heaviness in my chest, left arm pain, pain in my left arm, jaw pain, cold sweat, breathless, heart pain, seene me dard, seene mein dard, chhati me dard, chhati mein dard, chati me dard, chhati ma dukhavo, सीने में दर्द, छाती में दर्द, छातीत दुखत, છાતીમાં દુખાવો",
            "Chest pressure or pain that spreads to the arm, jaw or back, with sweating, nausea or breathlessness, can be a heart attack.",
            listOf("Call 112 / 108 immediately.", "Sit them down, resting, in the position they find easiest (often half-sitting).",
                "If they're not allergic and a doctor hasn't told them otherwise, give one 300 mg aspirin to chew slowly.",
                "If they have prescribed heart medicine (like a GTN spray), help them use it.", "Stay with them; be ready to start CPR."),
            listOf("Don't let them walk around or drive themselves.", "Don't wait to see if it passes."),
            listOf("Always: chest pain lasting more than a few minutes needs emergency care.")),
        t("selfharm", "Thoughts of suicide or self-harm", E, "suicide, suicidal, kill myself, killing myself, end my life, ending my life, want to die, wish i was dead, better off dead, self harm, self-harm, harm myself, cut myself on purpose, don't want to live, no reason to live, marna chahta, marna chahti, jeena nahi chahta, jeena nahi chahti, आत्महत्या, मरना चाहता, मरना चाहती, આત્મહત્યા",
            "You don't have to handle this alone. Talking to someone now can help, and these feelings can pass with support.",
            listOf("Call Tele-MANAS on 14416 (free, day and night, in many Indian languages). If you might act on these thoughts now, call 112.",
                "Tell someone you trust and ask them to stay with you, or go where other people are.",
                "Move away from anything you could use to hurt yourself.",
                "If it's someone else: listen calmly, take it seriously, stay with them and make the call together."),
            listOf("Don't stay alone with these thoughts.", "Avoid alcohol and drugs; they make it harder to stay safe."),
            listOf("Always: a doctor or counsellor can help, even if the thoughts come and go.")),
        t("stroke", "Stroke (BE FAST)", E, "stroke, face drooping, slurred speech, arm weakness, paralysis, sudden confusion, sudden vision loss",
            "Every minute matters. Check BE FAST: Balance, Eyes, Face drooping, Arm weakness, Speech slurred, Time to call 112.",
            listOf("Call 112 / 108 now and note the time the symptoms started.", "Keep them safe and lying with the head slightly raised.",
                "If they're drowsy but breathing, turn them on their side (recovery position)."),
            listOf("Don't give food, water or medicines (swallowing may be affected).", "Don't wait for symptoms to improve."),
            listOf("Always: treatment works best within the first few hours.")),
        t("bleeding", "Severe bleeding", E, "severe bleeding, deep cut, blood spurting, wound bleeding heavily",
            "Firm, direct pressure stops most bleeding.",
            listOf("Call 112 for heavy bleeding.", "Press firmly on the wound with a clean cloth or pad. Keep pressing for at least 10 minutes.",
                "If blood soaks through, add more cloth on top; don't remove the first layer.", "Raise the injured part above heart level if possible.",
                "Keep them lying down and warm if they look pale or faint."),
            listOf("Don't remove an object stuck in a wound: press around it.", "Don't keep lifting the cloth to check."),
            listOf("Bleeding that won't stop after 10 minutes of pressure.", "Deep, gaping wounds or wounds from dirty or rusty objects (tetanus shot).")),
        t("anaphylaxis", "Severe allergic reaction", E, "anaphylaxis, swelling face, swollen lips, throat swelling, allergy breathing, hives all over, bee sting allergy",
            "Swelling of the face or throat, wheezing or faintness after food, a sting or a medicine is an emergency.",
            listOf("Call 112.", "If they carry an adrenaline auto-injector, help them use it in the outer thigh.",
                "Let them sit up if breathing is hard; lie them flat with legs raised if they feel faint.",
                "A second auto-injector can be used after 5 minutes if there's no improvement."),
            listOf("Don't make them stand or walk.", "Don't rely on antihistamine tablets alone for a severe reaction."),
            listOf("Always: even if they improve, they need hospital checks.")),
        t("seizure", "Seizure / fits", E, "seizure, fits, convulsion, epilepsy, shaking unconscious",
            "Protect them from injury and time the seizure.",
            listOf("Move hard or sharp objects away; cushion the head.", "Time it.", "When the shaking stops, turn them onto their side and check breathing.",
                "Stay with them until they're fully awake."),
            listOf("Don't hold them down.", "Don't put anything in the mouth (not a spoon, not your fingers).", "Don't give water until fully alert."),
            listOf("Call 112 if it lasts more than 5 minutes, repeats, it's their first seizure, they're injured, pregnant or don't wake up.")),
        t("heatstroke", "Heatstroke", E, "heatstroke, heat stroke, very high temperature, hot dry skin, confused in heat, collapse in sun",
            "Very hot skin, confusion or collapse after heat exposure is life-threatening.",
            listOf("Call 112.", "Move them to shade or a cool room.", "Cool fast: wet the skin with cool water and fan them; put cold packs in the armpits, neck and groin.",
                "If fully awake, give sips of cool water or ORS."),
            listOf("Don't give fluids to someone who is confused or drowsy.", "Don't give paracetamol for heatstroke: it doesn't help."),
            listOf("Always: heatstroke needs hospital care.")),
        t("snakebite", "Snake bite", E, "snake bite, snakebite, bitten by snake, cobra, krait, viper",
            "Keep calm and still, and get to a hospital with anti-snake venom quickly.",
            listOf("Call 108 / 112 and go to the nearest hospital.", "Keep the person calm and as still as possible.",
                "Keep the bitten limb still and below heart level; remove rings, watches and tight clothes.",
                "Note the time of the bite and, only if it's safe, a photo of the snake."),
            listOf("Don't cut, suck or wash the bite.", "Don't tie a tight tourniquet.", "Don't use ice, herbs or go to a traditional healer first."),
            listOf("Always: every snake bite needs hospital assessment, even if it doesn't hurt.")),
        t("headinjury", "Head injury", E, "head injury, hit head, concussion, fell on head, knocked out",
            "Most bumps are minor, but watch closely for 24–48 hours.",
            listOf("Rest and apply a cold pack wrapped in cloth for 10–20 minutes.", "Have someone stay with them for the first 24 hours.",
                "Paracetamol can help the headache (follow the label)."),
            listOf("Don't return to sport or the gym the same day.", "Don't drink alcohol."),
            listOf("Call 112 for: knocked out, a seizure, repeated vomiting, worsening headache, confusion, unequal pupils, clear fluid from the nose or ears, weakness.")),
        t("poisoning", "Poisoning / overdose", E, "poisoning, swallowed chemical, overdose, swallowed medicine, kerosene, pesticide",
            "Find out what, how much and when, and get medical help right away.",
            listOf("Call 112 / 108.", "Keep the container or label to show the doctor.", "If they're unconscious but breathing, place them on their side."),
            listOf("Don't make them vomit.", "Don't give milk, salt water or anything else unless told to by a doctor."),
            listOf("Always: any suspected poisoning needs medical help.")),

        // INJURIES
        t("cuts", "Cuts & scrapes", I, "cut, scrape, graze, wound, small cut, bleeding finger",
            "Clean, cover and watch for infection.",
            listOf("Press with a clean cloth until bleeding stops.", "Rinse under clean running water for a few minutes.",
                "Apply an antiseptic cream if you have one and cover with a clean dressing.", "Change the dressing daily or when wet."),
            listOf("Don't put turmeric paste, coffee powder or toothpaste on open wounds.", "Don't use cotton wool directly on the wound."),
            listOf("A deep or gaping cut, or one on the face or a joint.", "Signs of infection: spreading redness, pus, fever.", "Dirty or rusty object and no tetanus shot in 5 years.")),
        t("burns", "Minor burns", I, "burn, scald, hot water, hot oil, steam burn, kitchen burn",
            "Cool the burn under running water for 20 minutes.",
            listOf("Cool under cool (not ice-cold) running water for 20 minutes.", "Remove rings or tight items near the burn before swelling starts.",
                "Cover loosely with cling film or a clean non-fluffy cloth.", "Paracetamol can help with pain."),
            listOf("Don't apply ice, butter, toothpaste, oil or ink.", "Don't burst blisters."),
            listOf("Burns larger than your palm, deep, white or charred, or on the face, hands, feet, genitals or joints.", "Electrical or chemical burns: call 112.")),
        t("sprain", "Sprain or strain (ankle, wrist)", I, "sprain, twisted ankle, strain, swollen ankle, wrist sprain, pulled muscle",
            "For the first 2–3 days: protect, rest, ice, compress and elevate.",
            listOf("Rest the joint and avoid putting full weight on it.", "Ice (wrapped in cloth) for 15–20 minutes every 2–3 hours on day 1–2.",
                "Use an elastic bandage that's snug but not tight.", "Keep it raised above heart level when sitting.",
                "Start gentle movement as pain allows after 48 hours."),
            listOf("Don't apply heat, massage hard or drink alcohol in the first 48 hours.", "Don't train through sharp pain."),
            listOf("You can't put weight on it or take 4 steps.", "It looks deformed, numb or very swollen.", "No improvement after a week.")),
        t("fracture", "Possible broken bone", I, "fracture, broken bone, bone deformed, can't move arm, fall injury",
            "Keep it still and get it checked.",
            listOf("Keep the injured part still in the position you found it.", "Support it with a sling, pillow or rolled cloth.",
                "Apply a wrapped cold pack.", "Go to a hospital; call 112 for a leg, hip, neck or back injury."),
            listOf("Don't try to straighten it.", "Don't move someone with a suspected neck or back injury."),
            listOf("Always: suspected fractures need an X-ray.")),
        t("nosebleed", "Nosebleed", I, "nosebleed, nose bleeding, blood from nose",
            "Lean forward and pinch the soft part of the nose.",
            listOf("Sit up and lean forward.", "Pinch the soft part of the nose firmly for 10–15 minutes without letting go.",
                "Breathe through the mouth and spit out blood.", "Afterwards avoid blowing the nose or heavy lifting for a day."),
            listOf("Don't tilt the head back.", "Don't lie down."),
            listOf("Bleeding longer than 20 minutes, after a head injury, or you're on blood thinners.", "Frequent nosebleeds.")),
        t("bites", "Insect bites & stings", I, "insect bite, bee sting, wasp, mosquito bite, ant bite, itching bite",
            "Most cause local swelling and itch that settle in a few days.",
            listOf("Scrape out a bee sting sideways with a card.", "Wash with soap and water.", "Apply a cold pack for 10 minutes.",
                "Calamine lotion or an antihistamine tablet (follow the label) can ease itching."),
            listOf("Don't scratch.", "Don't squeeze the sting."),
            listOf("Swelling of the face or throat or trouble breathing: call 112.", "Spreading redness, pus or fever.")),
        t("dogbite", "Dog, cat or monkey bite", I, "dog bite, cat bite, monkey bite, animal bite, scratch rabies, rabies",
            "Rabies is fatal but preventable: every bite or scratch that breaks the skin needs a doctor today.",
            listOf("Wash the wound with soap and running water for 15 minutes.", "Apply an antiseptic such as povidone-iodine.",
                "Go to a hospital or clinic the same day for rabies vaccine (and immunoglobulin if needed) and tetanus."),
            listOf("Don't apply chilli, turmeric, oil or herbs.", "Don't stitch or tightly cover the wound yourself.", "Don't wait to see if the animal gets sick."),
            listOf("Always: any bite or scratch that breaks the skin.")),
        t("sunburn", "Sunburn", I, "sunburn, sun burn, red skin sun, tanning burn",
            "Cool, moisturise and stay out of the sun.",
            listOf("Cool showers or damp cloths.", "Apply aloe vera gel or a gentle moisturiser.", "Drink extra water.", "Paracetamol can help with pain."),
            listOf("Don't pop blisters.", "Don't go back into strong sun until healed."),
            listOf("Large blisters, fever, chills or feeling faint.")),
        t("eye", "Something in the eye", I, "eye, dust in eye, eye irritation, chemical in eye, red eye",
            "Rinse gently with clean water.",
            listOf("Wash your hands.", "Blink and rinse the eye with clean water for several minutes.", "For chemicals, rinse for 20 minutes and go to hospital."),
            listOf("Don't rub the eye.", "Don't try to remove anything stuck on the eye itself."),
            listOf("Pain, blurred vision or redness that doesn't settle, an object stuck in the eye, or any chemical splash.")),

        // ILLNESS
        t("cold", "Common cold", L, "cold, runny nose, sneezing, blocked nose, stuffy nose, zukam",
            "A viral infection that usually clears in 7–10 days. Antibiotics don't help.",
            listOf("Rest and drink plenty of warm fluids.", "Steam inhalation and saline nose drops ease a blocked nose.",
                "Gargle with warm salt water for a sore throat.", "Paracetamol helps aches or fever (follow the label).",
                "Training: light activity is fine if symptoms are above the neck only; skip hard sessions."),
            listOf("Don't take antibiotics unless a doctor prescribes them.", "Don't train hard with fever or chest symptoms."),
            listOf("Symptoms lasting over 10 days or getting worse.", "High fever, breathlessness or chest pain.", "Ear pain or facial pain with fever.")),
        t("fever", "Fever & flu", L, "fever, flu, body ache, high temperature, chills, viral fever, bukhar",
            "Most fevers are viral and settle in 2–3 days. In the monsoon, fever with body ache can be dengue or malaria: get tested.",
            listOf("Rest and drink plenty of fluids (water, ORS, soups, coconut water).", "Paracetamol for fever or aches, at the dose on the label.",
                "Sponge with lukewarm water if you're very hot.", "Check the temperature every few hours and note it.",
                "No workouts until 24 hours after the fever has gone."),
            listOf("Don't take ibuprofen or aspirin if dengue is possible (it can cause bleeding).", "Don't take leftover antibiotics.", "Don't exercise with a fever."),
            listOf("Fever above 39.4 °C (103 °F) or lasting more than 3 days.", "Severe headache, stiff neck, rash, bleeding gums, severe stomach pain or vomiting.",
                "Breathlessness, confusion or drowsiness.")),
        t("throat", "Sore throat", L, "sore throat, throat pain, throat infection, pain swallowing, tonsils",
            "Usually viral and better in about a week.",
            listOf("Gargle with warm salt water several times a day.", "Warm drinks with honey and ginger (honey not for babies under 1 year).",
                "Throat lozenges and paracetamol can help."),
            listOf("Don't smoke.", "Don't take antibiotics without a prescription."),
            listOf("Trouble swallowing saliva or breathing.", "High fever, white patches on the tonsils or swollen neck glands.", "Lasting more than a week.")),
        t("cough", "Cough", L, "cough, dry cough, wet cough, khansi, chest congestion",
            "Most coughs after a cold settle within 3 weeks.",
            listOf("Warm fluids, honey with warm water, and steam.", "Sleep with the head slightly raised.", "Avoid smoke and dust."),
            listOf("Don't combine several cough syrups.", "Don't give cough syrups to young children without a doctor's advice."),
            listOf("Cough lasting more than 3 weeks (get checked for TB).", "Coughing blood, breathlessness, chest pain or high fever.", "Weight loss or night sweats.")),
        t("headache", "Headache", L, "headache, head pain, migraine, sar dard, tension headache",
            "Most are tension headaches from stress, poor sleep, dehydration or skipped meals.",
            listOf("Drink water and eat something.", "Rest in a quiet, dark room.", "Paracetamol (follow the label).", "Gently stretch the neck and shoulders."),
            listOf("Don't take painkillers more than 2–3 days a week regularly (it can cause rebound headaches)."),
            listOf("Sudden, severe \"worst ever\" headache: call 112.", "Headache with fever and stiff neck, confusion, weakness or vision changes.",
                "After a head injury, or new headaches over age 50.")),
        t("acidity", "Acidity & heartburn", L, "acidity, heartburn, gas, acid reflux, indigestion, burning chest after food, bloating",
            "A burning feeling after meals, often from spicy, oily or late meals.",
            listOf("Eat smaller meals and don't lie down for 2–3 hours after eating.", "Cut down on tea, coffee, fried and very spicy food.",
                "An antacid (follow the label) can give quick relief.", "Raise the head of the bed if it's worse at night."),
            listOf("Don't train hard straight after a large meal."),
            listOf("Chest pain with sweating or breathlessness: treat as a heart problem, call 112.", "Trouble swallowing, vomiting blood, black stools, or weight loss.",
                "Needing antacids most days for over 2 weeks.")),
        t("diarrhoea", "Loose motions & dehydration", L, "diarrhoea, diarrhea, loose motion, loose stools, dehydration, stomach upset, food poisoning, vomiting",
            "The main danger is dehydration. Oral rehydration solution (ORS) is the treatment.",
            listOf("Drink ORS after every loose stool: small sips often if you feel sick.",
                "No ORS packet? Mix 6 level teaspoons of sugar and ½ level teaspoon of salt in 1 litre of clean water.",
                "Keep eating light food: rice, khichdi, curd, banana, toast.", "Wash hands with soap, especially before eating.",
                "Rest from training until you've kept food down and feel normal for 24 hours."),
            listOf("Don't take anti-diarrhoea tablets if there's blood in the stool or a high fever.", "Avoid sugary drinks, alcohol and very oily food."),
            listOf("Signs of dehydration: very little urine, dizziness, dry mouth, sunken eyes.", "Blood in the stool, high fever or severe stomach pain.",
                "Can't keep fluids down, or lasting more than 2 days (1 day for children and older adults).")),
        t("constipation", "Constipation", L, "constipation, hard stools, can't pass stool, kabz",
            "Usually improves with fibre, fluids and movement.",
            listOf("Drink more water.", "Add fibre: fruit, vegetables, whole grains, dals, isabgol (psyllium) with plenty of water.",
                "Walk daily.", "Don't ignore the urge to go."),
            listOf("Don't use stimulant laxatives for more than a few days without advice."),
            listOf("Severe stomach pain, vomiting or a swollen belly.", "Blood in the stool, or weight loss.", "A change in habit lasting over 3 weeks.")),
        t("allergy", "Allergies & hay fever", L, "allergy, sneezing allergy, itchy eyes, dust allergy, hives, rash itch",
            "Sneezing, itchy eyes or an itchy rash from dust, pollen or a food.",
            listOf("Avoid the trigger if you know it.", "Rinse the nose with saline and wash your face after being outdoors.",
                "A non-drowsy antihistamine (follow the label) can help."),
            listOf("Don't drive after a drowsy antihistamine."),
            listOf("Swelling of the lips, face or throat, or trouble breathing: call 112.", "Wheezing or symptoms that stop you sleeping.")),
        t("ulcer", "Mouth ulcers", L, "mouth ulcer, mouth sore, canker sore, chhale",
            "Most heal in 1–2 weeks.",
            listOf("Rinse with warm salt water.", "Avoid very spicy, sour or hot food.", "An ulcer gel from the pharmacy can numb the pain."),
            listOf("Don't keep touching it with the tongue or fingers."),
            listOf("An ulcer lasting more than 3 weeks, or frequent ulcers.", "Ulcers with fever or difficulty eating.")),
        t("period", "Period cramps", L, "period pain, menstrual cramps, periods, dysmenorrhea",
            "Cramping in the lower belly is common in the first days of a period.",
            listOf("A hot water bag on the lower belly.", "Gentle exercise, walking or yoga often helps.",
                "Paracetamol or a period-pain tablet from the pharmacy (follow the label).", "Stay hydrated."),
            listOf("Don't push through very heavy lifting if you feel faint."),
            listOf("Pain that stops daily activities, very heavy bleeding, or bleeding between periods.", "Severe pain with fever or a possible pregnancy.")),
        t("faint", "Fainting & dizziness", L, "faint, fainting, dizzy, light headed, blackout, low bp, giddiness",
            "Often from standing up fast, heat, skipped meals, dehydration or low blood sugar.",
            listOf("Lie down and raise the legs, or sit with the head between the knees.", "Loosen tight clothes and get fresh air.",
                "When better, drink water and eat something sweet then a proper meal."),
            listOf("Don't stand up quickly.", "Don't drive until fully recovered."),
            listOf("Fainting during exercise, with chest pain, palpitations or breathlessness.", "Not waking within a minute: call 112.", "Repeated fainting.")),
        t("stress", "Stress, anxiety & low mood", L, "stress, anxiety, panic attack, low mood, depression, can't sleep, overthinking",
            "Mental health is part of fitness. Support is free and confidential: Tele-MANAS 14416.",
            listOf("Slow breathing: in for 4 seconds, out for 6, for 2–3 minutes.", "Move daily: even a 10-minute walk helps mood.",
                "Keep regular sleep and meal times.", "Talk to someone you trust."),
            listOf("Don't rely on alcohol or sleeping pills to cope."),
            listOf("Low mood most days for 2 weeks or more.", "Thoughts of self-harm: call 14416 or 112 now, or go to the nearest hospital.")),

        // TRAINING
        t("doms", "Muscle soreness after workout", T, "doms, sore muscles, muscle soreness, body pain after gym, stiffness",
            "Delayed soreness peaks 24–72 hours after a new or hard workout. It's normal.",
            listOf("Keep moving: walking or light cycling helps.", "Gentle stretching and foam rolling.", "Eat enough protein and sleep well.",
                "Train other muscle groups while the sore ones recover."),
            listOf("Don't push heavy lifts on very sore muscles."),
            listOf("Very dark (cola-coloured) urine, severe swelling or pain much worse than expected: see a doctor the same day (possible rhabdomyolysis).")),
        t("cramp", "Muscle cramps", T, "cramp, muscle cramp, calf cramp, leg cramp, spasm",
            "A sudden, painful tightening, often in the calf.",
            listOf("Gently stretch the muscle (for a calf cramp, pull the toes towards you).", "Massage the muscle.",
                "Drink water or ORS, especially after sweating a lot."),
            listOf("Don't keep exercising hard through repeated cramps."),
            listOf("Frequent cramps without a clear cause, or with swelling, redness or weakness.")),
        t("backstrain", "Lower back strain", T, "back pain, lower back, back hurts, back injury, lower back pain, back strain, lifted wrong, kamar dard",
            "Most back strains improve within a few weeks. Gentle movement is better than bed rest.",
            listOf("Stay gently active: short walks.", "Heat packs and paracetamol can ease pain.", "Return to lifting gradually with lighter weights and good form."),
            listOf("Don't stay in bed for days.", "Don't deadlift or squat heavy until pain-free."),
            listOf("Numbness around the groin, or problems controlling bladder or bowel: emergency, call 112.",
                "Leg weakness or numbness, fever, or pain after a fall.", "Pain not improving after 4–6 weeks.")),
        t("blister", "Blisters & calluses", T, "blister, callus, hand blister, foot blister, ripped callus",
            "From friction on the hands (bars) or feet (running).",
            listOf("Leave small blisters intact and cover with a plaster.", "For a torn blister, wash, apply antiseptic and cover.",
                "Use chalk, gloves or well-fitting shoes; file thick calluses gently."),
            listOf("Don't peel the skin off."),
            listOf("Redness, warmth, pus or fever (infection). People with diabetes should get foot blisters checked.")),
        t("heatexhaustion", "Heat exhaustion during exercise", T, "heat exhaustion, overheating, sweating heavily, exhausted heat, dehydrated workout",
            "Heavy sweating, weakness, headache or nausea in the heat. Act before it becomes heatstroke.",
            listOf("Stop exercising and move to a cool place.", "Lie down with legs raised.", "Sip water or ORS.", "Cool the skin with wet cloths and a fan."),
            listOf("Don't continue training that day."),
            listOf("No improvement within 30 minutes, confusion, or hot dry skin: call 112 (heatstroke).")),
    )

    /** Topics matching a search, emergencies first; all topics when the query is blank. */
    fun search(query: String): List<Topic> {
        val words = query.lowercase().split(' ', ',').map { it.trim() }.filter { it.length >= 2 }
        if (words.isEmpty()) return topics
        return topics.map { t ->
            val hay = (t.title.lowercase() + " " + t.keywords.joinToString(" "))
            t to words.count { w -> w in hay }
        }.filter { it.second > 0 }.sortedWith(compareByDescending<Pair<Topic, Int>> { it.second }.thenBy { if (it.first.emergency) 0 else 1 }).map { it.first }
    }

    fun byId(id: String) = topics.firstOrNull { it.id == id }

    /** The guide a free-text health question is about (a whole keyword phrase must appear), emergencies first. */
    fun match(question: String): Topic? {
        val q = plain(question)
        return topics.map { t -> t to t.keywords.map(::plain).filter { k -> k in q || (k.trim().length >= 5 && k.trim() in q) }.sumOf { it.length } }
            .filter { it.second > 0 }
            .maxWithOrNull(compareBy<Pair<Topic, Int>> { if (it.first.emergency) 1 else 0 }.thenBy { it.second })?.first
    }

    /** Lower case, letters and digits of any script, "can't" as "cant", framed by spaces so whole words can be found. */
    private fun plain(s: String) = " " + s.lowercase().replace(Regex("['’]"), "").replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim() + " "

    /**
     * [answer] with the emergency numbers in front when the question is about an emergency and the answer forgot them.
     * The AI is told to do this itself; this makes sure of it.
     */
    fun withEmergencyNumbers(topic: Topic?, answer: String): String {
        if (topic == null || !topic.emergency) return answer
        val mental = topic.id == "selfharm"
        if (if (mental) "14416" in answer else Regex("\\b(112|108)\\b").containsMatchIn(answer)) return answer
        return (if (mental) "Please call Tele-MANAS on 14416 now (free, day and night), or 112 if you are in danger." else "⚠ This can be an emergency. Call 112 or 108 now.") + "\n\n" + answer
    }

    /** Plain-text version of a guide for the offline coach. */
    fun format(t: Topic): String = buildString {
        if (t.emergency && t.id != "selfharm") appendLine("⚠ This can be an emergency. Call 112 or 108 now if it's serious.\n")
        appendLine("${t.title}: ${t.summary}\n")
        appendLine("What to do:")
        t.steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
        if (t.avoid.isNotEmpty()) { appendLine("\nAvoid:"); t.avoid.forEach { appendLine("• $it") } }
        appendLine("\nSee a doctor if:"); t.doctor.forEach { appendLine("• $it") }
        append("\nGeneral first-aid information, not a diagnosis.")
    }
}
