package ch.coachpoulpy.android.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import ch.coachpoulpy.android.R
import ch.coachpoulpy.shared.ChartScale
import ch.coachpoulpy.shared.BarUnit
import ch.coachpoulpy.shared.ChartBar
import ch.coachpoulpy.shared.PeriodBars
import ch.coachpoulpy.shared.StatBlock
import ch.coachpoulpy.shared.Units
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * One of You's Weekly graphs, each its own block: the active time chart or the distance chart, in a card with its own scale.
 * A bar per day, month or year following the period, the current one last in the stronger colour. The card has an info
 * button at its top right with the notes. With no session in the period the block shows Poulpy's empty state when [showEmpty]
 * (the first graph that shows) and nothing otherwise, so two graphs never repeat it.
 */
@Composable
internal fun WeeklyGraphCard(block: StatBlock, bars: PeriodBars, showEmpty: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val units = LocalUnitSystem.current
    if (bars.bars.all { it.sessions == 0 }) {
        if (showEmpty) WeeklyGraphsEmpty(modifier)
        return
    }
    val labels = bars.bars.map { barLabel(bars.unit, it, bars.bars.size > MANY_BARS) }
    val info = infoText(bars)
    if (block == StatBlock.STEPS_GRAPH) {
        val steps = bars.bars.map { it.steps.toDouble() }
        // Drawn like the time chart, in the primary blue.
        GraphCard(
            heading = stringResource(R.string.you_blockGraphSteps),
            title = stringResource(stepsTitle(bars.unit)),
            info = info,
            bars = bars.bars,
            labels = labels,
            values = steps,
            top = ChartScale.niceTop(steps.max()),
            tick = { compactCount(it) },
            empty = stringResource(R.string.you_graphsNoSteps),
            current = colors.primary,
            past = if (dark) PoulpyPalette.Lagoon800 else PoulpyPalette.Lagoon300,
            modifier = modifier,
        )
    } else if (block == StatBlock.TIME_GRAPH) {
        val context = LocalContext.current
        GraphCard(
            heading = stringResource(R.string.you_blockGraphTime),
            title = stringResource(timeTitle(bars.unit)),
            info = info,
            bars = bars.bars,
            labels = labels,
            values = bars.bars.map { it.activeSeconds.toDouble() },
            top = ChartScale.niceTopSeconds(bars.bars.maxOf { it.activeSeconds }).toDouble(),
            tick = { compactTime(context, it.toLong()) },
            empty = null,
            current = colors.primary,
            past = if (dark) PoulpyPalette.Lagoon800 else PoulpyPalette.Lagoon300,
            modifier = modifier,
        )
    } else {
        val distances = bars.bars.map { Units.distance(it.distanceMeters, units, 1).value }
        // Deep blue, not ember: ember is kept for Poulpy's grumpy side.
        GraphCard(
            heading = stringResource(R.string.you_blockGraphDistance),
            title = stringResource(distanceTitle(bars.unit), Units.distance(1000.0, units).unit),
            info = info,
            bars = bars.bars,
            labels = labels,
            values = distances,
            top = ChartScale.niceTop(distances.max()),
            tick = { value -> if (value % 1.0 == 0.0) String.format(Locale.getDefault(), "%.0f", value) else String.format(Locale.getDefault(), "%.1f", value) },
            empty = stringResource(R.string.you_graphsNoDistance),
            current = if (dark) PoulpyPalette.Lagoon100 else PoulpyPalette.Lagoon800,
            past = if (dark) PoulpyPalette.Neutral700 else PoulpyPalette.Neutral300,
            modifier = modifier,
        )
    }
}

/** Past this many bars the plot packs them tight and labels only every [LABEL_EVERY]th one, counting back from the current. */
private const val MANY_BARS = 12
private const val LABEL_EVERY = 7

