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
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import java.net.Inet4Address

sealed interface Screen {
  data object Home : Screen

  data object Picker : Screen

  data class Protocol(val preset: String) : Screen

  data object IpEntry : Screen

  data class TextEntry(val kind: TextKind) : Screen

  data object Recent : Screen

  data class Query(val entry: casa.nerds.homie.dns.QueryEntry) : Screen
}

enum class TextKind { IP, TLS, HTTPS }

@Composable
fun App(model: AppModel, requestOn: () -> Unit) {
  var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
  var homeFocus by remember { mutableIntStateOf(HOME_TOGGLE) }
  fun push(s: Screen) {
    stack = stack + s
  }
  fun pop() {
    stack = stack.dropLast(1)
  }
  fun home() {
    stack = listOf(Screen.Home)
  }
  BackHandler(enabled = stack.size > 1) { pop() }

  // A tv-material Surface at the root sets the content color every Text inherits.
  Surface(Modifier.fillMaxSize(), colors = SurfaceDefaults.colors(containerColor = Palette.background, contentColor = Palette.text)) {
  BoxWithConstraints(Modifier.fillMaxSize()) {
  val narrow = maxWidth < NARROW
  // TV overscan: keep 5 % of the width and height clear; phones need only a margin.
  Box(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = if (narrow) 16.dp else 48.dp, vertical = if (narrow) 16.dp else 27.dp)) {
    val config = model.config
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
            push(Screen.Picker)
          },
          onRecent = {
            homeFocus = HOME_RECENT
            push(Screen.Recent)
          },
        )
      Screen.Picker ->
        PickerScreen(
          model = model,
          onRouter = { v4 ->
            model.choose(config.copy(mode = Mode.ROUTER, ipv4Only = v4))
            home()
          },
          onPreset = { push(Screen.Protocol(it)) },
          onCustomIp = { push(Screen.IpEntry) },
          onCustomText = { push(Screen.TextEntry(it)) },
        )
      is Screen.Protocol ->
        ProtocolScreen(
          presetId = s.preset,
          current = config.protocol.takeIf { config.mode == Mode.PRESET && config.preset == s.preset },
          onPick = { p ->
            model.choose(config.copy(mode = Mode.PRESET, preset = s.preset, protocol = p))
            home()
          },
        )
      Screen.IpEntry -> {
        val start =
          config.customIp.takeIf { it.isNotEmpty() }
            ?: model.network?.dns?.firstOrNull { it is Inet4Address }?.let { Planner.show(it) }
            ?: ""
        IpEntryScreen(
          initial = start,
          onSave = { ip ->
            model.choose(config.copy(mode = Mode.CUSTOM_IP, customIp = ip))
            home()
          },
          onKeyboard = {
            pop()
            push(Screen.TextEntry(TextKind.IP))
          },
        )
      }
      is Screen.TextEntry ->
        TextEntryScreen(
          kind = s.kind,
          initial =
            when (s.kind) {
              TextKind.IP ->
                config.customIp.ifEmpty { model.network?.dns?.firstOrNull { it is Inet4Address }?.let { Planner.show(it) }.orEmpty() }
              TextKind.TLS -> config.customTls
              TextKind.HTTPS -> config.customHttps.ifEmpty { "https://" }
            },
          onSave = { v ->
            model.choose(
              when (s.kind) {
                TextKind.IP -> config.copy(mode = Mode.CUSTOM_IP, customIp = v)
                TextKind.TLS -> config.copy(mode = Mode.CUSTOM_TLS, customTls = v)
                TextKind.HTTPS -> config.copy(mode = Mode.CUSTOM_HTTPS, customHttps = v)
              }
            )
            home()
          },
          onCancel = { pop() },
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
