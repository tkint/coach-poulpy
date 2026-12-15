@file:OptIn(kotlin.time.ExperimentalTime::class)

package ch.coachpoulpy.android.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import ch.coachpoulpy.android.R
import ch.coachpoulpy.shared.AppGraph
import ch.coachpoulpy.shared.DevicesModel
import ch.coachpoulpy.shared.LiveDataCardUi
import ch.coachpoulpy.shared.LiveDataDetailsUi
import ch.coachpoulpy.shared.Origin
import ch.coachpoulpy.shared.Quantity
import ch.coachpoulpy.shared.RowKind
import ch.coachpoulpy.shared.SourceRowUi
import ch.coachpoulpy.shared.StepCounter
import ch.coachpoulpy.shared.UnitSystem
import ch.coachpoulpy.shared.Units
import java.text.NumberFormat
import kotlin.coroutines.resume
import kotlin.time.Clock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Settings › Devices › Data sources: one card per reading, every device that sends it, one source picked. */
@Composable
fun LiveDataScreen(graph: AppGraph, onBack: () -> Unit, onOpen: (DeviceRoute) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val model = remember(graph) { graph.devices(AppPreferences(context)) }
    val state by model.state.collectAsStateWithLifecycle()
    val units by graph.settings(AppPreferences(context)).state.collectAsStateWithLifecycle()
    val stride = model.stride.meters

    SubPage(stringResource(R.string.devices_dataSources), null, onBack, modifier, topPadding = PoulpySpace.md, spacing = 12.dp) {
        state.liveData.forEach { card ->
            SourceCard(
                title = card.title(),
                live = card.rows.any { it.connected },
                onHeader = if (card.hasDetails) ({ onOpen(DeviceRoute.LiveDataDetails(card.quantity)) }) else null,
            ) {
                card.rows.forEach { row -> SourceRow(card.quantity, row, units.units, stride) { model.setSource(card.quantity, row.key) } }
                if (card.rows.isEmpty()) NoSourceRow(card.quantity)
            }
        }
    }
}

