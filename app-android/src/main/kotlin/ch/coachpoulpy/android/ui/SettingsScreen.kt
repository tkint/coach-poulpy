package ch.coachpoulpy.android.ui

import android.content.ActivityNotFoundException
import androidx.health.connect.client.HealthConnectClient
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.coachpoulpy.android.R
import ch.coachpoulpy.core.model.BodyMetric
import ch.coachpoulpy.device.ftms.DeviceKind
import ch.coachpoulpy.shared.AppGraph
import ch.coachpoulpy.shared.ConnectionStatus
import ch.coachpoulpy.shared.DeviceMeasureUi
import ch.coachpoulpy.shared.KnownDeviceUi
import ch.coachpoulpy.shared.Quantity
import java.util.Locale

/**
 * The You tab: You itself, and the pages it opens (Settings, Profile, Account, Weight, Height, Devices and Edit statistics).
 * Device pages open over the tabs through [onOpen], the account's screens through [onAccount].
 */
@Composable
fun SettingsScreen(
    graph: AppGraph,
    language: String,
    page: SettingsPage,
    onPage: (SettingsPage) -> Unit,
    onOpen: (DeviceRoute) -> Unit,
    onAccount: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val up = { onPage(page.parent ?: SettingsPage.HUB) }
    BackHandler(enabled = page != SettingsPage.HUB, onBack = up)
    when (page) {
        SettingsPage.HUB -> YouScreen(
            graph, language,
            onSettings = { onPage(SettingsPage.SETTINGS) },
            onProfile = { onPage(SettingsPage.PROFILE) },
            onEdit = { onPage(SettingsPage.EDIT_STATISTICS) },
            onSteps = { onPage(SettingsPage.STEPS) },
            modifier = modifier,
        )
        SettingsPage.SETTINGS -> SettingsPageScreen(graph, up, onPage, modifier)
        SettingsPage.PROFILE -> ProfileScreen(graph, language, up, onPage, modifier)
        SettingsPage.ACCOUNT -> AccountPage(up, onAccount, onPage, modifier)
        SettingsPage.ACCOUNT_PASSWORD -> AccountPasswordPage(up, modifier)
        SettingsPage.ACCOUNT_DEVICES -> AccountDevicesPage(up, modifier)
        SettingsPage.ACCOUNT_EXPORT -> AccountExportPage(up, modifier)
        SettingsPage.WEIGHT -> BodyScreen(graph, BodyMetric.WEIGHT, language, up, modifier)
        SettingsPage.HEIGHT -> BodyScreen(graph, BodyMetric.HEIGHT, language, up, modifier)
        SettingsPage.DEVICES -> DevicesPage(graph, up, onOpen, onDataSources = { onPage(SettingsPage.DATA_SOURCES) }, modifier)
        SettingsPage.DATA_SOURCES, SettingsPage.STEPS_SOURCES -> LiveDataScreen(graph, up, onOpen, modifier)
        SettingsPage.EDIT_STATISTICS -> EditStatisticsScreen(graph, language, up, modifier)
        SettingsPage.STEPS -> StepsScreen(graph, up, onSource = { onPage(SettingsPage.STEPS_SOURCES) }, modifier)
    }
}

