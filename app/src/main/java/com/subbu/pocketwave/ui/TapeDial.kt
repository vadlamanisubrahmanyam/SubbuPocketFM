package com.subbu.pocketwave.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.BandPlan
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.ui.theme.LocalRadio
import com.subbu.pocketwave.ui.theme.MonoFamily
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Shared tuning maths for the tape dial and the knob. Positions are in (fractional) channel steps. */
class TuningModel(val plan: BandPlan, val stationKhz: List<Int>) {
    private val stationSteps = stationKhz.map { plan.stepOf(it) }
    val maxStep: Float get() = plan.steps.toFloat()

    /** Nearest station within [tolerance] steps of [pos], else null. */
    fun stationNear(pos: Float, tolerance: Float): Int? {
        var best: Int? = null
        var bestD = Float.MAX_VALUE
        stationSteps.forEachIndexed { i, s ->
            val d = abs(s - pos)
            if (d <= tolerance && d < bestD) { best = i; bestD = d }
        }
        return best?.let { stationKhz[it] }
    }

    /** Where the dial comes to rest: on a nearby station, else on the nearest channel. */
    fun restingStep(pos: Float): Float {
        val tol = if (plan.band == Band.SW) 4f else 1.5f
        stationNear(pos, tol)?.let { return plan.stepOf(it) }
        return pos.roundToInt().toFloat().coerceIn(0f, maxStep)
    }

    fun khzAt(pos: Float): Int {
        stationNear(pos, 0.5f)?.let { return it }
        return plan.khzAt(pos.roundToInt())
    }
}

fun hapticTick(view: View, onStation: Boolean) {
    val c = when {
        onStation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        onStation -> HapticFeedbackConstants.VIRTUAL_KEY
        else -> HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(c)
}

private fun pxPerStepFor(band: Band): Dp = when (band) {
    Band.FM -> 14.dp
    Band.MW -> 10.dp
    Band.LW -> 16.dp
    Band.SW -> 3.dp
    Band.WEB -> 56.dp
}

/**
 * The tape dial: a horizontal scale under a fixed amber needle. Drag to tune, fling to travel,
 * and it settles on a station when one is close.
 */
@Composable
fun TapeDial(
    plan: BandPlan,
    khz: Int,
    stationKhz: List<Int>,
    stationLabel: String,
    haptics: Boolean,
    onMove: (Int) -> Unit,
    onSettle: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
) {
    val colors = LocalRadio.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val model = remember(plan, stationKhz) { TuningModel(plan, stationKhz) }
    val pxPerStep = with(density) { pxPerStepFor(plan.band).toPx() }
    var pos by remember(plan) { mutableFloatStateOf(plan.stepOf(khz)) }
    var dragging by remember { mutableStateOf(false) }
    val anim = remember(plan) { Animatable(plan.stepOf(khz)) }
    val latestMove by rememberUpdatedState(onMove)
    val latestSettle by rememberUpdatedState(onSettle)
    var lastStep by remember(plan) { mutableFloatStateOf(floor(plan.stepOf(khz))) }
    var lastStation by remember(plan) { mutableStateOf<Int?>(null) }

    // Follow frequency changes made elsewhere (buttons, presets, search) while idle.
    LaunchedEffect(khz, plan) {
        if (!dragging && !anim.isRunning && model.khzAt(pos) != khz) {
            val target = plan.stepOf(khz)
            if (abs(target - pos) < 40) {
                anim.snapTo(pos)
                anim.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow)) { pos = value }
            } else {
                pos = target
            }
        }
    }

    fun update(p: Float) {
        val clamped = p.coerceIn(0f, model.maxStep)
        pos = clamped
        val step = floor(clamped)
        val st = model.stationNear(clamped, 0.5f)
        if (haptics) {
            if (st != null && st != lastStation) hapticTick(view, true)
            else if (step != lastStep && plan.band != Band.SW) hapticTick(view, false)
        }
        lastStep = step
        lastStation = st
        latestMove(model.khzAt(clamped))
    }

    fun settleFrom(velocitySteps: Float) {
        scope.launch {
            anim.snapTo(pos)
            if (abs(velocitySteps) > 1f) {
                anim.updateBounds(0f, model.maxStep)
                anim.animateDecay(velocitySteps, exponentialDecay(frictionMultiplier = 1.4f)) { update(value) }
                anim.updateBounds(null, null)
            }
            val rest = model.restingStep(pos)
            anim.animateTo(rest, spring(stiffness = Spring.StiffnessMedium)) { update(value) }
            latestSettle(model.khzAt(rest))
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(colors.panel, colors.bg)))
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .semantics {
                contentDescription = "Tuning dial"
                stateDescription = "${FreqFormat.full(plan.band, khz)}. $stationLabel"
                progressBarRangeInfo = ProgressBarRangeInfo(pos, 0f..model.maxStep.coerceAtLeast(1f))
                setProgress { v -> val r = model.restingStep(v); pos = r; latestSettle(model.khzAt(r)); true }
                customActions = listOf(
                    CustomAccessibilityAction("Tune up") { val r = (pos + 1).coerceAtMost(model.maxStep); pos = r; latestSettle(model.khzAt(r)); true },
                    CustomAccessibilityAction("Tune down") { val r = (pos - 1).coerceAtLeast(0f); pos = r; latestSettle(model.khzAt(r)); true },
                )
            }
            .pointerInput(plan, stationKhz) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        tracker.resetTracking()
                        scope.launch { anim.stop() }
                    },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        update(pos - dx / pxPerStep)
                    },
                    onDragEnd = {
                        dragging = false
                        val v = tracker.calculateVelocity().x
                        settleFrom(-v / pxPerStep)
                    },
                    onDragCancel = {
                        dragging = false
                        settleFrom(0f)
                    },
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawScale(plan, pos, pxPerStep, stationKhz, colors.line, colors.muted, colors.fg, colors.teal, measurer)
            // Needle
            val cx = size.width / 2
            drawLine(colors.amber.copy(alpha = 0.25f), Offset(cx, 4.dp.toPx()), Offset(cx, size.height - 4.dp.toPx()), strokeWidth = 8.dp.toPx())
            drawLine(colors.amber, Offset(cx, 4.dp.toPx()), Offset(cx, size.height - 4.dp.toPx()), strokeWidth = 2.dp.toPx())
        }
    }
}

