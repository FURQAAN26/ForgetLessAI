# Changelog — Forget Less Development Journey

Chronological history of all 9 preserved milestones in this repository, from initial browser prototype to Stage 2 native Android application.

## Phase 1: Web & PWA Prototypes (`releases/prototypes/`)

### `ForgetLess_v1.zip` — Initial Browser Prototype
- Single-page HTML prototype (`ForgetLess/index.html`, 6,514 bytes) and `README.txt` (703 bytes).
- Implemented browser local-storage habit tracking, time/day/destination/importance attributes, Remembered/Forgotten history, memory score, and basic forgetting-risk prediction.

### `ForgetLess_v2.zip` — Progressive Web App (PWA) Prototype
- Upgraded to an installable PWA shell (`index.html`, `manifest.json`, `sw.js`, `README.txt`).
- Added memory rules, personalized weak-spot prediction, dashboard metrics, and streak tracking.

### `ForgetLess_AI_v4.zip` — AI-Branded Web Iteration
- Expanded single-page prototype (`ForgetLess_AI_v4/index.html`, 11,068 bytes) with adaptive client-side forgetting-risk model, AI guidance, leaderboard, dark/light mode, live weather, and geolocation map.

### `ForgetLess_AI_v5.zip` — Final Web Prototype
- Streamlined web prototype (`ForgetLess_AI_v5/index.html`, 8,903 bytes) adding Web Speech API voice briefing and Web Bluetooth device selection before transitioning to native Kotlin/Compose.

---

## Phase 2: Native Kotlin & Jetpack Compose Android App (`releases/android-builds/`)

### `ForgetLessAI_READY.zip` — Initial Native Android MVVM Build
- Native Android app (`com.forgetless.ai`) built with Kotlin, Jetpack Compose, Room (`HabitEntity`, `HabitEventEntity`, `SavedDestinationEntity`), Open-Meteo weather, Google Routes, Firebase Firestore sync, Google Sign-In, Geofencing, Exact Alarms (`BootRescheduleReceiver`), Offline Voice/TTS, CSV Export, 9 Compose screens, 2 unit tests, 1 instrumented smoke test, and GitHub Actions CI.

### `ForgetLessAI_stage1.zip` — Domain Core & Unit Test Expansion
- Added pure-Kotlin domain layer (`HabitSchedule`, `OccurrenceRules`, `OccurrenceRiskEngine`, `Gamification`, `DomainModels`) and expanded JUnit tests to 5 suites.

### `ForgetLessAI_FINAL_v2 (8).zip` — Intermediate Stage 2 Persistence Build
- Added `HabitOccurrenceEntity` and `HabitOccurrenceDao` to `ForgetLessDatabase` and expanded repository/settings logic.

### `ForgetLessAI_COMPLETE.zip` — Consolidated Stage 1 + Occurrence Build
- Consolidated occurrence tracking with expanded `HomeScreen`, `HabitsScreen`, `LeaderboardScreen`, and `OccurrenceRiskEngine`.

### `ForgetLessAI_FINAL.zip` — Stage 2 Release Candidate (`source-code/`)
- Added persistent first-run onboarding (`OnboardingScreen`) via DataStore.
- Added weekday schedule masks, 1–2 daily reminder slots, duplicate-safe daily response caps, and Room migration 1 → 2.
- Wired the occurrence-based 20-item risk engine into active UI screens and added XP/levels/personal leagues, voice reminder styles (Concise/Friendly/Coach), Facebook Login scaffolding, `local.properties.example`, `CHANGELOG_STAGE2.md`, and a 6th unit test suite (`Stage2ScheduleTest`).
