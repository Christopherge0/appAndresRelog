package com.petalo.ciclo.wear.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.petalo.ciclo.wear.R
import com.petalo.ciclo.wear.data.WatchRepository
import com.petalo.ciclo.wear.data.WatchText
import com.petalo.ciclo.wear.watchRepository
import com.petalo.core.model.Catalog
import com.petalo.core.util.Dates
import com.petalo.core.sync.WearProtocol.ActionType
import com.petalo.core.sync.WearProtocol.WatchAction
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class WatchScreen { HOME, MOOD, PAIN, HEADACHE, FLOW, BODY }

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = watchRepository
        // Si ella ya activó los sensores, se asegura de que sigan juntando datos.
        if (com.petalo.ciclo.wear.body.BodyStore(this).passiveOn) {
            lifecycleScope.launch {
                com.petalo.ciclo.wear.body.SensorsManager(this@WearMainActivity).startPassive()
            }
        }
        setContent {
            PetaloWearTheme { WatchApp(repository) }
        }
    }
}

@Composable
private fun WatchApp(repository: WatchRepository) {
    val snapshot by repository.snapshot.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(WatchScreen.HOME) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val savedText = stringResource(R.string.saved)
    val noPhoneText = stringResource(R.string.no_phone)
    val listState = rememberScalingLazyListState()

    LaunchedEffect(Unit) { repository.pull() }

    // Al cambiar de pantalla la lista vuelve arriba.
    LaunchedEffect(screen) { listState.scrollToItem(0) }

    fun send(type: ActionType, value: String? = null) {
        scope.launch {
            val ok = repository.send(WatchAction(type, LocalDate.now().toString(), value))
            Toast.makeText(context, if (ok) savedText else noPhoneText, Toast.LENGTH_SHORT).show()
            screen = WatchScreen.HOME
        }
    }

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        val prediction = snapshot?.let { repository.predict() }
        val current = screen
        if (current == WatchScreen.BODY) {
            BodyScreen(listState) { screen = WatchScreen.HOME }
        } else run {
            ScalingLazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    snapshot == null -> {
                        item {
                            Text(
                                stringResource(R.string.no_data),
                                textAlign = TextAlign.Center,
                                color = WearBlush,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                        // Los sensores funcionan aunque el teléfono aún no esté conectado.
                        item { SoftChip("💓 " + stringResource(R.string.body_title), order = 1) { screen = WatchScreen.BODY } }
                    }
                    current == WatchScreen.HOME -> {
                        if (prediction != null) {
                            item { CycleBadge(day = prediction.cycleDay, progress = WatchText.progress(prediction), modifier = Modifier.popIn(0)) }
                            item {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.popIn(1).padding(horizontal = 8.dp),
                                ) {
                                    Text(
                                        WatchText.headline(context, prediction),
                                        style = MaterialTheme.typography.title3,
                                        fontWeight = FontWeight.Bold,
                                        color = WearBlush,
                                        textAlign = TextAlign.Center,
                                    )
                                    // La misma fecha que muestra el teléfono en Inicio y Calendario.
                                    if (!prediction.inPeriod && prediction.daysLate == 0) {
                                        Text(
                                            stringResource(R.string.next_around, Dates.short(prediction.nextStart)),
                                            style = MaterialTheme.typography.caption1,
                                            color = WearBubblegum,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                            val open = prediction.inPeriod && snapshot?.periods?.maxByOrNull { it.start }?.end == null
                            item {
                                if (open) PinkChip("✔️ " + stringResource(R.string.ended)) { send(ActionType.END_PERIOD) }
                                else if (!prediction.inPeriod) PinkChip("🌸 " + stringResource(R.string.started)) { send(ActionType.START_PERIOD) }
                            }
                        } else {
                            item { PinkChip("🌸 " + stringResource(R.string.started)) { send(ActionType.START_PERIOD) } }
                        }
                        if (snapshot?.pillReminder == true) item {
                            if (snapshot?.pillToday == true) SoftChip("💊 " + stringResource(R.string.pill_done)) {}
                            else PinkChip("💊 " + stringResource(R.string.pill)) { send(ActionType.PILL_TAKEN) }
                        }
                        item { SoftChip("💖 " + stringResource(R.string.mood), order = 4) { screen = WatchScreen.MOOD } }
                        item { SoftChip("🩹 " + stringResource(R.string.pain), order = 5) { screen = WatchScreen.PAIN } }
                        item { SoftChip("🤕 " + stringResource(R.string.headache), order = 6) { screen = WatchScreen.HEADACHE } }
                        item { SoftChip("💧 " + stringResource(R.string.flow), order = 7) { screen = WatchScreen.FLOW } }
                        item { SoftChip("💓 " + stringResource(R.string.body_title), order = 8) { screen = WatchScreen.BODY } }
                    }
                    current == WatchScreen.MOOD -> {
                        item { ListHeader { Text(stringResource(R.string.mood)) } }
                        Catalog.moods.forEachIndexed { i, mood ->
                            item { SoftChip("${mood.emoji} ${mood.label}", order = i + 1) { send(ActionType.MOOD, mood.id) } }
                        }
                        item { BackChip { screen = WatchScreen.HOME } }
                    }
                    current == WatchScreen.PAIN -> {
                        item { ListHeader { Text(stringResource(R.string.pain)) } }
                        Catalog.painLevels.forEachIndexed { i, label ->
                            item { SoftChip("${PAIN_EMOJI.getOrElse(i) { "" }} $label".trim(), order = i + 1) { send(ActionType.PAIN, i.toString()) } }
                        }
                        item { BackChip { screen = WatchScreen.HOME } }
                    }
                    current == WatchScreen.HEADACHE -> {
                        item { ListHeader { Text(stringResource(R.string.headache)) } }
                        Catalog.headacheLevels.forEachIndexed { i, label ->
                            item { SoftChip("${PAIN_EMOJI.getOrElse(i) { "" }} $label".trim(), order = i + 1) { send(ActionType.HEADACHE, i.toString()) } }
                        }
                        item { BackChip { screen = WatchScreen.HOME } }
                    }
                    else -> {
                        item { ListHeader { Text(stringResource(R.string.flow)) } }
                        Catalog.flowLevels.forEachIndexed { i, label ->
                            item { SoftChip("${FLOW_EMOJI.getOrElse(i) { "" }} $label".trim(), order = i + 1) { send(ActionType.FLOW, i.toString()) } }
                        }
                        item { BackChip { screen = WatchScreen.HOME } }
                    }
                }
            }
        }
    }
}

private val PAIN_EMOJI = listOf("😌", "🙂", "😣", "😖")
private val FLOW_EMOJI = listOf("🤍", "🩷", "💧", "💧💧", "💧💧💧")

/** Rosa intenso para que el texto blanco se lea bien. */
private val WearBerry = Color(0xFFC2006E)

/** Entrada con rebote; [order] escalona los elementos. */
internal fun Modifier.popIn(order: Int): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(order * 60L)
        p.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        scaleX = 0.85f + 0.15f * p.value
        scaleY = 0.85f + 0.15f * p.value
        translationY = (1f - p.value) * 30f
    }
}

