package casa.nerds.homie.ui

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import casa.nerds.homie.config.Addresses
import casa.nerds.homie.config.OctetEditor

/** An IPv4 address with the remote only: four numbers changed with Up and Down or typed with digit keys. */
@Composable
fun IpEntryScreen(initial: String, onSave: (String) -> Unit, onKeyboard: () -> Unit) {
  var editor by remember { mutableStateOf(OctetEditor.of(initial)) }
  val boxes = remember { List(4) { FocusRequester() } }
  var lastStepAt by remember { mutableLongStateOf(0L) }
  LaunchedEffect(editor.focus) { boxes[editor.focus].requestFocus() }

  // With a touchscreen there is no D-pad: a tap on a number opens the keyboard instead.
  val touch = LocalInputModeManager.current.inputMode == InputMode.Touch
  BoxWithConstraints(Modifier.fillMaxSize()) {
  val narrow = maxWidth < NARROW
  val boxWidth = if (narrow) 70.dp else 108.dp
  Column(Modifier.fillMaxSize()) {
    ScreenTitle("IP address", "The DNS server to send every lookup to")
    Spacer(Modifier.height(24.dp))
    @Composable
    fun Buttons() {
      Button(onClick = { onSave(editor.text) }, modifier = Modifier.onTap { onSave(editor.text) }) { Text("Save", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false) }
      OutlinedButton(onClick = onKeyboard, modifier = Modifier.onTap(onKeyboard)) { Text("Keyboard", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (narrow) 4.dp else 10.dp)) {
      for (i in 0..3) {
        if (i > 0) Text(".", style = MaterialTheme.typography.displaySmall, color = Palette.muted)
        Surface(
          onClick = { if (touch) onKeyboard() else onSave(editor.text) },
          modifier =
            Modifier.size(width = boxWidth, height = 92.dp)
              .onTap(onKeyboard)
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
              },
          shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
          colors =
            ClickableSurfaceDefaults.colors(
              containerColor = Palette.surfaceHigh,
              contentColor = Palette.text,
              focusedContainerColor = Palette.accent,
              focusedContentColor = Palette.onAccent,
            ),
        ) {
          Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(editor.octets[i].toString(), style = if (narrow) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall)
          }
        }
      }
      if (!narrow) {
        Spacer(Modifier.size(16.dp))
        Buttons()
      }
    }
    if (narrow) {
      Spacer(Modifier.height(16.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Buttons() }
    }
    Spacer(Modifier.height(32.dp))
    if (touch) {
      Text("Tap a number to type the address.", style = MaterialTheme.typography.bodyLarge, color = Palette.muted)
    } else {
      Hint("▲ ▼", "change the number")
      Hint("◀ ▶", "move between numbers")
      Hint("0 – 9", "type a number on the remote's keypad")
      Hint("OK", "save")
    }
  }
  }
}

@Composable
private fun Hint(keys: String, what: String) {
  Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(keys, style = MaterialTheme.typography.titleMedium, color = Palette.accent, modifier = Modifier.size(width = 96.dp, height = 30.dp))
    Text(what, style = MaterialTheme.typography.bodyLarge, color = Palette.muted)
  }
}

/** Free text with the TV's on-screen keyboard: an IPv6 address, a DNS-over-TLS host or a DNS-over-HTTPS URL. */
@Composable
fun TextEntryScreen(kind: TextKind, initial: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
  val state = rememberTextFieldState(initial, TextRange(initial.length))
  var error by remember { mutableStateOf("") }
  val field = remember { FocusRequester() }
  LaunchedEffect(Unit) { field.requestFocus() }
  val (title, help) =
    when (kind) {
      TextKind.IP -> "IP address" to "IPv4 or IPv6, like 192.168.1.2 or 2001:db8::53"
      TextKind.TLS -> "DNS-over-TLS server" to "The server's hostname, like dns.example.com (port 853)"
      TextKind.HTTPS -> "DNS-over-HTTPS address" to "The full URL, like https://dns.example.com/dns-query"
    }
  fun save() {
    val v = state.text.toString().trim()
    val ok =
      when (kind) {
        TextKind.IP -> Addresses.isIp(v)
        TextKind.TLS -> Addresses.isHostname(v)
        TextKind.HTTPS -> Addresses.isHttpsUrl(v)
      }
    if (ok) onSave(v) else error = "That does not look right. $help."
  }

  Column(Modifier.fillMaxSize()) {
    ScreenTitle(title, help)
    Spacer(Modifier.height(16.dp))
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(state.text) { error = "" }
    BasicTextField(
      state = state,
      lineLimits = TextFieldLineLimits.SingleLine,
      textStyle = MaterialTheme.typography.headlineSmall.copy(color = Palette.text),
      cursorBrush = SolidColor(Palette.accent),
      keyboardOptions = KeyboardOptions(keyboardType = if (kind == TextKind.HTTPS) KeyboardType.Uri else KeyboardType.Ascii, imeAction = ImeAction.Done, autoCorrectEnabled = false),
      onKeyboardAction = { save() },
      modifier =
        Modifier.fillMaxWidth()
          .focusRequester(field)
          .onFocusChanged { focused = it.isFocused }
          .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Palette.accent else Palette.muted), RoundedCornerShape(12.dp))
          .padding(horizontal = 20.dp, vertical = 16.dp),
    )
    Spacer(Modifier.height(12.dp))
    Text(error, style = MaterialTheme.typography.bodyLarge, color = Palette.error)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Button(onClick = { save() }, modifier = Modifier.onTap { save() }) { Text("Save", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false) }
      OutlinedButton(onClick = onCancel, modifier = Modifier.onTap(onCancel)) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
  }
}
