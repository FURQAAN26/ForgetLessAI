# ForgetLess AI - first run

1. Install the current stable Android Studio.
2. Open the `ForgetLessAI` folder (the folder containing `settings.gradle.kts`).
3. Let Android Studio sync and download Gradle/dependencies. Do not add Firebase or Maps yet.
4. Run the `app` debug configuration on a physical Android phone.
5. Grant notification permission first. Grant location/microphone only when you use those features.
6. If you see a Gradle/Kotlin compiler error, copy the first error block from the Build window before changing anything.

Optional integrations:
- Firebase/Google Sign-In: add your own `app/google-services.json`.
- Google Maps/Routes: add `MAPS_API_KEY=...` to `local.properties`.

The project intentionally works in local-only mode without either integration.

## Stage 1 (domain core) - added
New pure-Kotlin rules under `app/src/main/java/com/forgetless/ai/domain/`:
`model/`, `schedule/HabitSchedule.kt`, `occurrence/OccurrenceRules.kt`, `risk/OccurrenceRiskEngine.kt`,
`gamification/Gamification.kt`, with tests in `app/src/test/java/com/forgetless/ai/domain/`.
These are NOT wired into the app screens yet; the old RiskEngine is still what the UI calls.