@Composable
internal fun ColumnScope.Devices(graph: AppGraph, onOpen: (DeviceRoute) -> Unit, onDataSources: () -> Unit) {
    val context = LocalContext.current
    val model = remember(graph) { graph.devices(AppPreferences(context)) }
    val state by model.state.collectAsStateWithLifecycle()
    val bluetooth = rememberBluetoothGate()
    LaunchedEffect(model) { if (bluetooth.isReady) model.connectAutomatically() }

    BluetoothProblems(bluetooth)
    if (state.known.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.devices_emptyTitle),
            body = stringResource(R.string.devices_emptyBody) + " " + stringResource(R.string.devices_switchOn),
            button = stringResource(R.string.devices_addFirst),
            onClick = { onOpen(DeviceRoute.Add) },
            buttonIcon = Lucide.Plus,
        )
        return
    }
    SectionLabel(R.string.devices_yours)
    state.known.forEach { device ->
        KnownRow(device, onClick = { onOpen(DeviceRoute.Device(device.key)) }, onConnect = { bluetooth.whenReady { model.connect(device.key) } })
    }
    HealthApps()
    Spacer(Modifier.size(PoulpySpace.xs))
    OutlinedSurface(onClick = onDataSources) {
        Row(Modifier.padding(PoulpySpace.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Lucide.SlidersHorizontal, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.devices_dataSources), fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.devices_dataSourcesHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun KnownRow(device: KnownDeviceUi, onClick: () -> Unit, onConnect: () -> Unit) {
    OutlinedSurface(onClick = onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            DeviceAvatar(device.kind, device.status == ConnectionStatus.CONNECTED)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(device.name, fontWeight = FontWeight.ExtraBold)
                StatusLine(device)
                Text(
                    device.provides.map { stringResource(it.label) }.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (device.status == ConnectionStatus.IDLE || device.status == ConnectionStatus.FAILED) {
                PoulpyButton(onClick = onConnect, kind = PoulpyButtonKind.Tonal) { Text(stringResource(R.string.devices_connect)) }
            } else {
                Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusLine(device: KnownDeviceUi) {
    val connected = device.status == ConnectionStatus.CONNECTED
    val color = if (connected) PoulpyTheme.extraColors.success else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (device.status == ConnectionStatus.CONNECTING || device.status == ConnectionStatus.RECONNECTING) {
            PoulpyLoader(size = 16.dp)
        } else {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (connected) color else MaterialTheme.colorScheme.outline))
        }
        Spacer(Modifier.size(6.dp))
        val text = listOfNotNull(
            stringResource(device.status.label),
            device.batteryPercent?.let { stringResource(R.string.devices_battery, it) },
        ).joinToString(" · ")
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun DeviceAvatar(kind: DeviceKind?, on: Boolean, size: Int = 48) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            kind.icon,
            contentDescription = null,
            tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The screens Settings › Devices opens over the tabs. */
sealed interface DeviceRoute {
    data object Add : DeviceRoute
    data class LiveDataDetails(val quantity: Quantity) : DeviceRoute
    data class Device(val key: String) : DeviceRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            AppBar(title, leading = { BackButton(onBack) })
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = PoulpySpace.lg, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

/** Searches for devices to add, for as long as the screen is open. */
@Composable
fun DeviceAddScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val model = remember(graph) { graph.devices(AppPreferences(context)) }
    val state by model.state.collectAsStateWithLifecycle()
    val bluetooth = rememberBluetoothGate()
    LaunchedEffect(model) { bluetooth.whenReady(model::startScan) }
    DisposableEffect(model) { onDispose { model.stopScan() } }

    PageScaffold(stringResource(R.string.devices_add), onBack) {
        BluetoothProblems(bluetooth, onAllow = { bluetooth.whenReady(model::startScan) })
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PoulpyRadius.lg), color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.scanning) PoulpyLoader(size = 112.dp)
                Text(stringResource(R.string.treadmill_scanning), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(stringResource(R.string.devices_scanHint), textAlign = TextAlign.Center)
                if (state.scanning) {
                    PoulpyButton(onClick = onBack, kind = PoulpyButtonKind.Secondary) { Text(stringResource(R.string.treadmill_stopScan)) }
                }
            }
        }
        state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        if (state.found.isNotEmpty()) SectionLabel(R.string.devices_found)
        state.found.forEach { device ->
            OutlinedSurface {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    DeviceAvatar(device.kind, on = device.kind != null, size = 44)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(device.name, fontWeight = FontWeight.ExtraBold)
                        Text(stringResource(device.kind.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    PoulpyButton(onClick = { model.add(device.key); onBack() }) { Text(stringResource(R.string.devices_addOne)) }
                }
            }
        }
        Text(stringResource(R.string.devices_addedHidden), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One added device: what it sends and how steady its signal is, plus connect, auto-connect and forget. */
@Composable
fun DeviceScreen(graph: AppGraph, key: String, onBack: () -> Unit, onDataSources: () -> Unit) {
    val context = LocalContext.current
    val model = remember(graph) { graph.devices(AppPreferences(context)) }
    val state by model.state.collectAsStateWithLifecycle()
    val units by graph.settings(AppPreferences(context)).state.collectAsStateWithLifecycle()
    val bluetooth = rememberBluetoothGate()
    val device = state.known.firstOrNull { it.key == key }
    var confirmForget by remember { mutableStateOf(false) }
    if (device == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val connected = device.status == ConnectionStatus.CONNECTED

    PageScaffold(device.name, onBack) {
        Text(
            listOfNotNull(
                stringResource(device.status.label),
                device.batteryPercent?.let { stringResource(R.string.devices_battery, it) },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        device.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        device.notSharing.firstOrNull()?.let { silent ->
            NotSharingCard(silent, onCheckAgain = {
                model.disconnect(device.key)
                bluetooth.whenReady { model.connect(device.key) }
            })
        }
        SectionLabel(R.string.devices_sends)
        OutlinedSurface {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                device.provides.forEach { quantity ->
                    val row = state.liveData.firstOrNull { it.quantity == quantity }?.rows?.firstOrNull { it.key == device.key }
                    val rate = device.signal?.updatesPerSecond
                    val detail = when {
                        !connected -> null
                        quantity in device.notSharing -> row?.ageSeconds?.let { stringResource(R.string.devices_sendsLast, age(it)) } ?: stringResource(R.string.devices_sendsNothing)
                        rate == null -> stringResource(R.string.devices_sendsNothing)
                        rate >= 0.8 -> stringResource(R.string.devices_sendsOnceASecond)
                        else -> stringResource(R.string.devices_sendsEvery, (1 / rate).toInt().coerceAtLeast(1))
                    }
                    MeasureRow(
                        stringResource(quantity.label),
                        detail,
                        row?.value?.takeIf { quantity !in device.notSharing }?.let { formatValue(quantity, it, units.units, withUnit = true) } ?: "—",
                        choice = device.measures.firstOrNull { it.quantity == quantity },
                        onUse = { on -> model.useDevice(device.key, quantity, on) },
                    )
                }
                device.batteryPercent?.let {
                    MeasureRow(stringResource(R.string.devices_battery2), stringResource(R.string.devices_batteryHint), "$it%")
                }
            }
        }
        TextButton(onClick = onDataSources, modifier = Modifier.height(PoulpySize.touch)) { Text(stringResource(R.string.devices_changeSources)) }
        val signal = device.signal
        if (connected && signal != null && device.notSharing.isEmpty()) {
            SectionLabel(R.string.devices_signal)
            OutlinedSurface {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    MeasureRow(
                        stringResource(R.string.devices_updateRate), null,
                        stringResource(R.string.devices_updateRateValue, String.format(Locale.getDefault(), "%.1f", signal.updatesPerSecond)),
                    )
                    MeasureRow(stringResource(R.string.devices_gaps), stringResource(R.string.devices_gapsHint), signal.gaps.toString())
                }
            }
        }
        SectionLabel(R.string.settings_devices)
        OutlinedSurface {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.devices_autoConnect), fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.devices_autoConnectHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = device.autoConnect, onCheckedChange = { model.setAutoConnect(device.key, it) })
            }
        }
        BluetoothProblems(bluetooth)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (device.status == ConnectionStatus.IDLE || device.status == ConnectionStatus.FAILED) {
                PoulpyButton(onClick = { bluetooth.whenReady { model.connect(device.key) } }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.devices_connect))
                }
            } else {
                PoulpyButton(onClick = { model.disconnect(device.key) }, kind = PoulpyButtonKind.Secondary, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.devices_disconnect))
                }
            }
            TextButton(onClick = { confirmForget = true }, modifier = Modifier.weight(1f).height(PoulpySize.touch)) {
                Text(stringResource(R.string.devices_forget), color = PoulpyTheme.extraColors.grumpy)
            }
        }
    }
    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text(stringResource(R.string.devices_forgetTitle, device.name)) },
            text = { Text(stringResource(R.string.devices_forgetBody)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    model.forget(device.key)
                }) { Text(stringResource(R.string.devices_forget), color = PoulpyTheme.extraColors.grumpy) }
            },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** One number of a device: its value, then "Use this device" when another device sends it too, or "Used" when this one is the only source. */
