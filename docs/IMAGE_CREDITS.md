# Image credits

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

The app's hero photos live in `app/src/main/res/drawable-nodpi/hero_*.webp`. There are 10 of them:

auth_welcome, coach_ai, fasting_habits, fuel_nutrition, health_wellness, home_today, onboarding_setup, profile_identity, progress_transform, train_workout.

- **Source:** generated with an AI image tool by the app owner. Added on 8 Dec 2026 in commit 482e8c9. The exact tool wasn't recorded.
- **No stock photos:** the app contains no stock or third-party photos. Photos tried on 16 Dec 2026 were removed before release.
- **Checked on 16 Dec 2026:** none of the images shows a visible brand logo, trademark, text or a recognisable public figure.

Light mode uses a light twin of each photo, `hero_light_*.webp` (added on 30 Dec 2026):

- **Cut from the dark photo above, on a light background:** auth_welcome, fasting_habits, fuel_nutrition, health_wellness, onboarding_setup, progress_transform, train_workout. No new source or licence applies.
- **Drawn in code as 3D scenes for this app (three.js, no outside models or textures):** coach_ai, home_today, profile_identity.

The share cards use four pictures in the same folder, `share_*.webp`. Each is cut from one of the hero photos above, so no new source or licence applies:

| Picture | Cut from |
| --- | --- |
| `share_athlete_front` | `hero_auth_welcome` |
| `share_athlete_back` | `hero_progress_transform` |
| `share_bowl` | `hero_fuel_nutrition` |
| `share_texture` | `hero_profile_identity` |

Before adding an image, record its source and licence here. For AI images, record the tool, and check that its terms allow commercial use.

## Exercise photos

The exercise pages load photos of real people from [free-exercise-db](https://github.com/yuhonas/free-exercise-db). They are not stored in the app.

- **Stated licence:** The Unlicense (public domain).
- **Doubt:** the maintainer writes that the origin of the images is unknown and use is at your own risk ([issue 2](https://github.com/yuhonas/free-exercise-db/issues/2)). In several photos the shirt shows the name Bodybuilding.com (checked on 26 Dec 2026), so another company may own them.
- **Before release:** get the rights, or replace the photos with a set that is licensed for use in a paid app.
- `ExercisePhotoMatches.kt` lists which of our own exercises use these photos.