@Composable
private fun CycleBadge(day: Int, progress: Float, modifier: Modifier = Modifier) {
    // El anillo se llena desde cero y el corazón late.
    var target by remember { mutableStateOf(0f) }
    LaunchedEffect(progress) { target = progress }
    val shown by animateFloatAsState(target, tween(1200), label = "anillo")
    val beat = rememberInfiniteTransition(label = "latido")
    val scale by beat.animateFloat(1f, 1.18f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "escala")
    Box(modifier.size(116.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = shown,
            modifier = Modifier.fillMaxSize(),
            indicatorColor = WearPink,
            trackColor = WearTrack,
            strokeWidth = 9.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("💗", modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
            Text(
                stringResource(R.string.day, day),
                style = MaterialTheme.typography.title2,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}

@Composable
internal fun PinkChip(label: String, order: Int = 2, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = {
            Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, color = Color.White)
        },
        colors = ChipDefaults.gradientBackgroundChipColors(
            startBackgroundColor = WearPink,
            endBackgroundColor = WearBerry,
            contentColor = Color.White,
        ),
        modifier = Modifier.fillMaxWidth().popIn(order),
    )
}

@Composable
internal fun SoftChip(label: String, order: Int = 3, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis, color = WearBlush) },
        colors = ChipDefaults.chipColors(backgroundColor = WearTrack, contentColor = WearBlush),
        modifier = Modifier.fillMaxWidth().popIn(order),
    )
}

@Composable
internal fun BackChip(onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = { Text("⬅️ " + stringResource(R.string.back), color = WearBubblegum) },
        colors = ChipDefaults.childChipColors(contentColor = WearBubblegum),
        modifier = Modifier.fillMaxWidth(),
    )
}