@Composable
private fun MeasureRow(title: String, hint: String?, value: String, choice: DeviceMeasureUi? = null, onUse: (Boolean) -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text(value, fontWeight = FontWeight.ExtraBold)
        }
        if (choice != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (choice.canChoose) R.string.devices_useDevice else R.string.devices_used),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (choice.canChoose) Switch(checked = choice.isSource, onCheckedChange = onUse)
            }
        }
    }
}

/** The device is connected but one of its numbers never comes: what to turn on, in crimson with an icon, never ember. */
@Composable
private fun NotSharingCard(quantity: Quantity, onCheckAgain: () -> Unit) {
    val context = LocalContext.current
    val heart = quantity == Quantity.HEART_RATE
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PoulpyRadius.md), color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Lucide.CircleExclamationPoint, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.devices_notSharingTitle, stringResource(quantity.label).lowercase(Locale.getDefault())),
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(stringResource(if (heart) R.string.devices_notSharingHeart else R.string.devices_notSharingOther), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (heart) {
                        PoulpyButton(onClick = { openGoogleHealth(context) }, kind = PoulpyButtonKind.Secondary) { Text(stringResource(R.string.devices_openGoogleHealth)) }
                    }
                    PoulpyButton(onClick = onCheckAgain, kind = PoulpyButtonKind.Secondary) { Text(stringResource(R.string.devices_checkAgain)) }
                }
            }
        }
    }
}

