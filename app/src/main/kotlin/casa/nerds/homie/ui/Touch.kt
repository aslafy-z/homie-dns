package casa.nerds.homie.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Makes a tv-material control answer a finger too: those controls only react to the remote's
 * OK key, so on a phone or tablet nothing would happen when tapped.
 */
fun Modifier.onTap(onClick: () -> Unit): Modifier = composed {
  val latest by rememberUpdatedState(onClick)
  pointerInput(Unit) { detectTapGestures { latest() } }
}
