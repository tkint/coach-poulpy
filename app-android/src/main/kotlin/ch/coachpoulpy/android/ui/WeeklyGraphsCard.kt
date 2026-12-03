package ch.coachpoulpy.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import ch.coachpoulpy.android.R
import ch.coachpoulpy.shared.BarUnit
import ch.coachpoulpy.shared.ChartBar
import ch.coachpoulpy.shared.PeriodBars
import ch.coachpoulpy.shared.Units
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * You's Weekly graphs: active minutes and distance as bars, a bar per day, week, month or year following the period, the
 * current one last in the stronger colour. The info button at the top right holds the notes; with no session in the period
 * the card shows Poulpy's empty state instead.
 */
@Composable
internal fun WeeklyGraphsCard(bars: PeriodBars, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val units = LocalUnitSystem.current
    if (bars.bars.all { it.activeMinutes == 0 && it.distanceMeters == 0.0 }) {
        WeeklyGraphsEmpty(modifier)
        return
    }
    val unitName = Units.distance(1000.0, units).unit
    val labels = bars.bars.map { barLabel(bars.unit, it) }
    var infoOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PoulpyRadius.lg),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Box {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BarChart(
                    title = stringResource(minutesTitle(bars.unit)),
                    bars = bars.bars,
                    labels = labels,
                    value = { it.activeMinutes.toDouble() },
                    text = { it.toInt().toString() },
                    current = colors.primary,
                    past = if (dark) PoulpyPalette.Lagoon800 else PoulpyPalette.Lagoon300,
                    barHeight = 76,
                )
                // Deep blue, not ember: ember is kept for Poulpy's grumpy side.
                BarChart(
                    title = stringResource(distanceTitle(bars.unit), unitName),
                    bars = bars.bars,
                    labels = labels,
                    value = { Units.distance(it.distanceMeters, units, 1).value },
                    text = { String.format(Locale.getDefault(), "%.1f", it) },
                    current = if (dark) PoulpyPalette.Lagoon100 else PoulpyPalette.Lagoon800,
                    past = if (dark) PoulpyPalette.Neutral700 else PoulpyPalette.Neutral300,
                    barHeight = 56,
                )
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    labels.forEach { label ->
                        Text(
                            label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { infoOpen = true }, modifier = Modifier.size(PoulpySize.touch)) {
                    Icon(Lucide.Info, contentDescription = stringResource(R.string.you_graphsInfo), modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = infoOpen, onDismissRequest = { infoOpen = false }) {
                    Column(Modifier.widthIn(max = 240.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.you_blockGraphs), style = MaterialTheme.typography.titleSmall)
                        Text(infoText(bars), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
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

/** One bar per entry, the last one in the stronger colour, the value above each bar. */
@Composable
private fun BarChart(
    title: String,
    bars: List<ChartBar>,
    labels: List<String>,
    value: (ChartBar) -> Double,
    text: (Double) -> String,
    current: Color,
    past: Color,
    barHeight: Int,
) {
    val max = bars.maxOfOrNull(value)?.takeIf { it > 0 } ?: 1.0
    val description = bars.indices.joinToString { "${labels[it]}: ${text(value(bars[it]))}" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 40.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height((barHeight + 24).dp).clearAndSetSemantics { contentDescription = "$title. $description" },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            bars.forEachIndexed { index, bar ->
                val v = value(bar)
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.weight(1f))
                    if (v > 0) Text(text(v), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 3.dp)
                            .height((barHeight * (v / max)).dp.coerceAtLeast(2.dp))
                            .background(
                                if (index == bars.lastIndex) current else past,
                                RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp),
                            ),
                    )
                }
            }
        }
    }
}

private fun minutesTitle(unit: BarUnit): Int = when (unit) {
    BarUnit.DAY -> R.string.you_graphsMinutesDay
    BarUnit.WEEK -> R.string.you_graphsMinutesWeek
    BarUnit.MONTH -> R.string.you_graphsMinutesMonth
    BarUnit.YEAR -> R.string.you_graphsMinutesYear
}

private fun distanceTitle(unit: BarUnit): Int = when (unit) {
    BarUnit.DAY -> R.string.you_graphsDistanceDay
    BarUnit.WEEK -> R.string.you_graphsDistanceWeek
    BarUnit.MONTH -> R.string.you_graphsDistanceMonth
    BarUnit.YEAR -> R.string.you_graphsDistanceYear
}

/** The short label under a bar: the weekday letter, the day a week starts, the month letter or the year. */
private fun barLabel(unit: BarUnit, bar: ChartBar): String {
    val date = Instant.ofEpochMilli(bar.startMillis).atZone(ZoneId.systemDefault())
    return when (unit) {
        BarUnit.DAY -> date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
        BarUnit.WEEK -> date.dayOfMonth.toString()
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
        BarUnit.WEEK -> stringResource(R.string.you_graphsInfoWeek, shortDayMonth(first), shortDayMonth(last))
        BarUnit.MONTH -> stringResource(R.string.you_graphsInfoMonth, monthYear(first), monthYear(last))
        BarUnit.YEAR -> stringResource(R.string.you_graphsInfoYear, yearOf(first))
    }
}
