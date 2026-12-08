package ch.coachpoulpy.android.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.coachpoulpy.android.LiveRecordingService
import ch.coachpoulpy.android.R
import ch.coachpoulpy.shared.AppGraph
import ch.coachpoulpy.shared.BeltStatus
import ch.coachpoulpy.shared.FinishPromptUi
import ch.coachpoulpy.shared.FinishReason
import ch.coachpoulpy.shared.LiveChoice
import ch.coachpoulpy.shared.LiveConnection
import ch.coachpoulpy.shared.LiveMetric
import ch.coachpoulpy.shared.LiveModel
import ch.coachpoulpy.shared.LiveTile
import ch.coachpoulpy.shared.LiveUiState
import ch.coachpoulpy.shared.Measure
import ch.coachpoulpy.shared.PhaseResultUi
import ch.coachpoulpy.shared.RecordingUi
import ch.coachpoulpy.shared.SummaryUi
import ch.coachpoulpy.shared.UnitSystem
import ch.coachpoulpy.shared.Units
import java.util.Locale

/** The Live tab: every connected device's numbers together, the recorder under them, all on one screen. */
@Composable
fun LiveScreen(
    graph: AppGraph,
    language: String,
    onManageDevices: () -> Unit,
    modifier: Modifier = Modifier,
    /** Says whether the screen takes the whole display, tab bar included: a mixed workout plays full screen (#82). */
    onFullScreen: (Boolean) -> Unit = {},
    /** A pushed Live screen has a back chevron in its title row; null on the tab. */
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val memory = remember(context) { AppPreferences(context) }
    // Shared by the whole app: leaving the tab keeps the devices connected and the recording going.
    val model = remember(graph) { graph.live(memory, language) }
    val devices = remember(graph) { graph.devices(memory) }
    val state by model.state.collectAsStateWithLifecycle()
    val bluetooth = rememberBluetoothGate()
    // From now on each recording runs in the foreground service, with its notification.
    LaunchedEffect(model) { LiveRecordingService.follow(context, model) }

    // The phone stays awake while recording, as it sits on the treadmill's console.
    val view = LocalView.current
    DisposableEffect(state.recording != null) {
        view.keepScreenOn = state.recording != null
        onDispose { view.keepScreenOn = false }
    }
    // Opening the tab connects the added devices, without asking for anything.
    LaunchedEffect(devices) { if (bluetooth.isReady) devices.connectAutomatically() }

    // A workout that mixes walks and runs with other exercises plays full screen, with the treadmill numbers on top.
    val recording = state.recording
    val player = recording?.player
    LaunchedEffect(player != null) { onFullScreen(player != null) }
    DisposableEffect(Unit) { onDispose { onFullScreen(false) } }
    if (recording != null && player != null) {
        LiveWorkoutPlayer(state, recording, player, model, modifier)
        return
    }

    Column(
        modifier.fillMaxSize().padding(start = PoulpySpace.lg, end = PoulpySpace.lg, top = PoulpySpace.xs, bottom = PoulpySpace.md),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Lucide.ChevronLeft, contentDescription = stringResource(R.string.action_back)) }
            Text(stringResource(R.string.tab_live), style = tabTitleStyle(), modifier = Modifier.weight(1f))
            ConnectedChip(state.connectedCount, onManageDevices)
        }
        // No device found or connecting: the view shows read-only, with a card where the controls go.
        val nothingConnected = state.connection == LiveConnection.EMPTY && state.recording == null
        val connecting = state.connection == LiveConnection.CONNECTING && state.recording == null
        // The numbers and the steps scroll; the finish question and the recorder stay whole at the bottom.
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.belt in HALTED && state.waitingFor == null) BeltBanner(state.belt)
            if (state.tiles.isNotEmpty()) LivePanel(state.tiles) else if (state.connectedCount > 0) {
                Text(stringResource(R.string.live_waiting), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.recording?.let { if (it.steps.isNotEmpty() || it.restSeconds != null) SessionSteps(it, state.units) }
        }
        state.finishPrompt?.let { FinishCard(it, model) }
        when {
            nothingConnected -> NothingConnected(onManageDevices)
            connecting -> Connecting(state.connecting)
            else -> Recorder(state, model)
        }
    }
    state.summary?.let { SummaryDialog(it, state.units, onDismiss = model::clearSummary) }
}