// CLEANUP: #585 the Google Health package name is a guess from the Fitbit app; confirm it on a phone with the Fitbit Air (device test).
private fun openGoogleHealth(context: android.content.Context) {
    val intent = listOf("com.google.android.apps.healthdata", "com.fitbit.FitbitMobile").firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
    if (intent != null) context.startActivity(intent)
}

@Composable
private fun BluetoothProblems(bluetooth: BluetoothGate, onAllow: (() -> Unit)? = null) {
    if (bluetooth.bluetoothOff) {
        Text(stringResource(R.string.devices_bluetoothOff), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
    }
    if (bluetooth.permissionDenied) {
        Text(stringResource(R.string.devices_permissionNeeded), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        onAllow?.let { PoulpyButton(onClick = it) { Text(stringResource(R.string.devices_allowBluetooth)) } }
    }
}

@Composable
internal fun SectionLabel(@StringRes text: Int) {
    Text(
        stringResource(text).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
internal fun OutlinedSurface(onClick: (() -> Unit)? = null, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(PoulpyRadius.md)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surface, border = border, content = content)
    } else {
        Surface(modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surface, border = border, content = content)
    }
}

private val ConnectionStatus.label: Int
    get() = when (this) {
        ConnectionStatus.CONNECTED -> R.string.devices_statusConnected
        ConnectionStatus.CONNECTING -> R.string.devices_statusConnecting
        ConnectionStatus.RECONNECTING -> R.string.devices_statusReconnecting
        ConnectionStatus.FAILED -> R.string.devices_statusFailed
        ConnectionStatus.IDLE -> R.string.devices_statusIdle
    }

internal val DeviceKind?.label: Int
    get() = when (this) {
        DeviceKind.TREADMILL -> R.string.kind_treadmill
        DeviceKind.FOOT_POD -> R.string.kind_footPod
        DeviceKind.HEART_RATE -> R.string.kind_heartRate
        null -> R.string.kind_unknown
    }

private val DeviceKind?.icon: ImageVector
    get() = when (this) {
        DeviceKind.TREADMILL -> Lucide.Gauge
        DeviceKind.FOOT_POD -> Lucide.Footprints
        DeviceKind.HEART_RATE -> Lucide.HeartPulse
        null -> Lucide.Bluetooth
    }

/** Health apps: Health Connect once it is connected from You's Today; the row opens its settings. */
@Composable
private fun ColumnScope.HealthApps() {
    val context = LocalContext.current
    val connected by produceState(false) { value = runCatching { HealthConnect.connected(context) }.getOrDefault(false) }
    if (!connected) return
    SectionLabel(R.string.you_healthApps)
    OutlinedSurface(onClick = {
        try { context.startActivity(HealthConnectClient.getHealthConnectManageDataIntent(context)) } catch (_: ActivityNotFoundException) { }
    }) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.HeartHandshake, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.you_healthConnect), fontWeight = FontWeight.ExtraBold)
                Text(stringResource(R.string.you_healthConnected), style = MaterialTheme.typography.bodySmall, color = PoulpyTheme.extraColors.success, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.you_healthReads), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
