# ForgetLess AI

A native Android app (Kotlin + Jetpack Compose) that predicts what you're likely to forget
based on your own habits, destination, time, weather, and history — and reminds you before
you leave.

This README assumes you are new to Android Studio. Follow it top to bottom the first time.

---

## 1. What's actually working vs. what needs your setup

| Feature | Status |
|---|---|
| Habit CRUD, persists across restarts (Room) | ✅ Fully working out of the box |
| Event history / memory statistics | ✅ Fully working out of the box |
| Risk engine (transparent scoring model) | ✅ Fully working out of the box, has unit tests |
| Weather (Open-Meteo) | ✅ Fully working out of the box — no key needed |
| Location + geofencing | ✅ Works once you grant permission on your phone |
| Reminders / silent-mode-bypassing alarms | ✅ Works once you grant notification + exact-alarm permission |
| Offline voice commands + TTS | ✅ Works out of the box |
| Cross-device sync (Firebase + real Google Sign-In button) | ✅ Fully wired — needs **your own free Firebase project** to activate — Step 4 below |
| Google Maps route screen (shows live route + distance/time) | ✅ Fully wired — needs **your own free Google Maps API key** to activate — Step 5 below |
| CSV export (real file + share sheet) | ✅ Fully working — no permission needed, uses scoped storage |
| Delete all my data | ✅ Fully working — wipes Room, settings, scheduled reminders, and signs out |

Nothing here fakes data — the weather, location, and stats screens all show real values
or an honest error/empty state.

---

## 2. Install Android Studio

1. Download Android Studio (the current stable version) from developer.android.com/studio.
2. Install it and let it also install the Android SDK when prompted.
3. Open Android Studio → **More Actions → SDK Manager** → under "SDK Platforms" tick
   **Android 15 (API 35)** (or the latest installed SDK compatible with the project) → Apply.

## 3. Open this project

1. Unzip the file you downloaded from this chat.
2. Android Studio → **Open** → select the unzipped `ForgetLessAI` folder (the one containing
   `settings.gradle.kts`).
3. Wait for "Gradle sync" to finish (bottom status bar). The first sync downloads
   dependencies and can take several minutes.

If sync fails immediately, first let Android Studio finish downloading the project Gradle dependencies. Firebase and Maps are optional for the first local run.

## 4. Firebase setup (required for cross-device sync)

1. Go to console.firebase.google.com → **Add project** → name it anything (e.g. "ForgetLess").
2. Once created, click **Add app → Android**.
3. Package name: `com.forgetless.ai` (must match exactly).
4. Download the `google-services.json` file it gives you.
5. Copy that file into `ForgetLessAI/app/google-services.json` (same folder as `build.gradle.kts`
   for the app module).
6. Back in the Firebase console: **Build → Authentication → Get started → Sign-in method →
   enable Google**.
7. **Build → Firestore Database → Create database** → start in test mode, then immediately go
   to the **Rules** tab and paste in the contents of `firestore.rules` (included in this
   project) → **Publish**. That file restricts every user to only their own data instead of
   leaving the database open to anyone with your app's config.
8. Re-sync Gradle in Android Studio (File → Sync Project with Gradle Files).

Without this file, the app still builds and runs — sign-in/sync just won't work, and the
Settings screen will say "Not signed in."

## 5. Google Maps setup (required for route display)

1. Go to console.cloud.google.com → create a project (or reuse the Firebase one — they can
   share a Google Cloud project).
2. **APIs & Services → Library** → enable **Maps SDK for Android** and **Routes API** (the
   current-generation replacement for the older "Directions API" — this project calls the
   Routes API directly).
3. **APIs & Services → Credentials → Create credentials → API key**.
4. Restrict the key to Android apps → add your package name `com.forgetless.ai` and your
   debug SHA-1 (Android Studio: **Gradle panel → app → Tasks → android → signingReport**,
   copy the SHA1 under "debug").
5. Open (or create) `ForgetLessAI/local.properties` and add this line:
   ```
   MAPS_API_KEY=your_key_here
   ```
   `local.properties` is already git-ignored — never commit a real API key.

Until you do this, location, weather, and reminders still work fully; only the visual map/
route screen needs the key.

## 6. Run it on your phone (recommended over the emulator for location/Bluetooth testing)

1. On your phone: **Settings → About phone → tap "Build number" 7 times** to unlock Developer
   Options.
2. **Settings → Developer options → enable USB debugging.**
3. Plug your phone into your computer with a USB cable. Tap "Allow" on the phone's popup.
4. In Android Studio, your phone's name should appear in the device dropdown (top toolbar).
   Select it, then click the green **Run ▶** button.
5. First install will ask you to grant permissions — read each explanation screen, then
   allow.

## 7. Testing each critical requirement

