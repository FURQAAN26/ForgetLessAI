# ForgetLess AI - Stage 2

This build extends the working Stage 1 project instead of replacing it.

## Implemented
- First-run onboarding: name, age, purpose, role, wake/sleep time.
- Profile persistence with DataStore.
- Weekday-based habit schedules.
- One or two reminder slots per scheduled day.
- Today's habit list hides resolved items while preserving history.
- Daily response limits prevent button-spamming from inflating counters.
- Second reminder can act as a correction/second response slot.
- Risk engine now uses the occurrence-based 20-item model and correctly treats 17/20 forgotten as high/critical rather than low.
- Risk history collapses two reminder responses on one day into one forgetting occurrence.
- XP, levels and personal leagues dashboard.
- Futuristic dark-first visual theme and emoji/micro-celebration touches.
- Voice reminder style choices: Concise, Friendly, Coach.
- Voice reminders are read aloud when enabled.
- Google login remains available through Firebase Authentication.
- Facebook Login scaffolding added; it activates only after a real Facebook App ID/client token and Firebase Facebook provider are configured.
- Reminder scheduling respects selected weekdays and survives reboot through the existing boot receiver.
- Room database migration 1 -> 2 preserves existing habit data while adding schedule fields.

## Verification
- Pure Kotlin domain sources compile successfully with Kotlin compiler available in the build environment.
- The full Android/Gradle build was not executable in this environment because no Gradle wrapper or Gradle installation is included in the uploaded project/container. Android Studio should perform the final Gradle sync/build on the Windows machine.

## Required external setup
- Firebase `google-services.json` for package `com.forgetless.ai` for Google/Firebase login and sync.
- Firebase Authentication: enable Google and Facebook providers.
- Facebook/Meta App ID and Client Token for Facebook Login.
- Optional Google Maps API key in `local.properties`.
