# ForgetLess AI (`com.forgetless.ai`)

**An AI-assisted habit, routine, commute, and Focus To-Do productivity Android app built with Kotlin, Jetpack Compose, Room, WorkManager, ML Kit, Open-Meteo, and Google APIs.**

ForgetLess AI predicts what you are likely to forget based on your routines, college timetable, live weather, destination traffic, and past forgetting patterns — and alerts you with silent-mode-bypassing reminders (`STREAM_ALARM`) before you walk out the door.

---

## Step-by-Step Build History (Everything Built Till Now)

1. **Initial Foundation & Web/PWA Prototypes (`be9bf2f`, `b7dbaf0`)**
   - Archived 4 early web/PWA prototypes (`ForgetLess_v1` through `ForgetLess_AI_v5`) validating forgetting-risk scoring and reminder flows, plus the initial native Android Studio project in `forget-less-github-upload/source-code/`.
2. **Phase 1 — Architecture, Geofencing, Alarms & CI (`753af53`)**
   - Wired Room database (`ForgetLessDatabase`), background `WorkManager` / `BroadcastReceiver` pipelines (`ReminderAlarmReceiver`, `FullScreenAlarmActivity`, `GeofenceBroadcastReceiver`, `BootRescheduleReceiver`), Open-Meteo live weather, and GitHub Actions APK CI (`.github/workflows/build-apk.yml`).
3. **Phase 2 — Futuristic Dark Compose UI & Bottom Navigation (`6dd115b`)**
   - Redesigned the UI around a dark futuristic Material 3 theme (`CyanAccent`, `Indigo40`, `Teal40`, `FuturisticCard`, `StatusPill`) with 5-tab navigation (`Home`, `Habits`, `Focus`, `Risk`, and `More`).
4. **Phase 3 — Deadlines, Subtasks, Recurrence & Custom Sounds (`d36a0b2`)**
   - Added one-off deadlines, checklists/subtasks (`SubtaskEntity`), recurrence modes (`NONE`, `DAILY`, `WEEKDAYS`, `MONTHLY`), custom alarm sounds, and one-tap reschedule/snooze actions.
5. **Phase 4 — Dedicated Focus Mode (`6d807ca`)**
   - Added initial deep-work timer, breaks, session history (`FocusSessionEntity`), fullscreen distraction-free surface, and Memory League XP rewards.
6. **Phase 5 — Gamification, Streaks, Achievements & Smarter Risk Engine (`5720832`)**
   - Connected XP levels, Memory Leagues, streaks, achievement badges (`GamificationEvaluator`), and duplicate-safe anti-spam daily alert rules.
7. **Phase 6 — Offline Voice Assistant & Device Calendar Sync (`114d9b6`)**
   - Added voice task creation with clarification and device calendar conflict checking + two-way task sync (`CalendarRepository`).
8. **4-Pillar AI & Smart Commute Upgrade (`89d31b6`)**
   - **Google OAuth + Calendar Auto-Sync:** Credential Manager / Google Sign-In (`calendar.readonly`) + periodic `WorkManager` sync creating deduplicated birthday, meeting, and class reminders.
   - **Smart Multi-Route Traffic & Weather Commute Engine:** Stacked `SavedRoute` Room entities (Route 1, 2, 3), Fused Location + activity recognition learning, pre-departure `WorkManager` check (`CommuteMonitorWorker`) comparing **Google Routes API** (`TRAFFIC_AWARE_OPTIMAL`) vs **Open-Meteo** rain alerts.
   - **College Timetable Analyzer & Gear Checklist:** Image/PDF timetable upload with **ML Kit Text Recognition (OCR)** (`TimetableSlotEntity`), automatic subject-to-gear mapping (e.g. Lab Coat, Observation Book), and one-tap daily overrides (`TimetableDayOverrideEntity`).
   - **Forgetting Pattern Prediction Foundation:** Behavioral logging (`ForgettingLogEntity`) and decoupled `ForgettingPredictor` / `HistoricalRiskPredictor` scoring (`0.0–1.0`) with early escalation when risk >= `0.65`.
9. **Startup Permission Flow & Game-Like Interactive Route Picker (`08cbc70`)**
   - Added automatic startup permission requests (Notifications, Fine/Coarse Location, Calendar, Mic, Activity Recognition) with immediate GPS/weather/calendar refresh on grant (`MainActivity.kt`).
   - Upgraded `RouteScreen` so users can tap Google Maps to drop Destination pins or Via-Road pins, tap colored route polylines to compare live options, and lock a chosen path as their **Standard Route (Route 1)**, with package/SHA-1 header support (`RouteApi.kt`).