@Composable
private fun ConnectedChip(count: Int, onClick: () -> Unit) {
    val success = PoulpyTheme.extraColors.success
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(PoulpyRadius.pill),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.height(36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (count > 0) success else MaterialTheme.colorScheme.outline))
            Spacer(Modifier.size(6.dp))
            Text(
                if (count > 0) pluralStringResource(R.plurals.live_connected, count, count) else stringResource(R.string.live_noneConnected),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun NothingConnected(onManageDevices: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(PoulpyRadius.lg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The error takes the loader's place: crimson with an icon.
            Icon(Lucide.CircleExclamationPoint, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
            Text(stringResource(R.string.live_emptyTitle), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(stringResource(R.string.live_emptyBody), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            PoulpyButton(onClick = onManageDevices, size = PoulpyButtonSize.Lg) {
                Text(stringResource(R.string.live_manageDevices))
            }
        }
    }
}

@Composable
private fun Connecting(names: List<String>) {
    Surface(
        shape = RoundedCornerShape(PoulpyRadius.lg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PoulpyLoader(size = 48.dp)
            Text(
                if (names.size == 1) stringResource(R.string.live_connectingOne, names.single()) else stringResource(R.string.live_connectingMany),
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun BeltBanner(belt: BeltStatus) {
    val extras = PoulpyTheme.extraColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(PoulpyRadius.lg)).background(extras.grumpyContainer).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Pause, contentDescription = null, tint = extras.grumpy, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(10.dp))
        Text(
            stringResource(if (belt == BeltStatus.PAUSED) R.string.treadmill_beltPaused else R.string.treadmill_beltStopped),
            color = extras.onGrumpyContainer,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** Speed and pace large, the rest two by two. Six small tiles at most, so the screen never scrolls. */
@Composable
internal fun LivePanel(tiles: List<LiveTile>) {
    val big = tiles.filter { it.metric == LiveMetric.SPEED || it.metric == LiveMetric.PACE }
    val small = (tiles - big.toSet()).take(6)
    Surface(shape = RoundedCornerShape(PoulpyRadius.lg), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (big.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    big.forEach { BigTile(it, Modifier.weight(1f)) }
                }
            }
            small.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { SmallTile(it, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BigTile(tile: LiveTile, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(PoulpyRadius.md), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(stringResource(tile.metric.label).uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
            Text(tile.formatted(), fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(tile.unit, style = MaterialTheme.typography.labelLarge)
            tile.source?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SmallTile(tile: LiveTile, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(PoulpyRadius.lg), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                listOfNotNull(stringResource(tile.metric.label), tile.source).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${tile.formatted()} ${tile.unit}".trim(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun Recorder(state: LiveUiState, model: LiveModel) {
    Surface(
        shape = RoundedCornerShape(PoulpyRadius.lg),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val recording = state.recording
            val waiting = state.waitingFor
            when {
                recording != null -> Recording(recording, state.units, model)
                waiting != null -> Waiting(waiting, model)
                else -> ChoicePicker(state, model)
            }
        }
    }
}

@Composable
private fun ChoicePicker(state: LiveUiState, model: LiveModel) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    // The recording notification needs asking on Android 13+; the answer changes nothing else.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // The phone's step counter needs physical activity allowed: asked once per launch, with the reason first, never blocking the recording.
    val steps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) PhonePedometer.start(context) }
    var explainSteps by rememberSaveable { mutableStateOf(false) }
    val start = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!PhonePedometer.allowed(context) && !PhonePedometer.asked) {
            PhonePedometer.asked = true
            explainSteps = true
        }
        model.startRecording(state.selected)
    }
    if (explainSteps) {
        AlertDialog(
            onDismissRequest = { explainSteps = false },
            text = { Text(stringResource(R.string.devices_stepsPermission)) },
            confirmButton = {
                TextButton(onClick = {
                    explainSteps = false
                    steps.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                }) { Text(stringResource(R.string.devices_stepsAllow)) }
            },
            dismissButton = { TextButton(onClick = { explainSteps = false }) { Text(stringResource(R.string.devices_stepsNotNow)) } },
        )
    }
    Text(
        stringResource(R.string.live_whatDoing).uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
    // One field showing the choice; the sheet holds the recent ones and every other.
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = PoulpySize.textField)
            .clip(RoundedCornerShape(PoulpyRadius.md))
            .border(1.5.dp, colors.outline, RoundedCornerShape(PoulpyRadius.md))
            .clickable(onClickLabel = stringResource(R.string.live_change)) { picking = true }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(state.choice?.name.orEmpty(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.ExtraBold)
            val note = state.choice?.note
            if (!note.isNullOrEmpty()) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Icon(Lucide.ChevronDown, contentDescription = null, tint = colors.onSurfaceVariant)
    }
    if (state.hasTreadmill) FollowMode(state.followTreadmill)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PoulpyButton(onClick = start, size = PoulpyButtonSize.Lg, modifier = Modifier.weight(1f)) {
            Text(stringResource(if (state.hasTreadmill && state.followTreadmill) R.string.live_waitTreadmill else R.string.treadmill_start))
        }
        if (state.hasTreadmill) FollowToggle(state.followTreadmill, model::setFollowTreadmill)
    }
    if (picking) {
        ChoiceSheet(state, onPick = { model.select(it); picking = false }, onDismiss = { picking = false })
    }
}

/** The recent choices, every treadmill walk and run, then the workouts, one tap to pick. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSheet(state: LiveUiState, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = PoulpySpace.lg, end = PoulpySpace.lg, bottom = 28.dp).selectableGroup()) {
            Text(stringResource(R.string.live_whatDoing), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            listOf(
                R.string.live_groupRecent to state.recent,
                R.string.live_groupWalking to state.walking,
                R.string.live_groupRunning to state.running,
                R.string.live_groupWorkouts to state.workouts,
            ).forEach { (title, choices) ->
                if (choices.isEmpty()) return@forEach
                Text(
                    stringResource(title).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
                )
                choices.forEach { choice ->
                    val on = choice.key == state.selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(PoulpyRadius.md))
                            .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .selectable(selected = on, role = Role.RadioButton) { onPick(choice.key) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(choice.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.ExtraBold)
                            if (choice.note.isNotEmpty()) {
                                Text(choice.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        RadioButton(selected = on, onClick = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun Recording(recording: RecordingUi, units: UnitSystem, model: LiveModel) {
    val statusColor = if (recording.paused) PoulpyTheme.extraColors.grumpy else MaterialTheme.colorScheme.error
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.live_sessionTime), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(clock(recording.elapsedSeconds), fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold)
        }
        Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
        Spacer(Modifier.size(6.dp))
        Text(
            stringResource(if (recording.paused) R.string.treadmill_paused else R.string.live_recording),
            color = statusColor,
            fontWeight = FontWeight.ExtraBold,
        )
    }
    if (recording.freeRun) {
        // The step under way, or the rest after ending one.
        val rest = recording.restSeconds
        Text(
            if (rest != null) {
                "${stringResource(R.string.treadmill_rest)} · ${clock(rest)}"
            } else {
                "${stringResource(R.string.live_step, recording.phaseNumber)} · ${clock(recording.stepElapsedSeconds)}"
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
    } else {
        val parts = listOfNotNull(
            stringResource(R.string.treadmill_phase, recording.phaseNumber, recording.phaseCount),
            if (recording.isRest) stringResource(R.string.treadmill_rest) else null,
            recording.targetSpeedKmh?.let { stringResource(R.string.treadmill_targetSpeed, measure(Units.speed(it, units))) },
            recording.targetDistanceMeters?.let { stringResource(R.string.treadmill_targetDistance, it.toInt()) },
        )
        Row {
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            recording.phaseRemainingSeconds?.let { Text(stringResource(R.string.treadmill_remaining, clock(it)), style = MaterialTheme.typography.bodyMedium) }
        }
    }
    // Recording: only Pause (and Skip in a workout). Paused: Resume, End step or Finish.
    if (recording.paused) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PoulpyButton(onClick = model::resumeRecording, kind = PoulpyButtonKind.Secondary, size = PoulpyButtonSize.Lg, modifier = Modifier.weight(1f)) {
                Icon(Lucide.Play, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.treadmill_resume))
            }
            PoulpyButton(
                onClick = model::endStep,
                kind = PoulpyButtonKind.Secondary,
                size = PoulpyButtonSize.Lg,
                enabled = recording.restSeconds == null,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.live_endStep)) }
        }
        PoulpyButton(onClick = model::stopRecording, size = PoulpyButtonSize.Lg, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.treadmill_stop)) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PoulpyButton(onClick = model::pauseRecording, kind = PoulpyButtonKind.Secondary, size = PoulpyButtonSize.Lg, modifier = Modifier.weight(1f)) {
                Icon(Lucide.Pause, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.treadmill_pause))
            }
            if (!recording.freeRun) {
                PoulpyButton(onClick = model::skipPhase, kind = PoulpyButtonKind.Secondary, size = PoulpyButtonSize.Lg, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.treadmill_skip)) }
            }
        }
    }
}

/** The steps done so far in this session, each with its own time, and the rest between them. */
@Composable
private fun SessionSteps(recording: RecordingUi, units: UnitSystem) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(PoulpyRadius.lg), color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.live_stepsTitle).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() },
            )
            recording.steps.forEach { step ->
                StepLine(stepTitle(step), stepParts(step, units))
                step.restAfterSeconds?.takeIf { it > 0 }?.let { StepLine(stringResource(R.string.treadmill_rest), clock(it), muted = true) }
            }
            val rest = recording.restSeconds
            if (rest != null) {
                StepLine(stringResource(R.string.treadmill_rest), clock(rest), muted = true, current = true)
            } else {
                StepLine(stringResource(R.string.live_step, recording.phaseNumber), clock(recording.stepElapsedSeconds), current = true)
            }
        }
    }
}

