package casa.nerds.homie.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
  @Test
  fun `a TV keeps its overscan margins and its two panes`() {
    val tv = Layout.of(tv = true, widthDp = 960f, heightDp = 540f)
    assertTrue(tv.wide)
    assertEquals(48.dp, tv.horizontal)
    assertEquals(27.dp, tv.vertical)
    assertEquals(Type.Tv, tv.type)
  }

  @Test
  fun `a phone is one column with a small margin`() {
    val phone = Layout.of(tv = false, widthDp = 412f, heightDp = 892f)
    assertFalse(phone.wide)
    assertEquals(18.dp, phone.horizontal)
    assertEquals(Type.Phone, phone.type)
  }

  @Test
  fun `two panes show from the width that leaves both 600 dp between the margins`() {
    for (width in listOf(599f, 600f, 635f)) assertFalse("$width", Layout.of(false, width, 900f).wide)
    for (width in listOf(636f, 695f, 696f, 1280f)) assertTrue("$width", Layout.of(false, width, 900f).wide)
  }

  @Test
  fun `a wide but low window stays one column`() {
    assertFalse(Layout.of(false, 892f, 412f).wide)
    assertFalse(Layout.of(false, 900f, 479f).wide)
    assertTrue(Layout.of(false, 900f, 480f).wide)
  }

  @Test
  fun `the margins never depend on the width, only on the device`() {
    var width = 300f
    while (width <= 1300f) {
      val layout = Layout.of(false, width, 900f)
      assertEquals(18.dp, layout.horizontal)
      // What is left between the margins is what the panes were promised.
      if (layout.wide) assertTrue(width - 2 * layout.horizontal.value >= Layout.PANES_WIDTH)
      assertTrue(Layout.of(true, width, 540f).wide)
      width += 1f
    }
  }
}
