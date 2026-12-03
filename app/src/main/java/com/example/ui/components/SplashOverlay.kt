package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.IndigoSoftBorder
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate900
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashOverlay(
    onBeginReveal: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val springEase = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
    val exitEase = remember { CubicBezierEasing(0.4f, 0f, 0.2f, 1f) }
    val density = LocalDensity.current

    val iconScale = remember { Animatable(0.85f) }
    val iconAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetDp = remember { Animatable(10f) }
    val progressValue = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayOffsetDp = remember { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "splash_emerald_pulse")
    val dotScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emerald_dot_scale"
    )
    val haloAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emerald_halo_alpha"
    )

    LaunchedEffect(Unit) {
        // 0.0s - 0.4s: App icon scales (0.85 -> 1.0) and fades in smoothly
        launch {
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 400, easing = springEase)
            )
        }
        launch {
            iconAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = springEase)
            )
        }

        // 0.2s - 0.6s: Title, subtitle & progress bar glide upward (10dp -> 0) and fade in
        launch {
            delay(200L)
            launch {
                textAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 400, easing = springEase)
                )
            }
            launch {
                textOffsetDp.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 400, easing = springEase)
                )
            }
        }

        // 0.15s - 1.1s: Progress bar sweeps cleanly
        launch {
            delay(150L)
            progressValue.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 920, easing = FastOutSlowInEasing)
            )
        }

        // 1.1s - 1.4s: Reveal Home underneath while overlay fades & lifts slightly (-12dp)
        delay(1100L)
        onBeginReveal()

        val fadeJob = launch {
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 300, easing = exitEase)
            )
        }
        val liftJob = launch {
            overlayOffsetDp.animateTo(
                targetValue = -12f,
                animationSpec = tween(durationMillis = 300, easing = springEase)
            )
        }
        fadeJob.join()
        liftJob.join()
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .zIndex(50f)
            .graphicsLayer {
                alpha = overlayAlpha.value
                translationY = with(density) { overlayOffsetDp.value.dp.toPx() }
            }
            .background(SlateBackground)
            .drawBehind {
                // Subtle radial indigo-to-slate glow centered behind the emblem
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            IndigoSoft.copy(alpha = 0.85f),
                            IndigoPrimary.copy(alpha = 0.05f),
                            SlateBackground
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = size.minDimension * 0.72f
                    )
                )
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("splash_overlay")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
        ) {
            // Elevated rounded icon container
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = PureWhite,
                shadowElevation = 14.dp,
                border = BorderStroke(1.dp, IndigoSoftBorder.copy(alpha = 0.7f)),
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = iconScale.value
                        scaleY = iconScale.value
                        alpha = iconAlpha.value
                    }
                    .testTag("splash_icon_container")
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    AppLogoBadge(
                        size = 82.dp,
                        cornerRadius = 20.dp,
                        shadowElevation = 4.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Title & Subtitle gliding up cleanly (0.2s - 0.6s)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = with(density) { textOffsetDp.value.dp.toPx() }
                }
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    ),
                    color = Slate900,
                    modifier = Modifier.testTag("splash_title")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.splash_subtitle),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = Slate500,
                    modifier = Modifier.testTag("splash_subtitle")
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Subtle animated progress bar + pulsing emerald accent dot
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                    alpha = haloAlpha
                                }
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(116.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(SlateBorder.copy(alpha = 0.7f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = progressValue.value.coerceIn(0f, 1f))
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            IndigoPrimary,
                                            EmeraldPrimary
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}
