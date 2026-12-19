package casa.nerds.homie.ui

import android.content.ClipData
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.NativeClipboard

/** [text] without the zero-width spaces [Labels.wrapping] puts in for line breaks. */
fun plain(text: CharSequence): String = text.toString().replace("​", "")

/**
 * The system clipboard, given only [plain] text: a name or an address copied off the screen
 * pastes as it is typed, without the invisible break points it is drawn with.
 */
class PlainClipboard(private val base: Clipboard) : Clipboard {
  override val nativeClipboard: NativeClipboard
    get() = base.nativeClipboard

  override suspend fun getClipEntry(): ClipEntry? = base.getClipEntry()

  override suspend fun setClipEntry(clipEntry: ClipEntry?) {
    val data = clipEntry?.clipData
    val text = data?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.text
    base.setClipEntry(if (text == null) clipEntry else ClipEntry(ClipData.newPlainText(data.description.label, plain(text))))
  }
}

/** [content], which a long press selects and copies when [on]; a remote has no use for it. */
@Composable
fun Selectable(on: Boolean, content: @Composable () -> Unit) {
  if (on) SelectionContainer(content = content) else content()
}
