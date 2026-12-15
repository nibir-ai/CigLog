<p align="center">
  <img src="docs/images/cover.png" width="100%" alt="CigLog. One tap to log a cigarette. Your day at a glance.">
</p>

<p align="center">
  <a href="https://github.com/nibir-ai/CigLog/releases/latest/download/CigLog.apk"><img src="docs/images/download.svg" width="296" alt="Download CigLog for Android"></a>
</p>
<p align="center">
  <b>Android 8.0+</b> &nbsp; · &nbsp; Signed APK &nbsp; · &nbsp; <a href="https://github.com/nibir-ai/CigLog/releases/latest">Release notes</a>
</p>

## Your day, hour by hour

Tap the cigarette or **Log cigarette** to save the time. The count updates immediately. Made a mistake? Tap **Undo**.

<img src="docs/images/shots.png" width="100%" alt="Today’s clock, seven-day statistics and the history calendar on three Android screens">

[**Today**](docs/images/today.png) shows your count since midnight. Tap the clock to see when you last logged. Drag the hands or slide along the timeline to check any hour. Lift your finger and the hands return to live time.

[**Stats**](docs/images/stats.png) finds your peak hour and shows how your habits change over seven days, thirty days or all time. Every ten entries count as one pack.

[**History**](docs/images/history.png) lets you revisit a day, correct a timestamp, record a missed cigarette or remove an entry.

The box beside today’s count shows how many full packs you’ve logged across all days. At 29 entries it reads **×2**. Entry 30 changes it to **×3**. Undo and History corrections keep both counts in sync.

<details>
<summary><b>Watch the third pack finish on entry 30</b></summary>

<p align="center"><img src="docs/images/entry.gif" width="416" alt="The count changes from 29 to 30, the badge reaches three packs, and the empty pack closes before a fresh one opens"></p>

The paper burns down in 17.4 seconds. When the last ash falls, the pack opens to show the remaining cigarettes. Every tenth entry closes the empty box and starts a fresh pack.

You can log again at any point. Sound and haptics are optional.

</details>

<br>

<a href="docs/images/widgets.png"><img align="right" src="docs/images/widgets.gif" width="36%" alt="Compact and wide widgets animated on the Android home screen"></a>

## A tap from home

Choose the **2×1** compact widget or the **4×2** wide widget during setup, in Settings or in Android’s widget picker.

Tap the cigarette or **+** to log from home. The number rolls, a puff of smoke rises and the cigarette slides into place. The wide widget also shows your last log time.

Tap the count to open Today. If a cigarette is still burning, the animation picks up where you are.

## Yours to keep

Your journal works offline without an account or cloud backup. Choose light, [dark](docs/images/dark.png) or system appearance.

Use **Settings → Export log as CSV** before uninstalling or changing phones. Uninstalling removes your local journal.

<br clear="all">

## Updates inside CigLog

Open **Settings → [App updates](docs/images/updates.png) → Check for updates** to see what’s new. Turn on **Check automatically** to check GitHub when you open the app, at most once a day. It’s off by default.

Tap **Download update** when you’re ready. CigLog checks the file size, SHA-256 digest, app ID, version and signing certificate before offering **Install update**. Android may ask you to allow installs from CigLog. Return to the app and confirm the update in Android’s installer.

Only the updater uses the internet. Checks and downloads contact GitHub without sending your entries.

---

<details>
<summary><b>Installing and updating</b></summary>

Download <a href="https://github.com/nibir-ai/CigLog/releases/latest/download/CigLog.apk">CigLog.apk</a> on your Android phone. Open it and follow the Android installer. If you’re on 1.2.0 or earlier, install this APK over your current copy once to get in-app updates. Keep the existing app installed to preserve your history.

</details>

<details>
<summary><b>Building from source</b></summary>

Use JDK 17, Android SDK 36 and Build Tools 35.0.0. Set ANDROID_HOME to your SDK directory.

~~~sh
./gradlew testDebugUnitTest assembleRelease
./tools/sign-release.sh
~~~

The signing script creates a private signing key under ~/.local/share/ciglog/signing on first use. Keep that directory private and backed up for your own future builds. A self-signed build cannot update an official release.

</details>

<sub>Real Android captures with sample entries. Built with Kotlin and Jetpack Compose. Set in <a href="MANROPE-LICENSE.txt">Manrope</a> and <a href="JERSEY-LICENSE.txt">Jersey 10</a>.</sub>
