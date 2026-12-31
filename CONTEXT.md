# Coach Poulpy

A personal training platform where people build workouts, follow plans, train through guided sessions and watch their progress, coached by Poulpy, a reversible plush octopus.

## Language

### Catalog and workouts

**Exercise**:
One movement from the curated catalog, identified by a slug that never changes.
_Avoid_: Move, drill

**Catalog**:
The curated set of exercises and curated workouts held in the server database, edited and published in the admin and downloaded by phones item by item, without an account. The catalog as a whole has no version, and nothing ships bundled ([ADR 0033](docs/adr/0033-the-server-database-is-the-catalog-and-nothing-ships-bundled.md)).
_Avoid_: Exercise database, library (the library is the user's)

**Curated workout**:
A workout in the catalog, written by the admin at one level, with its own slug and revisions like an exercise. It is always available without an account, with nothing to save, and shows in the person's workout list beside their own, marked by a **Curated** badge; the list filters by that origin. Editing it makes a personal copy, as for a synced shared plan ([ADR 0034](docs/adr/0034-curated-workouts-are-catalog-items-at-three-levels.md), [ADR 0009](docs/adr/0009-shared-plans-are-synced-or-copied.md)).
_Avoid_: Template, preset, program, plan (a plan is weeks of workouts)

**Level**:
The difficulty level of a workout or a plan: starter, steady or strong (working names until the brand pages settle them). Three fixed levels, the same for every goal, with no numbers. A curated workout or plan always has one; a person's own can have one too, and the list filters by it.
_Avoid_: Difficulty (as a term in code and copy, say level), rank, grade, variation (a variation is an exercise made easier or harder)

**Workout family**:
The curated workouts that are the same workout at different levels, each its own curated workout with its own reps, rests and rounds. A family has at most one workout per level.
_Avoid_: Series, group (a group is a step holding other steps)

**Revision**:
One numbered, finished state of a single catalog exercise or curated workout (1, 2, 3…). A published revision never changes; the server serves each item's latest, and a phone takes an item only when its revision is higher than the one it has ([ADR 0030](docs/adr/0030-the-catalog-changes-by-exercise-revision-not-by-catalog-version.md)).
_Avoid_: Version (workouts and plans have versions; the catalog doesn't), release (a release is an app build), catalog update

**Catalog draft**:
The catalog the admin is editing on the server, which no phone sees until its exercises are published; the admin shows what it adds, edits, retires and offers again since each exercise's latest published revision; publishing an exercise gives only that exercise a new revision. Called the draft where only the catalog is meant; it is not a mockup draft or an unsaved workout.
_Avoid_: Staging, work in progress

**Retired exercise**:
A catalog exercise no longer offered, kept so the workouts that use it still open. The admin can offer it again in a later revision.
_Avoid_: Deleted exercise

**Variation**:
A catalog exercise that does the same movement made easier or harder, like the knee push-up and the diamond push-up for the push-up. Variations are equals in one group, ordered from easiest to hardest, and each keeps its own slug, records and history.
_Avoid_: Progression, regression, alternative

**Alias**:
Another name people search an exercise by, like "RDL" or "abdos", kept per language in the catalog and never shown.
_Avoid_: Keyword

**Focus**:
What an exercise is for: strength, cardio, mobility, stretching, warm-up or cool down. An exercise can have several. The exercise list filters by it.
_Avoid_: Category, type (the movement pattern is how it moves, not what it is for)

**Position**:
How the body is placed doing an exercise: standing, seated or on the floor (lying, kneeling, all fours). An exercise can have several.
_Avoid_: Posture, stance

**Tag**:
A fact worth knowing before picking an exercise, worked out from the catalog rather than stored: no jumping, each side, hold, timed. Not an alias, which is only a search name.
_Avoid_: Keyword, label

**Format**:
How a workout is built, chosen when it is created and changeable from the builder (the exercises then either follow the new format or keep their order): a **circuit** goes round several exercises, each done once per round, so its exercises have no sets; **sets** does one exercise at a time, all its sets with a rest between them, then the next.
_Avoid_: Workout type, kind, sport, category

**Workout**:
A versioned list of parts in one format, ready to be done.
_Avoid_: Routine, program, training

**Automatic name**:
The name a workout gets when it is saved or imported with a blank one: its first exercise, then "(+2)" for the other exercises it uses ("Squat (+2)"), in the app's language. A workout always has a name; once saved the automatic name is an ordinary name and can be renamed.

**Part**:
One section of a workout, holding its steps: the warm-up (at most one, first), the work part (exactly one, "Work"), or the cool down (at most one, last).
_Avoid_: Phase (a phase is one stretch of a timeline), block, section

**Step**:
One node of a part's tree: an exercise with its prescription, a group, or a rest. An exercise step has a role: exercise or recover; a rest is a recover step with no exercise.
_Avoid_: Item, block

**Group**:
A step holding other steps: a sequence, superset, circuit or interval set with rounds. The builder calls the group it makes a **Repeat**: steps done a number of times, one level deep.
_Avoid_: Block, round (a round is one pass through a group)

**Repeat**:
The builder's name for a group: "Repeat 4 times" around a run and a walk. It holds exercises and rests, never another repeat.
_Avoid_: Loop, set (a set belongs to one exercise's prescription)

**Until button press**:
A walk or run's duration with no set amount: the step ends when the person taps Next. On the last step it reads **until the end**, and the tap finishes the session.
_Avoid_: Lap, open-ended

**Mixed workout**:
A workout with at least one walk or run and at least one other exercise, such as a run warm-up then squats. Live offers it after the workouts made only of walks and runs, and plays it with the workout player's steps; only the walk and run steps follow the treadmill ([ADR 0018](docs/adr/0018-live-plays-mixed-workouts-with-the-players-steps.md)).
_Avoid_: Hybrid

**Prescription**:
What an exercise step asks for: its sets, and per set a target, load, intensity, tempo and the rest before the next set, none after the last. In a circuit an exercise holds one set, and the repeat around it does the rounds.
_Avoid_: Target (a target is one part of a prescription), plan

**Swap**:
Replacing the exercise of a step in the builder with any other catalog exercise, a variation or not. The step keeps its place, role, sets, weight and rest, and its reps or time unless the new exercise is measured another way; nothing changes until the swap is confirmed in the step sheet.
_Avoid_: Replace, substitute

### Plans and scheduling

**Plan**:
A versioned set of weeks, each day holding zero or more workouts, written out in full.
_Avoid_: Program, schedule, routine

**Enrollment**:
One person following one version of a plan from a start date.
_Avoid_: Subscription, assignment

**Calendar entry**:
One workout an enrollment schedules on a date, with a status: planned, done, skipped or moved.
_Avoid_: Appointment, slot

**Target curve**:
How a plan's target changes over its weeks: a base plus a raw value per week, a fixed step, a multiplier or a repeating cycle of percentages, with any week overridable (ADR 0037).

**Benchmark**:
A test a plan asks for first, whose dated result sets the base of the targets that name it; skipped by entering an estimate or choosing a level (ADR 0037).

**Difficulty rating**:
The answer a person gives after a session: one of five levels from very easy to very hard, or pain. Pain is never read as effort.

**Adjustment**:
A bounded change to later sessions of an enrollment made from difficulty ratings. It is stored on the enrollment, never in the plan, and the person can see and undo it.

**Slack**:
The weeks a plan may repeat or slip before its goal date is at risk; set by the plan's author.

**Planned workout**:
A workout a person put on a day themselves, outside any plan.
_Avoid_: Scheduled session

**Goal**:
A measurable target with an optional deadline, whose progress is computed from sessions.
_Avoid_: Objective

### Training

**Session**:
One workout actually done, from start to end, whether guided, free, recorded from a device only, or a workout with a walk or run followed in Live.
_Avoid_: Execution, activity, workout log, training

In code, the header of a session (its id, source, start and end, workout and notes) is a `SessionRecord`; `Session` is the engine's state machine that folds the event log.

**Session event**:
One thing that happened during a session (a set done with its values, a set skipped, a rest, a pause), stored in order and never changed. It names the planned occurrence it is about (ADR 0035). In code, `SessionLogEvent`, until the old phase-index `SessionEvent` is removed.
_Avoid_: Log entry

**Interruption**:
The app stopping during a session without a pause the person chose, because it was killed or crashed. When the app opens again the session resumes stopped at its last checkpoint, and the time between counts as neither training nor a pause.
_Avoid_: Crash pause

**Session plan**:
The copy of what was planned that a session keeps from its start, in its own format, so the session never needs its workout (ADR 0035). A free recording's plan starts empty and grows with each step.
_Avoid_: Snapshot (in screens), workout copy

**Occurrence**:
One planned step or set at one place in a session plan, with its own id: the second run of an interval repeat and the third are two occurrences. Session events and readings refer to occurrences.
_Avoid_: Slot, phase (that is the engine's timeline)

**Session recap**:
What opening a finished session shows: its figures, then each part of the workout with the exercises actually done in it (sets, reps or time, load, what was skipped). It is built from the session's events and never edited. In code, `SessionRecap`.
_Avoid_: Session detail, session summary (that is the figures alone)

**Workout from a session**:
What "Create a workout" in a finished session's menu makes: an unsaved workout in the builder of what was actually done, read from the session's own plan and log (ADR 0035). Each exercise keeps its sets done, skipped ones left out, with the reps, time, distance and load done as targets (a walk or a run also takes the average speed a machine reported as its pace); the rest taken after a set, or the pause a step was ended in, is the rest after it; a repeat keeps the rounds started. In code, `SessionWorkout`.
_Avoid_: Copy of a session

**Timeline**:
The flat run of work, rest and transition phases a workout compiles to before a session runs it. A free recording's timeline is open-ended: it grows one manual phase each time the user ends a step, and the pause between two steps is their rest.
_Avoid_: Playlist, sequence

**Phase**:
One stretch of a timeline with its own completion rule: manual, timer, distance or round count. Each phase knows the part it comes from; a part is not a phase.
_Avoid_: Interval (an interval set is a group)

**Cue**:
A prompt the engine raises during a session (countdown, switch sides, next exercise) that each platform turns into sound, vibration or text.
_Avoid_: Notification, alert

### Devices

**Metric source**:
Anything that streams samples into a session; a treadmill today, a heart rate strap later.
_Avoid_: Sensor, integration

**Sample**:
One timestamped reading from a metric source: speed, incline, distance, heart rate or cadence. A session keeps them as readings, apart from its log (ADR 0035).
_Avoid_: Data point, packet

**Steps source**:
Where a steps count comes from: the phone pedometer (measured) or an estimate from a foot pod's cadence (calculated). Automatic prefers the measured one. The estimate uses the **stride length**, taken from the profile height until the user calibrates it.
_Avoid_: Step provider

**Signal quality**:
How steadily a device sends: its update rate, and its gaps (no reading for more than 3 seconds). A connected device silent for 10 seconds on a number it should send is **not sharing** it.
_Avoid_: Connection strength (that is the Bluetooth signal, a different thing)

### Profile

**Profile**:
What a person tells the app about themselves, all optional and kept on the phone: a display name, birthdate, pronouns, sex assigned at birth, goal, experience, resting heart rate. Body measurements are logged beside it, not inside it.
_Avoid_: Account (a Profile is not an account: it never leaves the phone), user data

**Body measurement**:
One dated weight or height entry in the person's log. Entries are only added or corrected, never summed, and each chart is drawn from them.
_Avoid_: Weigh-in record, vital

**Statistics**:
What You shows about the sessions done, as blocks (sessions and time, the time graph, the distance graph and the steps graph, then weight, longest run and full octopus) for one period. The period switch (7 days, 30 days, Year, All time) sets every block; Edit chooses which blocks show and in what order, kept on the phone. Derived from the sessions, never typed in.
_Avoid_: Stats page, dashboard, progress

**Weekly graphs**:
The three bar charts of Statistics, active time, distance and steps, each its own block with its own toggle in Edit (Time graph, Distance graph, Steps graph). Steps are the sessions' steps counts added up (measured or estimated from speed); a session without a count adds none, and a period with no steps says so in the card. Each has a bar per day for 7 and 30 days, per month for Year and per year for All time; the last bar is the current one. The info button at the card's top right holds the notes, and a period with no session shows Poulpy's empty state once, in place of the first graph that shows. In code, `PeriodBars`.

**Period**:
The span the statistics add up: the last 7 days, 30 days or year counting today, or everything. A session counts on the day it started.
_Avoid_: Range (the weight and height charts have a range), timeframe

**Badge**:
A mark of something done, shown on Achievements (opened from the motivation row on Home). A locked badge is only a "?" and is never named. Once earned a badge is never taken back, even if the session that earned it is deleted. First walk is a treadmill session with some distance at an average speed of 6.5 km/h or less, or, when no machine sent readings, a free walk or run recorded in Live or a session of a workout made only of walks and runs (Record and the catalog treat a walk and a run as one thing, so nothing tells them apart without readings); First record and Goal met stay locked until records and a weekly goal exist.
_Avoid_: Trophy, medal, streak reward

**Unit system**:
Metric or imperial, chosen once in Settings. Everything is stored metric (kg, cm, km) and converted only for display and input, so switching never changes a stored value.
_Avoid_: Locale, measurement preference

**Pain window**:
The time after the person says where it hurts (pain or rehab) during which Poulpy stays on the blue side, in the Patched up pose, and no entry counts as missed. 72 hours by default, or 1 week, 2 weeks, or until the person clears it; setting it again starts the time over.
_Avoid_: Injury mode, sick leave

**Body map**:
A front and a back muscle chart whose areas, left and right apart, light up: where it hurts today when picked, what an exercise works, and, as a heat map, how much a workout works each muscle. Skin has no fill, so it implies no skin tone.
_Avoid_: Anatomy picture, body diagram

**Body figure**:
Which of the two builds the body map is drawn in, Wider shoulders or Wider hips. A drawing choice only: not gender, not linked to sex assigned at birth, never used for estimates.
_Avoid_: Avatar, body type, male or female figure

**Pronouns**:
How the person wants to be addressed, used for French agreement and Poulpy's lines. Never inferred from a name or from sex assigned at birth.
_Avoid_: Gender (the app does not ask for it)

### Sharing and coaching

**Library**:
A person's own workouts and plans, catalog items they kept, and items shared with them.
_Avoid_: Collection, favourites

**Library entry**:
A shared workout or plan saved in a library, either synced to the author's latest version or as a copy.
_Avoid_: Bookmark, fork

**Workout file**:
A workout saved as a `.poulpyworkout` file to send to another guest, which opens it in the app to add a copy to their library.
_Avoid_: Backup

**Share card**:
A picture of a finished session (workout name, date, time, sets and any machine values, with Poulpy) sent through the phone's share sheet. It never shows heart rate, and it is a brag card, not a way to share the workout itself (that is the workout file).
_Avoid_: Screenshot, certificate

**FIT export**:
A finished session written as a `.fit` activity file, saved on the phone from the share sheet of a session (which also offers the session as an image), then uploaded on the websites: Garmin Connect's import page (connect.garmin.com/modern/import-data) and Strava's upload page (strava.com/upload/select). Opening the file in the Garmin Connect app does not import it: the app reads it as a course and asks for a point on a map (ADR 0011). Its FIT sport follows what the session holds: only walks and runs are running (treadmill running when a treadmill sent readings), anything else is strength training for Sets and cardio for Circuit. Strength sets carry their planned reps and weight; a walk or run writes a lap per phase and a record per sample.
_Avoid_: Sync, upload (nothing leaves the phone by itself)

**Coach link**:
The tie an athlete grants a coach, which the athlete can revoke at any time.
_Avoid_: Team, connection

### People

**Guest**:
A person using the app with no account; everything stays on their phone.
_Avoid_: Anonymous user, offline user

**Account**:
A person's identity on the server, made when a guest signs up; their phones and the website sync through it.
_Avoid_: User, profile (the profile is what the person tells the app about themselves)

**Confirmed email**:
An account's address once its owner has tapped the link sent to it; nothing leaves the phone before ([Accounts](docs/accounts.md)).
_Avoid_: Verified account, activated account

**Pending registration**:
An account whose email isn't confirmed yet; the admin's status lists them, and they leave the list once the link is opened ([The admin area](docs/admin.md#status)).
_Avoid_: Unverified user, inactive account

**Sign-in**:
One phone or browser signed in to an account, named by its device, with its own tokens; revoking a token or reusing a refresh token ends it alone.
_Avoid_: Session (a session is a workout done), login

**Outbox**:
The changes a signed-in phone has made and not yet pushed to the account; signing out waits for it to be empty ([Sync](docs/sync.md)).
_Avoid_: Queue, pending uploads

**Cursor**:
Where a phone's last pull stopped: a number counting every change the server stored for the account, never a time.
_Avoid_: Last sync date, timestamp

**Caller**:
Whoever an API request comes from, as the server sees it: an account, the client it comes through and that client's scopes.
_Avoid_: Principal, user

**Scope**:
One right a token grants, named `resource:action` (`sessions:read`).
_Avoid_: Permission, role (a role, like admin, belongs to the account)

**Server setting**:
A value an admin changes in the admin without a deploy, such as the from-address of the emails; it wins over its default from the environment. Secrets, like the SMTP password, are never one ([The admin area](docs/admin.md#settings)).
_Avoid_: Config, preference (a preference belongs to a person)

**Personal access token**:
A token a person makes in Settings for their own scripts or the MCP server: named, scoped, with an expiry, revocable.
_Avoid_: API key

### Poulpy

**Poulpy**:
The coach mascot, a reversible plush octopus: blue side when the plan is on track, ember side when a session slipped.
_Avoid_: Avatar, character, octopus

**Mood**:
Poulpy's feeling, one of six shades: proud, happy, recovering on the blue side; annoyed, grumpy, fuming on the ember side.
_Avoid_: State, emotion

**Pose**:
A full drawing of Poulpy for a moment that matters (Champion, Straining, Sleeping...), as opposed to a plain mood portrait.
_Avoid_: Sticker, illustration

**Tentacle**:
One of the eight segments of Poulpy's ring; each finished session lights one, and a lit tentacle never goes dark.
_Avoid_: Point, star, streak

**Full octopus**:
All eight tentacles lit, which shows the Champion pose and starts a new ring.
_Avoid_: Level, badge
