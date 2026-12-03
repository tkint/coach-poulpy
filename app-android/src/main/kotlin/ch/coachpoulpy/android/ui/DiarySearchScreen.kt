package ch.coachpoulpy.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.coachpoulpy.android.R
import ch.coachpoulpy.core.model.BodyFigure
import ch.coachpoulpy.core.model.Equipment
import ch.coachpoulpy.core.model.ExerciseFocus
import ch.coachpoulpy.shared.AppGraph
import ch.coachpoulpy.shared.DiaryEntry
import ch.coachpoulpy.shared.DiaryFilters
import ch.coachpoulpy.shared.DistanceRange
import ch.coachpoulpy.shared.DurationRange
import ch.coachpoulpy.shared.Zones

/** The sheet a filter chip of the diary's search opens. */
private enum class DiaryFilterSheet { EQUIPMENT, FOCUS, ZONES, DURATION, DISTANCE }

/**
 * Search and filters over the diary's past sessions, opened from the search button on Home's Past heading: a pill search
 * on the session's and its exercises' names, five filter chips (equipment, focus, zones, duration, distance) that each
 * open a sheet, the count line, then the sessions that match by day.
 */
@Composable
fun DiarySearchScreen(
    graph: AppGraph,
    language: String,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val model = remember(graph, language) { graph.diarySearch(language) }
    val figure = remember(graph, context) { graph.profile(AppPreferences(context)).profile.value.bodyFigure ?: BodyFigure.SHOULDERS }
    var query by rememberSaveable { mutableStateOf("") }
    var equipment by rememberSaveable(stateSaver = enumSetSaver<Equipment>()) { mutableStateOf(emptySet()) }
    var focus by rememberSaveable(stateSaver = enumSetSaver<ExerciseFocus>()) { mutableStateOf(emptySet()) }
    var picked by rememberSaveable(stateSaver = stringSetSaver) { mutableStateOf(emptySet()) }
    var durations by rememberSaveable(stateSaver = enumSetSaver<DurationRange>()) { mutableStateOf(emptySet()) }
    var distances by rememberSaveable(stateSaver = enumSetSaver<DistanceRange>()) { mutableStateOf(emptySet()) }
    var sheet by rememberSaveable { mutableStateOf<DiaryFilterSheet?>(null) }
    val filters = DiaryFilters(equipment, focus, Zones.zones(picked), durations, distances)
    val results = remember(model, query, filters) { model.filter(query, filters) }
    val clearFilters = {
        equipment = emptySet()
        focus = emptySet()
        picked = emptySet()
        durations = emptySet()
        distances = emptySet()
    }
    val show: @Composable (Int) -> String = { pluralStringResource(R.plurals.home_filterShow, it, it) }
    val colors = MaterialTheme.colorScheme

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 12.dp, top = PoulpySpace.xs), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack, stringResource(R.string.home_backToHome))
            Text(stringResource(R.string.home_searchSessions), style = MaterialTheme.typography.headlineSmall)
        }
        ListFilters(
            query = query,
            onQuery = { query = it },
            placeholder = stringResource(R.string.home_searchPlaceholder),
            label = stringResource(R.string.home_searchSessions),
            countLabel = results.countLabel,
            chips = {
                item {
                    FilterChipButton(
                        Lucide.Dumbbell, equipment.size, stringResource(R.string.exercises_equipment),
                        pluralStringResource(R.plurals.exercises_equipmentTicked, equipment.size, equipment.size),
                    ) { sheet = DiaryFilterSheet.EQUIPMENT }
                }
                item {
                    FilterChipButton(
                        Lucide.Target, focus.size, stringResource(R.string.exercises_focus),
                        pluralStringResource(R.plurals.exercises_focusTicked, focus.size, focus.size),
                    ) { sheet = DiaryFilterSheet.FOCUS }
                }
                item {
                    val zones = filters.zones.size
                    FilterChipButton(
                        Lucide.PersonStanding, zones, stringResource(R.string.exercises_zones),
                        pluralStringResource(R.plurals.exercises_zonesTicked, zones, zones),
                    ) { sheet = DiaryFilterSheet.ZONES }
                }
                item {
                    FilterChipButton(
                        Lucide.Timer, durations.size, stringResource(R.string.home_duration),
                        pluralStringResource(R.plurals.home_durationTicked, durations.size, durations.size),
                    ) { sheet = DiaryFilterSheet.DURATION }
                }
                item {
                    FilterChipButton(
                        Lucide.Route, distances.size, stringResource(R.string.home_distance),
                        pluralStringResource(R.plurals.home_distanceTicked, distances.size, distances.size),
                    ) { sheet = DiaryFilterSheet.DISTANCE }
                }
            },
            action = {
                if (!filters.isEmpty) {
                    TextButton(onClick = clearFilters) { Text(stringResource(R.string.home_clearFilters), fontWeight = FontWeight.ExtraBold) }
                }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(start = PoulpySpace.lg, end = PoulpySpace.lg, top = PoulpySpace.xs, bottom = PoulpySpace.xl),
            verticalArrangement = Arrangement.spacedBy(PoulpySpace.sm),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(results.entries, key = { entry -> if (entry is DiaryEntry.Session) "session:${entry.row.id}" else "day:${(entry as DiaryEntry.DayHeading).dateMillis}" }) { entry ->
                when (entry) {
                    is DiaryEntry.DayHeading -> RuledLabel(
                        if (entry.isToday) stringResource(R.string.history_todayDay, dayLabel(entry.dateMillis)) else dayLabel(entry.dateMillis),
                        color = if (entry.isToday) colors.primary else colors.onSurfaceVariant,
                    )
                    is DiaryEntry.Session -> SessionCard(entry.row, highlighted = false, diary = true) { onOpenSession(entry.row.id) }
                    else -> Unit
                }
            }
            if (results.count == 0) {
                item(key = "empty") {
                    val word = query.trim()
                    EmptyState(
                        title = if (word.isEmpty()) stringResource(R.string.home_noFit) else stringResource(R.string.home_nothingFor, word),
                        body = stringResource(if (word.isEmpty()) R.string.home_noFitHint else R.string.home_nothingHint),
                        button = stringResource(R.string.home_clearAll),
                        onClick = {
                            query = ""
                            clearFilters()
                        },
                        modifier = Modifier.padding(top = PoulpySpace.md),
                    )
                }
            }
        }
    }

    val close = { sheet = null }
    when (sheet) {
        null -> Unit
        DiaryFilterSheet.EQUIPMENT -> FilterOptionSheet(
            title = stringResource(R.string.exercises_equipment),
            hint = stringResource(R.string.home_equipmentHint),
            rows = model.equipmentOptions.map { OptionRow(it.equipment, it.label, it.countLabel) },
            ticked = equipment,
            fitting = { model.filter(query, filters.copy(equipment = it)).count },
            onApply = {
                equipment = it
                close()
            },
            onDismiss = close,
            showLabel = show,
        )
        DiaryFilterSheet.FOCUS -> FilterOptionSheet(
            title = stringResource(R.string.exercises_focus),
            hint = stringResource(R.string.home_focusHint),
            rows = model.focusOptions.map { OptionRow(it.value, it.label, it.countLabel) },
            ticked = focus,
            fitting = { model.filter(query, filters.copy(focus = it)).count },
            onApply = {
                focus = it
                close()
            },
            onDismiss = close,
            showLabel = show,
        )
        DiaryFilterSheet.ZONES -> ZonesSheet(
            figure = figure,
            language = language,
            picked = picked,
            fitting = { model.filter(query, filters.copy(zones = Zones.zones(it))).count },
            onApply = {
                picked = it
                close()
            },
            onDismiss = close,
            hint = stringResource(R.string.home_zonesHint),
            showLabel = show,
        )
        DiaryFilterSheet.DURATION -> FilterOptionSheet(
            title = stringResource(R.string.home_duration),
            hint = stringResource(R.string.home_durationHint),
            rows = model.durationOptions.map { OptionRow(it.value, it.label, it.countLabel) },
            ticked = durations,
            fitting = { model.filter(query, filters.copy(durations = it)).count },
            onApply = {
                durations = it
                close()
            },
            onDismiss = close,
            showLabel = show,
        )
        DiaryFilterSheet.DISTANCE -> FilterOptionSheet(
            title = stringResource(R.string.home_distance),
            hint = stringResource(R.string.home_distanceHint),
            rows = model.distanceOptions.map { OptionRow(it.value, it.label, it.countLabel) },
            ticked = distances,
            fitting = { model.filter(query, filters.copy(distances = it)).count },
            onApply = {
                distances = it
                close()
            },
            onDismiss = close,
            showLabel = show,
        )
    }
}
