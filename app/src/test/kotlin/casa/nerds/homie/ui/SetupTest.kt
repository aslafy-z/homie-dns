package casa.nerds.homie.ui

import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class SetupTest {
  private fun ip(s: String) = InetAddress.getByName(s)

  @Test
  fun `the local network is asked for when the choice forwards to it`() {
    val lan = listOf(ip("192.168.0.253"), ip("fe80::1"))
    assertTrue(Planner.wantsLocal(Choice(), lan))
    assertTrue(Planner.wantsLocal(Choice(ipv4Only = false), lan))
    // Before the network is known, a router's servers are taken to be local.
    assertTrue(Planner.wantsLocal(Choice(), emptyList()))
    assertFalse(Planner.wantsLocal(Choice(), listOf(ip("9.9.9.9"))))
    assertTrue(Planner.wantsLocal(Choice(mode = Mode.CUSTOM_IP, customIp = "172.20.0.53"), lan))
    assertTrue(Planner.wantsLocal(Choice(mode = Mode.CUSTOM_IP, customIp = "fd00::53"), emptyList()))
    assertFalse(Planner.wantsLocal(Choice(mode = Mode.CUSTOM_IP, customIp = "100.64.0.53"), lan))
    assertFalse(Planner.wantsLocal(Choice(mode = Mode.CUSTOM_IP, customIp = "1.1.1.1"), lan))
    assertFalse(Planner.wantsLocal(Choice(mode = Mode.PRESET), lan))
    assertFalse(Planner.wantsLocal(Choice(mode = Mode.CUSTOM_HTTPS, customHttps = "https://dns.home.arpa/dns-query"), lan))
  }

  @Test
  fun `every step has a page with one action and a way past it`() {
    for (step in Step.entries) {
      for (wifi in WifiNames.entries) {
        for (refused in listOf(false, true)) {
          val page = Setup.page(step, "TV", wifi, refused)
          assertTrue(page.title.isNotEmpty() && page.action.isNotEmpty() && page.skip.isNotEmpty() && page.lines.isNotEmpty())
        }
      }
    }
    assertEquals("Not now", Setup.page(Step.VPN, "TV", WifiNames.ON, false).skip)
  }

  @Test
  fun `a refused local network points to the app's settings`() {
    val asked = Setup.page(Step.LOCAL_NETWORK, "device", WifiNames.ON, localRefused = false)
    val refused = Setup.page(Step.LOCAL_NETWORK, "device", WifiNames.ON, localRefused = true)
    assertEquals("Continue", asked.action)
    assertEquals("Open app settings", refused.action)
    assertNotEquals(asked.lines, refused.lines)
  }

  @Test
  fun `the Wi-Fi name step says which half is missing`() {
    assertEquals("Continue", Setup.page(Step.WIFI_NAMES, "TV", WifiNames.OFF, false).action)
    assertEquals("Open settings", Setup.page(Step.WIFI_NAMES, "TV", WifiNames.LOCATION_OFF, false).action)
    assertTrue(Setup.page(Step.WIFI_NAMES, "TV", WifiNames.LOCATION_OFF, false).lines.first().contains("this TV"))
  }

  @Test
  fun `the row that reopens the setup counts what is left`() {
    assertEquals("Nothing left to allow", Setup.summary(emptyList()))
    assertEquals("2 left · Background activity, Wi-Fi names", Setup.summary(listOf(Step.BATTERY, Step.WIFI_NAMES)))
  }
}
