# Forget Less (`com.forgetless.ai`)

**An AI-assisted habit, routine, and contextual reminder application — documented from its initial single-file HTML prototype to a native Kotlin & Jetpack Compose Android application.**

> **Portfolio Note:** This repository archives the authentic, unmodified development progression of **Forget Less** across 9 preserved build milestones (4 web/PWA prototypes and 5 native Android iterations). No application code was altered during portfolio packaging.

---

## 1. Project Introduction
**Forget Less** is a personal productivity and routine-management Android application (and early PWA prototype series) that predicts what you are likely to forget based on your habits, destination, time, weather, and past history — and reminds you before you leave.

## 2. Problem Statement
Standard to-do lists and static alarm apps treat every reminder identically, ignoring real-world context such as:
- Recurring weekday habit schedules and multi-slot daily reminder windows.
- Environmental and travel conditions (local weather changes, saved destination routes, and physical geofences).
- Historical forgetting patterns across occurrences (where missing 17 out of 20 scheduled occurrences indicates a critical forgetting risk).

## 3. Our Solution
Forget Less combines structured weekday habit scheduling with an occurrence-based **Risk Engine** (`RiskEngine` and `OccurrenceRiskEngine`), **context-aware triggers** (geofencing, location tracking, Open-Meteo weather, and Google Routes), **silent-mode-bypassing alarms** (`STREAM_ALARM`), **offline voice commands/TTS**, and **gamified XP/levels/leagues** inside a local-first Room architecture with optional Firebase cross-device sync.

## 4. Objectives
- Validate core forgetting-risk scoring and reminder workflows rapidly through browser and PWA prototypes (`ForgetLess_v1` through `ForgetLess_AI_v5`).
- Build a native Android application (`com.forgetless.ai`) in Kotlin and Jetpack Compose that works out of the box in offline/local mode without requiring paid API keys.
- Preserve every development milestone transparently in a clean, recruiter- and developer-ready GitHub repository.

## 5. Features Actually Implemented (Verified in Source Code)

### Native Android Application (`source-code/` — `ForgetLessAI_FINAL`)
| Feature | Implementation Status | Technical Details |
| :--- | :--- | :--- |
| **First-Run Onboarding & Profile** | ✅ Implemented | `OnboardingScreen.kt` + DataStore persistence (name, age, purpose, role, wake/sleep time) |
| **Habit CRUD & Weekday Schedules** | ✅ Implemented | `HabitsScreen.kt`, `HabitsViewModel.kt`, Room `ForgetLessDatabase` (Migration 1 → 2) with weekday masks and 1–2 reminder slots/day |
| **Duplicate-Safe Daily Responses** | ✅ Implemented | Daily response slot limits prevent repeated button taps from inflating lifetime counters; 2nd reminder acts as a correction window |
| **Occurrence-Based Risk Engine** | ✅ Implemented | `OccurrenceRiskEngine.kt` & `RiskEngine.kt` (20-occurrence model classifying 17/20 forgotten as High/Critical) with unit tests |
| **Weather Integration** | ✅ Implemented | `OpenMeteoApi.kt` & `WeatherRepository.kt` — live local weather with offline/stale error states (no API key required) |
| **Location & Geofence Reminders** | ✅ Implemented | `LocationTracker.kt`, `GeofenceHelper.kt`, `GeofenceBroadcastReceiver.kt` — triggers departure/arrival reminders for saved spots |
| **Silent-Mode-Bypassing Alarms & Boot Persistence** | ✅ Implemented | `ReminderScheduler.kt`, `ReminderAlarmReceiver.kt`, `FullScreenAlarmActivity.kt`, `BootRescheduleReceiver.kt` (`STREAM_ALARM`) |
| **Offline Voice Commands & TTS** | ✅ Implemented | `VoiceAssistant.kt` — supports Concise, Friendly, and Coach voice reminder styles |
| **Gamification & Analytics** | ✅ Implemented | `Gamification.kt`, `StatsScreen.kt`, `LeaderboardScreen.kt` — XP, levels, personal leagues, and daily memory score |
| **CSV Export & Data Wipe** | ✅ Implemented | `CsvExporter.kt` (scoped storage `FileProvider` share sheet) & `DataManagementRepository.kt` ("Delete all my data") |
| **Cloud Sync & Social Login** | ⚙️ Wired (Requires User Keys) | `FirestoreSyncService.kt`, `GoogleAuthHelper.kt`, `FacebookAuthHelper.kt`, `firestore.rules` — activates when user supplies `google-services.json` & Meta App credentials |
| **Google Maps Route Screen** | ⚙️ Wired (Requires User Key) | `RouteScreen.kt`, `RouteApi.kt`, `RouteRepository.kt` — activates when `MAPS_API_KEY` is added to `local.properties` |
| **Automated Tests & Cloud CI** | ✅ Implemented | 6 JUnit test suites (`app/src/test`), 1 instrumented smoke test (`MainActivitySmokeTest`), and `.github/workflows/build-apk.yml` |

### Early Web & PWA Prototypes (`releases/prototypes/`)
- **`ForgetLess_v1.zip`:** Browser prototype (`index.html`, 6.5 KB) with local storage habit tracking, memory score, and basic forgetting-risk prediction.
- **`ForgetLess_v2.zip`:** Installable Progressive Web App (`index.html`, `manifest.json`, `sw.js`) adding weak-spot prediction, dashboard metrics, and streaks.
- **`ForgetLess_AI_v4.zip`:** Expanded web prototype (`index.html`, 11.0 KB) adding adaptive risk modeling, leaderboard, dark/light mode, live weather, and geolocation map.
- **`ForgetLess_AI_v5.zip`:** Streamlined web prototype (`index.html`, 8.9 KB) adding Web Speech API voice briefing and Web Bluetooth device selection.

