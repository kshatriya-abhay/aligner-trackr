package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** [preview]: how much of the way back a full swipe goes before it's let go, enough to see where back leads. */
enum class PageMotion(val preview: Float) {
  /** A full screen opened over another: it slides in over it, and back uncovers it again. */
  OVER(0.4f),

  /** Steps of one flow, under a header that stays: a short slide and a fade. */
  STEP(0.8f),

  /** Tabs, which have no order: a fade. */
  FADE(0.8f),
}

private const val MILLIS = 350
private const val FADE_OUT = 120
private val emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/**
 * Shows [page], moving between pages with [motion]. Back goes to [back] through [onBack], or is left
 * to whatever is outside when null. During a back swipe the page follows the finger and the one
 * behind shows; letting go finishes from there, and swiping back again cancels.
 * [depth] orders the pages: a deeper one opens over a shallower one.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun <T : Any> Pages(
  page: T,
  back: T?,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  motion: PageMotion = PageMotion.OVER,
  depth: (T) -> Int = { 0 },
  content: @Composable (T) -> Unit,
) {
  val state = remember { SeekableTransitionState(page) }
  val transition = rememberTransition(state, label = "page")
  val scope = rememberCoroutineScope()
  val current by rememberUpdatedState(page)
  // During a swipe the motion must be linear, to keep up with the finger.
  var swiping by remember { mutableStateOf(false) }
  var settling by remember { mutableStateOf<Job?>(null) }

  PredictiveBackHandler(enabled = back != null) { events ->
    val to = back
    try {
      settling?.cancel()
      events.collect { event ->
        // Not while the page is still opening: there's nothing settled to swipe away yet.
        if (to != null && state.currentState == current) {
          swiping = true
          state.seekTo(event.progress * motion.preview, to)
        }
      }
      onBack()
    } catch (e: CancellationException) {
      // This coroutine is done for, so the way back to the page runs in another.
      if (swiping) {
        settling = scope.launch {
          val from = state.fraction
          val start = withFrameMillis { it }
          while (state.fraction > 0f && to != null) {
            val t = withFrameMillis { (it - start) / 150f }
            state.seekTo(from * (1f - t).coerceAtLeast(0f), to)
          }
          state.snapTo(current)
          swiping = false
        }
      }
      throw e
    }
  }
  LaunchedEffect(page) {
    state.animateTo(page)
    swiping = false
  }

  transition.AnimatedContent(modifier, transitionSpec = { move(motion, depth, swiping) }) { shown ->
    // The page on top gets the rounded corners of a card while it moves.
    val corner by this.transition.animateDp(label = "corner") {
      if (it == EnterExitState.Visible || motion != PageMotion.OVER || depth(shown) == 0) 0.dp else 28.dp
    }
    // And the one it covers dims, to tell the two apart.
    val dim by this.transition.animateFloat(label = "dim") {
      if (it == EnterExitState.Visible || motion != PageMotion.OVER || depth(shown) > 0) 0f else 0.32f
    }
    Box(
      Modifier
        .graphicsLayer {
          shape = RoundedCornerShape(corner)
          clip = corner > 0.dp
        }
        .drawWithContent {
          drawContent()
          if (dim > 0f) drawRect(Color.Black, alpha = dim)
        },
    ) { content(shown) }
  }
}

private fun <T> AnimatedContentTransitionScope<T>.move(motion: PageMotion, depth: (T) -> Int, swiping: Boolean): ContentTransform {
  val opening = depth(targetState) > depth(initialState)
  val easing = if (swiping) LinearEasing else emphasized
  val direction = if (opening) SlideDirection.Start else SlideDirection.End
  // One page fades out before the other fades in, so the two are never seen through each other.
  val fadesIn = fadeIn(tween(MILLIS - FADE_OUT, FADE_OUT, easing))
  val fadesOut = fadeOut(tween(FADE_OUT, easing = LinearEasing))
  val move = when (motion) {
    PageMotion.FADE -> fadesIn togetherWith fadesOut
    PageMotion.STEP ->
      (slideIntoContainer(direction, tween(MILLIS, easing = easing)) { it / 5 } + fadesIn) togetherWith
        (slideOutOfContainer(direction, tween(MILLIS, easing = easing)) { it / 5 } + fadesOut)
    // The page underneath stays put.
    PageMotion.OVER ->
      if (opening) {
        slideIntoContainer(direction, tween(MILLIS, easing = easing)) togetherWith ExitTransition.KeepUntilTransitionsFinished
      } else {
        EnterTransition.None togetherWith
          (slideOutOfContainer(direction, tween(MILLIS, easing = easing)) + scaleOut(tween(MILLIS, easing = easing), targetScale = 0.85f))
      }
  }
  move.targetContentZIndex = depth(targetState).toFloat()
  return move using null
}
