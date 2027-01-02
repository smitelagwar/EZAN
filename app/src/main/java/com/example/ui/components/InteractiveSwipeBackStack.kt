package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAnimationLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * iOS-standard interactive swipe-to-go-back parameters.
 */
object InteractiveSwipeBackDefaults {
    /** Screen-width fraction beyond which releasing commits the back navigation (37% = middle of 35-40%). */
    const val DISMISS_THRESHOLD_FRACTION = 0.37f

    /** Horizontal rightward fling velocity (in dp/sec) that commits back navigation even below threshold. */
    val FLING_VELOCITY_THRESHOLD_DP = 880.dp

    /** Minimum horizontal travel (in dp) required alongside a fling to prevent accidental micro-flicks. */
    val FLING_MIN_TRAVEL_DP = 24.dp

    /** Negative horizontal velocity (in dp/sec) cancelling a pop even if past distance threshold. */
    val CANCEL_FLING_VELOCITY_DP = 320.dp

    /** Underneath page parallax offset fraction at rest behind foreground page (iOS UINavigationController ~28%). */
    const val UNDERLAY_PARALLAX_FRACTION = 0.28f

    /** Maximum scrim darkness over the underneath page when foreground is at rest. */
    const val UNDERLAY_SCRIM_MAX_ALPHA = 0.24f

    /** Width of the dynamic soft edge shadow cast to the left of the sliding foreground page. */
    val EDGE_SHADOW_WIDTH = 22.dp

    /** Left edge inset (dp) reserved for Android's system edge back gesture (handled via PredictiveBackHandler). */
    val SYSTEM_EDGE_RESERVE_DP = 20.dp

    /** Horizontal-to-vertical dominance ratio required to lock into swipe-back without colliding with scroll/switches. */
    const val HORIZONTAL_DOMINANCE_RATIO = 1.65f

    /** Smooth iOS deceleration curve for programmatic push/pop transitions. */
    val IosDecelEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
}

/**
 * Evaluates whether a released horizontal swipe-back gesture should commit pop or snap back.
 * Extracted as a pure function for deterministic unit testing.
 */
internal fun shouldCommitInteractivePop(
    dragOffsetPx: Float,
    containerWidthPx: Float,
    velocityXPxPerSec: Float,
    flingVelocityThresholdPxPerSec: Float,
    flingMinTravelPx: Float,
    cancelFlingVelocityPxPerSec: Float,
    dismissThresholdFraction: Float = InteractiveSwipeBackDefaults.DISMISS_THRESHOLD_FRACTION
): Boolean {
    if (containerWidthPx <= 1f || dragOffsetPx <= 0f) return false
    // Strong deliberate flick back toward the left cancels pop even past threshold
    if (velocityXPxPerSec <= -cancelFlingVelocityPxPerSec) return false
    // Crisp rightward fling commits pop once finger moved past minimum travel
    if (velocityXPxPerSec >= flingVelocityThresholdPxPerSec && dragOffsetPx >= flingMinTravelPx) {
        return true
    }
    return dragOffsetPx >= containerWidthPx * dismissThresholdFraction
}

/**
 * Zero-recomposition bridge synchronizing root-level interactive swipe-to-go-back progress
 * between [InteractiveSwipeBackStack] and the host navigation container (e.g., MainActivity).
 *
 * Reading [progress] exclusively inside `graphicsLayer` / `drawWithContent` prevents full-tree
 * recompositions during 120Hz drags while eliminating 1-frame `LaunchedEffect` lag.
 */
@Stable
class RootSwipeBackBridge {
    var isActive by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var skipNextNavTransition by mutableStateOf(false)

    fun update(offsetPx: Float, widthPx: Float) {
        val p = if (widthPx > 1f) (offsetPx / widthPx).coerceIn(0f, 1f) else 0f
        progress = p
        if (p > 0.001f && !isActive) {
            isActive = true
        }
    }

    fun reset() {
        isActive = false
        progress = 0f
        skipNextNavTransition = false
    }
}

/**
 * Single source of truth controlling an interactive iOS-style navigation stack.
 * All three back triggers (interactive right-swipe, top-bar Back button, and Android system/predictive back)
 * coordinate through this single controller so double-pop, stuck offsets, or desynced stacks cannot occur.
 */
