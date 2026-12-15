<p align="center">
  <img src="docs/images/cover.png" width="100%" alt="CigLog. One tap to log a cigarette. Your day at a glance.">
</p>

<p align="center">
  <a href="https://github.com/nibir-ai/CigLog/releases/latest/download/CigLog.apk"><img src="docs/images/download.svg" width="296" alt="Download CigLog for Android"></a>
</p>
<p align="center">
  <b>Android 8.0+</b> &nbsp; · &nbsp; Signed APK &nbsp; · &nbsp; <a href="https://github.com/nibir-ai/CigLog/releases/latest">Release notes</a>
</p>

<a href="docs/images/whats-new.png"><img align="right" width="31%" src="docs/images/whats-new.png" alt="The in-app release summary for CigLog 1.5.0"></a>

## New in 1.5.0

- Read your week in chapters and check the dates behind each observation.
- Explore repeated changes in **Stats → What changed together**. Rate what fits your experience. Feedback stays on your device.
- Try a pause or seven-day experiment, then compare similar days.
- Catch accidental repeat taps, back up your journal and preview private PDF stories.
- Fixed uneven corners on the compact and wide home screen widgets. The tap highlight now follows the rounded edge.

[Get the signed update](https://github.com/nibir-ai/CigLog/releases/download/v1.5.0/CigLog.apk) or use **Settings → App updates**. You can revisit this summary in **Settings → What’s new**.

Already installed the original 1.5.0? Download the APK above and install it over your existing copy to get the widget fix (build 11). The in-app updater skips releases with the same version name.

<br clear="all">

## Your day, hour by hour

Tap the cigarette or **Log cigarette** to save the time. The count updates immediately. Made a mistake? Tap **Undo**.

<img src="docs/images/shots.png" width="100%" alt="Today’s clock, seven-day statistics and the history calendar on three Android screens">

[**Today**](docs/images/today.png) shows your count since the start of your day, midnight by default. Tap the clock to see when you last logged. Drag the hands or slide along the timeline to check any hour. Lift your finger and the hands return to live time.

[**Stats**](docs/images/stats.png) finds your peak hour and shows how your habits change over seven days, thirty days or all time. Every ten entries count as one pack.

[**History**](docs/images/history.png) lets you revisit a day, correct a timestamp, record a missed cigarette or remove an entry.

The box beside today’s count shows how many full packs you’ve logged across all days. At 29 entries it reads **×2**. Entry 30 changes it to **×3**. Undo and History corrections keep both counts in sync.

<details>
<summary><b>Watch the third pack finish on entry 30</b></summary>

<p align="center"><img src="docs/images/entry.gif" width="416" alt="The count changes from 29 to 30, the badge reaches three packs, and the empty pack closes before a fresh one opens"></p>

The paper burns down in 17.4 seconds. When the last ash falls, the pack opens to show the remaining cigarettes. Every tenth entry closes the empty box and starts a fresh pack.

Sound and haptics are optional.

</details>

## Your story

Open **Stats → Read the story** for the last seven completed days. Tap **Next** to move through your journal, or **Why am I seeing this?** to check a claim against its dates. Open **Monthly stories** for earlier calendar months. These screenshots use sample entries on Android 12.

<p align="center">
  <img src="docs/images/story-week.png" width="39%" alt="Seven confirmed days and the count compared with the previous week">
  <img src="docs/images/story-first.png" width="39%" alt="Two pixel clocks comparing typical first entries at 8:09 and 9:04">
</p>

- **Today** can show a single observation. Choose **Useful** to prioritize similar topics or **Hide** to put that topic aside for four weeks. Missing entries never prove a smoke-free day.
- **Explore your timeline** in History or Stats to compare two dates, filter by part of day, inspect a tag or replay a past day. **Memories** in History highlights journal milestones.
- **Seven-day experiments** in Stats lets you try one change alongside your plan. Try a walk during pauses, a different first-log time, a smoke-free hour or a week of tagging. Review the results and repeat an experiment if you want.
- **Stories and privacy** in Settings controls observations, story visibility, motion, cat animation and feedback. Story analysis runs locally. The optional PDF preview lists the summaries, including any costs or tags, before you choose where to save the unencrypted file.

See [how CigLog builds a story](docs/stories.md) for the comparison rules and privacy details.

## Cut down at your pace

Choose **Cut down at my pace** on Today or in Settings to try a plan. **Try a pause** works without a plan.

- **Avoid accidental repeats.** New entries must be at least two minutes apart, including across midnight. Today, both widgets, pause responses and time corrections share this rule. A blocked tap leaves the count and timer unchanged. Daily goals stay advisory. Older entries remain intact.
- **Choose a focus.** Try a later first log, a daily maximum, longer gaps, a smoke-free time window or just pauses. Set your own review date, skip it or pause the plan. Quiet logging turns off the cigarette animation and ignition sound.
- **Take a pause.** Tap **Pause 5 min** to start immediately. Use **Pause length** to change the default to 2, 5 or 10 minutes. Choose an activity while the timer runs. Return to the timer to record what happened, wait again or close it. Expiry never adds an entry. The wide widget opens the timer with **Pause**. The **+** still logs once.
- **Review your week.** Tap a date in **History** to add a missed entry or confirm the day. **Confirm days** lets you review a week together. Check an empty day only if it was smoke-free. Past days without confirmation stay unknown or partial. Correcting a timestamp or count asks you to review the affected days again.
- **See the evidence.** Open **Stats → Weekly review** to inspect the last seven completed days beside the previous seven. Trends require four matching confirmed weekdays per measure. First-log comparisons use medians and exclude smoke-free days. Gap comparisons need two logs per day. Stats shows the daily average once two days are confirmed. Tap a comparison to see the dates behind it.
- **Explore patterns and costs.** Choose **Tag** on Today, or use **Edit time** to move the last log back 5 or 15 minutes. Use **Undo last log** within 15 minutes of the entry, including a widget tap. For older entries, open **History**. Add dated prices, currencies and real pack sizes under **Settings → Pack prices**. The illustrated pack counter still groups ten entries.
- **Choose quit support** to set a quit date, save a personal reason and review confirmed smoke-free days. You can also open an external support guide in your browser.

Under **Settings → Day and reminders**, change when a day starts or enable a quiet daily check-in. Times follow the device time zone. Android may delay reminders. Reminders start off and contain no journal details.

<br>

<a href="docs/images/widgets.png"><img align="right" src="docs/images/widgets.gif" width="36%" alt="Compact and wide widgets animated on the Android home screen"></a>

## A tap from home

Choose the **2×1** compact widget or the **4×2** wide widget during setup, in Settings or in Android’s widget picker.

Tap the cigarette or **+** to log from home. The number rolls, a puff of smoke rises and the cigarette slides into place. The wide widget also shows your last log time.

Tap the count to open Today. If a cigarette is still burning, the animation picks up where you are.

## Yours to keep

Your journal works offline without an account or cloud backup. Choose light, [dark](docs/images/dark.png) or system appearance.

Use **Settings → Backup and restore** before changing phones. Store the unencrypted file privately. Preview the file before replacing the current journal. Restoring includes plans, prices, tags, day settings, confirmations, pauses and experiments. Appearance, reminders and update preferences stay on the device.

**Export entries only · CSV** saves only the original entry IDs and times for a spreadsheet. Uninstalling removes the local journal.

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
