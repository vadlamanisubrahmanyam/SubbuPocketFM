# SubbuPocketWave

A personal pocket radio for Android, built for the Galaxy S24 Ultra and working on other Android
phones, tablets and foldables (Android 8.0 or newer). No ads, no sign-in, presets stay on the phone.

**How it gets sound:** the S24 Ultra has no FM chip, and no phone can receive AM or shortwave.
So SubbuPocketWave plays each station's internet stream and places it on a real dial at its
on-air band and frequency. Station data comes from the free, community-run
[radio-browser.info](https://www.radio-browser.info) directory. A USB SDR dongle mode for true
over-the-air reception is planned as a later phase.

## Features

- **Tuner:** tape dial (drag, fling, snaps onto stations) or a rotary knob (Settings). Haptic tick per
  step and a firmer click on a station. Optional soft static between stations.
- **Bands:** FM, MW (AM), SW, LW and Web (internet-only). Channel steps follow your region
  (9 or 10 kHz on MW, 0.1 or 0.2 MHz on FM). SW meter-band shortcuts (49 m, 41 m, 31 m, 25 m…).
- **Scan and auto-store:** scans a band near you (GPS or country), checks every stream really
  plays, picks the best stream per frequency, and stores the results as presets: replace that band's
  presets, append, or review first.
- **Search:** one box for `90.4`, `1017 khz`, `sw 9.41` or a station name. Number keypad and voice search.
  Exact frequency matches first, then nearby, then names. Filters for band and "my country".
- **Presets:** quick slots per band in a row under the dial that scrolls sideways (10 by default).
  Switching band shows that band's own slots. Tap to play, hold to save or clear. Scans fill them.
  More → Presets per band sets the number of slots for each band (3–20) and opens an editor to
  choose, reorder, rename and clear each slot.
  Unlimited presets in folders
  (Presets, Home, Car, your own). Rename, reorder, move, set a station's band and frequency.
  Recent stations. Export and import presets as a JSON file.
- **Playback:** background play with lock-screen and notification controls, Bluetooth and headset
  buttons, Galaxy Watch, S Pen Air actions (media keys), auto-reconnect when the network drops,
  song titles from the stream, song history with YouTube and Spotify search.
  **Stop** (top of the tuner and on the now-playing screen) ends the stream and removes the notification;
  **Exit** (power icon on the tuner, now-playing screen and the media notification) also ends the
  background service and closes the app, asking first if a recording is running.
- **Extras:** sleep timer with fade-out, radio alarm (fade-in, repeat days, snooze, falls back to a
  tone if there is no internet), stream recording to `Music/SubbuPocketWave` and scheduled recordings,
  equalizer and bass boost, home-screen widget with play/pause and 4 presets, Android Auto,
  Chromecast, data saver.
- **Layouts:** phone layout with bottom tabs; tablets, foldables and landscape get the tuner on the
  left and stations/search/settings on the right.
- **Look (More → Look):** Light, Dark or Follow phone. 14 light backgrounds (Cloud, Snow, Pearl, Mist,
  Sky, Aqua, Mint, Sage, Lemon, Ivory, Sand, Peach, Blush, Lavender) with a choice of dark text colour
  (Charcoal, Black, Navy, Forest, Brown, Plum); 8 dark backgrounds; a custom hex colour for either;
  8 accent colours for the needle and buttons; live preview. Optional Material You accents.

## Repo layout

```
SubbuPocketWave/
├── app/
│   ├── build.gradle.kts            # versions, signing (committed keystore), dependencies
│   ├── release.keystore            # self-signed release key (same pattern as the other apps)
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/frequencies.json # extra broadcaster frequencies; add your own
│       └── java/com/subbu/pocketwave/
│           ├── data/       # bands, frequency parser, Radio Browser client, Room database, scanner, settings
│           ├── playback/   # Media3 service (Android Auto, Cast, reconnect), sleep timer, equalizer, static
│           ├── record/     # recording worker and scheduler
│           ├── alarm/      # radio alarm and wake-up screen
│           ├── widget/     # home-screen widget (Glance)
│           └── ui/         # Compose screens: tuner, tape dial, knob, search, stations, more, sheets
├── scripts/make_keystore.py        # only if you want a new keystore
├── .github/workflows/build.yml     # builds the signed APK on every push to main
└── gradlew, gradle/wrapper/        # Gradle 8.11.1
```

## Getting the APK

1. In GitHub Desktop: **File → Add local repository** → pick this `SubbuPocketWave` folder
   (choose "create a repository" if it asks), commit, then **Publish repository** (keep it private).
2. Every push to `main` builds the APK (or run it from the **Actions** tab → *Build signed APK* →
   *Run workflow*). The first run takes about 8–12 minutes while Gradle downloads libraries.
3. Open the finished run → **Artifacts** → `subbupocketwave-release-apk` → download the zip →
   inside is `SubbuPocketWave-1.0.<run>.apk`.
4. On the phone, open the APK and allow **Install unknown apps** for the app you opened it from.

No repo secrets are needed: the keystore and its password are committed, as in your other apps.
Keep the repo private. Every build gets a higher version number, so a new APK installs over the
old one and keeps your presets.

If a build fails, open the failed step in the Actions log and copy the lines starting with `e:`
(Kotlin errors) or `FAILURE:`.

## Build on a computer (optional)

Install Android Studio, open this folder, and press Run. Or from a terminal with JDK 17 and the
Android SDK installed:

```
./gradlew :app:assembleDebug
```

## First run on the phone

1. Allow notifications (for the lock-screen player).
2. Tap **Scan FM near me** and allow location (approximate is enough). It finds the stations around
   you, checks they play, stores the best 10 in FM P1–P10 and starts the nearest one.
3. Scan MW, SW and Web from the tuner the same way.
4. For the alarm and scheduled recordings, Android may ask you to allow **Alarms & reminders**.

## Known limits

- Sound comes from the internet, so it uses mobile data (about 30–60 MB per hour at 64–128 kbps).
- A station is placed on the dial only when its name or the bundled list says its frequency.
  For any other station, use *Set band and frequency* (hold its preset tile, or Info on the
  now-playing screen).
- Stations that stream in HLS segments cannot be recorded.
- The equalizer does not apply while casting.

## New keystore (optional)

```
pip install cryptography
python scripts/make_keystore.py <new-password> pocketwave
```

Then put the new password in the `signingConfigs` block of `app/build.gradle.kts`.
Phones with the old APK must uninstall it once.
