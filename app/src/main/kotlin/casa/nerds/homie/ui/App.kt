package casa.nerds.homie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import casa.nerds.homie.dns.QueryEntry
import java.net.Inet4Address

/** Whose DNS choice a picker edits. */
sealed interface Target {
  /** The network the device is on: its saved entry, created on first save. */
  data object Here : Target

  /** Every network without an entry of its own. */
  data object Other : Target

  /** A saved network, by its place in the list. */
  data class Saved(val index: Int) : Target
}

sealed interface Screen {
  data object Home : Screen

  data class Picker(val target: Target) : Screen

  data class Protocol(val preset: String, val target: Target) : Screen

  data class IpEntry(val target: Target) : Screen

  data class TextEntry(val kind: TextKind, val target: Target) : Screen

  data object Advanced : Screen

  data object Networks : Screen

  data class Network(val index: Int) : Screen

  data object Recent : Screen

  data class Query(val entry: QueryEntry) : Screen
}

enum class TextKind { IP, TLS, HTTPS }

@Composable
fun App(model: AppModel, requestOn: () -> Unit, askWifiNames: () -> Unit) {
  var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
  var homeFocus by remember { mutableIntStateOf(HOME_TOGGLE) }
  fun push(s: Screen) {
    stack = stack + s
  }
  fun pop() {
    stack = stack.dropLast(1)
  }
  /** After a choice is saved: back to the screen the picker was opened from. */
  fun saved() {
    stack = stack.takeWhile { it !is Screen.Picker }
  }
  BackHandler(enabled = stack.size > 1) { pop() }
  val touch = LocalInputModeManager.current.inputMode == InputMode.Touch
  val firstV4 = model.network?.dns?.firstOrNull { it is Inet4Address }?.let { Planner.show(it) }.orEmpty()

  // A tv-material Surface at the root sets the content color every Text inherits.
  Surface(Modifier.fillMaxSize(), colors = SurfaceDefaults.colors(containerColor = Palette.background, contentColor = Palette.text)) {
  BoxWithConstraints(Modifier.fillMaxSize()) {
  val narrow = maxWidth < NARROW
  // TV overscan: keep 5 % of the width and height clear; phones need only a margin.
  Box(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = if (narrow) 16.dp else 48.dp, vertical = if (narrow) 16.dp else 27.dp)) {
    when (val s = stack.last()) {
      Screen.Home ->
        HomeScreen(
          model = model,
          initialFocus = homeFocus,
          onToggle = {
            homeFocus = HOME_TOGGLE
            if (model.running) model.turnOff() else requestOn()
          },
          onPicker = {
            homeFocus = HOME_DNS
            push(Screen.Picker(Target.Here))
          },
          onRecent = {
            homeFocus = HOME_RECENT
            push(Screen.Recent)
          },
          onAdvanced = {
            homeFocus = HOME_ADVANCED
            push(Screen.Advanced)
          },
        )
      Screen.Advanced -> AdvancedScreen(model, onNetworks = { push(Screen.Networks) }, onWifiNames = askWifiNames)
      is Screen.Picker -> {
        val c = model.choiceOf(s.target)
        PickerScreen(
          choice = c,
          title = model.titleOf(s.target),
          dns = model.network?.dns.orEmpty(),
          onRouter = { v4 ->
            model.choose(s.target, c.copy(mode = Mode.ROUTER, ipv4Only = v4))
            saved()
          },
          onPreset = { push(Screen.Protocol(it, s.target)) },
          // With a touchscreen the keyboard is quicker than four number boxes.
          onCustomIp = { push(if (touch) Screen.TextEntry(TextKind.IP, s.target) else Screen.IpEntry(s.target)) },
          onCustomText = { push(Screen.TextEntry(it, s.target)) },
        )
      }
      is Screen.Protocol -> {
        val c = model.choiceOf(s.target)
        ProtocolScreen(
          presetId = s.preset,
          current = c.protocol.takeIf { c.mode == Mode.PRESET && c.preset == s.preset },
          onPick = { p ->
            model.choose(s.target, c.copy(mode = Mode.PRESET, preset = s.preset, protocol = p))
            saved()
          },
        )
      }
      is Screen.IpEntry -> {
        val c = model.choiceOf(s.target)
        IpEntryScreen(
          initial = c.customIp.ifEmpty { firstV4 },
          onSave = { ip ->
            model.choose(s.target, c.copy(mode = Mode.CUSTOM_IP, customIp = ip))
            saved()
          },
          onKeyboard = {
            pop()
            push(Screen.TextEntry(TextKind.IP, s.target))
          },
        )
      }
      is Screen.TextEntry -> {
        val c = model.choiceOf(s.target)
        TextEntryScreen(
          kind = s.kind,
          initial =
            when (s.kind) {
              TextKind.IP -> c.customIp.ifEmpty { firstV4 }
              TextKind.TLS -> c.customTls
              TextKind.HTTPS -> c.customHttps.ifEmpty { "https://" }
            },
          onSave = { v ->
            model.choose(
              s.target,
              when (s.kind) {
                TextKind.IP -> c.copy(mode = Mode.CUSTOM_IP, customIp = v)
                TextKind.TLS -> c.copy(mode = Mode.CUSTOM_TLS, customTls = v)
                TextKind.HTTPS -> c.copy(mode = Mode.CUSTOM_HTTPS, customHttps = v)
              },
            )
            saved()
          },
          onCancel = { pop() },
        )
      }
      Screen.Networks ->
        NetworksScreen(
          model = model,
          onOpen = { push(Screen.Network(it)) },
          onOther = { push(Screen.Picker(Target.Other)) },
        )
      is Screen.Network ->
        NetworkScreen(
          model = model,
          index = s.index,
          onPicker = { push(Screen.Picker(Target.Saved(s.index))) },
          onForget = {
            model.forget(s.index)
            pop()
          },
        )
      Screen.Recent -> RecentScreen(model, onOpen = { push(Screen.Query(it)) })
      is Screen.Query -> QueryScreen(s.entry, model.status.upstream)
    }
  }
  }
  }
}

const val HOME_TOGGLE = 0
const val HOME_DNS = 1
const val HOME_RECENT = 2
const val HOME_ADVANCED = 3