## 6. Technologies & Tools Used
- **Languages:** Kotlin (Android), HTML5 / CSS3 / JavaScript (Early Web & PWA Prototypes)
- **Android UI:** Jetpack Compose, Material 3, Navigation Compose, Material Icons Extended
- **Architecture:** MVVM (`ViewModel` + `Repository` + `Domain` engines + `ServiceLocator`)
- **Local Persistence:** Android Room (`2.6.1`) with KSP, Jetpack DataStore Preferences (`1.1.1`)
- **Location, Maps & Networking:** Google Play Services Location & Maps, Maps Compose, Retrofit (`2.11.0`), Gson, OkHttp, Open-Meteo API
- **Cloud & Auth (Opt-in):** Firebase BOM (`33.4.0` — Auth & Firestore), Google Play Services Auth, Facebook Login SDK (`17.0.2`)
- **Testing & CI/CD:** JUnit 4, Kotlinx Coroutines Test, AndroidX Espresso/Compose UI Test, GitHub Actions (`build-apk.yml` with JDK 17 & Gradle 8.9)

## 7. Application Architecture
```text
com.forgetless.ai
├── data/
│   ├── local/          # Room Database (ForgetLessDatabase), Entities, DAOs, Converters
│   ├── remote/         # OpenMeteoApi, RouteApi, FirestoreSyncService
│   └── repository/     # HabitRepository, SettingsRepository, DataManagementRepository
├── domain/
│   ├── auth/           # GoogleAuthHelper, FacebookAuthHelper
│   ├── export/         # CsvExporter
│   ├── gamification/   # Gamification (XP, levels, leagues)
│   ├── location/       # LocationTracker, GeofenceHelper
│   ├── model/          # DomainModels
│   ├── notification/   # ReminderScheduler
│   ├── occurrence/     # OccurrenceRules
│   ├── risk/           # RiskEngine, OccurrenceRiskEngine
│   ├── schedule/       # HabitSchedule
│   └── voice/          # VoiceAssistant
├── ui/
│   ├── navigation/     # Screen routes
│   ├── screens/        # Onboarding, Home, Habits, Checklist, Risk, Route, LocationWeather, Stats, Leaderboard, Settings
│   ├── theme/          # Color, Type, Theme
│   └── *ViewModel.kt   # HabitsViewModel, RouteViewModel, SettingsViewModel
└── worker/             # ReminderAlarmReceiver, FullScreenAlarmActivity, NotificationActionReceiver, GeofenceBroadcastReceiver, BootRescheduleReceiver
```

## 8. Screenshots
See [`screenshots/`](./screenshots/) for application UI captures. *(Device/emulator screenshots can be added directly into `screenshots/`.)*

## 9. Installation & Local Build Instructions
1. **Prerequisites:** Android Studio (current stable version) with **JDK 17** and **Android SDK (API 35/36)**.
2. **Clone the Repository:**
   ```bash
   git clone https://github.com/FURQAAN26/forget-less.git
   cd forget-less/source-code
   ```
3. **Local Configuration (Optional Integrations):**
   - The app compiles and runs in full local/offline mode without external keys.
   - To enable **Google Maps Routes**, copy `local.properties.example` to `local.properties` and set `MAPS_API_KEY=your_key_here`.
   - To enable **Firebase Auth & Cloud Sync**, add your own `google-services.json` inside `source-code/app/` and publish `firestore.rules` in your Firebase Console.
   - To enable **Facebook Login**, replace `YOUR_FACEBOOK_APP_ID` and `YOUR_FACEBOOK_CLIENT_TOKEN` in `source-code/app/src/main/res/values/strings.xml`.
4. **Build via GitHub Actions (No Computer Needed):**
   - Push to GitHub and open the **Actions** tab → **Build ForgetLess APK** (uses Gradle 8.9 and JDK 17 in the cloud to output `ForgetLessAI-debug-apk`).
5. **Build Locally in Android Studio:**
   - Open `forget-less/source-code` in Android Studio, allow Gradle sync to complete, and run the `app` configuration on an Android 8.0+ (API 26+) device.

## 10. Current Development Status
- **Current Milestone:** Stage 2 Release Candidate (`ForgetLessAI_FINAL`) preserved unmodified in `source-code/`, alongside all 8 prior milestones in `releases/`.
- **Security Verification:** Audited across all 9 archives — zero hardcoded API keys, `google-services.json`, or signing keystores are present in the repository.

## 11. Planned / Future Roadmap *(Not Yet Implemented)*
- [ ] Google Places address autocomplete for saved destinations.
- [ ] Expanded instrumented UI tests across Habits CRUD, Risk, and Settings screens.
- [ ] Signed release `.aab` generation for Google Play Console internal/closed testing.

## 12. Credits & Role Transparency
- **Creator & Product Lead:** Furqaan (`@FURQAAN26`) — conceived the ForgetLess IDT project, directed product iterations across 9 milestones from browser prototype to native Android Stage 2, and tested builds on Android hardware.
- **Development Workflow:** Built iteratively using AI-assisted software engineering tools alongside human product direction, verification, and testing.
