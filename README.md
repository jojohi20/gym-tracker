# Trainingslog (Android)

Native Android app for a two-day split plan (Brust/Rücken, Arme): log weight × reps per work set
and see progress per exercise (Top-Satz, e1RM, Volumen, Wdh.). German UI, data stored locally (Room),
no network permission.

- Kotlin, Jetpack Compose (Material 3), single Activity, one ViewModel, Room + KSP, charts on `Canvas`
- minSdk 26, compileSdk 37.2, targetSdk 37 · package `de.trainingslog.app`
- Fonts: Barlow / Barlow Condensed (SIL OFL, see `FONTS-OFL.txt`)

## Build

Needs JDK 17+ and the Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`, `platform-tools`);
point `local.properties` at it (`sdk.dir=/path/to/android-sdk`).

```sh
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests + Robolectric screenshots → app/build/screenshots/
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Layout

- `domain/Calc.kt` – top set, e1RM (Epley), volume, set count from "A+3", weight steps, German formatting
- `data/` – Room entities (Day, Exercise, Session, SetEntry), DAO, seed plan, JSON backup
- `ui/` – Overview, exercise screen (stats, chart, entry form, history, edit), settings
