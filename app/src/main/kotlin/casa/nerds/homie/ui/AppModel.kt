package casa.nerds.homie.ui

import casa.nerds.homie.dns.quietly
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.net.VpnService
import android.os.PowerManager
import android.content.ServiceConnection
import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Config
import casa.nerds.homie.config.ConfigStore
import casa.nerds.homie.config.Halt
import casa.nerds.homie.config.NetworkRule
import casa.nerds.homie.config.Planner
import casa.nerds.homie.dns.Totals
import casa.nerds.homie.net.NetworkWatcher
import casa.nerds.homie.net.Underlying
import casa.nerds.homie.net.Vpns
import casa.nerds.homie.update.UpdateJob
import casa.nerds.homie.update.UpdateState
import casa.nerds.homie.update.Updater
import casa.nerds.homie.vpn.DnsVpnService
import casa.nerds.homie.vpn.State
import casa.nerds.homie.vpn.Status

/** The screen's state: the saved choice, the VPN process's status, and the network's DNS servers. */
class AppModel(private val app: Context) {
  var config by mutableStateOf(ConfigStore.read(app))
    private set

  var status by mutableStateOf(Status())
    private set

  /** The queries since the app was installed and those that failed: what the VPN process last told, or what it had saved when this screen opened. */
  var allTime by mutableStateOf(DnsVpnService.totals(app).read())
    private set

  var network by mutableStateOf<Underlying?>(null)
    private set

  /** The user refused the system's VPN consent just now; the next press of the switch asks again. */
  private var declined by mutableStateOf(false)

  /** How many times the VPN consent was refused since the screen opened: the setup ends on the next one. */
  var declines by mutableIntStateOf(0)
    private set

  /** What Android does not allow yet, in the order the setup asks; read again whenever the screen comes back. */
  var steps by mutableStateOf(listOf<Step>())
    private set

  /** The system's dialog for the local network was answered no; it may not show a second time. */
  var localRefused by mutableStateOf(false)
    private set

  private val setup = app.getSharedPreferences("setup", Context.MODE_PRIVATE)

  /** What the home screen shows: the tunnel's state, or why there is none. */
  val phase: Phase
    get() = Phase.of(status.state, config.halt, declined, status.block)

  /** The tunnel is up or coming up, whether or not it has somewhere to forward to. */
  val running: Boolean
    get() = status.state != State.OFF

  /** An Android TV, with its overscan and its remote; anything else is a phone or a tablet. */
  val tv: Boolean = app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

  /** How the screen names the device. */
  val device: String = if (tv) "TV" else "device"

  private val main = Handler(Looper.getMainLooper())

  /** Finds, downloads and installs newer releases; see [Updater]. */
  val updater = Updater.get(app)

  var update by mutableStateOf(updater.state)
    private set

  var updateError by mutableStateOf(updater.error)
    private set

  var automaticUpdates by mutableStateOf(updater.automatic)
    private set

  private var stopListening: (() -> Unit)? = null
  private val watcher =
    NetworkWatcher(app, main, useNames = { config.wifiNames }) {
      network = it
      refreshSteps()
    }
  private var service: Messenger? = null
  private var bound = false

  private val incoming =
    Messenger(
      Handler(Looper.getMainLooper()) { msg ->
        if (msg.what == DnsVpnService.MSG_STATUS) {
          val next = Status.decode(msg.data.getString(DnsVpnService.KEY_STATUS).orEmpty())
          // The VPN process may have turned itself off (revoked consent): read what it saved.
          if (next.state != status.state) config = ConfigStore.read(app)
          status = next
          allTime = Totals(next.allQueries, next.allFailures)
        }
        true
      }
    )

  private val connection =
    object : ServiceConnection {
      override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
        val m = Messenger(binder)
        service = m
        send(m, DnsVpnService.MSG_REGISTER)
      }

      override fun onServiceDisconnected(name: ComponentName?) {
        service = null
        // The VPN process is gone; if it turned itself off, the saved choice says why.
        config = ConfigStore.read(app)
        status = Status()
      }