/** One chart in its own card: the title and the info button, then the plot, or [empty] when it has nothing to draw. */
@Composable
private fun GraphCard(
    heading: String,
    title: String,
    info: String,
    bars: List<ChartBar>,
    labels: List<String>,
    values: List<Double>,
    top: Double,
    tick: (Double) -> String,
    empty: String?,
    current: Color,
    past: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var infoOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PoulpyRadius.lg),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { infoOpen = true }, modifier = Modifier.size(PoulpySize.touch)) {
                        Icon(Lucide.Info, contentDescription = stringResource(R.string.you_graphsInfo), modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = infoOpen, onDismissRequest = { infoOpen = false }) {
                        Column(Modifier.widthIn(max = 240.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(heading, style = MaterialTheme.typography.titleSmall)
                            Text(info, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
            Column(Modifier.padding(end = 12.dp)) {
                if (empty != null && values.all { it == 0.0 }) {
                    Text(empty, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                } else {
                    BarPlot(title, labels, values, top, tick, current, past)
                }
            }
        }
    }
}

/**
 * The plot: a scale on the left with gridlines at 0, half and the top, a bar per entry and its label below. The bar at
 * [currentIndex] takes the [current] colour; past many bars only every [labelEvery]th label shows, counting back from the last.
 */
@Composable
internal fun BarPlot(
    title: String,
    labels: List<String>,
    values: List<Double>,
    top: Double,
    tick: (Double) -> String,
    current: Color,
    past: Color,
    currentIndex: Int = values.lastIndex,
    labelEvery: Int = if (values.size > MANY_BARS) LABEL_EVERY else 1,
) {
    val colors = MaterialTheme.colorScheme
    val plotHeight = 96.dp
    val scaleWidth = 44.dp
    val grid = colors.outlineVariant
    val gap = if (values.size > MANY_BARS) 2.dp else 6.dp
    val description = values.indices.joinToString { "${labels[it]}: ${tick(values[it])}" }
    Column(Modifier.clearAndSetSemantics { contentDescription = "$title. $description" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(scaleWidth).height(plotHeight), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                listOf(top, top / 2, 0.0).forEach { value ->
                    Text(tick(value), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(plotHeight)
                    .drawBehind {
                        listOf(0f, 0.5f, 1f).forEach { fraction ->
                            val y = size.height * fraction
                            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                    },
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
                    values.forEachIndexed { index, v ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(if (v > 0) (plotHeight * (v / top).toFloat().coerceIn(0f, 1f)).coerceAtLeast(2.dp) else 0.dp)
                                .background(
                                    if (index == currentIndex) current else past,
                                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp),
                                ),
                        )
                    }
                }
            }
        }
        Row(Modifier.padding(start = scaleWidth + 8.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            labels.forEachIndexed { index, label ->
                Text(
                    if ((labels.lastIndex - index) % labelEvery == 0) label else "",
                    modifier = Modifier.weight(1f).wrapContentWidth(Alignment.CenterHorizontally, unbounded = true),
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The empty state: Poulpy and one line, in the same dashed box as the other empty places. */
@Composable
private fun WeeklyGraphsEmpty(modifier: Modifier) {
    EmptyState(
        title = stringResource(R.string.you_graphsEmptyTitle),
        body = stringResource(R.string.you_graphsEmptyBody),
        modifier = modifier.fillMaxWidth(),
        image = R.drawable.poulpy_mood_happy,
    )
}

/** An active time to the second, such as "4 s", "12 min 30 s" or "1 h 5 min": every unit that is not zero. */
@Composable
internal fun activeTime(seconds: Long): String {
    val context = LocalContext.current
    val parts = listOf(
        seconds / 3600 to R.string.you_timeHours,
        seconds % 3600 / 60 to R.string.history_minutes,
        seconds % 60 to R.string.you_timeSeconds,
    ).filter { (value, _) -> value > 0 }.map { (value, id) -> context.getString(id, value) }
    return parts.joinToString(" ").ifEmpty { context.getString(R.string.you_timeSeconds, 0L) }
}

/** The same to the second, short enough for a bar: "4 s", then "12:30", then "1:05:03". */
private fun compactTime(context: Context, seconds: Long): String {
    return when {
        seconds < 60 -> context.getString(R.string.you_timeSeconds, seconds)
        seconds < 3600 -> String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
        else -> String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds % 3600 / 60, seconds % 60)
    }
}

private fun timeTitle(unit: BarUnit): Int = when (unit) {
    BarUnit.DAY -> R.string.you_graphsTimeDay
    BarUnit.MONTH -> R.string.you_graphsTimeMonth
    BarUnit.YEAR -> R.string.you_graphsTimeYear
}

private fun stepsTitle(unit: BarUnit): Int = when (unit) {
    BarUnit.DAY -> R.string.you_graphsStepsDay
    BarUnit.MONTH -> R.string.you_graphsStepsMonth
    BarUnit.YEAR -> R.string.you_graphsStepsYear
}

/** A step count short enough for the scale: "800", "6k", "1.5k", "2M". */
internal fun compactCount(value: Double): String {
    val (scaled, suffix) = when {
        value >= 1_000_000 -> value / 1_000_000 to "M"
        value >= 1_000 -> value / 1_000 to "k"
        else -> value to ""
    }
    val digits = if (scaled % 1.0 == 0.0) 0 else 1
    return String.format(Locale.getDefault(), "%.${digits}f", scaled) + suffix
}

private fun distanceTitle(unit: BarUnit): Int = when (unit) {
    BarUnit.DAY -> R.string.you_graphsDistanceDay
    BarUnit.MONTH -> R.string.you_graphsDistanceMonth
    BarUnit.YEAR -> R.string.you_graphsDistanceYear
}

/** The short label under a bar: the weekday letter (the day of the month when there are many days), the month letter or the year. */
private fun barLabel(unit: BarUnit, bar: ChartBar, manyDays: Boolean): String {
    val date = Instant.ofEpochMilli(bar.startMillis).atZone(ZoneId.systemDefault())
    return when (unit) {
        BarUnit.DAY -> if (manyDays) date.dayOfMonth.toString() else date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
        BarUnit.MONTH -> date.month.getDisplayName(TextStyle.NARROW, Locale.getDefault())
        BarUnit.YEAR -> date.year.toString()
    }
}

/** What the info button says: the span the bars cover and how to read them. */
@Composable
private fun infoText(bars: PeriodBars): String {
    val first = bars.bars.first().startMillis
    val last = bars.bars.last().startMillis
    return when (bars.unit) {
        BarUnit.DAY -> stringResource(R.string.you_graphsInfoDay, shortDayMonth(first), shortDayMonth(last))
        BarUnit.MONTH -> stringResource(R.string.you_graphsInfoMonth, monthYear(first), monthYear(last))
        BarUnit.YEAR -> stringResource(R.string.you_graphsInfoYear, yearOf(first))
    }
}
