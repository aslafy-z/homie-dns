package casa.nerds.homie.ui

import casa.nerds.homie.dns.quietly
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import casa.nerds.homie.config.Config
import casa.nerds.homie.config.ConfigStore
import casa.nerds.homie.net.NetworkWatcher
import casa.nerds.homie.net.Underlying
import casa.nerds.homie.vpn.DnsVpnService
import casa.nerds.homie.vpn.State
import casa.nerds.homie.vpn.Status

/** The screen's state: the saved choice, the VPN process's status, and the network's DNS servers. */
class AppModel(private val app: Context) {
  var config by mutableStateOf(ConfigStore.read(app))
    private set

  var status by mutableStateOf(Status())
    private set

  var network by mutableStateOf<Underlying?>(null)
    private set

  /** The VPN is up or coming up; an error while it runs (no DNS server) still counts. */
  val running: Boolean
    get() =
      when (status.state) {
        State.ON, State.STARTING -> true
        State.ERROR -> config.enabled
        State.OFF -> false
      }

  /** How the screen names the device: "TV" on Android TV, "device" elsewhere. */
  val device: String = if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) "TV" else "device"

  private val main = Handler(Looper.getMainLooper())
  private val watcher = NetworkWatcher(app, main) { network = it }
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
        status = status.copy(state = if (status.state == State.ERROR) State.ERROR else State.OFF)
      }

      override fun onBindingDied(name: ComponentName?) {
        // The service stopped; bind again so its next start is seen.
        unbind()
        bind()
      }
    }

  fun attach() {
    config = ConfigStore.read(app)
    watcher.start()
    bind()
  }

  fun detach() {
    service?.let { send(it, DnsVpnService.MSG_UNREGISTER) }
    unbind()
    watcher.stop()
  }

  /** Saves a new choice; a running VPN switches to it at once. */
  fun choose(c: Config) {
    config = c
    ConfigStore.write(app, c)
    if (status.state != State.OFF) app.startService(DnsVpnService.intent(app, DnsVpnService.ACTION_RELOAD))
  }

  /** Call once the system's VPN consent is granted. */
  fun turnOn() {
    config = config.copy(enabled = true)
    ConfigStore.write(app, config)
    status = Status(state = State.STARTING)
    app.startForegroundService(DnsVpnService.intent(app, DnsVpnService.ACTION_START))
  }

  fun turnOff() {
    config = config.copy(enabled = false)
    ConfigStore.write(app, config)
    if (status.state != State.OFF) app.startService(DnsVpnService.intent(app, DnsVpnService.ACTION_STOP))
    status = Status()
  }

  /** Empties the recent queries and the counters in the VPN process. */
  fun clearRecent() {
    service?.let { send(it, DnsVpnService.MSG_CLEAR) }
  }

  fun consentRefused() {
    status = Status(state = State.ERROR, message = "Permission refused. Homie DNS needs it to direct the TV's DNS.")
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
}
