package ch.coachpoulpy.shared

import ch.coachpoulpy.catalog.Catalog
import ch.coachpoulpy.core.model.Equipment
import ch.coachpoulpy.core.model.Exercise
import ch.coachpoulpy.core.model.ExerciseFocus
import ch.coachpoulpy.core.model.SessionPlan
import ch.coachpoulpy.data.local.LocalStore
import ch.coachpoulpy.data.local.logEvents
import ch.coachpoulpy.data.local.sessionPlan
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** How long a session lasted, as the Duration sheet lists it. A lower bound is in, an upper bound out: 30 minutes is "30 to 45". */
enum class DurationRange(private val fromMinutes: Int, private val untilMinutes: Int?) {
    UNDER_20(0, 20),
    FROM_20_TO_30(20, 30),
    FROM_30_TO_45(30, 45),
    OVER_45(45, null);

    internal operator fun contains(activeSeconds: Long): Boolean =
        activeSeconds >= fromMinutes * 60L && (untilMinutes == null || activeSeconds < untilMinutes * 60L)
}

/** How far a session went, in kilometres, as the Distance sheet lists it. Bounds count as in [DurationRange]. */
enum class DistanceRange(private val fromKm: Int, private val untilKm: Int?) {
    UNDER_3(0, 3),
    FROM_3_TO_5(3, 5),
    FROM_5_TO_10(5, 10),
    OVER_10(10, null);

    internal operator fun contains(meters: Double): Boolean =
        meters >= fromKm * 1000.0 && (untilKm == null || meters < untilKm * 1000.0)
}

/**
 * What the diary's search narrows the past to. Inside one filter a session needs any ticked item; across filters it needs
 * all of them. An empty set is a filter that is off.
 */
data class DiaryFilters(
    val equipment: Set<Equipment> = emptySet(),
    val focus: Set<ExerciseFocus> = emptySet(),
    /** Body map zones by area name without a side (`pectoral`), as [Zones.zones] gives them. */
    val zones: Set<String> = emptySet(),
    val durations: Set<DurationRange> = emptySet(),
    val distances: Set<DistanceRange> = emptySet(),
) {
    val isEmpty: Boolean get() = equipment.isEmpty() && focus.isEmpty() && zones.isEmpty() && durations.isEmpty() && distances.isEmpty()
}

/** The sessions that match, by day, newest first: [entries] hold only [DiaryEntry.DayHeading] and [DiaryEntry.Session]. */
data class DiaryResults(val entries: List<DiaryEntry>, val count: Int, val countLabel: String)

/**
 * Search and filters over the diary's past sessions: a query on the session's name and the names of its exercises, and the
 * library's Equipment, Focus and Zones filters plus Duration and Distance. Exercises, their muscles and their focus are read
 * from each session's own plan (ADR 0035), so a deleted workout or a renamed exercise changes nothing; only the equipment an
 * exercise needs is looked up in the [catalog], and an exercise the catalog no longer has just has none.
 */
