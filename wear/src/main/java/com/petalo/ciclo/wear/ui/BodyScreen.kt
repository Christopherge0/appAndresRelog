package com.petalo.ciclo.wear.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.petalo.ciclo.wear.R
import com.petalo.ciclo.wear.body.BodyCapabilities
import com.petalo.ciclo.wear.body.BodyData
import com.petalo.ciclo.wear.body.BodyPermissions
import com.petalo.ciclo.wear.body.BodyStore
import com.petalo.ciclo.wear.body.LiveHeart
import com.petalo.ciclo.wear.body.SensorsManager
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * «Mi cuerpo»: los sensores del Galaxy Watch (del 4 en adelante).
 * Cada reloj muestra solo lo que de verdad tiene.
 */
@Composable
fun BodyScreen(listState: ScalingLazyListState, onBack: () -> Unit) {
    val context = LocalContext.current
    val sensors = remember { SensorsManager(context) }
    val store = remember { BodyStore(context) }
    // Se recalcula cuando ella responde a un permiso.
    var permissionRound by remember { mutableIntStateOf(0) }
    val caps by produceState<BodyCapabilities?>(null) { value = sensors.capabilities() }
    val data by remember { store.observe() }.collectAsState(initial = store.read())

    val heartOk = remember(permissionRound) { BodyPermissions.heart(context) }
    val activityOk = remember(permissionRound) { BodyPermissions.activity(context) }
    val needsBackground = remember(permissionRound) { BodyPermissions.needsBackground(context) }

    LaunchedEffect(permissionRound, caps) {
        if (caps?.anything == true && (heartOk || activityOk)) sensors.startPassive()
    }

    val foregroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionRound++
    }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionRound++
    }

    var measuring by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<LiveHeart?>(null) }
    LaunchedEffect(measuring, heartOk) {
        live = null
        if (measuring && heartOk) sensors.liveHeartRate().collect { live = it }
    }

    val stats = caps?.let { bodyStats(it, data, heartOk, activityOk) } ?: emptyList()

    ScalingLazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { ListHeader { Text(stringResource(R.string.body_title), color = WearBlush, fontWeight = FontWeight.Bold) } }
        val c = caps
        when {
            c == null -> item { Caption(stringResource(R.string.body_checking)) }
            !c.anything -> item { Caption(stringResource(R.string.body_none)) }
            else -> {
                val wantsHeart = c.liveHeartRate || c.passiveHeartRate
                val wantsActivity = c.passiveTypes.any { it != androidx.health.services.client.data.DataType.HEART_RATE_BPM } || c.sleepState
                if ((wantsHeart && !heartOk) || (wantsActivity && !activityOk)) {
                    item { Caption(stringResource(R.string.body_ask)) }
                    item { PinkChip("💗 " + stringResource(R.string.body_allow), order = 1) { foregroundLauncher.launch(BodyPermissions.foreground) } }
                }
                if (c.liveHeartRate && heartOk) {
                    item { LiveHeartBadge(measuring, live, Modifier.popIn(1)) }
                    item {
                        if (measuring) SoftChip("⏸️ " + stringResource(R.string.body_stop), order = 2) { measuring = false }
                        else PinkChip("💓 " + stringResource(R.string.body_measure), order = 2) { measuring = true }
                    }
                }
                stats.forEachIndexed { i, (emoji, value, label) ->
                    item { StatChip(emoji, value, label, order = i + 3) }
                }
                if (data.isEmpty && (heartOk || activityOk)) {
                    item { Caption(stringResource(R.string.body_collecting)) }
                }
                if (c.passiveHeartRate && needsBackground) {
                    item {
                        SoftChip("🌙 " + stringResource(R.string.body_all_day), order = 9) {
                            BodyPermissions.background?.let(backgroundLauncher::launch)
                        }
                    }
                }
                item { Caption(stringResource(R.string.body_note)) }
            }
        }
        item { BackChip(onBack) }
    }
}

/** Arma la lista de datos: solo lo que el reloj mide, tiene permiso y ya tiene valor. */
@Composable
private fun bodyStats(c: BodyCapabilities, d: BodyData, heartOk: Boolean, activityOk: Boolean): List<Triple<String, String, String>> {
    val hour = remember { DateTimeFormatter.ofPattern("h:mm a") }
    return buildList {
        if (activityOk && c.steps) d.steps?.let { add(Triple("👟", "%,d".format(it), stringResource(R.string.body_steps))) }
        if (activityOk && c.distance) d.distanceMeters?.let { add(Triple("🌷", "%.1f km".format(it / 1000), stringResource(R.string.body_distance))) }
        if (activityOk && c.calories) d.calories?.let { add(Triple("🔥", "%,d kcal".format(it.toInt()), stringResource(R.string.body_calories))) }
        if (activityOk && c.floors) d.floors?.let { add(Triple("🪜", "%d".format(it.toInt()), stringResource(R.string.body_floors))) }
        if (heartOk) d.lastHeartRate?.let { bpm ->
            val at = d.lastHeartRateAt?.atZone(ZoneId.systemDefault())?.format(hour).orEmpty()
            add(Triple("💗", stringResource(R.string.body_bpm, bpm), stringResource(R.string.body_last_heart, at)))
        }
        if (heartOk && d.minHeartRate != null && d.maxHeartRate != null && d.minHeartRate != d.maxHeartRate) {
            add(Triple("📈", "${d.minHeartRate}–${d.maxHeartRate}", stringResource(R.string.body_range)))
        }
        if (activityOk && c.sleepState) d.sleepMinutes?.let {
            add(Triple("😴", stringResource(R.string.body_sleep_value, it / 60, it % 60), stringResource(R.string.body_sleep)))
        }
    }
}

@Composable
private fun LiveHeartBadge(measuring: Boolean, live: LiveHeart?, modifier: Modifier = Modifier) {
    val beat = rememberInfiniteTransition(label = "latido")
    // Late al ritmo de su pulso (o tranquilo mientras no mide).
    val period = live?.bpm?.let { (60_000 / it.coerceIn(40, 200)) / 2 } ?: 650
    val scale by beat.animateFloat(1f, if (measuring) 1.25f else 1.08f, infiniteRepeatable(tween(period), RepeatMode.Reverse), label = "escala")
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("💓", style = MaterialTheme.typography.display3, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
        val text = when {
            !measuring -> stringResource(R.string.body_tap_to_measure)
            live?.bpm != null -> stringResource(R.string.body_bpm, live.bpm)
            live != null && !live.onWrist -> stringResource(R.string.body_wrist)
            else -> stringResource(R.string.body_measuring)
        }
        Text(
            text,
            style = if (live?.bpm != null && measuring) MaterialTheme.typography.title1 else MaterialTheme.typography.caption1,
            fontWeight = FontWeight.Bold,
            color = if (live?.bpm != null && measuring) Color.White else WearBubblegum,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StatChip(emoji: String, value: String, label: String, order: Int) {
    Chip(
        onClick = {},
        label = { Text("$emoji $value", fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        secondaryLabel = { Text(label, color = WearBubblegum, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        colors = ChipDefaults.chipColors(backgroundColor = WearTrack, contentColor = WearBlush),
        modifier = Modifier.fillMaxWidth().popIn(order),
    )
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.caption2,
        color = WearBlush,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
}