/** A reading nothing sends yet: what can, so the screen shows everything the app reads. */
@Composable
private fun NoSourceRow(quantity: Quantity) {
    Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = PoulpySpace.md, vertical = PoulpySpace.sm)) {
        Text(stringResource(R.string.devices_noSource), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(quantity.canSend), fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What can send each reading, for a card with no source yet. */
private val Quantity.canSend: Int
    get() = when (this) {
        Quantity.SPEED -> R.string.devices_noSourceSpeed
        Quantity.HEART_RATE -> R.string.devices_noSourceHeartRate
        Quantity.CADENCE -> R.string.devices_noSourceCadence
        Quantity.INCLINE -> R.string.devices_noSourceIncline
        Quantity.ENERGY -> R.string.devices_noSourceEnergy
        Quantity.POWER -> R.string.devices_noSourcePower
        Quantity.STEPS -> R.string.devices_noSourceSteps
    }

/** One number's details: pick the source, compare the devices over the last minute, and for steps the stride length. */
@Composable
fun LiveDataDetailsScreen(graph: AppGraph, quantity: Quantity, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val model = remember(graph) { graph.devices(AppPreferences(context)) }
    val state by model.state.collectAsStateWithLifecycle()
    val units by graph.settings(AppPreferences(context)).state.collectAsStateWithLifecycle()
    // The state changes with every reading, so the details follow it.
    val details = remember(state) { model.details(quantity) }
    if (details == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    var calibrating by remember { mutableStateOf(false) }
    val steps = quantity == Quantity.STEPS

    SubPage(
        details.card.title(),
        stringResource(if (steps) R.string.devices_stepsSub else R.string.devices_detailsSub),
        onBack,
        modifier,
        topPadding = PoulpySpace.md,
        spacing = 12.dp,
    ) {
        SourceCard(title = stringResource(R.string.devices_sourceCard), live = true, onHeader = null) {
            details.card.rows.forEach { row -> SourceRow(quantity, row, units.units, details.strideMeters) { model.setSource(quantity, row.key) } }
        }
        SourceCard(title = stringResource(if (steps) R.string.devices_sinceStart else R.string.devices_last60), live = true, onHeader = null) {
            CompareChart(details, units.units)
            details.gap?.let { gap ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.devices_biggestGap), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val difference = formatValue(quantity, gap.difference, units.units, withUnit = true)
                    Text(
                        if (steps) stringResource(R.string.devices_gapSteps, difference, String.format(Locale.getDefault(), "%.1f", gap.percent)) else difference,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
        if (steps) {
            SectionLabel(R.string.devices_estimateLabel)
            OutlinedSurface(onClick = { calibrating = true }) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.devices_strideTitle), fontWeight = FontWeight.ExtraBold)
                        Text(
                            stringResource(if (details.strideCalibrated) R.string.devices_strideCalibrated else R.string.devices_strideFromHeight),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(details.strideMeters?.let { stride(it) } ?: "—", fontWeight = FontWeight.ExtraBold)
                    Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (calibrating) StrideDialog(model, details, onDismiss = { calibrating = false })
}

@Composable
private fun StrideDialog(model: DevicesModel, details: LiveDataDetailsUi, onDismiss: () -> Unit) {
    var distance by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.devices_strideCalibrate)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.devices_strideCalibrateBody))
                OutlinedTextField(distance, { distance = it; invalid = false }, label = { Text(stringResource(R.string.devices_strideDistance)) }, singleLine = true)
                OutlinedTextField(count, { count = it; invalid = false }, label = { Text(stringResource(R.string.devices_strideSteps)) }, singleLine = true)
                if (invalid) Text(stringResource(R.string.devices_strideInvalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val meters = distance.replace(',', '.').toDoubleOrNull()
                val steps = count.toIntOrNull()
                if (meters != null && steps != null && model.calibrateStride(steps, meters)) onDismiss() else invalid = true
            }) { Text(stringResource(R.string.devices_strideSave)) }
        },
        dismissButton = {
            Row {
                if (details.strideCalibrated) TextButton(onClick = { model.resetStride(); onDismiss() }) { Text(stringResource(R.string.devices_strideReset)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun SourceCard(title: String, live: Boolean, onHeader: (() -> Unit)?, content: @Composable () -> Unit) {
    OutlinedSurface {
        Column(Modifier.padding(PoulpySpace.md), verticalArrangement = Arrangement.spacedBy(PoulpySpace.xs)) {
            val header: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    if (live) LiveTag()
                    if (onHeader != null) Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (onHeader != null) Surface(onClick = onHeader, color = MaterialTheme.colorScheme.surface) { header() } else header()
            content()
        }
    }
}

@Composable
private fun LiveTag() {
    Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(PoulpyTheme.extraColors.success))
        Text(stringResource(R.string.devices_liveTag), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceRow(quantity: Quantity, row: SourceRowUi, units: UnitSystem, stride: Double?, onPick: () -> Unit) {
    val name = row.title()
    val shape = RoundedCornerShape(PoulpyRadius.sm)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (row.selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
            .selectable(selected = row.selected, role = Role.RadioButton, onClick = onPick)
            .heightIn(min = 52.dp)
            .padding(horizontal = PoulpySpace.md, vertical = PoulpySpace.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PoulpySpace.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            row.detail(stride)?.let { Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(
            row.value?.let { (if (row.origin == Origin.CALCULATED) "≈ " else "") + formatValue(quantity, it, units, withUnit = true) } ?: "—",
            fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
        )
        if (row.selected) Icon(Lucide.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SourceRowUi.title(): String = when (kind) {
    RowKind.AUTOMATIC -> stringResource(R.string.devices_sourceAutomatic)
    RowKind.DEVICE -> name
    RowKind.PHONE_PEDOMETER -> stringResource(R.string.devices_pedometerSource)
    RowKind.CADENCE_ESTIMATE -> stringResource(R.string.devices_estimateSource)
    RowKind.HEALTH_APP -> stringResource(R.string.you_healthConnect)
}

@Composable
private fun SourceRowUi.detail(stride: Double?): String? = when (kind) {
    RowKind.AUTOMATIC -> when (via) {
        RowKind.DEVICE -> name
        RowKind.PHONE_PEDOMETER -> stringResource(R.string.devices_pedometerSource)
        RowKind.CADENCE_ESTIMATE -> stringResource(R.string.devices_estimateSource)
        RowKind.HEALTH_APP -> stringResource(R.string.you_healthConnect)
        else -> null
    }
    RowKind.DEVICE -> if (!connected) stringResource(R.string.devices_statusIdle) else ageSeconds?.let { stringResource(R.string.devices_ageMeasured, age(it)) } ?: stringResource(R.string.devices_waitingMeasured)
    RowKind.PHONE_PEDOMETER -> stringResource(R.string.devices_pedometerDetail)
    RowKind.CADENCE_ESTIMATE -> stringResource(R.string.devices_estimateDetail, stride?.let { stride(it) } ?: "—")
    RowKind.HEALTH_APP -> stringResource(R.string.devices_healthDetail)
}

@Composable
private fun LiveDataCardUi.title(): String = stringResource(if (quantity == Quantity.SPEED) R.string.devices_cardSpeed else quantity.label)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompareChart(details: LiveDataDetailsUi, units: UnitSystem) {
    val quantity = details.card.quantity
    val points = details.series.flatMap { it.points }
    if (points.isEmpty()) return
    val values = points.map { display(quantity, it.value, units) }
    var low = values.min()
    var high = values.max()
    if (high - low < 1e-6) { low -= 1; high += 1 }
    val pad = (high - low) * 0.1
    low -= pad
    high += pad
    val end = points.maxOf { it.at.toEpochMilliseconds() }
    val window = LiveDataDetailsUi.WINDOW_SECONDS * 1000L
    // Steps count from the start of the session, so their chart spans it all; the others the last minute.
    val start = if (quantity == Quantity.STEPS) points.minOf { it.at.toEpochMilliseconds() } else end - window
    val span = (end - start).coerceAtLeast(1L)
    val chosen = MaterialTheme.colorScheme.primary
    val second = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.height(130.dp), verticalArrangement = Arrangement.SpaceBetween) {
            listOf(high, (high + low) / 2, low).forEach {
                Text(axis(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.size(6.dp))
        Canvas(Modifier.weight(1f).height(130.dp)) {
            listOf(0.1f, 0.5f, 0.9f).forEach { f -> drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1.dp.toPx()) }
            // The chosen source is drawn last, on top.
            details.series.sortedBy { it.chosen }.forEachIndexed { index, series ->
                val others = details.series.filterNot { it.chosen }
                val dashed = !series.chosen && others.indexOf(series) >= 1
                val color = if (series.chosen) chosen else second
                var previous: Offset? = null
                series.points.forEach { point ->
                    val x = ((point.at.toEpochMilliseconds() - start).toFloat() / span).coerceIn(0f, 1f) * size.width
                    val y = (1f - ((display(quantity, point.value, units) - low) / (high - low)).toFloat()) * size.height
                    val here = Offset(x, y)
                    previous?.let {
                        drawLine(
                            color, it, here, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
                            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())) else null,
                        )
                    }
                    previous = here
                }
            }
        }
    }
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        details.series.forEach { series ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(10.dp)) { drawCircle(if (series.chosen) chosen else second) }
                Spacer(Modifier.size(6.dp))
                Text(series.label(), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ch.coachpoulpy.shared.SourceSeriesUi.label(): String = when (key) {
    DevicesModel.PEDOMETER -> stringResource(R.string.devices_pedometerSource)
    DevicesModel.ESTIMATE -> stringResource(R.string.devices_estimateSource)
    DevicesModel.HEALTH_APP -> stringResource(R.string.you_healthConnect)
    else -> name
}

internal val Quantity.label: Int
    get() = when (this) {
        Quantity.SPEED -> R.string.quantity_speed
        Quantity.HEART_RATE -> R.string.quantity_heartRate
        Quantity.CADENCE -> R.string.quantity_cadence
        Quantity.INCLINE -> R.string.quantity_incline
        Quantity.ENERGY -> R.string.quantity_energy
        Quantity.POWER -> R.string.quantity_power
        Quantity.STEPS -> R.string.quantity_steps
    }

/** A value in the person's units, for the chart's scale. */
private fun display(quantity: Quantity, value: Double, units: UnitSystem): Double =
    if (quantity == Quantity.SPEED) Units.speed(value, units).value else value

internal fun formatValue(quantity: Quantity, value: Double, units: UnitSystem, withUnit: Boolean): String = when (quantity) {
    Quantity.SPEED -> Units.speed(value, units).let { "${decimal(it.value, it.decimals)}${if (withUnit) " " + it.unit else ""}" }
    Quantity.HEART_RATE -> decimal(value, 0) + if (withUnit) " bpm" else ""
    Quantity.CADENCE -> decimal(value, 0) + if (withUnit) " spm" else ""
    Quantity.INCLINE -> decimal(value, 1) + if (withUnit) " %" else ""
    Quantity.ENERGY -> decimal(value, 0) + if (withUnit) " kcal" else ""
    Quantity.POWER -> decimal(value, 0) + if (withUnit) " W" else ""
    Quantity.STEPS -> NumberFormat.getIntegerInstance().format(value.toLong())
}

private fun decimal(value: Double, decimals: Int) = String.format(Locale.getDefault(), "%.${decimals}f", value)

private fun axis(value: Double) = decimal(value, if (value >= 100) 0 else 1)

private fun stride(meters: Double) = decimal(meters, 2) + " m"

/** "0.4 s" under a minute, else "2 min". */
internal fun age(seconds: Double): String = if (seconds < 60) decimal(seconds, 1) + " s" else (seconds / 60).toInt().toString() + " min"

/**
 * The phone's step counter, feeding the steps quantity and You's Today. For Live it counts from when it started
 * listening this launch; every reading also goes to the day's steps by hour. Only while the person allowed physical
 * activity, which Live asks for when a recording starts and Today when the phone counts alone.
 * CLEANUP: #585 the count restarts with the app, not with each recording; tie it to Live's session when Live reports its start.
 */
internal object PhonePedometer {
    private var listener: SensorEventListener? = null
    private var baseline: Int? = null
    private var model: DevicesModel? = null

    /** Whether Live already offered to allow it since the app opened, so a refusal is not asked again at once. */
    var asked = false

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    private var day: StepCounter? = null

    /** One reading of the counter, for the background job; null when the phone has none or it doesn't answer. */
    suspend fun readOnce(context: Context): Long? {
        val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val counter = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        return withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { done ->
                val once = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        manager.unregisterListener(this)
                        if (done.isActive) done.resume(event.values[0].toLong())
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                manager.registerListener(once, counter, SensorManager.SENSOR_DELAY_NORMAL)
                done.invokeOnCancellation { manager.unregisterListener(once) }
            }
        }
    }

    /** Starts counting when allowed; [devices] and [counter] are kept so the permission answer can start it later with [start]. */
    fun start(context: Context, devices: DevicesModel? = null, counter: StepCounter? = null) {
        if (devices != null) model = devices
        if (counter != null) day = counter
        val model = model ?: return
        if (listener != null || !allowed(context)) return
        val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val counter = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        val steps = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // The sensor counts since the phone started; this session's steps start from the first reading.
                val total = event.values[0].toInt()
                val first = baseline ?: total.also { baseline = it }
                model.reportPedometer(total - first)
                day?.record(total.toLong(), Clock.System.now())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        listener = steps
        manager.registerListener(steps, counter, SensorManager.SENSOR_DELAY_NORMAL)
    }
}
