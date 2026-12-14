# CigLog

Private cigarette journal for Android 8.0 and later, built with Kotlin and Jetpack Compose.

## Using it

- Tap **Log cigarette** once. The log saves immediately. Tap **Undo** on the confirmation if it was a mistake.
- Read the 24-hour dial clockwise from midnight. Each dot marks a log. Tap or drag around the ring to inspect an hour, then tap the center or wait to return to today.
- The day changes at local midnight. Morning starts at 5 am, midday at 11 am, evening at 4 pm and night at 9 pm. The dial, hourly distribution and calendar share those colors.
- **Stats** shows rolling 7-day and 30-day windows, or all time. Averages start at the later of the period start and the first log, include today and count zero days. The previous-period comparison appears once the journal covers that full period. Gaps use elapsed time between consecutive entries on the same local day. Peak hours are clock hours, with ties shown.
- Every ten saved entries make a pack. The ignition and pack transition play for live in-app taps. The total for that transition spans days. Stats counts packs within the selected window. Deleting or undoing an entry reduces the corresponding counts.
- In **History**, tap a date with a ring to jump to its logs. The number inside a ring is the count and the number beneath it is the date. Tap a row to edit or delete. **Add** records an earlier time.
- The gear opens appearance, sound, haptics, widgets and CSV export. The widgets have two targets. Tap the dial to record without opening the app, or tap the count to open CigLog. If pinning is unavailable, open the launcher’s widget picker. Android may delay unattended date refresh while asleep. The next log always uses the current local day.

No account, network permissions, ad SDK or cloud backup. SQLite stores absolute timestamps on the phone. Display and statistics use the current device time zone. Uninstalling removes this data. Export a CSV to retain a readable copy. CSV import is not implemented.

## Building

Install JDK 17, Android SDK platform 36 and build-tools 35.0.0. Set ANDROID_HOME or put sdk.dir in local.properties. The wrapper uses Gradle 8.13.

```sh
./gradlew testDebugUnitTest assembleDebug
./gradlew assembleRelease
./tools/sign-release.sh
```

The last command requires ANDROID_HOME and produces CigLog.apk in the project root. It uses the existing private key and password under ~/.local/share/ciglog/signing/ or generates them on the first run. Keep that directory backed up securely and out of version control. Future in-place upgrades need the same signing key and package name. The debug and release keys differ, so use separate devices for testing and everyday logging.

## Materials

Manrope and Source Serif 4 are bundled with their OFL texts. The ignition image and prompt are documented in [Artwork](docs/Artwork.md). Both sound effects are synthesized locally by tools/make_sounds.py. The app draws the dial, time marks, smoke, flame, pack, charts and widget graphics using native Android and Compose drawing APIs. Files under screenshots/ are user references and stay outside the APK.

## Motion previews

The [app walkthrough](docs/previews/CigLog.mp4) and [widget walkthrough](docs/previews/widgets.mp4) show the Android 12 emulator and synthetic data. Because the emulator was headless, the clips include the app's ignition sound synchronized in post. Actual volume and haptics depend on device settings. The widget uses launcher animations for live taps, with a static update when system animators are disabled. Test phones may handle widget refresh and animations differently.
