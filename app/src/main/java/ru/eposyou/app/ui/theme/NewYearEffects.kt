package ru.eposyou.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val SNOWFLAKE_SVG_PATH =
    "M7.007.5a.5.5 0 0 1 1 0v2.024a1 1 0 0 0 .268-.227l1.027-1.233a.5.5 0 0 1 .769.64L8.275 3.86a1 1 0 0 1-.268.227v2.548l2.207-1.274q0-.172.062-.346l.968-2.632a.5.5 0 1 1 .938.345l-.554 1.506a1 1 0 0 0-.062.346l1.753-1.012a.5.5 0 1 1 .5.866l-1.753 1.012q.15.087.33.119l1.582.273a.5.5 0 1 1-.17.986l-2.764-.478a1 1 0 0 1-.33-.12L8.506 7.5l2.207 1.274a1 1 0 0 1 .33-.119l2.764-.478a.5.5 0 1 1 .17.986l-1.582.273a1 1 0 0 0-.33.12l1.753 1.011a.5.5 0 1 1-.5.866l-1.753-1.012q0 .173.062.346l.554 1.506a.5.5 0 0 1-.938.345l-.968-2.632a1 1 0 0 1-.062-.346L8.007 8.366v2.548q.149.087.268.227l1.796 2.155a.5.5 0 0 1-.769.64l-1.027-1.233a1 1 0 0 0-.268-.226V14.5a.5.5 0 0 1-1 0v-2.024a1 1 0 0 0-.269.227l-1.027 1.233a.5.5 0 0 1-.768-.64l1.795-2.155a1 1 0 0 1 .269-.227V8.366L4.8 9.64q0 .172-.062.346l-.969 2.632a.5.5 0 1 1-.938-.345l.554-1.506a1 1 0 0 0 .062-.346l-1.753 1.012a.5.5 0 0 1-.5-.866l1.753-1.012a1 1 0 0 0-.33-.119l-1.582-.273a.5.5 0 0 1 .17-.986l2.764.478q.181.032.33.12L6.508 7.5L4.3 6.226a1 1 0 0 1-.33.119l-2.765.478a.5.5 0 1 1-.17-.986l1.582-.273a1 1 0 0 0 .33-.12l-1.753-1.01a.5.5 0 1 1 .5-.866L3.447 4.58q0-.172-.062-.346L2.83 2.727a.5.5 0 1 1 .938-.345l.969 2.632a1 1 0 0 1 .062.346l2.207 1.274V4.086a1 1 0 0 1-.269-.227L4.943 1.704a.5.5 0 0 1 .768-.64l1.027 1.233q.12.141.269.227z"

private data class Snowflake(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val sizeDp: Float,
    val driftAmpDp: Float,
    val driftFreq: Float,
    val rotSpeedDeg: Float,
    val phase: Float,
    val alpha: Float
)

@Composable
fun FallingSnowOverlay(modifier: Modifier = Modifier) {
    val snowflakePath = remember {
        PathParser().parsePathString(SNOWFLAKE_SVG_PATH).toPath().apply {
            fillType = PathFillType.EvenOdd
        }
    }

    val flakes = remember {
        val rnd = Random(2027)
        List(44) {
            Snowflake(
                xFrac = rnd.nextFloat(),
                yOffset = rnd.nextFloat(),
                speed = 0.04f + rnd.nextFloat() * 0.055f,
                sizeDp = 10f + rnd.nextFloat() * 12f,
                driftAmpDp = 8f + rnd.nextFloat() * 16f,
                driftFreq = 0.6f + rnd.nextFloat() * 1.1f,
                rotSpeedDeg = (if (rnd.nextBoolean()) 1f else -1f) * (18f + rnd.nextFloat() * 34f),
                phase = rnd.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.38f + rnd.nextFloat() * 0.45f
            )
        }
    }

    val frameTime = remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                frameTime.longValue = now - startNanos
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = frameTime.longValue / 1_000_000_000f
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        flakes.forEach { f ->
            val yFrac = (f.yOffset + t * f.speed) % 1.08f - 0.04f
            val y = yFrac * h
            val drift = sin(t * f.driftFreq + f.phase) * f.driftAmpDp.dp.toPx()
            val x = (f.xFrac * w + drift + w) % w
            val targetPx = f.sizeDp.dp.toPx()
            val scale = targetPx / 16f
            val angle = (t * f.rotSpeedDeg + f.phase * 57f) % 360f

            withTransform({
                translate(left = x, top = y)
                rotate(degrees = angle, pivot = Offset.Zero)
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                translate(left = -8f, top = -8f)
            }) {
                drawPath(
                    path = snowflakePath,
                    color = Color(0xFFEAF4FF).copy(alpha = f.alpha)
                )
            }
        }
    }
}

