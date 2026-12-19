package casa.nerds.homie.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec

/**
 * How far a list scrolls to show the focused item, in pixels: not at all while the item is
 * fully visible, else just enough to show it whole plus [peek] of what lies beyond, so the
 * remote shows there is more. An item larger than the list keeps its top in view.
 */
fun keepInView(offset: Float, size: Float, container: Float, peek: Float): Float {
  val end = offset + size
  return when {
    offset >= 0f && end <= container -> 0f
    size + peek >= container -> offset
    offset < 0f -> offset - peek
    else -> end - container + peek
  }
}

/** Replaces Compose for TV's pivot scrolling, which parks the focused row near the top and cuts rows in half. */
@OptIn(ExperimentalFoundationApi::class)
class KeepInView(private val peek: Float) : BringIntoViewSpec {
  @Suppress("OVERRIDE_DEPRECATION")
  override val scrollAnimationSpec: AnimationSpec<Float> = spring()

  override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
    keepInView(offset, size, containerSize, peek)
}
