package casa.nerds.homie.ui

import androidx.compose.foundation.clickable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role

/**
 * The one way a control is activated: OK on the remote, Enter on a keyboard, or a single tap. A
 * finger that scrolls the list under the control does not activate it, and accessibility services
 * see one click action. [focus] is kept true while the control has the focus, so it can draw it.
 */
fun Modifier.press(focus: MutableState<Boolean>, role: Role = Role.Button, onClick: () -> Unit): Modifier =
  onFocusChanged { focus.value = it.isFocused }.clickable(interactionSource = null, indication = null, role = role, onClick = onClick)
