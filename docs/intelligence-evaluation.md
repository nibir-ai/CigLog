# 1.5 intelligence evaluation plan

The earlier 52/100 was a subjective assessment. There is no collected multi-user outcome dataset in this project. The following engineering checks and prospective user evaluation answer separate questions.

## Engineering benchmark, defined before implementation

Run the actual Kotlin analysis on generated journals. Use a fixed development seed and an independently generated evaluation seed. Give each of five tasks equal weight. Generate 200 journals per task, balanced between a persistent signal and a control. A positive must identify the right direction and segment, a control must produce no such claim. Report each task separately, false positives and misses. Require at least 95% overall and at least 90% in every task. Do not count ordinary app tests as benchmark points.

1. Locate a sustained change in one part of the day across paired weekdays. Controls include isolated spikes and reversals.
2. Identify a six-week shift in first-log times despite weekday differences. Controls include mixed directions and one abnormal week.
3. Detect recurring tag and time associations on separate days. Controls include uniform tagging and a single heavily tagged day.
4. Find an activity with a repeatable difference in answered pauses. Controls include sparse answers and reversals between periods.
5. Evaluate a completed experiment against the same weekdays before it. Controls include flat outcomes and too few confirmed pairs.

Additional gates cover missing days, edited records, shifted day boundaries, feedback persistence, historical leakage and comparison against an unpersonalized baseline on unseen days. Generated data tests specific behaviours and cannot establish population usefulness.

## Real-world target

A 95+ claim about actual usefulness requires prospective, voluntary evaluation across different people. Preselect the evaluation period and include people who log sparsely. Record whether distinct observations are accurate and useful, track unanswered prompts separately, review harmful or misleading claims, and compare personalized selection with the previous version. Report per-person outcomes, coverage, uncertainty and dropouts. Require at least 95% of rated observations to be both accurate and useful on a participant-weighted basis, a meaningful improvement over the previous version, and no unresolved safety-critical claims. No background telemetry or recruitment is authorized by this plan.

## Engineering results for 1.5.0

Run `./gradlew testDebugUnitTest --tests '*IntelligenceTest'`. Seeds, fixtures and assertions are in `app/src/test/java/dev/nibir/ciglog/IntelligenceTest.kt`.

The first development run scored 1,000/1,000. The first evaluation (seed 2159928) scored 999/1,000 and missed one six-week trend. A separate stress test detected 43 chance differences in time-of-day counts across 500 random journals. We tightened the time-of-day rule and changed trend detection to compare every pair of weekly medians, rejecting isolated jumps. Both earlier sets then passed. A fresh run with seed 3575494 passed all five tasks, 200/200 each.

On the original 500 random journals the revised analysis showed no segment, trend or context findings. On 500 new six-week journals it described two time-of-day differences. On 500 new two-week journals it described eleven. All thirteen arose by chance. The dates and differences are real within those generated histories, but the observations cannot establish a lasting habit. This stress test does not evaluate all features or every distribution of missing data.

A separate 28-day walk-forward check used a deliberately regular weekday/weekend schedule. The adaptive baseline had zero mean absolute count error against 1.43 for the pooled median on that example. This does not estimate future performance with real journals.

The benchmark is a regression test designed alongside the implementation. New seeds use the same generator and are not independent external validation. No real-world usefulness score is available.