class DiarySearchModel internal constructor(
    rows: List<SessionRow>,
    planOf: (String) -> SessionPlan?,
    private val catalog: Catalog,
    languageCode: String,
    private val now: Instant,
    private val zone: TimeZone,
    private val delete: (String) -> Unit = {},
) {
    private val labels = Labels(languageCode)
    private val entries = rows.map { Entry(it, planOf(it.id), catalog) }

    /** What the Equipment sheet lists: the equipment some session used, "No equipment" first, each with its sessions. */
    val equipmentOptions: List<EquipmentOption> = Equipment.entries
        .filter { it != Equipment.MAT }
        .mapNotNull { item ->
            val count = entries.count { entry -> entry.exercises.any { it.mentions(item) } }
            if (count == 0) null else EquipmentOption(item, labels.equipment(item), count, labels.sessions(count))
        }

    /** What the Focus sheet lists, in order; one no session has is left out. */
    val focusOptions: List<FilterOption<ExerciseFocus>> = ExerciseFocus.entries.mapNotNull { item ->
        val count = entries.count { item in it.focus }
        if (count == 0) null else FilterOption(item, labels.focus(item), count, labels.sessions(count))
    }

    /** What the Duration sheet lists: every range, with how many sessions fall in it. */
    val durationOptions: List<FilterOption<DurationRange>> = DurationRange.entries.map { range ->
        val count = entries.count { it.row.activeSeconds in range }
        FilterOption(range, labels.durationRange(range), count, labels.sessions(count))
    }

    /** What the Distance sheet lists: every range, with how many sessions fall in it. */
    val distanceOptions: List<FilterOption<DistanceRange>> = DistanceRange.entries.map { range ->
        val count = entries.count { entry -> entry.row.distanceMeters?.let { it in range } == true }
        FilterOption(range, labels.distanceRange(range), count, labels.sessions(count))
    }

    /** Deletes a session opened from the results, for Swift; open a new search model afterwards so it is gone from the list. */
    fun deleteSession(sessionId: String) = delete(sessionId)

    /** The sessions matching [query] (every word of it, in any order, in the session's name or an exercise's) and [filters]. */
    fun filter(query: String = "", filters: DiaryFilters = DiaryFilters()): DiaryResults {
        val words = SearchText.words(query)
        val matching = entries.filter { it.matches(words, filters) }.map { it.row }
        val days = diaryTimeline(matching, now, zone).filter { it is DiaryEntry.DayHeading || it is DiaryEntry.Session }
        return DiaryResults(days, matching.size, labels.sessions(matching.size))
    }

    companion object {
        /** The model over every finished session [store] holds now. */
        internal fun of(store: LocalStore, catalog: Catalog, languageCode: String, clock: Clock = Clock.System, zone: TimeZone = TimeZone.currentSystemDefault()): DiarySearchModel {
            val labels = Labels(languageCode)
            val rows = store.finishedSessionsNow().mapNotNull { session -> session.realTotals?.let { sessionRow(session, it, labels) } }
            return DiarySearchModel(rows, { id -> store.sessionPlan(id)?.run(store.logEvents(id)) }, catalog, languageCode, clock.now(), zone, store::deleteSession)
        }
    }

    private class Entry(val row: SessionRow, plan: SessionPlan?, catalog: Catalog) {
        private val name = SearchText.fold(row.title)
        private val nameWords = SearchText.words(row.title)

        val exercises: List<Used> = plan?.exercises.orEmpty().map { planned ->
            val exercise = catalog[planned.slug]
            Used(
                exercise = exercise,
                words = (planned.name?.all.orEmpty() + exercise?.name?.all.orEmpty() + exercise?.aliases?.all.orEmpty())
                    .flatMap(SearchText::words),
                focus = planned.focus,
                zones = BodyMap.worked(planned.muscleGroups).map { it.removeSuffix("-left").removeSuffix("-right") }.toSet(),
            )
        }
        val focus: Set<ExerciseFocus> = exercises.flatMap { it.focus }.toSet()

        fun matches(words: List<String>, filters: DiaryFilters): Boolean =
            words.all { word -> word in name || nameWords.any { it.startsWith(word) } || exercises.any { used -> used.words.any { it.startsWith(word) } } } &&
                (filters.equipment.isEmpty() || exercises.any { it.uses(filters.equipment) }) &&
                (filters.focus.isEmpty() || focus.any { it in filters.focus }) &&
                (filters.zones.isEmpty() || exercises.any { used -> used.zones.any { it in filters.zones } }) &&
                (filters.durations.isEmpty() || filters.durations.any { row.activeSeconds in it }) &&
                (filters.distances.isEmpty() || row.distanceMeters?.let { meters -> filters.distances.any { meters in it } } == true)
    }

    /** One exercise of a session: what to match a query against, and what the filters read. [exercise] is null when the catalog lacks it. */
    private class Used(val exercise: Exercise?, val words: List<String>, val focus: List<ExerciseFocus>, val zones: Set<String>) {
        /** The same rule as the library's Equipment filter: every need is ticked and something ticked is used, or nothing is needed. */
        fun uses(ticked: Set<Equipment>): Boolean {
            val exercise = exercise ?: return false
            return (Equipment.BODYWEIGHT in ticked && exercise.equipment.isEmpty()) ||
                (exercise.fits(ticked) && exercise.allEquipment.any { it in ticked })
        }

        fun mentions(item: Equipment): Boolean {
            val exercise = exercise ?: return false
            return if (item == Equipment.BODYWEIGHT) exercise.equipment.isEmpty() else item in exercise.allEquipment
        }
    }
}
