package casa.nerds.homie.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role

/**
 * The one way a control is activated: OK on the remote, Enter on a keyboard, or a single tap. A
 * finger that scrolls the list under the control does not activate it, and accessibility services
 * see one click action. [source] tells the control when it has the focus, so it can draw it.
 */
fun Modifier.press(source: MutableInteractionSource, role: Role = Role.Button, onClick: () -> Unit): Modifier =
  clickable(interactionSource = source, indication = null, role = role, onClick = onClick)

/** Makes a tv-material control, which only reacts to the remote's OK key, answer a tap too. */
fun Modifier.onTap(onClick: () -> Unit): Modifier = composed {
  val latest by rememberUpdatedState(onClick)
  pointerInput(Unit) { detectTapGestures { latest() } }
}
