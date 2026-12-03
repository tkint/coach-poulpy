# How the phone keeps a session

How the phone stores a session while it runs, what the history reads afterwards, and how sessions recorded before this design were moved onto it. It is for anyone changing the session tables or sync; the rest of the picture is in [Architecture](./architecture.md#storage-and-sync).

A session keeps its own plan and a log of what was done, so it never needs its workout or the catalog ([ADR 0035](./adr/0035-a-session-keeps-its-plan-and-what-was-done.md)). The phone stores five things beside the session's header:

- **The session plan**, written once when the session starts, with its format version.
- **The log**: session events about the plan's occurrences, each with its kind's version, its wall-clock time and its elapsed time on the phone's monotonic clock.
- **A checkpoint**: the last moment the session was known to be running, written over as it goes.
- **Readings** from connected machines, one row each, written in small batches.
- **The sets, steps and rests done**, derived from the plan and the log in the same transaction as each event, and rebuilt from them at any time. Queries read these.

When the app is killed mid-session, it writes an *interrupted* event at the checkpoint when it opens again. The session then stands where it was at that second, stopped until the person resumes, and the time the app was not running counts as neither training nor a pause they chose. Elapsed time goes on from the checkpoint.

The player and Live still run a session on the engine's compiled timeline. `SessionLogTranslator` follows them phase by phase and writes the matching session events on the plan's occurrences:

- **Values done** are the plan's, except what the phone measures: the time on a timed or open set, and the distance a treadmill counted. A timed set ended before its time is *ended early*. Entering the reps or load actually done waits for its mockup.
- **A free recording** starts with an empty plan; each step it reaches is added with its exercise and one open set.
- **The clock** goes on while the phone sleeps: Android counts from `elapsedRealtime`, iOS from `CLOCK_MONOTONIC`. The checkpoint moves up every 5 seconds, and readings are written at the checkpoint or 10 at a time.

The history rows, the session recap, statistics, achievements, the share card and the .FIT file read only the plan, the log and the readings, never the workout or the catalog: deleting a workout changes none of them, and a set of 7 reps against 8 planned shows 7. A session recorded before ADR 0035 has no plan, so it shows only its saved figures until [#572](https://github.com/tkint/coach-poulpy/issues/572) migrates it.

Sync carries the plan with the session's header, each log entry and each batch of readings as it is written, and the phone that pulls them writes its derived tables from them ([Sync](./sync.md#how-each-kind-of-change-merges)). The checkpoint stays on the phone. The engine's phase events are still written and synced beside the log, because the player and Live replay them to resume a session. The account export on the server builds its .FIT files from the plan, the log and the readings; a session an old app sent only phase events of is in the export's JSON but has no .FIT file.

## Sessions recorded before the plan and the log

A session with no plan is moved onto one when the app opens, and after each sync, which may bring old sessions from a phone not yet updated (`SessionMigration`, [#572](https://github.com/tkint/coach-poulpy/issues/572)). It runs the old phase events through the same translator as a live session, so the result is what a session recorded today would hold. Four cases:

- **Its workout version is still on the phone.** That version becomes the plan, and the events land on its occurrences. The values done are the planned ones, apart from the time a timed set took, since nothing else was kept.
- **It is a free recording.** The plan is empty and each step ended becomes a step. The exercise is the catalog entry whose name, in any language, is the session's title, and a walk when none matches.
- **Its workout is gone.** The plan is empty and the log keeps the start, the pauses, the end and the readings. Its saved figures stay as they were.
- **It has readings.** They move to the readings table, linked to the set or rest they were taken in.

Each session is migrated in one transaction, once, and a session with a plan is never touched again. A session left open is migrated only when the app opens, never after a sync, whose events may not all be there yet. Occurrence ids come from a counter, so every phone gives the same ids to the same session. The old events stay in place for the old-format reader, which goes in a later release ([#568](https://github.com/tkint/coach-poulpy/issues/568)).
