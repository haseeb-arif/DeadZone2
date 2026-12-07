# Dead Zone (Android, Kotlin + Jetpack Compose)

Open this folder in Android Studio (Ladybug or newer, JDK 17), let Gradle sync, run on a phone (Wi-Fi tests need a real device).

## Built
Welcome, permissions, Map (heat map + tap to test), Testing, Result (verdicts), Error, Why this spot is weak,
Router placement, Places, Add place, Best time, Network check, Report (English/Urdu letter + share), Me.

## Added in round 2
Walls (per place), upload speed, GPS walk map, SIM signal screen with repeating weak times, PDF report, quick settings tile.

## Shared speeds (many users, same router)
Opt-in, off by default. Sends only speed, hour of day and a hashed router ID. Setup (free, about 5 minutes):
1. supabase.com -> New project.
2. SQL Editor -> paste `supabase_setup.sql` -> Run.
3. Project settings -> API: copy the Project URL and the anon public key.
4. Paste them into `app/src/main/java/com/deadzone/shared/SupabaseConfig.kt`, rebuild.
Limits: anyone can submit readings, so data can be faked; comparisons show only from 3+ other people; same router on 2.4 and 5 GHz can appear as two networks.

## Not built yet
Nothing major. The widget is a simple one that shows your latest result and opens the app.

## Verified
`app/src/main/java/com/deadzone/core` is plain Kotlin and has 47 unit tests (app/src/test) that pass.
The Android code (UI, Room, measurement) was NOT compiled; send me any build errors.

## Round 4 additions
Simple mode, word glossary, square detail with history chart, place types with filter, cancel a running test,
delete confirmations, Undo after deleting a test, screen-reader labels on map squares, home-screen widget,
Settings (report language, plan speed, CSV export, delete all), Network health (speed by hour, congestion,
repeating slow times), busy hours by Wi-Fi from shared data.
