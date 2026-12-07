@file:OptIn(kotlin.time.ExperimentalTime::class)

package ch.coachpoulpy.android.ui

import android.Manifest
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import ch.coachpoulpy.android.R
import ch.coachpoulpy.shared.AppGraph
import ch.coachpoulpy.shared.ChartScale
import ch.coachpoulpy.shared.DevicesModel
import ch.coachpoulpy.shared.StepsBarUnit
import ch.coachpoulpy.shared.StepsChart
import ch.coachpoulpy.shared.StepsPeriod
import ch.coachpoulpy.shared.TodayModel
import ch.coachpoulpy.shared.TodayState
import ch.coachpoulpy.shared.Units
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.text.NumberFormat
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Clock

/** Asked once a person closes the Health Connect row: the phone counts alone from then on. */
private const val PHONE_ONLY = "today.phoneOnly"

/** How often Today reads Health Connect again while You is on screen. */
private const val HEALTH_EVERY_MS = 60_000L

/**
 * Keeps [TodayModel] fed with Health Connect while the screen is started: read at once, then every minute, and
 * cleared when it is not connected, so the phone's own count shows instead.
 */
@Composable
private fun FollowHealthConnect(today: TodayModel, refresh: Int) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(today, refresh) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val day = runCatching { if (HealthConnect.connected(context)) HealthConnect.read(context) else null }.getOrNull()
                today.reportHealth(day)
                delay(HEALTH_EVERY_MS)
            }
        }
    }
}

/**
 * You's Today (#585): a glance card per reading, heart rate, steps, energy and distance. Until a health app is
 * connected, one slim row offers Health Connect; closing it keeps the phone's own count, which needs physical activity.
 */
@Composable
internal fun ColumnScope.TodaySection(graph: AppGraph, onSteps: () -> Unit) {
    val context = LocalContext.current
    val memory = remember { AppPreferences(context) }
    val today = remember(graph) { graph.today(memory) }
    val state by today.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableStateOf(0) }
    FollowHealthConnect(today, refresh)

    var phoneOnly by rememberSaveable { mutableStateOf(memory.getString(PHONE_ONLY) == "true") }
    val activity = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) PhonePedometer.start(context, graph.devices(memory), graph.stepCounter(memory))
    }
    val health = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { refresh++ }
    val offerHealth = !phoneOnly && state.stepsSource != TodayModel.HEALTH && HealthConnect.possible(context)

    SectionTitle(stringResource(R.string.you_today))
    if (offerHealth) {
        ConnectRow(
            onConnect = {
                if (HealthConnect.available(context)) {
                    health.launch(HealthConnect.permissions)
                } else {
                    try { context.startActivity(HealthConnect.installIntent()) } catch (_: ActivityNotFoundException) { }
                }
            },
            onClose = {
                phoneOnly = true
                memory.putString(PHONE_ONLY, "true")
                if (!PhonePedometer.allowed(context)) activity.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            },
        )
    }
    TodayCards(state, onSteps)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = PoulpySpace.xs),
    )
}

