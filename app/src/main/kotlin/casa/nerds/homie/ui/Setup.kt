package casa.nerds.homie.ui

/**
 * What Android must allow for HomieDNS to work well, in the order the setup walks through them.
 * Only the VPN consent is needed to turn it on; each of the others has a Skip.
 */
enum class Step(val short: String) {
  /** The system's consent to set up a VPN. */
  VPN("VPN permission"),

  /** Android 17 and later: reaching a DNS server on the local network (the router's, a home lab's). */
  LOCAL_NETWORK("Local network"),

  /** No battery restriction: Android may otherwise stop the VPN or cut its network in the background. */
  BATTERY("Background activity"),

  /** Unrestricted data while Data Saver is on. */
  DATA("Data Saver"),

  /** Optional: the Location access that lets Android show Wi-Fi names. */
  WIFI_NAMES("Wi-Fi names"),
}

/** One page of the setup: what it is about, why, and the names of its two buttons. */
class StepPage(val title: String, val lines: List<String>, val action: String, val skip: String = "Skip")

object Setup {
  /**
   * The page of [step]. [localRefused]: the system's dialog for the local network was answered
   * no, and may not show again; [wifi] tells which half of the Wi-Fi names is missing.
   */
  fun page(step: Step, device: String, wifi: WifiNames, localRefused: Boolean): StepPage =
    when (step) {
      Step.VPN ->
        StepPage(
          "VPN permission",
          listOf("Android will ask to set up a local VPN.", "Only DNS lookups use it. Other traffic stays outside.", "Starting HomieDNS replaces any other active VPN."),
          "Continue",
          "Not now",
        )
      Step.LOCAL_NETWORK ->
        if (localRefused) {
          StepPage(
            "Reach DNS servers on your network",
            listOf("Android did not allow HomieDNS to reach the local network, so lookups sent to a DNS server there fail.", "Open the app's settings, then Permissions, and allow Nearby devices."),
            "Open app settings",
          )
        } else {
          StepPage(
            "Reach DNS servers on your network",
            listOf("Your DNS server is on the local network, like most routers and home lab resolvers.", "Android asks before an app may reach devices there. Without it, lookups fail."),
            "Continue",
          )
        }
      Step.BATTERY ->
        StepPage(
          "Background activity",
          listOf("To save battery, Android may stop HomieDNS or cut its network access while this $device does something else.", "Allow it to run without battery restrictions, so lookups keep working."),
          "Allow",
        )
      Step.DATA ->
        StepPage(
          "Data Saver",
          listOf("Data Saver is on: Android blocks network access for apps in the background.", "Allow unrestricted data for HomieDNS, so lookups keep working."),
          "Open settings",
        )
      Step.WIFI_NAMES ->
        if (wifi == WifiNames.LOCATION_OFF) {
          StepPage(
            "Recognize Wi-Fi by name",
            listOf("Optional. Location is off on this $device, so Android hides the name of the Wi-Fi network.", "Without it, HomieDNS tells networks apart by their router's address."),
            "Open settings",
          )
        } else {
          StepPage(
            "Recognize Wi-Fi by name",
            listOf("Optional. Android shows the name of the Wi-Fi network only to apps allowed to use the location.", "Without it, HomieDNS tells networks apart by their router's address."),
            "Continue",
          )
        }
    }

  /** The row that opens the setup again: what is left to allow. */
  fun summary(left: List<Step>): String = if (left.isEmpty()) "Nothing left to allow" else "${left.size} left · ${left.joinToString(", ") { it.short }}"
}
