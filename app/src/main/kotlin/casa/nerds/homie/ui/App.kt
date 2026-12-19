package casa.nerds.homie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import casa.nerds.homie.config.MatchKind
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import casa.nerds.homie.dns.Block
import java.net.Inet4Address

/** Whose DNS choice a picker edits. */
sealed interface Target {
  /** The choice that applies where the device is: its network's saved entry if it has one, else the common choice. */
  data object Here : Target

  /** Every network without an entry of its own. */
  data object Other : Target

  /** A saved network, by its place in the list. */
  data class Saved(val index: Int) : Target

  /** A network being added, saved only once its choice is picked. */
  data class New(val kind: MatchKind, val value: String) : Target
}

sealed interface Screen {
  data object Home : Screen

  data class Picker(val target: Target) : Screen

  data class Protocol(val preset: String, val target: Target) : Screen

  data class IpEntry(val target: Target) : Screen

  data class TextEntry(val kind: TextKind, val target: Target) : Screen

  data object Advanced : Screen

  data object Networks : Screen

  /** A saved network; [found] when it was opened in place of adding it again. */
  data class Network(val index: Int, val found: Boolean = false) : Screen

  /** How to recognize a network to add: by Wi-Fi name, router address, or as Ethernet. */
  data object AddNetwork : Screen

  /** The Wi-Fi name or router address of a network to add, from [initial]; [keyboard] types it as text. */
  data class RuleEntry(val kind: MatchKind, val initial: String, val keyboard: Boolean) : Screen

  data object Recent : Screen

  /** The setup of the Android allowances: all that is missing, or only [only]; see [SetupScreen]. */
  data class Setup(val only: Set<Step>?, val closes: Boolean) : Screen
}

enum class TextKind { IP, TLS, HTTPS }

/** A screen on the stack, with the control that had the focus when another screen covered it. */
private class Entry(val screen: Screen) {
  val focus = FocusSlot()
}