/** The slim Health Connect offer: one line, Connect, and a close button that keeps the phone only. */
@Composable
private fun ConnectRow(onConnect: () -> Unit, onClose: () -> Unit) {
    OutlinedSurface {
        Row(Modifier.padding(start = PoulpySpace.md, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.HeartHandshake, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(
                stringResource(R.string.you_todayConnectHealth),
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(horizontal = PoulpySpace.sm),
            )
            PoulpyButton(onClick = onConnect, kind = PoulpyButtonKind.Tonal, size = PoulpyButtonSize.Sm) {
                Text(stringResource(R.string.you_todayConnect))
            }
            IconButton(onClick = onClose, modifier = Modifier.size(PoulpySize.touch)) {
                Icon(Lucide.X, contentDescription = stringResource(R.string.you_todayPhoneOnly), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Heart rate and steps, then energy and distance, two to a row. */
@Composable
private fun TodayCards(state: TodayState, onSteps: () -> Unit) {
    val units = LocalUnitSystem.current
    val dash = "–"
    Column(verticalArrangement = Arrangement.spacedBy(PoulpySpace.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PoulpySpace.sm)) {
            GlanceCard(
                icon = Lucide.HeartPulse,
                label = stringResource(R.string.you_todayHeartRate),
                value = state.heartRate?.toString() ?: dash,
                unit = "bpm",
                line = state.restingHeartRate?.let { stringResource(R.string.you_todayResting, it.toString()) },
                onClick = null,
                modifier = Modifier.weight(1f),
            )
            val steps = state.steps
            GlanceCard(
                icon = Lucide.Footprints,
                label = stringResource(R.string.you_todaySteps),
                value = steps?.let { count(it.total) } ?: dash,
                unit = null,
                line = when {
                    steps == null -> stringResource(R.string.you_todayNotCounted)
                    steps.usualByNow != null -> stringResource(R.string.you_todayUsualByNow, count(steps.usualByNow!!))
                    else -> null
                },
                onClick = onSteps,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PoulpySpace.sm)) {
            GlanceCard(
                icon = Lucide.Flame,
                label = stringResource(R.string.you_todayEnergy),
                value = state.energyKcal?.toString() ?: dash,
                unit = "kcal",
                line = stringResource(if (state.stepsSource == TodayModel.HEALTH) R.string.you_todayActive else R.string.you_todayEnergyConnect),
                onClick = null,
                modifier = Modifier.weight(1f),
            )
            val distance = state.distanceMeters?.let { Units.distance(it, units, 1) }
            GlanceCard(
                icon = Lucide.Route,
                label = stringResource(R.string.you_todayDistance),
                value = distance?.value?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: dash,
                unit = distance?.unit ?: Units.distance(1000.0, units).unit,
                line = stringResource(R.string.you_todayWalked),
                onClick = null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GlanceCard(icon: ImageVector, label: String, value: String, unit: String?, line: String?, onClick: (() -> Unit)?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Column(Modifier.heightIn(min = 112.dp).padding(PoulpySpace.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = MaterialTheme.typography.headlineSmall, fontSize = 26.sp, lineHeight = 32.sp)
                if (unit != null) Text(" $unit", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            }
            if (line != null) Text(line, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariant)
        }
    }
    val shape = RoundedCornerShape(PoulpyRadius.md)
    val border = BorderStroke(1.dp, colors.outlineVariant)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = colors.surface, border = border) { content() }
    } else {
        Surface(modifier = modifier, shape = shape, color = colors.surface, border = border) { content() }
    }
}

private fun count(value: Long): String = NumberFormat.getIntegerInstance().format(value)

/**
 * Steps, opened from its Today card: Today / 7 days / 30 days / Year, the period's steps, today's distance and energy,
 * the chart, and the source, which opens Data sources.
 */
@Composable
fun StepsScreen(graph: AppGraph, onBack: () -> Unit, onSource: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val memory = remember { AppPreferences(context) }
    val today = remember(graph) { graph.today(memory) }
    val state by today.state.collectAsStateWithLifecycle()
    FollowHealthConnect(today, 0)
    var period by rememberSaveable { mutableStateOf(StepsPeriod.TODAY) }
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val chart = StepsChart.of(period, state.steps, state.stepsByDay, now)
    val units = LocalUnitSystem.current
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()

    SubPage(stringResource(R.string.quantity_steps), null, onBack, modifier, topPadding = PoulpySpace.sm, spacing = PoulpySpace.md) {
        StepsTabs(period) { period = it }
        Column(Modifier.fillMaxWidth().padding(top = PoulpySpace.md, bottom = PoulpySpace.xs), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(periodLabel(period)).uppercase(Locale.getDefault()), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(count(chart.total), style = MaterialTheme.typography.headlineLarge, fontSize = 48.sp, lineHeight = 56.sp)
            val usual = state.steps?.usualByNow
            Text(
                when {
                    period != StepsPeriod.TODAY -> stringResource(R.string.you_stepsPerDayAverage, count(chart.total / chart.steps.size))
                    usual != null -> stringResource(R.string.you_stepsUsualByThisTime, count(usual))
                    else -> stringResource(R.string.you_stepsUnit)
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceVariant,
            )
        }
        if (period == StepsPeriod.TODAY) {
            Row(horizontalArrangement = Arrangement.spacedBy(PoulpySpace.md)) {
                val distance = state.distanceMeters?.let { Units.distance(it, units, 1) }
                SmallStat(
                    stringResource(R.string.you_todayDistance),
                    distance?.let { String.format(Locale.getDefault(), "%.1f %s", it.value, it.unit) } ?: "–",
                    stringResource(R.string.you_stepsFromStride).takeIf { state.stepsSource != TodayModel.HEALTH },
                    Modifier.weight(1f),
                )
                SmallStat(
                    stringResource(R.string.you_todayEnergy),
                    state.energyKcal?.let { "$it kcal" } ?: "–",
                    stringResource(R.string.you_stepsActive),
                    Modifier.weight(1f),
                )
            }
        }
        OutlinedSurface {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val title = stringResource(chartTitle(chart.unit))
                Text(title, style = MaterialTheme.typography.labelLarge)
                val values = chart.steps.map { it.toDouble() }
                LinePlot(
                    title = title,
                    labels = chart.labels(),
                    values = values,
                    top = ChartScale.niceTop(values.maxOrNull()?.takeIf { it > 0 } ?: 1.0),
                    tick = { compactCount(it) },
                    line = colors.primary,
                    fill = if (dark) PoulpyPalette.Lagoon800 else PoulpyPalette.Lagoon300,
                    currentIndex = chart.currentIndex,
                    labelEvery = if (chart.unit == StepsBarUnit.HOUR) 1 else if (chart.steps.size > 12) 7 else 1,
                )
            }
        }
        SourceRow(state.stepsSource, onSource)
    }
}

/**
 * The Steps chart as a line: a point per hour, day or month up to now's, joined, with a light fill under it and now's
 * point marked. The scale and the labels are laid out as in the weekly graphs, each label under its point.
 */
@Composable
private fun LinePlot(
    title: String,
    labels: List<String>,
    values: List<Double>,
    top: Double,
    tick: (Double) -> String,
    line: Color,
    fill: Color,
    currentIndex: Int,
    labelEvery: Int,
) {
    val colors = MaterialTheme.colorScheme
    val plotHeight = 96.dp
    val scaleWidth = 44.dp
    val grid = colors.outlineVariant
    val surface = colors.surface
    val shown = values.take(currentIndex + 1)
    val description = shown.indices.joinToString { "${labels[it]}: ${tick(shown[it])}" }
    Column(Modifier.clearAndSetSemantics { contentDescription = "$title. $description" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(scaleWidth).height(plotHeight), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                listOf(top, top / 2, 0.0).forEach { value ->
                    Text(tick(value), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
            Canvas(Modifier.weight(1f).height(plotHeight)) {
                listOf(0f, 0.5f, 1f).forEach { fraction ->
                    val y = size.height * fraction
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                if (shown.isEmpty()) return@Canvas
                val step = size.width / values.size
                val points = shown.mapIndexed { index, v ->
                    Offset(step * (index + 0.5f), size.height * (1f - (v / top).toFloat().coerceIn(0f, 1f)))
                }
                val path = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val area = Path().apply {
                    addPath(path)
                    lineTo(points.last().x, size.height)
                    lineTo(points.first().x, size.height)
                    close()
                }
                drawPath(area, fill.copy(alpha = 0.5f))
                drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(surface, radius = 6.dp.toPx(), center = points.last())
                drawCircle(line, radius = 4.dp.toPx(), center = points.last())
            }
        }
        Row(Modifier.padding(start = scaleWidth + 8.dp)) {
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

@Composable
private fun StepsTabs(selected: StepsPeriod, onSelect: (StepsPeriod) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PoulpyRadius.md)).background(colors.surfaceVariant).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        StepsPeriod.entries.forEach { period ->
            val on = period == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = PoulpySize.chip)
                    .clip(RoundedCornerShape(PoulpyRadius.sm))
                    .background(if (on) colors.surface else colors.surfaceVariant)
                    .selectable(selected = on, onClick = { onSelect(period) }, role = Role.Tab)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(periodLabel(period)),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (on) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun periodLabel(period: StepsPeriod): Int = when (period) {
    StepsPeriod.TODAY -> R.string.you_today
    StepsPeriod.DAYS_7 -> R.string.you_period7
    StepsPeriod.DAYS_30 -> R.string.you_period30
    StepsPeriod.YEAR -> R.string.you_periodYear
}

private fun chartTitle(unit: StepsBarUnit): Int = when (unit) {
    StepsBarUnit.HOUR -> R.string.you_stepsPerHour
    StepsBarUnit.DAY -> R.string.you_graphsStepsDay
    StepsBarUnit.MONTH -> R.string.you_graphsStepsMonth
}

/** Hours every six (00, 06, 12, 18), days by their date, months by their first letters. */
private fun StepsChart.labels(): List<String> = starts.mapIndexed { index, start ->
    when (unit) {
        StepsBarUnit.HOUR -> if (index % 6 == 0) String.format(Locale.getDefault(), "%02d", index) else ""
        StepsBarUnit.DAY -> start.day.toString()
        StepsBarUnit.MONTH -> java.time.Month.of(start.month.ordinal + 1).getDisplayName(TextStyle.NARROW, Locale.getDefault())
    }
}

@Composable
private fun SmallStat(name: String, value: String, note: String?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier = modifier, shape = RoundedCornerShape(PoulpyRadius.md), color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = PoulpySpace.md, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontSize = 22.sp)
            if (note != null) Text(note, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariant)
        }
    }
}

/** Where the steps come from, opening Data sources. */
@Composable
private fun SourceRow(source: String?, onClick: () -> Unit) {
    val name = when (source) {
        TodayModel.HEALTH -> stringResource(R.string.you_healthConnect)
        DevicesModel.PEDOMETER -> stringResource(R.string.devices_pedometerSource)
        else -> null
    }
    OutlinedSurface(onClick = onClick) {
        Row(Modifier.padding(PoulpySpace.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(
                    if (source == TodayModel.HEALTH) Lucide.HeartHandshake else Lucide.Smartphone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.you_stepsSource), fontWeight = FontWeight.ExtraBold)
                if (name != null) {
                    Text(stringResource(R.string.you_stepsAutomatic, name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
