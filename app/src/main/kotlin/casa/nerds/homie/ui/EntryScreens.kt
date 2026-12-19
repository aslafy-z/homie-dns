package casa.nerds.homie.ui

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import casa.nerds.homie.config.Addresses
import casa.nerds.homie.config.OctetEditor

/**
 * An IPv4 address with the remote only: four numbers changed with Up and Down (a held key goes
 * faster) or typed with the digit keys, for the remotes that have them. Keyboard opens the text
 * field instead, the way to an IPv6 address.
 */
@Composable
fun IpEntryScreen(initial: String, onBack: () -> Unit, onSave: (String) -> Unit, onKeyboard: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  var editor by remember { mutableStateOf(OctetEditor.of(initial)) }
  val boxes = remember { List(4) { FocusRequester() } }
  var lastStepAt by remember { mutableLongStateOf(0L) }
  LaunchedEffect(editor.focus) { boxes[editor.focus].requestFocus() }
  // With a touchscreen there is no D-pad: a tap on a number opens the keyboard instead.
  val touch = LocalInputModeManager.current.inputMode == InputMode.Touch

  @Composable
  fun Buttons() {
    PillButton("Save", { onSave(editor.text) }, primary = touch)
    PillButton("Keyboard", onKeyboard)
  }

  Page("IP address", onBack, "Enter the address of your DNS server.") {
    Spacer(Modifier.height(if (layout.wide) 22.dp else 0.dp))
    Row(Modifier.padding(start = if (layout.wide) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
      for (i in 0..3) {
        if (i > 0) Box(Modifier.padding(horizontal = if (layout.wide) 9.dp else 3.dp).size(if (layout.wide) 8.dp else 5.dp).background(Palette.secondary, CircleShape))
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        val focus by animateFloatAsState(if (focused) 1f else 0f, motion(Motion.FOCUS), label = "focus")
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          // The arrows show on the number Up and Down change.
          Icon(Glyph.UP, Palette.mintLight.copy(alpha = focus), size = 26.dp)
          Spacer(Modifier.height(8.dp))
          Box(
            Modifier.size(width = if (layout.wide) 107.5.dp else 70.dp, height = if (layout.wide) 90.5.dp else 72.dp)
              .drawBehind { surface(Palette.elevated, focus, 15.dp) }
              .focusRequester(boxes[i])
              .onFocusChanged { if (it.isFocused && editor.focus != i) editor = editor.copy(focus = i, typed = "") }
              .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val native = e.nativeKeyEvent
                when (val code = native.keyCode) {
                  NativeKeyEvent.KEYCODE_DPAD_UP, NativeKeyEvent.KEYCODE_DPAD_DOWN -> {
                    val held = if (native.repeatCount == 0) 0L else native.eventTime - native.downTime
                    val size = OctetEditor.holdStep(held, native.eventTime - lastStepAt)
                    if (size > 0) {
                      editor = editor.hold(code == NativeKeyEvent.KEYCODE_DPAD_UP, size)
                      lastStepAt = native.eventTime
                    }
                  }
                  in NativeKeyEvent.KEYCODE_0..NativeKeyEvent.KEYCODE_9 -> editor = editor.digit(code - NativeKeyEvent.KEYCODE_0)
                  in NativeKeyEvent.KEYCODE_NUMPAD_0..NativeKeyEvent.KEYCODE_NUMPAD_9 -> editor = editor.digit(code - NativeKeyEvent.KEYCODE_NUMPAD_0)
                  else -> return@onPreviewKeyEvent false
                }
                true
              }
              .press(source) { if (touch) onKeyboard() else onSave(editor.text) }
              .semantics { contentDescription = "Number ${i + 1} of 4" },
            contentAlignment = Alignment.Center,
          ) {
            Text(editor.octets[i].toString(), style = type.digits, color = lerp(Palette.text, Palette.onFocus, focus))
          }
          Spacer(Modifier.height(8.dp))
          Icon(Glyph.DOWN, Palette.mintLight.copy(alpha = focus), size = 26.dp)
        }
      }
      if (layout.wide) {
        Spacer(Modifier.width(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Buttons() }
      }
    }
    if (!layout.wide) {
      Spacer(Modifier.height(16.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Buttons() }
    }
    Box(Modifier.padding(start = if (layout.wide) 12.dp else 0.dp, top = 24.dp, bottom = 28.dp, end = if (layout.wide) 10.dp else 0.dp).fillMaxWidth().height(1.dp).background(Palette.line))
    if (touch) {
      Text("Tap a number to type the address.", style = type.text, color = Palette.secondary)
    } else if (layout.wide) {
      Row(Modifier.padding(start = 12.dp)) {
        Column(Modifier.width(430.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
          Hint("↑  ↓", "Change the number")
          Hint("←  →", "Move between numbers")
        }
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
          Hint("0 - 9", "Type on the remote")
          Hint("OK", "Save this address")
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint("↑  ↓", "Change the number")
        Hint("←  →", "Move between numbers")
        Hint("0 - 9", "Type on the remote")
        Hint("OK", "Save this address")
      }
    }
  }
}

/** A key of the remote, and what it does here. */
@Composable
private fun Hint(keys: String, what: String) {
  val type = LocalLayout.current.type
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(width = 74.dp, height = 37.dp).background(Palette.elevated, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
      Text(keys, style = type.label, color = Palette.mintLight, maxLines = 1, softWrap = false)
    }
    Spacer(Modifier.width(17.dp))
    Text(what, style = type.text)
  }
}

/** Free text with the on-screen keyboard: an IPv6 address, a DNS-over-TLS host or a DNS-over-HTTPS URL. */
@Composable
fun TextEntryScreen(kind: TextKind, initial: String, onBack: () -> Unit, onSave: (String) -> Unit, onCancel: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  val state = rememberTextFieldState(initial, TextRange(initial.length))
  var error by remember { mutableStateOf("") }
  val field = remember { FocusRequester() }
  LaunchedEffect(Unit) { field.requestFocus() }
  val title =
    when (kind) {
      TextKind.IP -> "IP address"
      TextKind.TLS -> "DNS-over-TLS server"
      TextKind.HTTPS -> "DNS-over-HTTPS address"
    }
  val help =
    when (kind) {
      TextKind.IP -> "Enter an IPv4 or IPv6 address."
      TextKind.TLS -> "Enter the hostname only. DNS-over-TLS uses port 853."
      TextKind.HTTPS -> "Enter the full HTTPS URL of your DNS resolver."
    }
  // What is typed stays in the field when it is refused; the message says what is expected.
  fun save() {
    val v = state.text.toString().trim()
    error =
      when (kind) {
        TextKind.IP -> if (Addresses.isIp(v)) "" else "Enter an IPv4 or IPv6 address, like 192.168.1.2 or 2001:db8::53."
        TextKind.TLS -> if (Addresses.isHostname(v)) "" else "Enter the hostname only, like dns.example.com."
        TextKind.HTTPS -> if (Addresses.isHttpsUrl(v)) "" else "Enter the full URL, starting with https://."
      }
    if (error.isEmpty()) onSave(v)
  }

  Page(title, onBack, help) {
    Column(Modifier.padding(start = if (layout.wide) 12.dp else 0.dp, end = if (layout.wide) 12.dp else 0.dp, top = if (layout.wide) 28.dp else 0.dp)) {
      var focused by remember { mutableStateOf(false) }
      val focus by animateFloatAsState(if (focused) 1f else 0f, motion(Motion.FOCUS), label = "focus")
      LaunchedEffect(state.text) { error = "" }
      // The whole value stays reachable: the field scrolls under the cursor and never shortens it.
      BasicTextField(
        state = state,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = type.field.copy(color = Palette.text),
        cursorBrush = SolidColor(Palette.mintLight),
        keyboardOptions = KeyboardOptions(keyboardType = if (kind == TextKind.HTTPS) KeyboardType.Uri else KeyboardType.Ascii, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        onKeyboardAction = { save() },
        modifier =
          Modifier.fillMaxWidth()
            .focusRequester(field)
            .onFocusChanged { focused = it.isFocused }
            .drawBehind {
              val corner = CornerRadius(13.dp.toPx())
              drawRoundRect(Palette.surface, cornerRadius = corner)
              val width = (1f + 2.5f * focus).dp.toPx()
              drawRoundRect(lerp(Palette.elevated, Palette.focus, focus), cornerRadius = corner, style = Stroke(width))
            }
            .padding(horizontal = 22.dp, vertical = 20.dp),
      )
      Text(error, style = type.caption, color = if (error.isEmpty()) Color.Transparent else Palette.error, modifier = Modifier.padding(top = 14.dp, bottom = 14.dp, start = 2.dp))
      if (layout.wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          PillButton("Save", { save() })
          PillButton("Cancel", onCancel)
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          PillButton("Save", { save() }, Modifier.fillMaxWidth(), primary = true)
          PillButton("Cancel", onCancel, Modifier.fillMaxWidth())
        }
      }
    }
  }
}