@Stable
class SwipeBackStackController<T : Any>(
    private val scope: CoroutineScope,
    private val getStack: () -> List<T>,
    private val setStack: (List<T>) -> Unit,
    private val isMotionAllowed: () -> Boolean,
    private val isRichMotionAllowed: () -> Boolean
) {
    internal val offsetPx = Animatable(0f)
    internal var dragOffsetPx by mutableFloatStateOf(0f)
    internal var containerWidthPx by mutableFloatStateOf(0f)
    internal var isDragging by mutableStateOf(false)
    internal var isSettling by mutableStateOf(false)

    internal val currentOffsetPx: Float
        get() = if (isDragging) dragOffsetPx else offsetPx.value

    private var activeJob: Job? = null

    val canPopInternal: Boolean
        get() = getStack().isNotEmpty()

    /**
     * Pushes a new destination onto the stack with a smooth right-to-left iOS slide-in.
     * Guarded against duplicate rapid pushes of the identical top destination.
     */
    fun push(destination: T) {
        val current = getStack()
        if (current.lastOrNull() == destination && !isSettling) return

        activeJob?.cancel()
        isDragging = false

        val width = containerWidthPx
        setStack(current + destination)

        if (!isMotionAllowed() || width <= 1f) {
            isSettling = false
            activeJob = scope.launch { offsetPx.snapTo(0f) }
            return
        }

        isSettling = true
        activeJob = scope.launch {
            try {
                offsetPx.snapTo(width)
                val duration = if (isRichMotionAllowed()) 270 else 160
                offsetPx.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = duration,
                        easing = InteractiveSwipeBackDefaults.IosDecelEasing
                    )
                )
            } finally {
                isSettling = false
            }
        }
    }

    /**
     * Animates the current top sub-page smoothly off to the right and pops it once.
     * Safe against rapid repeated clicks (top-bar Back + system Back simultaneously).
     */
    fun popAnimated() {
        val current = getStack()
        if (current.isEmpty() || isSettling) return

        activeJob?.cancel()
        isDragging = false

        val width = containerWidthPx
        if (!isMotionAllowed() || width <= 1f) {
            setStack(current.dropLast(1))
            activeJob = scope.launch { offsetPx.snapTo(0f) }
            return
        }

        val targetStackSize = current.size
        isSettling = true
        activeJob = scope.launch {
            try {
                val remainingFraction = ((width - offsetPx.value) / width).coerceIn(0.15f, 1f)
                val baseDuration = if (isRichMotionAllowed()) 240 else 145
                val duration = (baseDuration * remainingFraction).toInt().coerceIn(90, baseDuration)
                offsetPx.animateTo(
                    targetValue = width,
                    animationSpec = tween(
                        durationMillis = duration,
                        easing = InteractiveSwipeBackDefaults.IosDecelEasing
                    )
                )
                // Only pop if stack wasn't already altered externally
                val latest = getStack()
                if (latest.size == targetStackSize && latest.isNotEmpty()) {
                    setStack(latest.dropLast(1))
                }
                offsetPx.snapTo(0f)
            } finally {
                isSettling = false
            }
        }
    }

    internal fun onDragStart() {
        if (isSettling) return
        activeJob?.cancel()
        dragOffsetPx = offsetPx.value
        isDragging = true
    }

    internal fun onDragSnapTo(targetPx: Float) {
        val width = containerWidthPx
        if (width <= 1f) return
        dragOffsetPx = targetPx.coerceIn(0f, width)
    }

    internal fun onDragEnd(
        commitPop: Boolean,
        velocityXPxPerSec: Float,
        onCommitPop: () -> Unit
    ) {
        val width = containerWidthPx
        val startOffset = if (isDragging) dragOffsetPx else offsetPx.value
        activeJob?.cancel()

        if (width <= 1f) {
            isDragging = false
            dragOffsetPx = 0f
            if (commitPop) onCommitPop()
            return
        }

        if (!isMotionAllowed()) {
            isDragging = false
            dragOffsetPx = 0f
            activeJob = scope.launch {
                offsetPx.snapTo(0f)
                if (commitPop) onCommitPop()
            }
            return
        }

        isSettling = true
        activeJob = scope.launch {
            try {
                // Snap Animatable synchronously to exact release position BEFORE leaving drag mode
                offsetPx.snapTo(startOffset.coerceIn(0f, width))
                isDragging = false
                if (commitPop) {
                    val remaining = (width - offsetPx.value).coerceAtLeast(0f)
                    val remainingFrac = (remaining / width).coerceIn(0.12f, 1f)
                    val velocityBoost = (velocityXPxPerSec / (width * 2.5f)).coerceIn(0f, 0.55f)
                    val duration = ((230f * remainingFrac) * (1f - velocityBoost))
                        .toInt()
                        .coerceIn(85, 230)
                    offsetPx.animateTo(
                        targetValue = width,
                        animationSpec = tween(
                            durationMillis = duration,
                            easing = InteractiveSwipeBackDefaults.IosDecelEasing
                        )
                    )
                    onCommitPop()
                    offsetPx.snapTo(0f)
                } else {
                    offsetPx.animateTo(
                        targetValue = 0f,
                        initialVelocity = velocityXPxPerSec.coerceIn(-width * 3f, width * 2f),
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            } finally {
                isDragging = false
                isSettling = false
            }
        }
    }

    internal fun resetImmediately() {
        activeJob?.cancel()
        isDragging = false
        dragOffsetPx = 0f
        isSettling = false
        scope.launch { offsetPx.snapTo(0f) }
    }
}

/**
 * High-performance, iOS-grade interactive swipe-to-go-back container.
 *
 * Supports:
 * 1. Nested internal stack (`backStack: List<T>`) over `rootContent`:
 *    - Live underlay rendering with `-28% -> 0%` GPU parallax and `0.24 -> 0` dimming scrim.
 *    - 0 GPU overdraw when resting (`alpha = 0f`), 0ms Frame-1 latency on drag start.
 *    - Dynamic soft left-edge shadow on the sliding foreground page.
 *    - Full `PredictiveBackHandler` support (Android 14+ system edge gesture + 3-button Back).
 * 2. Optional root-level swipe-back (`canSwipeBackFromRoot == true` when `backStack.isEmpty()`):
 *    - Slides the root screen right 1:1 with the finger while reporting live `[0f..1f]` progress
 *      to [onRootSwipeProgressChange] so the host container (e.g., MainActivity) can reveal the
 *      previous screen in synchronized parallax, then commits via [onRootSwipeBackCommit].
 * 3. Zero touch conflicts:
 *    - Listens on `PointerEventPass.Main` BEFORE locking so children (`Slider`, `Switch`,
 *      `LazyColumn`, `horizontalScroll`) always receive priority.
 *    - Only locks on deliberate rightward horizontal drags (`dx > touchSlop * 1.15f` AND
 *      `dx > |dy| * 1.65f` AND `!change.isConsumed`).
 *    - Once locked, consumes events in `PointerEventPass.Initial` so vertical scrolling or child
 *      taps never interfere mid-swipe.
 *    - Respects Android's left system edge back zone (`SYSTEM_EDGE_RESERVE_DP`) without fighting OS gestures.
 */
@Composable
fun <T : Any> InteractiveSwipeBackStack(
    backStack: List<T>,
    onBackStackChange: (List<T>) -> Unit,
    canSwipeBackFromRoot: Boolean = false,
    rootSwipeBridge: RootSwipeBackBridge? = null,
    onRootSwipeProgressChange: (Float) -> Unit = {},
    onRootSwipeBackCommit: () -> Unit = {},
    modifier: Modifier = Modifier,
    rootContent: @Composable (push: (T) -> Unit) -> Unit,
    pageContent: @Composable (page: T, push: (T) -> Unit, pop: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val animLevel = LocalAnimationLevel.current
    val density = LocalDensity.current
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current

    val currentStackState by rememberUpdatedState(backStack)
    val onStackChangeState by rememberUpdatedState(onBackStackChange)
    val canSwipeRootState by rememberUpdatedState(canSwipeBackFromRoot)
    val onRootProgressState by rememberUpdatedState(onRootSwipeProgressChange)
    val onRootCommitState by rememberUpdatedState(onRootSwipeBackCommit)
    val allowMotionState by rememberUpdatedState(animLevel.allowsMotion)
    val allowRichMotionState by rememberUpdatedState(animLevel.allowsRichMotion)

    val controller = remember(scope) {
        SwipeBackStackController(
            scope = scope,
            getStack = { currentStackState },
            setStack = { onStackChangeState(it) },
            isMotionAllowed = { allowMotionState },
            isRichMotionAllowed = { allowRichMotionState }
        )
    }

    // Separate Animatable + synchronous live drag offset for root-level swipe-back (0-frame lag)
    val rootOffsetPx = remember { Animatable(0f) }
    var rootDragOffsetPx by remember { mutableFloatStateOf(0f) }
    var isRootDragging by remember { mutableStateOf(false) }
    var isRootSettling by remember { mutableStateOf(false) }
    var rootCommitted by remember { mutableStateOf(false) }
    var rootJob by remember { mutableStateOf<Job?>(null) }

    fun currentRootOffsetPx(): Float = if (isRootDragging) rootDragOffsetPx else rootOffsetPx.value

    fun syncRootProgress(offsetPx: Float) {
        val w = controller.containerWidthPx
        val p = if (w > 1f) (offsetPx / w).coerceIn(0f, 1f) else 0f
        rootSwipeBridge?.update(offsetPx, w)
        onRootProgressState(p)
    }

    suspend fun animateRootExitAndCommit(startOffsetPx: Float, initialVelocityPxPerSec: Float) {
        val width = controller.containerWidthPx
        isRootSettling = true
        try {
            if (!allowMotionState || width <= 1f) {
                isRootDragging = false
                rootCommitted = true
                rootSwipeBridge?.isActive = true
                rootSwipeBridge?.progress = 1f
                rootSwipeBridge?.skipNextNavTransition = true
                onRootProgressState(1f)
                onRootCommitState()
                return
            }
            val clampedStart = startOffsetPx.coerceIn(0f, width)
            rootOffsetPx.snapTo(clampedStart)
            isRootDragging = false
            rootSwipeBridge?.isActive = true
            syncRootProgress(clampedStart)

            val remaining = (width - clampedStart).coerceAtLeast(0f)
            val remainingFrac = (remaining / width).coerceIn(0.14f, 1f)
            val velocityBoost = (initialVelocityPxPerSec / (width * 2.5f)).coerceIn(0f, 0.50f)
            val baseDuration = if (allowRichMotionState) 250f else 155f
            val duration = ((baseDuration * remainingFrac) * (1f - velocityBoost))
                .toInt()
                .coerceIn(95, baseDuration.toInt())
            rootOffsetPx.animateTo(
                targetValue = width,
                animationSpec = tween(
                    durationMillis = duration,
                    easing = InteractiveSwipeBackDefaults.IosDecelEasing
                )
            ) {
                syncRootProgress(value)
            }
            // Keep rootOffsetPx at `width` and bridge progress at `1f` so NavHost hands off
            // seamlessly with ExitTransition.None / EnterTransition.None (ZERO 1-frame snap-back flash!).
            rootCommitted = true
            rootSwipeBridge?.isActive = true
            rootSwipeBridge?.progress = 1f
            rootSwipeBridge?.skipNextNavTransition = true
            onRootProgressState(1f)
            onRootCommitState()
        } finally {
            isRootDragging = false
            isRootSettling = false
        }
    }

    suspend fun animateRootCancel(startOffsetPx: Float, initialVelocityPxPerSec: Float) {
        val width = controller.containerWidthPx
        isRootSettling = true
        try {
            if (!allowMotionState || width <= 1f) {
                isRootDragging = false
                rootOffsetPx.snapTo(0f)
            } else {
                val clampedStart = startOffsetPx.coerceIn(0f, width)
                rootOffsetPx.snapTo(clampedStart)
                isRootDragging = false
                rootOffsetPx.animateTo(
                    targetValue = 0f,
                    initialVelocity = initialVelocityPxPerSec.coerceIn(-width * 3f, width * 2f),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) {
                    syncRootProgress(value)
                }
            }
            rootSwipeBridge?.isActive = false
            rootSwipeBridge?.progress = 0f
            onRootProgressState(0f)
        } finally {
            isRootDragging = false
            isRootSettling = false
        }
    }

    // Safety invariant: only clear bridge on dispose if we weren't handed off via a committed root pop
    // (when committed, MainActivity's LaunchedEffect(currentRoute) resets bridge AFTER route switches).
    DisposableEffect(Unit) {
        onDispose {
            if (!rootCommitted) {
                rootSwipeBridge?.isActive = false
                rootSwipeBridge?.progress = 0f
                onRootProgressState(0f)
            }
        }
    }

    // Reset root offset cleanly if user enters a sub-page
    LaunchedEffect(backStack.isNotEmpty()) {
        if (backStack.isNotEmpty() && rootOffsetPx.value != 0f) {
            rootJob?.cancel()
            isRootDragging = false
            isRootSettling = false
            rootCommitted = false
            rootOffsetPx.snapTo(0f)
            rootSwipeBridge?.isActive = false
            rootSwipeBridge?.progress = 0f
            onRootProgressState(0f)
        }
    }

    // Predictive Back (Android 14+ edge gesture + standard 3-button / hardware Back key)
    // Covers BOTH internal sub-pages AND Settings Hub root -> Home for one unified silky iOS transition!
    PredictiveBackHandler(enabled = backStack.isNotEmpty() || canSwipeBackFromRoot) { progressFlow ->
        val isSubPageMode = currentStackState.isNotEmpty()
        val width = controller.containerWidthPx
        var receivedPredictiveEvent = false

        if (isSubPageMode) {
            try {
                progressFlow.collect { backEvent ->
                    if (!controller.isSettling && width > 1f && allowMotionState) {
                        receivedPredictiveEvent = true
                        controller.isDragging = true
                        controller.dragOffsetPx = (backEvent.progress * width).coerceIn(0f, width)
                    }
                }
                if (receivedPredictiveEvent) {
                    val targetStackSize = currentStackState.size
                    controller.onDragEnd(
                        commitPop = true,
                        velocityXPxPerSec = with(density) { 600.dp.toPx() },
                        onCommitPop = {
                            val latest = currentStackState
                            if (latest.size == targetStackSize && latest.isNotEmpty()) {
                                onStackChangeState(latest.dropLast(1))
                            }
                        }
                    )
                } else {
                    controller.isDragging = false
                    controller.popAnimated()
                }
            } catch (_: CancellationException) {
                controller.onDragEnd(
                    commitPop = false,
                    velocityXPxPerSec = 0f,
                    onCommitPop = {}
                )
            }
        } else if (canSwipeRootState && !isRootSettling && !rootCommitted) {
            try {
                progressFlow.collect { backEvent ->
                    if (width > 1f && allowMotionState) {
                        receivedPredictiveEvent = true
                        isRootDragging = true
                        val px = (backEvent.progress * width).coerceIn(0f, width)
                        rootDragOffsetPx = px
                        syncRootProgress(px)
                    }
                }
                val startPx = if (receivedPredictiveEvent) rootDragOffsetPx else rootOffsetPx.value
                val boostVel = if (receivedPredictiveEvent) with(density) { 550.dp.toPx() } else 0f
                rootJob?.cancel()
                rootJob = scope.launch { animateRootExitAndCommit(startPx, boostVel) }
            } catch (_: CancellationException) {
                val startPx = currentRootOffsetPx()
                rootJob?.cancel()
                rootJob = scope.launch { animateRootCancel(startPx, 0f) }
            }
        }
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    val edgeShadowWidthPx = with(density) { InteractiveSwipeBackDefaults.EDGE_SHADOW_WIDTH.toPx() }
    val systemEdgeReservePx = with(density) { InteractiveSwipeBackDefaults.SYSTEM_EDGE_RESERVE_DP.toPx() }
    val flingVelocityThresholdPx = with(density) { InteractiveSwipeBackDefaults.FLING_VELOCITY_THRESHOLD_DP.toPx() }
    val flingMinTravelPx = with(density) { InteractiveSwipeBackDefaults.FLING_MIN_TRAVEL_DP.toPx() }
    val cancelFlingVelocityPx = with(density) { InteractiveSwipeBackDefaults.CANCEL_FLING_VELOCITY_DP.toPx() }
    val touchSlopPx = viewConfig.touchSlop

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(
                touchSlopPx,
                systemEdgeReservePx,
                flingVelocityThresholdPx,
                flingMinTravelPx,
                cancelFlingVelocityPx
            ) {
                awaitPointerEventScope {
                    while (true) {
                        // Wait for first finger down on Main pass (non-blocking for all children)
                        val downEvent = awaitPointerEvent(PointerEventPass.Main)
                        val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                            ?: continue

                        val isSubPageMode = currentStackState.isNotEmpty()
                        val isRootMode = !isSubPageMode && canSwipeRootState

                        if (!isSubPageMode && !isRootMode) continue
                        if (isSubPageMode && controller.isSettling) continue
                        if (isRootMode && (isRootSettling || rootCommitted)) continue

                        // Respect Android's left system edge gesture zone so OS edge back never fights us
                        // (OS edge back still produces the exact same parallax animation via PredictiveBackHandler!)
                        if (down.position.x < systemEdgeReservePx) continue

                        val pointerId = down.id
                        val startPos = down.position
                        var locked = false
                        var aborted = false
                        var dragX = 0f
                        var crossedThresholdHapticSent = false
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        while (true) {
                            // CRITICAL CONFLICT-FREE TWO-PASS STRATEGY:
                            // - Before locking: observe on Main pass AFTER children (Sliders, Switches,
                            //   LazyColumn, horizontalScroll get first dibs and consume their own gestures).
                            // - After locking: intercept on Initial pass BEFORE children so vertical
                            //   scrolling or child taps can NEVER trigger mid-swipe!
                            val pass = if (locked) PointerEventPass.Initial else PointerEventPass.Main
                            val event = awaitPointerEvent(pass)
                            val change: PointerInputChange = event.changes.firstOrNull { it.id == pointerId }
                                ?: break

                            if (!change.pressed) {
                                if (locked) {
                                    change.consume()
                                    val width = controller.containerWidthPx
                                    val vx = runCatching { velocityTracker.calculateVelocity().x }.getOrDefault(0f)
                                    val commit = shouldCommitInteractivePop(
                                        dragOffsetPx = dragX,
                                        containerWidthPx = width,
                                        velocityXPxPerSec = vx,
                                        flingVelocityThresholdPxPerSec = flingVelocityThresholdPx,
                                        flingMinTravelPx = flingMinTravelPx,
                                        cancelFlingVelocityPxPerSec = cancelFlingVelocityPx
                                    )
                                    if (isSubPageMode) {
                                        val targetStackSize = currentStackState.size
                                        controller.onDragEnd(
                                            commitPop = commit,
                                            velocityXPxPerSec = vx,
                                            onCommitPop = {
                                                val latest = currentStackState
                                                if (latest.size == targetStackSize && latest.isNotEmpty()) {
                                                    onStackChangeState(latest.dropLast(1))
                                                }
                                            }
                                        )
                                    } else {
                                        val releaseOffset = dragX
                                        rootJob?.cancel()
                                        rootJob = scope.launch {
                                            if (commit) {
                                                animateRootExitAndCommit(releaseOffset, vx)
                                            } else {
                                                animateRootCancel(releaseOffset, vx)
                                            }
                                        }
                                    }
                                }
                                break
                            }

                            if (!locked) {
                                // If any child (Slider, Switch, LazyColumn, horizontalScroll) already consumed
                                // this pointer, immediately yield for the remainder of the touch gesture.
                                if (change.isConsumed) {
                                    aborted = true
                                    break
                                }

                                val totalDx = change.position.x - startPos.x
                                val totalDy = change.position.y - startPos.y
                                val absDx = abs(totalDx)
                                val absDy = abs(totalDy)

                                // Abort cleanly if user is scrolling vertically or dragging leftward
                                if (absDy > touchSlopPx || totalDx < -touchSlopPx * 0.6f) {
                                    aborted = true
                                    break
                                }

                                // Lock ONLY on deliberate rightward horizontal drag
                                val horizontalLockSlop = touchSlopPx * 1.15f
                                if (totalDx > horizontalLockSlop &&
                                    absDx > absDy * InteractiveSwipeBackDefaults.HORIZONTAL_DOMINANCE_RATIO
                                ) {
                                    locked = true
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val width = controller.containerWidthPx
                                    dragX = (totalDx - horizontalLockSlop).coerceIn(0f, width.coerceAtLeast(1f))
                                    if (isSubPageMode) {
                                        controller.onDragStart()
                                        controller.onDragSnapTo(dragX)
                                    } else {
                                        rootJob?.cancel()
                                        rootDragOffsetPx = dragX
                                        isRootDragging = true
                                        rootSwipeBridge?.isActive = true
                                        if (width > 1f) {
                                            syncRootProgress(dragX)
                                        }
                                    }
                                }
                            } else {
                                // Locked in interactive swipe-back: consume before children & track 1:1
                                val delta = change.positionChange()
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)

                                val width = controller.containerWidthPx
                                if (width > 1f) {
                                    dragX = (dragX + delta.x).coerceIn(0f, width)
                                    val snapTarget = dragX
                                    if (isSubPageMode) {
                                        controller.onDragSnapTo(snapTarget)
                                    } else {
                                        rootDragOffsetPx = snapTarget
                                        syncRootProgress(snapTarget)
                                    }
                                    if (!crossedThresholdHapticSent &&
                                        snapTarget >= width * InteractiveSwipeBackDefaults.DISMISS_THRESHOLD_FRACTION
                                    ) {
                                        crossedThresholdHapticSent = true
                                        runCatching {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    } else if (crossedThresholdHapticSent &&
                                        snapTarget < width * (InteractiveSwipeBackDefaults.DISMISS_THRESHOLD_FRACTION - 0.05f)
                                    ) {
                                        crossedThresholdHapticSent = false
                                    }
                                }
                            }
                        }

                        if (aborted) {
                            // Drain until finger lifts so we never accidentally re-trigger mid-scroll
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                val stillDown = ev.changes.any { it.id == pointerId && it.pressed }
                                if (!stillDown) break
                            }
                        }
                    }
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        if (controller.containerWidthPx != widthPx && widthPx > 1f) {
            controller.containerWidthPx = widthPx
        }

        val topPage = backStack.lastOrNull()
        val previousPage = if (backStack.size >= 2) backStack[backStack.size - 2] else null

        if (topPage == null) {
            // Root layer (e.g., SettingsHubContent) — translates right 1:1 during root interactive swipe-back
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = currentRootOffsetPx()
                    }
                    .drawWithContent {
                        drawContent()
                        val offset = currentRootOffsetPx()
                        if (offset > 0.5f && widthPx > 1f) {
                            val progress = (offset / widthPx).coerceIn(0f, 1f)
                            val shadowAlpha = 0.20f * (1f - progress * 0.85f)
                            if (shadowAlpha > 0.005f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = shadowAlpha)
                                        ),
                                        startX = -edgeShadowWidthPx,
                                        endX = 0f
                                    ),
                                    topLeft = Offset(-edgeShadowWidthPx, 0f),
                                    size = Size(edgeShadowWidthPx, size.height)
                                )
                            }
                        }
                    }
                    .background(backgroundColor)
            ) {
                rootContent(controller::push)
            }
        } else {
            // 1. UNDERLAY LAYER (warm in memory for 0ms Frame-1 drag start, 0 GPU overdraw at rest,
            //    occluded from TalkBack/tests via clearAndSetSemantics & touch blocker)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics {}
                    .pointerInput(Unit) {
                        // Never allow stray taps to leak into occluded underlay page
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                            }
                        }
                    }
                    .graphicsLayer {
                        val offset = controller.currentOffsetPx
                        val visible = offset > 0.5f
                        alpha = if (visible) 1f else 0f
                        if (visible && widthPx > 1f) {
                            val progress = (offset / widthPx).coerceIn(0f, 1f)
                            translationX = -widthPx *
                                InteractiveSwipeBackDefaults.UNDERLAY_PARALLAX_FRACTION *
                                (1f - progress)
                        } else {
                            translationX = 0f
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        val offset = controller.currentOffsetPx
                        if (offset > 0.5f && widthPx > 1f) {
                            val progress = (offset / widthPx).coerceIn(0f, 1f)
                            val scrimAlpha = InteractiveSwipeBackDefaults.UNDERLAY_SCRIM_MAX_ALPHA *
                                (1f - progress)
                            if (scrimAlpha > 0.002f) {
                                drawRect(Color.Black.copy(alpha = scrimAlpha))
                            }
                        }
                    }
                    .background(backgroundColor)
            ) {
                if (previousPage == null) {
                    rootContent(controller::push)
                } else {
                    pageContent(previousPage, controller::push, controller::popAnimated)
                }
            }

            // 2. FOREGROUND ACTIVE SUB-PAGE LAYER (tracks finger 1:1 + dynamic soft left edge shadow)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = controller.currentOffsetPx
                    }
                    .drawWithContent {
                        drawContent()
                        val offset = controller.currentOffsetPx
                        if (offset > 0.5f && widthPx > 1f) {
                            val progress = (offset / widthPx).coerceIn(0f, 1f)
                            val shadowAlpha = 0.22f * (1f - progress * 0.85f)
                            if (shadowAlpha > 0.005f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = shadowAlpha)
                                        ),
                                        startX = -edgeShadowWidthPx,
                                        endX = 0f
                                    ),
                                    topLeft = Offset(-edgeShadowWidthPx, 0f),
                                    size = Size(edgeShadowWidthPx, size.height)
                                )
                            }
                        }
                    }
                    .background(backgroundColor)
            ) {
                pageContent(topPage, controller::push, controller::popAnimated)
            }
        }
    }
}
