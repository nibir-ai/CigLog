# CigLog 1.5.0 · How a story is built

CigLog uses calculations and written templates on your phone. Stories are rebuilt from the journal when it changes. They describe recorded behaviour and never predict when to smoke. The cat responds to the time of day, pauses, returning to the app and selected milestones. A log never triggers a disappointed reaction.

## What the comparisons mean

- Weekly stories cover the last seven completed tracking days. A comparison needs four confirmed pairs of matching weekdays from the previous two weeks. The dates follow your chosen day start. Editing a timestamp can reopen a confirmation.
- Monthly stories cover a completed calendar month. They compare the first 14 days with the last 14 in order, using at least four confirmed pairs. Middle days still count in the monthly total. These pairs can fall on different weekdays.
- First-log comparisons use median minutes since your day started. Both days must have an entry. Gap comparisons average the intervals within each day, then give each eligible day equal weight. Both days must have two entries. Each comparison needs four pairs of its own.
- Cost chapters require a single currency and dated prices covering every compared log. These are estimates based on pack prices, not purchase records.
- Recurring hours need at least four confirmed days, a unique leading hour and logs on three separate days during that hour. Context chapters need at least five tagged entries and a unique leading tag used on three separate days. Tags record context without establishing a cause.
- Weekend comparisons use at least four confirmed weekend days and eight confirmed weekdays. A difference under half an entry per day is omitted.
- Today compares your running count with the median through the same minute on confirmed days from the preceding eight weeks. It needs at least seven days of general history. It can use a narrower comparison with at least five matching days if earlier records predict later counts more accurately. We compare the same weekday or the same part of the week against all days on at least fourteen recent dates. Each prediction uses only earlier dates. The narrower method must improve both halves of the check and reduce overall average absolute error by at least 20% and 0.25 entries. An observation appears only after a log, outside the usual range and at least two entries away from the median. Other observations can describe a recorded gap, a confirmed day or a pattern from the weekly story.
- Timeline shading marks hours with a log on at least half the confirmed days in the preceding four weeks. A long gap must exceed 1.5 times the median of at least eight intervals. Overnight gaps between tracking days are excluded.

## What changed together

- Time-of-day differences use equal weekday pairs across two weeks. At least five pairs must be confirmed. The difference must run the same way in every pair, or at least six of seven. When several periods qualify, the app avoids singling one out.
- First-log trends require the same four or more weekdays across six weeks, a median shift of at least 20 minutes and a consistent direction in at least 13 of 15 weekly comparisons. An isolated jump cannot qualify on its own.
- Context comparisons look for a recurring tag in the earlier fortnight, then check the same tag and time window in the next fortnight. Each date counts once. Pause comparisons likewise use two consecutive four-week periods and only dates with answered pauses both with and without the selected activity.
- Completed experiment comparisons exclude the first day. At least four days must be comparable with the previous week. Three quarters must shift together by at least ten minutes for first entries, one entry for an hour, or twenty percentage points for tags or answered pauses. Other changes can explain these differences.
- The app uses your feedback, recent experiments and plan to prioritize suggestions. Rating an observation inaccurate or unhelpful hides its topic from Today for four weeks. Your feedback summary covers 90 days. You can clear it in Settings.

## Experiments and memories

An experiment spans seven tracking days including its start date. The start day includes events from before you chose the experiment. Later-first-log and smoke-free-hour reviews use complete confirmed days. Walk reviews include only pauses with the walking activity. Unanswered pauses remain separate. A week of tagging measures how many entries have context. These summaries describe what happened during the experiment and cannot establish that the experiment caused a change.

Memories come from your earliest records, confirmations and experiments. Editing or restoring history can change them. The daytime gap memory considers consecutive entries on the same calendar and tracking day between 6 am and 10 pm.

## Privacy and portability

No story service, account, AI model download or new permission is required. Feedback and visibility preferences stay on this installation. Turning off stories hides memories and observations. Experiments remain available independently. You can reset feedback in Settings.

A PDF contains the period, chapter titles, observations and explanations shown in the export preview. It is unencrypted. The Android file picker can include cloud providers, so choose a private destination. No sharing happens automatically.

The 1.4 journal upgrades the local database to version 3. Backup format 2 includes experiments. Format 1 backups are accepted with no experiments. Restoring a backup replaces the journal, so save a current copy first.
