---
status: accepted
date: 2026-11-30
---

# A session keeps its plan and what was done

A session is a self-contained record of what was planned, what was actually done and what machines measured. It never needs its workout or the catalog to be understood, so a workout can be edited or deleted, and any session can become a workout again with the plan, what was done, or both ([#224](https://github.com/tkint/coach-poulpy/issues/224)). This amends [ADR 0003](./0003-sessions-are-append-only-event-logs.md): the log stays the record, but it now refers to a plan it carries itself and holds the values done.

## Why

Until now a session pointed at a workout version and logged which phase of its compiled timeline ended. Three things were lost:

- **The values done.** A set of 7 reps against 8 planned showed as 8, since only the plan held reps and loads.
- **The plan, once the workout was deleted.** Deleting a workout removes every version, and its sessions keep their figures only.
- **A free recording's exercise.** It has no plan, and only the exercise's display name was kept as the title.

The decision came from an independent design review asked to start from the needs alone; it reached the same shape.

## The decision

- **A session starts with a plan snapshot.** A copy of the workout as planned, in its own versioned session format, made when the session starts. The workout's id and version stay beside it as provenance, never needed to read it. Each exercise is kept as its slug plus its name and details at the time, so a later rename leaves history as it was.
- **Every planned occurrence has its own id.** Repeats are expanded in the snapshot: the second run of an interval repeat and the third has each its own id, and each set of an exercise too. The original repeat stays visible in the snapshot.
- **The log records facts against those ids, with the values done.** A set done, ended early or skipped, a step skipped, a rest started, adjusted and ended, a pause and resume, the session finished. A set done carries what was done (reps, time, distance, load, side); the target is read from the snapshot. A step or set the plan did not have is added to the snapshot's run by an event that names its exercise.
- **A free recording is an empty plan that grows.** Each step the person starts is added by an event with its exercise, then done like any other. Nothing else differs from a guided session.
- **Machine readings are a separate stream.** One row per reading with all its values, linked to the step it happened in when that is known, and to the session always. Readings are written in small batches.
- **Time is wall clock and elapsed.** Each event has its wall-clock time and the time elapsed on the phone's monotonic clock, so durations survive the phone's clock changing. A crash is told apart from a pause the person chose.
- **Formats are versioned.** The snapshot has a format version, and each kind of event has its own. The phone keeps a reader for every version it ever wrote, so old sessions stay readable.
- **Queries read tables derived from the log.** The steps and sets done, their targets and actual values, and the time spent, are written from the log as it grows, in the same transaction. They can be rebuilt from the log at any time, for example when a new statistic needs a value they did not hold.
- **One phone owns a session.** The phone that records a session is its only writer while it runs. Other phones receive it as events and never continue it, so merging stays a union of events with no branches.

## Correcting a finished session

Not offered yet, but the model allows it: a correction is a new event that states the right value for an occurrence, never an edit of an earlier event. The derived tables show the latest value, and the log keeps both.

## Considered options

- **Keep only rows that are updated as the session goes.** Easy to query, but the order of what happened is lost, crash recovery depends on every row being kept right, and a new question about past sessions can only be answered from the columns chosen up front.
- **One document per session.** Easy to store and sync, but per-exercise history, statistics over periods and machine readings would all mean reading every document.
- **Keep deleted workouts' versions instead of a snapshot.** Simple, but the plan stays outside the session, free recordings still have none, and the session still depends on how workouts compile.

## Consequences

- The player, Live and Record write the new events; the recap, statistics, achievements, the FIT file and the share card read the derived tables.
- "Create a workout" works from any session: from the plan, from what was done (skipped sets left out), or a mix.
- Sync sends the snapshot with the session's header and the events as today; readings sync in batches.

## Sessions recorded before this change

They are migrated once, on the phone, when the app first opens with the new format:

- **A session whose workout version still exists** gets that version as its plan snapshot, and its old events become events on occurrences, matched through the timeline that version compiles to. The values done are the planned ones, since nothing else was recorded.
- **A free recording** gets an empty plan with one step per step ended. Its exercise is found from its title in the catalog, and is a walk when none matches.
- **A session whose workout is gone** keeps its figures and gets an empty plan: there is nothing left to rebuild its steps from.
- **Readings** move to the readings stream, linked to the occurrence of the phase they were taken in.

The reader of the old format stays for one release, so a phone that syncs an old session from a phone not yet updated still migrates it. It is removed in a later release ([cleanup issue](https://github.com/tkint/coach-poulpy/issues/568)).
