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

<details>
<summary><b>See the tenth entry in motion</b></summary>

<p align="center"><img src="docs/images/entry.gif" width="420" alt="A cigarette lights, burns down and leaves a trail of smoke before a fresh one slides out of the pack"></p>

The paper burns down in 17.4 seconds. The last ash falls and a fresh cigarette slides out of the pack. Every tenth entry closes a numbered pack first. The pack count carries across days.

You can log again at any point. Sound and haptics are optional.

</details>

<br>

<a href="docs/images/widgets.png"><img align="right" src="docs/images/widgets.gif" width="36%" alt="Compact and wide widgets animated on the Android home screen"></a>

## A tap from home

Choose the **2×1** compact widget or the **4×2** wide widget during setup, in Settings or in Android’s widget picker.

Tap the cigarette or **+** to log from home. The number rolls, a puff of smoke rises and the cigarette slides into place. The wide widget also shows your last log time.

Tap the count to open Today. If a cigarette is still burning, the animation picks up where you are.

## Yours to keep

CigLog works offline. There’s no account, network permission or cloud backup. Choose light, [dark](docs/images/dark.png) or system appearance.

Use **Settings → Export log as CSV** before uninstalling or changing phones. Uninstalling removes your local journal.

<br clear="all">

---

<details>
<summary><b>Installing and updating</b></summary>

Download <a href="https://github.com/nibir-ai/CigLog/releases/latest/download/CigLog.apk">CigLog.apk</a> on your Android phone. Open it and follow the Android installer. To update, install the new release over your current copy. Keep the existing app installed to preserve your history.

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
