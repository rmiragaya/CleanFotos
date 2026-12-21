package com.ropa.cleanfotos.ui

import android.view.WindowInsets.Type.systemBars
import android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ropa.cleanfotos.*
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun photoRequest(photo: Photo): ImageRequest {
    val context = LocalContext.current
    return remember(context, photo.key) {
        ImageRequest.Builder(context)
            .data(photo.uri)
            .memoryCacheKey(photo.key)
            .crossfade(false)
            .build()
    }
}

@Composable
fun Viewer(
    deck: DeckState,
    working: Boolean,
    decide: (Photo, Choice) -> Unit,
    undo: () -> Unit,
    albums: () -> Unit,
    review: () -> Unit,
    partial: Boolean,
) {
    val photo = deck.current ?: return
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var ready by remember(photo.key) { mutableStateOf(false) }
    var failed by remember(photo.key) { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(1) }
    var offset by remember(photo.key) { mutableFloatStateOf(0f) }
    var animating by remember(photo.key) { mutableStateOf(false) }
    var submitted by remember(photo.key) { mutableStateOf(false) }
    var hidden by remember(photo.key) { mutableStateOf(false) }
    var zoom by remember(photo.key) { mutableFloatStateOf(1f) }
    var pan by remember(photo.key) { mutableStateOf(Offset.Zero) }
    val enabled = !working && !animating && !submitted
    val showControls = !hidden && zoom == 1f
    val progress = (abs(offset) / (width * SWIPE_FRACTION)).coerceIn(0f, 1f)

    fun restoreView() {
        zoom = 1f
        pan = Offset.Zero
        hidden = false
    }
    BackHandler(!showControls) { restoreView() }
    if (!showControls) {
        val view = LocalView.current
        DisposableEffect(view) {
            val controller = view.windowInsetsController
            val previous = controller?.systemBarsBehavior
            controller?.systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(systemBars())
            onDispose {
                controller?.show(systemBars())
                if (previous != null) controller.systemBarsBehavior = previous
            }
        }
    }
    // Keep a dismissed image off-screen until its replacement arrives. If the write
    // fails the key is unchanged and we can restore the same photo for another try.
    LaunchedEffect(photo.key, submitted, working) {
        if (submitted && !working) {
            withFrameNanos { }
            offset = 0f
            submitted = false
        }
    }

    fun release(choice: Choice?) {
        if (!enabled) return
        if (choice == Choice.MARK && photo.favorite) {
            decide(photo, choice)
        }
        val accepted = choice?.takeUnless { it == Choice.MARK && photo.favorite }
        val target = when (accepted) {
            Choice.MARK -> -1.35f * width
            Choice.KEEP -> 1.35f * width
            null -> 0f
        }
        animating = true
        scope.launch {
            try {
                if (accepted != null) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                animate(offset, target, animationSpec = tween(if (accepted == null) 175 else 215)) {
                    value, _ -> offset = value
                }
                if (accepted != null) {
                    submitted = true
                    decide(photo, accepted)
                }
            } finally {
                animating = false
                if (!submitted) offset = 0f
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onSizeChanged { width = it.width.coerceAtLeast(1) },
    ) {
        deck.next?.let { next ->
            AsyncImage(
                model = photoRequest(next),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 0.95f + progress * .05f
                    scaleY = scaleX
                    alpha = .55f + progress * .45f
                },
                contentScale = ContentScale.Fit,
            )
        }
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    translationX = offset
                    rotationZ = offset / width * 10f
                }
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = photoRequest(photo),
                contentDescription = photo.name,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                },
                contentScale = ContentScale.Fit,
                onSuccess = { ready = true },
                onError = { failed = true },
            )
            if (failed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No se pudo abrir la foto", fontWeight = FontWeight.SemiBold)
                    TextButton({ decide(photo, Choice.KEEP) }, enabled = enabled) { Text("Saltar sin borrar") }
                }
            } else if (!ready) {
                CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp)
            }
        }
        if (ready) {
            Box(
                Modifier.fillMaxSize().testTag("photo")
                    .pointerInput(photo.key, enabled, width) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown()
                            var pinched = false
                            var moved = false
                            var cancelled = false
                            var drag = Offset.Zero
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.isConsumed }) {
                                    cancelled = true
                                    break
                                }
                                val touch = event.changes.first()
                                if (event.changes.size > 1) {
                                    pinched = true
                                    offset = 0f
                                    val factor = event.calculateZoom()
                                    val newZoom = (zoom * factor).coerceIn(1f, 5f)
                                    val center = event.calculateCentroid(useCurrent = false)
                                    if (center.isSpecified) {
                                        val pivot = center - Offset(size.width / 2f, size.height / 2f)
                                        pan = (pan - pivot) * (newZoom / zoom) + pivot + event.calculatePan()
                                    }
                                    zoom = newZoom
                                } else {
                                    val delta = touch.position - touch.previousPosition
                                    drag += delta
                                    if (drag.getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (zoom > 1f) pan += delta
                                    else if (moved && !pinched && !hidden) offset = drag.x
                                }
                                if (zoom > 1f || pinched) {
                                    val maxX = size.width * (zoom - 1f) / 2
                                    val maxY = size.height * (zoom - 1f) / 2
                                    pan = Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
                                }
                                if (moved || pinched) event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })

                            when {
                                cancelled -> offset = 0f
                                pinched -> if (zoom < 1.04f) restoreView()
                                !moved -> if (hidden || zoom > 1f) restoreView() else hidden = true
                                !hidden && zoom == 1f -> release(swipeChoice(drag.x, drag.y, size.width))
                            }
                        }
                    },
            )
        }

        if (showControls) {
            ViewerControls(
                deck, partial, enabled && ready, enabled && deck.canUndo,
                onChoice = { release(it) }, undo = undo, albums = albums, review = review,
            )
        }
        if (progress > 0f) {
            val keep = offset > 0
            val protected = photo.favorite && !keep
            val color = if (keep) Mint else if (protected) Gold else Coral
            Row(
                Modifier.align(Alignment.Center).graphicsLayer { alpha = progress }
                    .clip(RoundedCornerShape(16.dp))
                    .background(color).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Symbol(if (keep) Glyph.Check else if (protected) Glyph.Star else Glyph.Trash, tint = Night)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (keep) "Conservar" else if (protected) "Favorita protegida" else "Marcar",
                    color = Night, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                )
            }
        }
    }
}
