package ru.eposyou.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PushDownPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val pullState = rememberPullToRefreshState()
    val clampedPull = pullState.distanceFraction.coerceIn(0f, 1.35f)
    val targetPushDp = if (isRefreshing) {
        72f
    } else {
        (clampedPull * 62f).coerceAtMost(86f)
    }
    val animatedPushDp by animateFloatAsState(
        targetValue = targetPushDp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 380f
        ),
        label = "smoothPush"
    )
    val targetArc = if (isRefreshing) 1f else (clampedPull / 1.15f).coerceIn(0f, 1f)
    val animatedArc by animateFloatAsState(
        targetValue = targetArc,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 200f
        ),
        label = "arcClose"
    )
    val visualFraction = (animatedPushDp / 64f).coerceIn(0f, 1f)
    val ringColor = MaterialTheme.colorScheme.primary

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
        indicator = {}
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedPushDp.dp)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            if (animatedPushDp > 4f) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            alpha = visualFraction
                            val s = 0.7f + 0.3f * visualFraction
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isRefreshing && animatedArc >= 0.96f) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.8.dp,
                            color = ringColor
                        )
                    } else {
                        Canvas(modifier = Modifier.size(26.dp)) {
                            val sweep = 360f * animatedArc
                            drawArc(
                                color = ringColor,
                                startAngle = -90f - sweep / 2f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(
                                    width = 2.8.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = animatedPushDp.dp.toPx()
                }
        ) {
            content()
        }
    }
}