      override fun onBindingDied(name: ComponentName?) {
        // The service stopped; bind again so its next start is seen.
        unbind()
        bind()
      }
    }

  fun attach() {
    config = ConfigStore.read(app)
    // Back from the system settings, the permission or the Location switch may have changed.
    watcher.stop()
    updater.visible = true
    stopListening =
      updater.listen {
        main.post {
          update = updater.state
          updateError = updater.error
          automaticUpdates = updater.automatic
        }
      }
    if (updater.available && updater.automatic) UpdateJob.schedule(app)
    updater.autoLater()
    watcher.start()
    refreshSteps()
    bind()
  }

  fun refreshSteps() {
    steps = Step.entries.filter(::missing)
  }

  private fun missing(step: Step): Boolean =
    when (step) {
      // prepare() would take the slot from another app's VPN: while one is up, there is no asking.
      Step.VPN -> Vpns.other(app) == null && VpnService.prepare(app) != null
      Step.LOCAL_NETWORK ->
        Build.VERSION.SDK_INT >= 37 &&
          app.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED &&
          Planner.wantsLocal(choiceOf(Target.Here), network?.dns.orEmpty())
      Step.BATTERY -> app.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(app.packageName) == false && batteryScreen != null
      Step.DATA -> app.getSystemService(ConnectivityManager::class.java)?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
      // Not offered again once the user turned names off on purpose.
      Step.WIFI_NAMES -> config.wifiNames && wifiNames.let { it == WifiNames.OFF || it == WifiNames.LOCATION_OFF }
    }

  /**
   * The screen that lifts the battery restrictions: Android's own question, else its list of
   * apps; null on a device with neither. Android TV answers both with an empty stub activity,
   * which shows nothing: that is no screen either.
   */
  val batteryScreen: Intent? by lazy {
    val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", app.packageName, null))
    listOf(ask, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)).firstOrNull { intent ->
      app.packageManager.resolveActivity(intent, 0)?.activityInfo?.name?.endsWith("EmptyStubActivity") == false
    }
  }

  /** The steps to walk through when turning on: what is missing, less what the user chose to skip. */
  fun stepsAtTurnOn(): List<Step> {
    val skipped = setup.getStringSet(KEY_SKIPPED, emptySet()).orEmpty()
    return steps.filter { it.name !in skipped }
  }

  /** Remembers that the user skipped [step], so turning on does not ask for it again. */
  fun skip(step: Step) {
    val skipped = setup.getStringSet(KEY_SKIPPED, emptySet()).orEmpty()
    setup.edit().putStringSet(KEY_SKIPPED, skipped + step.name).apply()
  }

  /** The system's answer to the request for the local network. */
  fun localNetworkAnswered(granted: Boolean) {
    localRefused = !granted
    refreshNetwork()
    refreshSteps()
  }

  fun detach() {
    updater.visible = false
    stopListening?.invoke()
    stopListening = null
    service?.let { send(it, DnsVpnService.MSG_UNREGISTER) }
    unbind()
    watcher.stop()
  }

  /** The choice a picker for [t] edits. */
  fun choiceOf(t: Target): Choice =
    when (t) {
      Target.Here -> config.choiceFor(network?.info)
      Target.Other -> config.other
      is Target.Saved -> config.rules.getOrNull(t.index)?.choice ?: config.other
      // A network being added starts from the choice it uses now.
      is Target.New -> config.other
    }

  /**
   * Whose choice a picker for [t] edits, as the picker names it before anything changes: a saved
   * network, else the common choice. A network is named only when it has an entry of its own.
   */
  fun scopeOf(t: Target): String {
    val rule =
      when (t) {
        Target.Here -> config.ruleFor(network?.info)
        Target.Other -> null
        is Target.Saved -> config.rules.getOrNull(t.index)
        is Target.New -> NetworkRule(t.kind, t.value, config.other)
      }
    return rule?.label ?: if (config.rules.isEmpty()) "Every network" else "Other networks"
  }

  /** Saves [c] for [t]; a running VPN switches to it at once. */
  fun choose(t: Target, c: Choice) {
    save(
      when (t) {
        Target.Here -> config.withChoiceFor(network?.info, c)
        Target.Other -> config.copy(other = c)
        is Target.Saved -> config.withChoiceAt(t.index, c)
        is Target.New -> config.withRule(t.kind, t.value, c)
      }
    )
  }

  fun forget(index: Int) = save(config.without(index))

  /** Saves the current network with a DNS of its own; returns its place in the list, or null. */
  fun addThisNetwork(): Int? {
    val info = network?.info ?: return null
    save(config.withOwnEntry(info))
    return config.rules.indexOfFirst { info.matches(it) }.takeIf { it >= 0 }
  }

  /**
   * Whether Wi-Fi networks are recognized by name. Android shows the name only to an app allowed
   * to use the location, and only while the device's Location is on.
   */
  val wifiNames: WifiNames
    get() {
      val info = network?.info
      if (info == null || !info.wifi) return WifiNames.NOT_ON_WIFI
      return when {
        !config.wifiNames || !locationAllowed -> WifiNames.OFF
        !locationOn() -> WifiNames.LOCATION_OFF
        else -> WifiNames.ON
      }
    }

  /** The app may use the location, which is what Android asks before it shows Wi-Fi names. */
  val locationAllowed: Boolean
    get() =
      app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

  val locationEnabled: Boolean
    get() = locationOn()

  /** Turns the use of Wi-Fi names on or off; both processes read the network again. */
  fun useWifiNames(on: Boolean) {
    save(config.copy(wifiNames = on))
    refreshNetwork()
  }

  private fun locationOn(): Boolean =
    if (Build.VERSION.SDK_INT >= 28) app.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
    else @Suppress("DEPRECATION") Settings.Secure.getInt(app.contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0

  /** Looks at the network again, after a permission was granted. */
  fun refreshNetwork() {
    watcher.restart()
    if (status.state != State.OFF) app.startService(DnsVpnService.intent(app, DnsVpnService.ACTION_RELOAD))
  }

  private fun save(c: Config) {
    config = c
    ConfigStore.write(app, c)
    if (status.state != State.OFF) app.startService(DnsVpnService.intent(app, DnsVpnService.ACTION_RELOAD))
  }

  fun switchAutomaticUpdates(on: Boolean) {
    updater.automatic = on
    if (on) updater.autoLater()
  }

  /** The step the update row offers now: install what is ready, download what was found, else check. */
  fun updateAction() =
    when (update) {
      is UpdateState.Ready -> updater.installLater()
      is UpdateState.Available -> updater.downloadLater()
      is UpdateState.Idle -> updater.checkLater()
      else -> Unit
    }

  /** Call once the system's VPN consent is granted, or while another app's VPN is up: the service then waits for it to go. */
  fun turnOn() = start(DnsVpnService.ACTION_START)

  /** Call once the system's VPN consent is granted, to take the slot from another app's VPN. */
  fun take() = start(DnsVpnService.ACTION_TAKE)

  private fun start(action: String) {
    declined = false
    config = config.copy(enabled = true, halt = Halt.NONE)
    ConfigStore.write(app, config)
    status = Status(state = State.STARTING)
    app.startForegroundService(DnsVpnService.intent(app, action))
  }

  fun turnOff() {
    declined = false
    config = config.copy(enabled = false, halt = Halt.NONE)
    ConfigStore.write(app, config)
    if (status.state != State.OFF) app.startService(DnsVpnService.intent(app, DnsVpnService.ACTION_STOP))
    status = Status()
  }

  /** Empties the recent queries in the VPN process and starts its counts since Clear over. */
  fun clearRecent() {
    service?.let { send(it, DnsVpnService.MSG_CLEAR) }
  }

  fun consentRefused() {
    declined = true
    declines++
  }

  private fun bind() {
    // Flag 0: never starts the service, but connects whenever it runs.
    bound = app.bindService(DnsVpnService.intent(app, DnsVpnService.ACTION_BIND), connection, 0)
  }

  private fun unbind() {
    if (bound) quietly { app.unbindService(connection) }
    bound = false
    service = null
  }

  private fun send(to: Messenger, what: Int) {
    try {
      to.send(Message.obtain(null, what).apply { replyTo = incoming })
    } catch (_: RemoteException) {}
  }

  private companion object {
    const val KEY_SKIPPED = "skipped"
  }
}

enum class WifiNames {
  NOT_ON_WIFI,
  /** The app may not use the location: names are hidden. */
  OFF,
  /** Allowed, but the device's Location is off: Android still hides the name. */
  LOCATION_OFF,
  ON,
}
