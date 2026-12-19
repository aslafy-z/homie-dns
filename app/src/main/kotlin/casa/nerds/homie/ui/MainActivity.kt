package casa.nerds.homie.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.net.VpnService
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import casa.nerds.homie.net.Vpns

class MainActivity : ComponentActivity() {
  private lateinit var model: AppModel
  /** A system dialog or settings screen is open over the app, which waits for it. */
  private var awaiting = false

  // Android shows Wi-Fi names only to apps allowed to use the location; nothing else is read.
  private val location =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      awaiting = false
      model.refreshNetwork()
      model.refreshSteps()
    }

  private val localNetwork =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      awaiting = false
      model.localNetworkAnswered(granted)
    }

  private val consent =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
      awaiting = false
      if (r.resultCode != Activity.RESULT_OK) model.consentRefused() else if (taking) model.take() else model.turnOn()
      taking = false
      model.refreshSteps()
    }

  /** The consent being asked is for taking the slot from another app's VPN. */
  private var taking = false

  // Back from a system settings screen: what it was opened for may be allowed now.
  private val settings =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      awaiting = false
      model.refreshNetwork()
      model.refreshSteps()
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    model = AppModel(applicationContext)
    setContent { HomieTheme { App(model, ::requestOn, ::takeOver, ::askWifiNames, openAppSettings = { openSettings(appDetails()) }, onStep = ::ask) } }
  }

  private fun requestOn() {
    // prepare() would take the slot from another app's VPN: turned on now, the service waits for it.
    if (Vpns.other(this) != null) {
      model.turnOn()
      return
    }
    withConsent(taking = false)
  }

  /** The button under the paused warning: takes the slot from the other app's VPN, which stops. */
  private fun takeOver() = withConsent(taking = true)

  private fun withConsent(taking: Boolean) {
    // The system asks once; after that prepare() returns null.
    val ask = VpnService.prepare(this)
    when {
      ask != null -> {
        awaiting = true
        this.taking = taking
        consent.launch(ask)
      }
      taking -> model.take()
      else -> model.turnOn()
    }
  }

  /** The Advanced switch: off turns names off at once; on goes through what Android still needs. */
  private fun askWifiNames() {
    when (model.wifiNames) {
      WifiNames.ON, WifiNames.LOCATION_OFF -> model.useWifiNames(false)
      WifiNames.OFF -> enableWifiNames()
      WifiNames.NOT_ON_WIFI -> Unit
    }
  }

  /** Turns names on, then asks for the location permission, then for Location, when missing. */
  private fun enableWifiNames() {
    if (!model.config.wifiNames) model.useWifiNames(true)
    when {
      !model.locationAllowed -> {
        awaiting = true
        // Android 12+ ignores a request for precise location made without the approximate one.
        location.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
      }
      !model.locationEnabled -> openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }
  }

  /** Asks Android for what [step] of the setup needs: its own dialog when there is one, else the screen of the setting. */
  private fun ask(step: Step) {
    when (step) {
      Step.VPN -> requestOn()
      Step.LOCAL_NETWORK ->
        if (model.localRefused) {
          openSettings(appDetails())
        } else {
          awaiting = true
          localNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
      Step.BATTERY -> openSettings(*listOfNotNull(model.batteryScreen).toTypedArray(), appDetails())
      Step.DATA -> openSettings(Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, Uri.fromParts("package", packageName, null)), appDetails())
      Step.WIFI_NAMES -> enableWifiNames()
    }
  }

  private fun appDetails() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

  /**
   * Opens the first of [screens] this device has, then the general settings. The app stays behind
   * it and looks again at what is allowed when the user comes back.
   */
  private fun openSettings(vararg screens: Intent) {
    awaiting = true
    for (intent in screens.toList() + Intent(Settings.ACTION_SETTINGS)) {
      try {
        settings.launch(intent)
        return
      } catch (_: ActivityNotFoundException) {}
    }
    awaiting = false
  }

  override fun onStart() {
    super.onStart()
    model.attach()
  }

  override fun onStop() {
    model.detach()
    super.onStop()
    // On a TV, leaving the screen ends this process: the VPN lives in its own (":vpn") and
    // everything the screen needs is read again on the next start, so nothing is lost and the
    // UI's memory (about 20 MB) is given back at once on a 2 GB device. Phones keep the usual
    // behavior: the app stays in Recents and Android reclaims its memory when it needs to.
    if (isTv && !isChangingConfigurations && !awaiting) {
      finishAndRemoveTask()
      exiting = true
    }
  }

  private var exiting = false

  private val isTv by lazy { packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }

  override fun onDestroy() {
    super.onDestroy()
    if (exiting) Process.killProcess(Process.myPid())
  }
}