@Composable
fun App(model: AppModel, requestOn: () -> Unit, takeOver: () -> Unit, askWifiNames: () -> Unit, openAppSettings: () -> Unit, onStep: (Step) -> Unit) {
  var stack by remember { mutableStateOf(listOf(Entry(Screen.Home))) }
  fun push(s: Screen) {
    stack = stack + Entry(s)
  }
  fun pop() {
    stack = stack.dropLast(1)
  }
  /**
   * After a choice is saved: back to the screen the picker was opened from, or for a network
   * just added, back to the list with the focus on it.
   */
  fun saved() {
    val add = stack.indexOfFirst { it.screen is Screen.AddNetwork }
    if (add < 0) {
      stack = stack.takeWhile { it.screen !is Screen.Picker }
      return
    }
    val new = (stack.last { it.screen is Screen.Picker }.screen as Screen.Picker).target as? Target.New
    stack = stack.take(add)
    if (new != null) stack.last().focus.key = "rule:${model.config.indexOf(new.kind, new.value)}"
  }

  /** The value of a network to add is typed: its choice next, or the network already saved. */
  fun entered(kind: MatchKind, value: String) {
    val found = model.config.indexOf(kind, value)
    if (found >= 0) {
      stack = stack.take(stack.indexOfFirst { it.screen is Screen.AddNetwork }) + Entry(Screen.Network(found, found = true))
      return
    }
    // Back from the picker finds the value as it was typed.
    val top = stack.last().screen as Screen.RuleEntry
    stack = stack.dropLast(1) + Entry(top.copy(initial = value)) + Entry(Screen.Picker(Target.New(kind, value)))
  }
  BackHandler(enabled = stack.size > 1) { pop() }
  val touch = LocalInputModeManager.current.inputMode == InputMode.Touch
  val firstV4 = model.network?.dns?.firstOrNull { it is Inet4Address }?.let { Planner.show(it) }.orEmpty()
  val top = stack.last()
  val lit by animateFloatAsState(if (model.phase == Phase.ON) 1f else 0f, motion(600), label = "glow")

  // A tv-material Surface at the root sets the content color every Text inherits.
  Surface(Modifier.fillMaxSize(), colors = SurfaceDefaults.colors(containerColor = Palette.background, contentColor = Palette.text)) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
      val layout = Layout.of(model.tv, maxWidth.value, maxHeight.value)
      CompositionLocalProvider(LocalLayout provides layout) {
        // The backdrop reaches the edges of the window; each screen keeps its own margins inside it.
        Box(Modifier.fillMaxSize().backdrop(top.screen == Screen.Home, layout.wide, lit).systemBarsPadding()) {
          key(top) {
            when (val s = top.screen) {
              Screen.Home ->
                HomeScreen(
                  model = model,
                  slot = top.focus,
                  onToggle = {
                    if (model.running) {
                      model.turnOff()
                    } else {
                      // With the VPN consent already given the tunnel starts at once; the setup
                      // then shows what else Android should allow, and every page of it has a Skip.
                      val todo = model.stepsAtTurnOn()
                      if (Step.VPN !in todo) requestOn()
                      if (todo.isNotEmpty()) push(Screen.Setup(todo.toSet(), closes = true))
                    }
                  },
                  onFix = {
                    if (model.phase == Phase.PAUSED) {
                      takeOver()
                    } else {
                      val steps = if (model.status.block == Block.LOCAL_NETWORK) setOf(Step.LOCAL_NETWORK) else setOf(Step.BATTERY, Step.DATA)
                      if (model.steps.any { it in steps }) push(Screen.Setup(steps, closes = true)) else openAppSettings()
                    }
                  },
                  onPicker = { push(Screen.Picker(Target.Here)) },
                  onRecent = { push(Screen.Recent) },
                  onAdvanced = { push(Screen.Advanced) },
                )
              Screen.Advanced ->
                AdvancedScreen(model, top.focus, ::pop, onNetworks = { push(Screen.Networks) }, onWifiNames = askWifiNames, onSetup = { push(Screen.Setup(null, closes = false)) })
              is Screen.Setup -> SetupScreen(model, s.only, s.closes, ::pop, onStep)
              is Screen.Picker -> {
                val c = model.choiceOf(s.target)
                PickerScreen(
                  choice = c,
                  scope = model.scopeOf(s.target),
                  adding = s.target is Target.New,
                  dns = model.network?.dns.orEmpty(),
                  slot = top.focus,
                  onBack = ::pop,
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
                  slot = top.focus,
                  onBack = ::pop,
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
                  onBack = ::pop,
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
                  ask = Ask.of(s.kind),
                  initial =
                    when (s.kind) {
                      TextKind.IP -> c.customIp.ifEmpty { firstV4 }
                      TextKind.TLS -> c.customTls
                      TextKind.HTTPS -> c.customHttps.ifEmpty { "https://" }
                    },
                  onBack = ::pop,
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
                  onCancel = ::pop,
                )
              }
              Screen.Networks ->
                NetworksScreen(model, top.focus, ::pop, onOpen = { push(Screen.Network(it)) }, onAdd = { push(Screen.AddNetwork) }, onOther = { push(Screen.Picker(Target.Other)) })
              Screen.AddNetwork ->
                AddNetworkScreen(
                  model,
                  top.focus,
                  ::pop,
                  onKind = { kind ->
                    val initial = model.config.suggestion(model.network?.info, kind).orEmpty()
                    when (kind) {
                      MatchKind.WIFI -> push(Screen.RuleEntry(kind, initial, keyboard = true))
                      // Four number boxes for the remote, the keyboard for a finger.
                      MatchKind.ROUTER -> push(Screen.RuleEntry(kind, initial, keyboard = touch))
                      MatchKind.ETHERNET -> push(Screen.Picker(Target.New(kind, "")))
                    }
                  },
                )
              is Screen.RuleEntry ->
                if (s.keyboard) {
                  TextEntryScreen(
                    ask = Ask.of(s.kind),
                    initial = s.initial,
                    // Typing replaces the suggested name or router; OK keeps it.
                    selectAll = true,
                    action = "Next",
                    onBack = ::pop,
                    onSave = { entered(s.kind, it) },
                    onCancel = ::pop,
                  )
                } else {
                  IpEntryScreen(
                    initial = s.initial,
                    title = "Router address",
                    help = "Enter the IPv4 address of the network's router.",
                    action = "Next",
                    okHint = "Go on with this address",
                    onBack = ::pop,
                    onSave = { entered(s.kind, it) },
                    onKeyboard = {
                      pop()
                      push(s.copy(keyboard = true))
                    },
                  )
                }
              is Screen.Network ->
                NetworkScreen(
                  model = model,
                  index = s.index,
                  found = s.found,
                  slot = top.focus,
                  onBack = ::pop,
                  onPicker = { push(Screen.Picker(Target.Saved(s.index))) },
                  onForget = {
                    model.forget(s.index)
                    pop()
                  },
                )
              Screen.Recent -> RecentScreen(model, ::pop)
            }
          }
        }
      }
    }
  }
}
