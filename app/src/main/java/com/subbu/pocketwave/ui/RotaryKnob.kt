package com.subbu.pocketwave.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.BandPlan
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.ui.theme.LocalRadio
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Channel steps per full turn of the knob. */
fun stepsPerTurn(band: Band): Int = when (band) {
    Band.FM -> 20   // 2 MHz per turn
    Band.MW -> 24
    Band.LW -> 14
    Band.SW -> 100  // 500 kHz per turn
    Band.WEB -> 8
}

/** A rotary tuning knob. Turn clockwise to tune up; a fast turn moves three times as far. */
@Composable
fun RotaryKnob(
    plan: BandPlan,
    khz: Int,
    stationKhz: List<Int>,
    stationLabel: String,
    haptics: Boolean,
    onMove: (Int) -> Unit,
    onSettle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 190.dp,
) {
    val colors = LocalRadio.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val model = remember(plan, stationKhz) { TuningModel(plan, stationKhz) }
    val degPerStep = 360f / stepsPerTurn(plan.band)
    var pos by remember(plan) { mutableFloatStateOf(plan.stepOf(khz)) }
    var dragging by remember { mutableStateOf(false) }
    var lastAngle by remember { mutableFloatStateOf(0f) }
    var lastStep by remember(plan) { mutableFloatStateOf(floor(pos)) }
    var lastStation by remember(plan) { mutableStateOf<Int?>(null) }
    val anim = remember(plan) { Animatable(pos) }
    val latestMove by rememberUpdatedState(onMove)
    val latestSettle by rememberUpdatedState(onSettle)

    LaunchedEffect(khz, plan) {
        if (!dragging && !anim.isRunning && model.khzAt(pos) != khz) pos = plan.stepOf(khz)
    }

    fun update(p: Float) {
        val c = p.coerceIn(0f, model.maxStep)
        pos = c
        val step = floor(c)
        val st = model.stationNear(c, 0.5f)
        if (haptics) {
            if (st != null && st != lastStation) hapticTick(view, true)
            else if (step != lastStep) hapticTick(view, false)
        }
        lastStep = step
        lastStation = st
        latestMove(model.khzAt(c))
    }

    fun settle() {
        scope.launch {
            anim.snapTo(pos)
            val rest = model.restingStep(pos)
            anim.animateTo(rest, spring(stiffness = Spring.StiffnessMedium)) { update(value) }
            latestSettle(model.khzAt(rest))
        }
    }

    Canvas(
        modifier
            .size(diameter)
            .semantics {
                contentDescription = "Tuning knob"
                stateDescription = "${FreqFormat.full(plan.band, khz)}. $stationLabel"
                customActions = listOf(
                    CustomAccessibilityAction("Tune up") { val r = (pos + 1).coerceAtMost(model.maxStep); pos = r; latestSettle(model.khzAt(r)); true },
                    CustomAccessibilityAction("Tune down") { val r = (pos - 1).coerceAtLeast(0f); pos = r; latestSettle(model.khzAt(r)); true },
                )
            }
            .pointerInput(plan, stationKhz) {
                fun angleOf(o: Offset): Float {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    return (atan2(o.y - c.y, o.x - c.x) * 180 / PI).toFloat()
                }
                detectDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        lastAngle = angleOf(o)
                        scope.launch { anim.stop() }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val a = angleOf(change.position)
                        var d = a - lastAngle
                        if (d > 180) d -= 360
                        if (d < -180) d += 360
                        lastAngle = a
                        val speed = if (abs(d) > 10f) 3f else 1f
                        update(pos + d / degPerStep * speed)
                    },
                    onDragEnd = { dragging = false; settle() },
                    onDragCancel = { dragging = false; settle() },
                )
            }
    ) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        // Body
        drawCircle(Brush.radialGradient(listOf(colors.line, colors.panel, colors.bg), center = c.copy(x = c.x * 0.8f, y = c.y * 0.7f), radius = r * 1.3f), r, c)
        drawCircle(colors.bg, r * 0.86f, c)
        drawCircle(Brush.radialGradient(listOf(colors.line, colors.panel), center = c.copy(x = c.x * 0.85f, y = c.y * 0.75f), radius = r), r * 0.8f, c)
        val angle = pos * degPerStep
        rotate(angle, c) {
            // Grip ridges
            for (i in 0 until 48) {
                val t = (i * 7.5f) * (PI / 180).toFloat()
                val inner = r * 0.62f
                val outer = r * 0.78f
                drawLine(
                    colors.bg.copy(alpha = 0.7f),
                    Offset(c.x + cos(t) * inner, c.y + sin(t) * inner),
                    Offset(c.x + cos(t) * outer, c.y + sin(t) * outer),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            // Indicator
            drawLine(colors.amber.copy(alpha = 0.3f), Offset(c.x, c.y - r * 0.74f), Offset(c.x, c.y - r * 0.5f), strokeWidth = 10.dp.toPx())
            drawLine(colors.amber, Offset(c.x, c.y - r * 0.74f), Offset(c.x, c.y - r * 0.5f), strokeWidth = 4.dp.toPx())
        }
        // Station marks around the rim, relative to the current position.
        stationKhz.forEach { s ->
            val deg = (plan.stepOf(s) - pos) * degPerStep
            if (abs(deg) < 170) {
                val t = ((deg - 90) * PI / 180).toFloat()
                drawCircle(colors.teal, 3.dp.toPx(), Offset(c.x + cos(t) * r * 0.93f, c.y + sin(t) * r * 0.93f))
            }
        }
    }
}
