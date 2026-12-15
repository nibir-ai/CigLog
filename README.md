<p align="center">
  <img src="docs/images/cover.png" width="100%" alt="CigLog — One tap to log a cigarette. A day you can read at a glance.">
</p>

<p align="center">
  <a href="https://github.com/nibir-ai/CigLog/releases/latest/download/CigLog.apk"><img src="docs/images/download.svg" width="296" alt="Download CigLog for Android"></a>
</p>
<p align="center">
  <b>Android 8.0+</b> &nbsp; · &nbsp; Signed APK &nbsp; · &nbsp; <a href="https://github.com/nibir-ai/CigLog/releases/latest">Release notes</a>
</p>

## Your day, hour by hour

Tap **Log cigarette** and the time is saved. The count rolls up, a brief spark lights the paper and a dot settles on the dial. Made a mistake? **Undo** takes it right back.

<img src="docs/images/shots.png" width="100%" alt="Today’s dial, seven-day statistics and the history calendar on three Android screens">

[**Today**](docs/images/today.png) starts at midnight. Follow the colors through morning, midday, evening and night. Drag around the dial to inspect an hour.

[**Stats**](docs/images/stats.png) finds your peak hour and shows how your habits change over seven days, thirty days or all time. Every ten entries count as one pack.

[**History**](docs/images/history.png) lets you revisit a day, correct a timestamp, record a missed cigarette or remove an entry.

<details>
<summary><b>See the tenth entry in motion</b></summary>

<p align="center"><img src="docs/images/entry.gif" width="420" alt="A recording of the log button lighting up, then ten filters settling into a pack"></p>

The pack count carries across days. The animation stays inside the button, so you can keep reading your totals. Sound and haptics are optional.

</details>

<br>

<img align="right" src="docs/images/widgets.png" width="26%" alt="Compact and daily dial widgets on the Android home screen">

## A tap from home

Choose the **2×1** counter or the **4×2** daily dial during setup, in Settings or in Android’s widget picker.

Tap **+** to record a cigarette without opening the app. Tap the count to open your journal.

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

<sub>Real Android captures with sample entries. Built with Kotlin and Jetpack Compose. Set in <a href="MANROPE-LICENSE.txt">Manrope</a> and <a href="SERIF-LICENSE.txt">Source Serif 4</a>.</sub>
