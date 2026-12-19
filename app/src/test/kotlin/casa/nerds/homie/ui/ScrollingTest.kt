package casa.nerds.homie.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollingTest {
  @Test
  fun `a fully visible item does not move the list`() {
    assertEquals(0f, keepInView(offset = 0f, size = 80f, container = 400f, peek = 30f))
    assertEquals(0f, keepInView(offset = 320f, size = 80f, container = 400f, peek = 30f))
  }

  @Test
  fun `an item past the bottom scrolls just enough, plus the peek`() {
    assertEquals(70f, keepInView(offset = 360f, size = 80f, container = 400f, peek = 30f))
  }

  @Test
  fun `an item above the top scrolls back, plus the peek`() {
    assertEquals(-50f, keepInView(offset = -20f, size = 80f, container = 400f, peek = 30f))
  }

  @Test
  fun `an item taller than the list keeps its top in view`() {
    assertEquals(-10f, keepInView(offset = -10f, size = 500f, container = 400f, peek = 30f))
    assertEquals(150f, keepInView(offset = 150f, size = 500f, container = 400f, peek = 30f))
  }
}