@Composable
private fun StepLine(title: String, detail: String, muted: Boolean = false, current: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val color = if (muted) colors.onSurfaceVariant else colors.onSurface
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (current) colors.primary else colors.surface))
        Spacer(Modifier.size(8.dp))
        Text(title, color = color, fontWeight = if (current) FontWeight.ExtraBold else FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(detail, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun stepTitle(step: PhaseResultUi): String =
    if (step.isRest) stringResource(R.string.treadmill_rest) else stringResource(R.string.live_step, step.phaseNumber)

@Composable
private fun stepParts(step: PhaseResultUi, units: UnitSystem): String = listOfNotNull(
    clock(step.durationSeconds),
    step.distanceMeters?.let { measure(Units.distance(it, units)) },
    step.averageSpeedKmh?.let { measure(Units.speed(it, units)) },
    step.onTargetPercent?.let { stringResource(R.string.treadmill_summaryOnTarget, it) },
).joinToString(" · ")

/** Which mode Start is in, auto or manual, with what each does behind the info button. */
@Composable
private fun FollowMode(on: Boolean) {
    var info by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (on) R.string.live_modeAuto else R.string.live_modeManual),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { info = true }, modifier = Modifier.size(40.dp)) {
            Icon(Lucide.Info, contentDescription = stringResource(R.string.live_modeInfoLabel), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            confirmButton = { TextButton(onClick = { info = false }) { Text(stringResource(R.string.action_done)) } },
            title = { Text(stringResource(R.string.live_followTreadmill)) },
            text = { Text(stringResource(R.string.live_modeInfo)) },
        )
    }
}

