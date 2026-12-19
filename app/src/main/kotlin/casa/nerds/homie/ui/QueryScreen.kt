package casa.nerds.homie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import casa.nerds.homie.dns.QueryEntry
import java.text.DateFormat
import java.util.Date

/** One lookup: what was asked, how it went, and every record of the answer. */
@Composable
fun QueryScreen(e: QueryEntry, upstream: String) {
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    ScreenTitle(e.name, "${e.type} lookup")
    Field("Result", e.outcome, if (e.ok) Palette.text else Palette.error)
    Field("Time", DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(e.atMillis)))
    Field("Took", "${e.millis} ms")
    if (upstream.isNotEmpty()) Field("Server", upstream)
    Text(
      "ANSWER",
      style = MaterialTheme.typography.labelMedium,
      color = Palette.accent,
      modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
    if (e.answers.isEmpty()) {
      Text("No records", style = MaterialTheme.typography.bodyLarge, color = Palette.muted)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      for (line in e.answers) Text(line, style = MaterialTheme.typography.bodyLarge)
    }
  }
}

@Composable
private fun Field(label: String, value: String, color: androidx.compose.ui.graphics.Color = Palette.text) {
  Row(Modifier.padding(vertical = 4.dp)) {
    Text(label, style = MaterialTheme.typography.bodyLarge, color = Palette.muted, modifier = Modifier.width(120.dp))
    Text(value, style = MaterialTheme.typography.bodyLarge, color = color)
  }
}