- **Persistence**: Add a habit → force-close the app (recent apps → swipe away) → reopen.
  The habit is still there (it's in a real SQLite file via Room, not memory).
- **Reboot survival**: Set a reminder time on a habit → restart your phone → the reminder
  still fires at that time (handled by `BootRescheduleReceiver`).
- **Location**: Location & Weather screen → grant permission → you should see real
  coordinates and a "Refresh" option.
- **Weather**: Same screen — temperature and forecast come from Open-Meteo live; turn on
  airplane mode and refresh to see the offline/error state.
- **Notifications through silent mode**: Mark a habit "High" or "Critical" importance with
  a reminder time a minute from now → put your phone on silent → the alarm still rings
  (it uses the same `STREAM_ALARM` mechanism as your phone's alarm clock).
- **Voice**: Settings → "Test voice" button should speak aloud through your phone's speaker
  or connected Bluetooth audio device if one is paired.
- **Unit tests**: Android Studio → right-click `app/src/test` → **Run 'Tests in ...'**. This
  runs `RiskEngineTest` and `HabitRepositoryTest` with no device needed.
- **Route screen**: Location & Weather screen → enter a name → tap "Save here" to save your
  current spot as a destination (do this a second time somewhere else, e.g. type in a
  different name after moving, to get two points to route between) → open the Route tab →
  tap a saved destination chip → the map draws the live driving route with distance/time.
  Needs Step 5 (Maps key) done first.
- **CSV export**: Settings → "Export my data (CSV)" → Android's share sheet opens with a real
  file attached — send it to yourself to check the contents.
- **Delete all data**: Settings → "Delete all my data" → confirm → every habit disappears and
  you're signed out; force-close and reopen the app to confirm it didn't come back.
- **Google Sign-In**: Settings → "Sign in with Google" → pick an account → the screen should
  then show "Signed in as ...". Needs Step 4 (Firebase) done first.
- **Geofence departure reminders**: Location & Weather screen → turn on "Enable geofence
  reminders" → grant "Allow all the time" when asked → save a destination (e.g. your current
  spot, named "Home") → walk/drive far enough away to exit that radius and back in — a
  reminder for your habits should fire automatically, with no app open.
- **Habit search**: Habits screen → type in the search box → the list filters by name,
  category, or destination as you type.
- **Celebration moment**: mark a habit "Forgot it" three times (via the Habits screen), then
  mark it "Remembered" — a congratulatory Snackbar should appear.
- **Daily memory score**: after marking at least one habit remembered or forgotten today, the
  Home screen shows a "Today's memory score" percentage card.
- **Diagnostics**: Settings → scroll to "About" → shows your real app version, Android
  version, and device model (not hardcoded placeholders).
- **Instrumented tests**: connect a device/emulator → right-click `app/src/androidTest` →
  **Run 'Tests in ...'**. This actually launches the app and checks the Home screen and
  navigation drawer work, unlike the JVM-only unit tests above.

## 8. Building a signed release (.aab) for Google Play

1. **Build → Generate Signed Bundle / APK → Android App Bundle**.
2. Click **Create new...** to make a keystore the first time — store this file and its
   passwords somewhere safe; losing it means you can never update your app again under
   the same listing.
3. Fill in the keystore/key passwords and alias, choose **release** build variant, finish.
4. The signed `.aab` appears under `app/release/`.

## 9. Remaining Play Console tasks (not something code can finish for you)

- Complete **Google Play Console → App content → Data safety** form, listing exactly what
  this app collects (location, if sync is on: email for auth) and why.
- Write and host a real **privacy policy** (a starting template is below) and link it in
  the Play Console listing.
- Complete **developer account verification** (identity + payment profile).
- Add store listing assets: screenshots, feature graphic, short/full description.
- Run at least a **closed/internal test track** before any production release.
- Firestore security rules are already provided (`firestore.rules`, applied in Step 4) — just
  confirm you actually published them in the Firebase console before going live.

### Privacy policy — starting template (⚠️ have this reviewed before publishing)

> ForgetLess AI stores your habit and reminder data on your device. If you enable
> cross-device sync, your data is also stored in your own Firebase account, associated
> with the email you sign in with, solely to make it available on your other devices.
> Location is used only to determine local weather and detect proximity to places you've
> saved; it is not shared with any third party and is not tracked continuously. Voice
> commands are processed on-device and are not recorded or transmitted. You can delete all
> your data at any time from Settings.

This is a starting point, not legal advice — have someone review it against your actual
final feature set before publishing.

---

## 10. Checklist of everything generated in this project

- [x] Stage A — Gradle/project setup, manifest, permissions
- [x] Stage B — Room database, DAOs, repository, migrations pattern, persistence
- [x] Stage C — Location (FusedLocationProvider) + geofencing
- [x] Stage D — Weather (Open-Meteo) with caching/error/stale states
- [x] Stage E — Risk engine + unit tests
- [x] Stage F — Reminders/notifications, silent-mode-bypassing alarm, boot rescheduling
- [x] Stage G — Offline voice assistant (TTS + SpeechRecognizer)
- [x] Stage H — All 8 Compose screens, light/dark Material 3 theme, navigation drawer
- [x] Cross-device sync — real Google Sign-In button + Firestore push/pull, needs your
      Firebase project (Step 4) to activate
- [x] Google Maps route screen — real map, live route, distance/time, needs your API key
      (Step 5) to activate
- [x] CSV export — real file written + Android share sheet, no storage permission needed
- [x] Delete all my data — wipes Room tables, settings, scheduled alarms, signs out
- [x] GitHub Actions cloud build (`.github/workflows/build-apk.yml` + `INSTALL_ON_PHONE.md`)
      so you can get an installable APK without a computer
- [x] Geofence departure reminders — actually registers geofences now (previously built but
      never wired up), with a proper background-location permission flow and explanation
- [x] Firestore security rules (`firestore.rules`) — locks each user to only their own data;
      you still have to paste it into the Firebase console (Step 4) for it to take effect
- [x] Habit search/filter bar on the Habits screen
- [x] Celebration Snackbar when you remember something you'd forgotten 3+ times before
- [x] Daily memory score card on Home, computed from today's actual remembered/forgotten events
- [x] Settings "About" diagnostics panel (real app version, Android version, device model)
- [x] One instrumented on-device UI test (`MainActivitySmokeTest`) — launches the real app and
      checks the Home screen and drawer navigation; still only one test, not full coverage
- [ ] Saved destinations are added manually (Location & Weather screen); there's no
      address search / autocomplete yet (would need the Places API + its own key)
- [ ] Broader instrumented test coverage (Habits CRUD, Risk screen, etc.) — only the one
      smoke test above exists so far

Nothing above was silently skipped — this list is the honest state of the project. Say the
word and I'll pick up any of the unchecked items next.


## Stage 2 additions

This version adds first-run onboarding/profile persistence, weekday-based habit scheduling, one or two daily reminder slots, duplicate-safe daily responses, an occurrence-based risk model, XP/levels/leagues, a futuristic theme, and Facebook Login scaffolding alongside Google Sign-In.

### Firebase / login setup
1. Add the Firebase `google-services.json` for package `com.forgetless.ai`.
2. Enable Google and Facebook providers under Firebase Authentication.
3. For Facebook, create a Meta app, put its App ID and Client Token into `app/src/main/res/values/strings.xml`, and configure the Firebase Facebook provider with the Meta App credentials.
4. Google Sign-In remains persistent through Firebase Authentication.

### Habit behaviour
- A habit has selected weekdays and one or two reminder times.
- It appears in today's list only on scheduled days and while today's response slots remain.
- One reminder allows one daily response; two reminders allow two response slots.
- A repeated tap cannot repeatedly inflate the lifetime forgotten/remembered counters.
- History is kept even when the item is no longer active today.

### Important
The project is configured for Java 17 / Android Studio's bundled JDK 17. Do not switch Gradle to JDK 25 for this project.

---

## Stage 3 Production Upgrades — Cloud Console & SHA-1 Setup

To activate the Google OAuth 2.0, Calendar Sync, and Multi-Route Traffic features on your device:

1. **Get your Android SHA-1 fingerprint:**
   - Open Android Studio → **Gradle panel → app → Tasks → android → signingReport** (or run `.\gradlew.bat :app:signingReport` in `source-code/`).
   - Copy the **SHA1** under `Variant: debug` (and later your Play/upload keystore SHA-1 for release builds).
2. **Firebase Console (`google-services.json`):**
   - Go to Firebase Console → **Project Settings → Your Android app (`com.forgetless.ai`) → Add fingerprint** → paste your SHA-1.
   - Re-download `google-services.json` into `source-code/app/google-services.json` (this auto-generates `default_web_client_id` required by Credential Manager).
   - Enable **Google** under **Build → Authentication → Sign-in method**.
3. **Google Cloud Console APIs & OAuth Consent Screen:**
   - Select the same Google Cloud project linked to Firebase.
   - **APIs & Services → Library** → Enable:
     - **Google Calendar API** (for OAuth `calendar.readonly` background sync)
     - **Maps SDK for Android**
     - **Routes API** (for `TRAFFIC_AWARE_OPTIMAL` multi-route comparison)
   - **APIs & Services → OAuth consent screen** → Add `https://www.googleapis.com/auth/calendar.readonly` to scopes and add your Google email under **Test users** while the app is in Testing status.
   - Add `MAPS_API_KEY=your_key_here` to `source-code/local.properties`.