/** A square button next to Start: on, the recording follows the treadmill. */
@Composable
private fun FollowToggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(PoulpyRadius.md),
        // Filled when on, outlined with a crossed-out icon when off, so the state reads at a glance.
        color = if (on) colors.primary else colors.surface,
        contentColor = if (on) colors.onPrimary else colors.onSurfaceVariant,
        border = if (on) null else BorderStroke(1.5.dp, colors.outline),
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(PoulpyRadius.md))
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(if (on) Lucide.RefreshCw else Lucide.RefreshCwOff, contentDescription = stringResource(R.string.live_followTreadmill))
        }
    }
}

/** Start was tapped with the belt still: the recording begins when the belt moves. */
@Composable
private fun Waiting(choice: LiveChoice, model: LiveModel) {
    Row(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(40.dp), strokeWidth = 4.dp)
        Spacer(Modifier.size(14.dp))
        Column {
            Text(stringResource(R.string.live_waitingTitle), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text(
                stringResource(R.string.live_waitingBody, choice.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PoulpyButton(onClick = model::cancelWaiting, kind = PoulpyButtonKind.Secondary, size = PoulpyButtonSize.Lg, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
        PoulpyButton(onClick = model::startNow, kind = PoulpyButtonKind.Secondary, size = PoulpyButtonSize.Lg, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.live_startNow)) }
    }
}

/** The treadmill went quiet or away for long, or the app was closed mid-recording: blue, never a reproach. */
@Composable
internal fun FinishCard(prompt: FinishPromptUi, model: LiveModel) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(PoulpyRadius.lg), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Lucide.Clock, contentDescription = null, tint = colors.primary, modifier = Modifier.size(26.dp))
                Spacer(Modifier.size(12.dp))
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    val lost = prompt.reason == FinishReason.TREADMILL_LOST
                    Text(
                        stringResource(
                            when (prompt.reason) {
                                FinishReason.TREADMILL_LOST -> R.string.live_finishLostTitle
                                FinishReason.APP_CLOSED -> R.string.live_finishClosedTitle
                                else -> R.string.live_finishStillTitle
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        when (prompt.reason) {
                            FinishReason.BELT_STOPPED ->
                                stringResource(R.string.live_finishStoppedBody, prompt.autoFinishMinutes, clock(prompt.endsAtSeconds))
                            FinishReason.APP_CLOSED ->
                                stringResource(R.string.live_finishClosedBody, clock(prompt.endsAtSeconds), prompt.autoFinishMinutes)
                            else -> stringResource(
                                if (lost) R.string.live_finishLostBody else R.string.live_finishStillBody,
                                prompt.sinceMinutes,
                                prompt.autoFinishMinutes,
                                clock(prompt.endsAtSeconds),
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PoulpyButton(onClick = model::keepGoing, kind = PoulpyButtonKind.Secondary, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.live_keepGoing)) }
                PoulpyButton(onClick = model::stopRecording, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.treadmill_stop)) }
            }
        }
    }
}

