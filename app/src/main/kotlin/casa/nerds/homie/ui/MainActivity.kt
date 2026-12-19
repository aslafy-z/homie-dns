package casa.nerds.homie.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.net.VpnService
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
  private lateinit var model: AppModel
  private var askingConsent = false

  // Android shows Wi-Fi names only to apps allowed to use the location; nothing else is read.
  private val location =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      askingConsent = false
      model.refreshNetwork()
    }

  private val consent =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
      askingConsent = false
      if (r.resultCode == Activity.RESULT_OK) model.turnOn() else model.consentRefused()
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    model = AppModel(applicationContext)
    setContent {
      HomieTheme {
        App(
          model = model,
          requestOn = {
            // The system asks once; after that prepare() returns null.
            val ask = VpnService.prepare(this)
            if (ask == null) {
              model.turnOn()
            } else {
              askingConsent = true
              consent.launch(ask)
            }
          },
          askWifiNames = {
            when (model.wifiNames) {
              WifiNames.OFF -> {
                askingConsent = true
                // Android 12+ ignores a request for precise location made without the approximate one.
                location.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
              }
              WifiNames.LOCATION_OFF -> openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
              WifiNames.ON -> openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
              WifiNames.NOT_ON_WIFI -> Unit
            }
          },
          openAppSettings = { openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) },
        )
      }
    }
  }

  /** A system settings screen; the general one when the device has no such screen. */
  private fun openSettings(intent: Intent) {
    try {
      startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      startActivity(Intent(Settings.ACTION_SETTINGS))
    }
  }

  override fun onStart() {
    super.onStart()
    model.attach()
  }

  override fun onStop() {
    model.detach()
    super.onStop()
    // Leaving the screen ends this process: the VPN lives in its own (":vpn") and everything
    // the screen needs is read again on the next start, so nothing is lost and the UI's memory
    // (about 20 MB) is given back at once instead of whenever Android reclaims it.
    if (!isChangingConfigurations && !askingConsent) {
      finishAndRemoveTask()
      exiting = true
    }
  }

  private var exiting = false

  override fun onDestroy() {
    super.onDestroy()
    if (exiting) Process.killProcess(Process.myPid())
  }
}