10. **Focus To-Do–Inspired Pomodoro Studio (`03ea27c`)**
    - Upgraded Focus Mode into a 3-tab suite (**Pomodoro**, **Tasks**, **Report**): Pomodoro cycle dots + Short/Long break cadence, Auto-start Break / Next Pomodoro, **Strict Mode** (locks Pause & Exit), zero-asset procedural **White Noise Engine** (`AmbientSoundEngine.kt`: Rain, Forest, Cafe, White Noise, Clock Tick) + completion chime, Today/Tomorrow task filtering with `completed/estimated` Pomodoro badges, **Focus Forest** level milestones, 7-day focus bar chart, and category time breakdown.

---

## Verified Test & Build Status
- **Unit Tests:** `71 / 71` passing across `11` suites (`0` failures, `0` skipped) via `:app:testDebugUnitTest`.
- **Android Instrumented Smoke Test:** `MainActivitySmokeTest` compiled via `:app:compileDebugAndroidTestKotlin`.

---

## Folder Structure
- `forget-less-github-upload/source-code/` — Full native Kotlin & Jetpack Compose Android project (`com.forgetless.ai`)
- `forget-less-github-upload/docs/` — Documentation & version comparisons
- `forget-less-github-upload/screenshots/` — App UI screenshots
- `forget-less-github-upload/releases/` — Preserved earlier build & prototype archives

---

## 15-Day Daily Step-by-Step Journal & Product Ideas (Target: 9:00 AM Daily)

> Updated daily step-by-step for 15 days at 9:00 AM IST with build progress and concrete next-step product ideas for ForgetLess AI.

### Day 1 / 15 (2026-12-11) — Full Catch-Up & Focus To-Do Studio Live
- **Step-by-Step Recap:** Consolidated all 10 build milestones from the initial web prototypes (`be9bf2f`) through Phases 1–6, the 4-pillar upgrade (`89d31b6`), the interactive Google Maps route picker (`08cbc70`), and the Focus To-Do Pomodoro Studio (`03ea27c`), with 71/71 unit tests verified.
- **Today's Idea — Pomodoro + Timetable Auto-Planner:** Auto-suggest today's top 3 study Focus tasks inside the **Focus To-Do Tasks** tab directly from the user's parsed **College Timetable** slots (e.g., if `DBMS Lab` is tomorrow morning, auto-queue `"Review DBMS Lab Manual (2 Pomodoros)"` tonight).

### 15-Day Idea Queue (Upcoming Daily Focus Areas)
- **Day 2:** Foreground Notification Timer for Focus To-Do (live ongoing countdown notification while screen is locked or outside the app).
- **Day 3:** Strict Mode App-Switch Warning (detect when user leaves ForgetLess during a Strict Pomodoro and log an optional distraction nudge).
- **Day 4:** Google Maps Route Quick-Pin Templates (Home, College, Gym one-tap presets + local search query helper).
- **Day 5:** Pre-Departure Smart Bundled Brief (single morning card combining Today's Carry Gear + Route 1 Traffic + Rain Chance + First Timetable Class).
- **Day 6:** Focus To-Do Subtasks Inside Active Pomodoro (check off checklist subtasks directly inside the fullscreen Focus surface).
- **Day 7:** Weekly Memory & Focus Digest Card (shareable image/summary card combining Memory Score, Focus Forest level, and total hours).
- **Day 8:** Smart Snooze Learning (adjust default snooze intervals using `ForgettingLogEntity` delay statistics).
- **Day 9:** Home-Screen Glance Widget (show Today's Carry Checklist + Next Class + Start 25m Pomodoro button).
- **Day 10:** Custom Ambient Mixer (layer Rain + Clock Tick together with independent volume sliders in `AmbientSoundEngine`).
- **Day 11:** Timetable PDF Multi-Page Parser & Conflict Detector (highlight overlapping classes and extra classes cleanly).
- **Day 12:** On-Device Risk Explainability Chip (show *why* an item scored >= 0.65, e.g. `"Missed 3 of last 4 rainy Mondays"`).
- **Day 13:** Battery-Friendly Commute Geofence Tuner (adaptive GPS polling radius near departure time only).
- **Day 14:** Export Focus Sessions & Timetable to CSV alongside Habits in `CsvExporter`.
- **Day 15:** Release Candidate Checklist & Play Store / Internal Testing Readiness Audit.