@Composable
private fun SummaryDialog(summary: SummaryUi, units: UnitSystem, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) } },
        title = { Text(stringResource(R.string.treadmill_summaryTitle)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SummaryLine(R.string.treadmill_summaryDuration, clock(summary.durationSeconds))
                summary.distanceMeters?.let { SummaryLine(R.string.metric_distance, measure(Units.distance(it, units))) }
                summary.averageSpeedKmh?.let { SummaryLine(R.string.treadmill_summaryAverageSpeed, measure(Units.speed(it, units))) }
                summary.averageHeartRateBpm?.let { SummaryLine(R.string.treadmill_summaryAverageHr, "$it bpm") }
                summary.maxHeartRateBpm?.let { SummaryLine(R.string.treadmill_summaryMaxHr, "$it bpm") }
                summary.energyKcal?.let { SummaryLine(R.string.metric_energy, "$it kcal") }
                summary.estimatedSteps?.let { SummaryLine(R.string.metric_steps, "≈ $it") }
                if (summary.phases.size > 1) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    summary.phases.forEach { phase ->
                        Text("${stepTitle(phase)}  ${stepParts(phase, units)}", style = MaterialTheme.typography.bodySmall)
                        phase.restAfterSeconds?.takeIf { it > 0 }?.let {
                            Text("${stringResource(R.string.treadmill_rest)}  ${clock(it)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun SummaryLine(@StringRes label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label))
        Text(value, fontWeight = FontWeight.Bold)
    }
}

private val LiveMetric.label: Int
    get() = when (this) {
        LiveMetric.SPEED -> R.string.metric_speed
        LiveMetric.PACE -> R.string.metric_pace
        LiveMetric.DISTANCE -> R.string.metric_distance
        LiveMetric.HEART_RATE -> R.string.metric_heartRate
        LiveMetric.CADENCE -> R.string.metric_cadence
        LiveMetric.INCLINE -> R.string.metric_incline
        LiveMetric.ENERGY -> R.string.metric_energy
        LiveMetric.POWER -> R.string.metric_power
        LiveMetric.STEPS_ESTIMATED -> R.string.metric_steps
    }

/** A missing value keeps its tile with a dash; a pace dash keeps the shape of a time. */
private fun LiveTile.formatted(): String {
    val v = value ?: return if (metric.isTime) "–:––" else "–"
    val text = if (metric.isTime) clock(v.toLong()) else decimal(v, decimals)
    return if (metric == LiveMetric.STEPS_ESTIMATED) "≈ $text" else text
}

private fun measure(m: Measure) = "${decimal(m.value, m.decimals)} ${m.unit}"

private fun decimal(value: Double, decimals: Int) = String.format(Locale.getDefault(), "%.${decimals}f", value)

private fun clock(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private val HALTED = setOf(BeltStatus.PAUSED, BeltStatus.STOPPED, BeltStatus.SAFETY_KEY, BeltStatus.STILL)
