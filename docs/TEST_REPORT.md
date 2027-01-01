# Test Report

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

| What | How | Result |
|---|---|---|
| Unit tests and simulated phone | `./gradlew :app:testDebugUnitTest`, also on GitHub for every pull request | See the latest *Android CI* run |
| Every function, one by one | [FUNCTIONAL_TEST_CATALOG.md](FUNCTIONAL_TEST_CATALOG.md), each result names the build and phone | Open cases are marked PENDING, PARTLY or BLOCKED there |
| Database rules and money | `qa/db/run.sh` | See `qa/README.md` |
| Owner console | `qa/console` scripts | See `qa/README.md` |
| Large text, screen reader names, button size | `AccessibilityTest` | Part of the unit tests |

## Only a person with a phone can check

- Camera, barcode, scale reading and voice input with real objects and noise.
- Reminders on Samsung, Xiaomi and OnePlus or realme phones overnight.
- Health Connect with a real watch.
- Google Play purchases with a license tester.
- TalkBack by ear, and the seven languages read by native speakers.
