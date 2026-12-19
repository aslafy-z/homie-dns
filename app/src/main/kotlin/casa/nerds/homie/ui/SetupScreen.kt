package casa.nerds.homie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text

/**
 * The Android allowances HomieDNS needs, one page each: why, one button that asks Android or
 * opens the right setting, and a Skip. Only what this device still lacks shows, among [only] when
 * given; a page goes away as soon as Android grants it, also when that happened in the system
 * settings meanwhile. Nothing here keeps the VPN from turning on once its own consent is given.
 * [closes]: leave after the last page instead of saying that nothing is left.
 */
@Composable
fun SetupScreen(model: AppModel, only: Set<Step>?, closes: Boolean, onBack: () -> Unit, onStep: (Step) -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  var passed by remember { mutableStateOf(setOf<Step>()) }
  val total = remember { model.steps.count { only == null || it in only } }
  val left = model.steps.filter { (only == null || it in only) && it !in passed }
  val step = left.firstOrNull()
  // A refused VPN consent ends the setup: the home screen says what happened.
  val declines = remember { model.declines }
  LaunchedEffect(model.declines) { if (model.declines != declines) onBack() }
  val first = remember { FocusRequester() }

  @Composable
  fun Body(lines: List<String>, buttons: @Composable () -> Unit) {
    Column(Modifier.padding(start = if (layout.wide) 12.dp else 0.dp, top = if (layout.wide) 22.dp else 0.dp).widthIn(max = 760.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for (line in lines) Text(line, style = type.text) }
      Spacer(Modifier.height(34.dp))
      if (layout.wide) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { buttons() } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { buttons() }
    }
    LaunchedEffect(Unit) { first.requestFocus() }
  }

  val wide = if (layout.wide) Modifier else Modifier.fillMaxWidth()
  if (step == null) {
    // Skipped pages are not allowances: only say that nothing is left when nothing is.
    if (closes || passed.isNotEmpty()) {
      LaunchedEffect(Unit) { onBack() }
    } else {
      Page("Android permissions", onBack) {
        Body(listOf("Android lets HomieDNS run and reach its DNS server.", "Nothing is left to allow.")) { PillButton("Done", onBack, wide.focusRequester(first), primary = !layout.wide) }
      }
    }
    return
  }
  key(step) {
    val page = Setup.page(step, model.device, model.wifiNames, model.localRefused)
    val place = (total - left.size + 1).coerceIn(1, total.coerceAtLeast(1))
    Page(page.title, onBack, if (total > 1) "Android setup · Step $place of $total" else "Android setup") {
      Body(page.lines) {
        PillButton(page.action, { onStep(step) }, wide.focusRequester(first), primary = !layout.wide)
        PillButton(
          page.skip,
          {
            // Without the VPN consent there is nothing to go on with; any other step can wait.
            if (step == Step.VPN) {
              onBack()
            } else {
              model.skip(step)
              passed = passed + step
            }
          },
          wide,
        )
      }
    }
  }
}
