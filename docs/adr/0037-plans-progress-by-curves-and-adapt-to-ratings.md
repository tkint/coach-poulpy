---
status: proposed
date: 2026-12-31
---

# Plans progress by curves and adapt to what the person rates

A plan no longer lists every number of every week by hand. Each target in it has a base and a curve, the week's value is computed, and what a person reports after a session adjusts later weeks without changing the plan. This amends [ADR 0009](./0009-shared-plans-are-synced-or-copied.md) only where it says plans are written out in full; versions stay immutable and an enrollment still pins one.

## The decision

- **A target has a base and a curve.** The base is a typed value or comes from a benchmark. The curve is one of: raw value per week, a fixed step per week, a multiplier per week, or a repeating cycle of percentages of the base (a deload week is one entry of a cycle). Any single week can override the computed value. A curve moves one measure at a time (reps, time, distance, load, pace).
- **A plan can ask for benchmarks.** A benchmark is a test the person does first (a max-reps set, a timed run). Its dated result is stored on the enrollment and feeds the bases of the targets that name it, by a ratio. A retest rebases only later sessions. A person who cannot or will not test enters an estimate or picks a level, and the plan starts.
- **The person rates each session**: five levels from very easy to very hard, plus a separate pain answer that is never read as effort.
- **Adaptation is an adjustment on the enrollment, never a new plan version.** "Too hard" steps the next session down at once; "too easy" steps up only after two in a row. A step is bounded (one notch of the curve, at most 10% of the planned value) and stays inside the plan's minimum and maximum. Pain, and any rehab plan, never steps up. The person can see every adjustment and undo it.
- **A plan states its slack**, the weeks it may repeat or slip. Skips, repeated weeks and step-downs move the projected end. When it passes the goal date, the person is told once and offered: move the goal date, repeat a week, or carry on.
- **The same logic runs on both phones**, in the shared Kotlin core, with tests. The apps only draw it.

## Why

- A curve is one definition that makes every week, so a 16-week plan is not 16 hand-typed weeks, and a person's own builder can show a graph of the result before saving.
- Keeping adjustments outside the plan keeps ADR 0009: a curated plan stays the same for everyone, and a synced update still applies from the next week.
- Stepping down at once and up slowly is the safe direction for a person training alone.

## Consequences

- Built-in plans can follow different known methods (linear, double progression, percentage waves, effort-based, bodyweight variant ladders) as data, not code. Each method's content is checked against a primary source and written in our own words and numbers before it enters the catalog.
- The builder and the enrolled plan page show planned against actual in a graph.
- A new SQLDelight migration holds ratings, adjustments and benchmark results; existing phones keep their data.
- The glossary gains: target curve, benchmark, adjustment, slack, difficulty rating.