private fun majorEvery(band: Band): Int = when (band) {
    Band.FM -> 1000
    Band.MW -> 100
    Band.LW -> 50
    Band.SW -> 500
    Band.WEB -> 1
}

private fun minorEvery(band: Band): Int = when (band) {
    Band.FM -> 500
    Band.MW -> 50
    Band.LW -> 25
    Band.SW -> 100
    Band.WEB -> 1
}

private fun DrawScope.drawScale(
    plan: BandPlan, pos: Float, pxPerStep: Float, stations: List<Int>,
    tickColor: androidx.compose.ui.graphics.Color, labelColor: androidx.compose.ui.graphics.Color,
    majorColor: androidx.compose.ui.graphics.Color, stationColor: androidx.compose.ui.graphics.Color,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val w = size.width
    val h = size.height
    val mid = w / 2
    val half = (mid / pxPerStep).toInt() + 2
    val center = pos.roundToInt()
    val major = majorEvery(plan.band)
    val minor = minorEvery(plan.band)
    val base = h - 22.dp.toPx()
    val labelStyle = TextStyle(color = labelColor, fontSize = 11.sp, fontFamily = MonoFamily)
    for (k in -half..half) {
        val idx = center + k
        if (idx < 0 || idx > plan.steps) continue
        val x = mid + (idx - pos) * pxPerStep
        val khz = plan.khzAt(idx)
        val isMajor = plan.band == Band.WEB || (khz % major) < plan.stepKhz
        val isMinor = !isMajor && (khz % minor) < plan.stepKhz
        if (plan.band == Band.SW && !isMajor && !isMinor && pxPerStep < 4.dp.toPx() && idx % 4 != 0) continue
        val len = when {
            isMajor -> 30.dp.toPx()
            isMinor -> 20.dp.toPx()
            else -> 11.dp.toPx()
        }
        drawLine(
            color = if (isMajor) majorColor else tickColor,
            start = Offset(x, base), end = Offset(x, base - len),
            strokeWidth = if (isMajor) 1.6f.dp.toPx() else 1.dp.toPx(),
        )
        if (isMajor) {
            val text = FreqFormat.tick(plan.band, khz)
            val layout = measurer.measure(text, labelStyle)
            drawText(layout, topLeft = Offset(x - layout.size.width / 2f, base + 4.dp.toPx()))
        }
    }
    val dotY = 12.dp.toPx()
    stations.forEach { s ->
        val x = mid + (plan.stepOf(s) - pos) * pxPerStep
        if (x in -8f..(w + 8f)) drawCircle(stationColor, radius = 3.dp.toPx(), center = Offset(x, dotY))
    }
}