@Composable
fun HeaderGarlandOverlay(modifier: Modifier = Modifier) {
    val frameTime = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                frameTime.longValue = now - startNanos
            }
        }
    }

    val bulbColors = remember {
        listOf(
            Color(0xFFFF5252),
            Color(0xFFFFD740),
            Color(0xFF40C4FF),
            Color(0xFF69F0AE),
            Color(0xFFFF80AB)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
    ) {
        val w = size.width
        if (w <= 0f) return@Canvas
        val t = frameTime.longValue / 1_000_000_000f

        val loops = 5
        val loopW = w / loops
        val wireTop = 2.dp.toPx()
        val wireSag = 11.dp.toPx()

        val wirePath = Path().apply {
            moveTo(0f, wireTop)
            for (i in 0 until loops) {
                val x0 = i * loopW
                val x1 = x0 + loopW
                val midX = (x0 + x1) / 2f
                quadraticTo(midX, wireTop + wireSag, x1, wireTop)
            }
        }
        drawPath(
            path = wirePath,
            color = Color(0xFF1F3B2C),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )

        val bulbsPerLoop = 3
        val totalBulbs = loops * bulbsPerLoop
        for (i in 0..totalBulbs) {
            val u = i.toFloat() / totalBulbs
            val x = u * w
            val localU = (i % bulbsPerLoop).toFloat() / bulbsPerLoop
            val sagFactor = 4f * localU * (1f - localU)
            val wireY = wireTop + (wireSag * 0.55f) * sagFactor
            val bulbY = wireY + 5.dp.toPx()

            val color = bulbColors[i % bulbColors.size]
            val pulse = 0.55f + 0.45f * sin(t * 2.6f + i * 0.9f)

            drawLine(
                color = Color(0xFF263238),
                start = Offset(x, wireY),
                end = Offset(x, bulbY - 2.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = 0.55f * pulse),
                        color.copy(alpha = 0f)
                    ),
                    center = Offset(x, bulbY),
                    radius = 12.dp.toPx()
                ),
                radius = 12.dp.toPx(),
                center = Offset(x, bulbY)
            )
            drawCircle(
                color = color.copy(alpha = 0.78f + 0.22f * pulse),
                radius = 3.8.dp.toPx(),
                center = Offset(x, bulbY)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * pulse),
                radius = 1.2.dp.toPx(),
                center = Offset(x - 1.dp.toPx(), bulbY - 1.dp.toPx())
            )
        }
    }
}

@Composable
fun SnowDriftsOverlay(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val backPath = Path().apply {
            moveTo(0f, h)
            val mounds = 6
            val segW = w / mounds
            for (i in 0 until mounds) {
                val x0 = i * segW
                val x1 = x0 + segW
                val mid = (x0 + x1) / 2f
                val peak = if (i % 2 == 0) 2.dp.toPx() else 5.dp.toPx()
                quadraticTo(mid, peak, x1, h * 0.68f)
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = backPath,
            color = Color(0xFFD6E9FF).copy(alpha = 0.9f)
        )

        val frontPath = Path().apply {
            moveTo(0f, h)
            val mounds = 5
            val segW = w / mounds
            for (i in 0 until mounds) {
                val x0 = i * segW
                val x1 = x0 + segW
                val mid = (x0 + x1) / 2f
                val peak = if (i % 2 == 1) 1.5.dp.toPx() else 6.dp.toPx()
                quadraticTo(mid, peak, x1, h * 0.78f)
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = frontPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.97f),
                    Color(0xFFEAF3FF).copy(alpha = 0.92f)
                )
            )
        )
    }
}
