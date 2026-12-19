package casa.nerds.homie.vpn

import casa.nerds.homie.dns.quietly
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import casa.nerds.homie.R
import casa.nerds.homie.config.Config
import casa.nerds.homie.config.ConfigStore
import casa.nerds.homie.config.Halt
import casa.nerds.homie.config.Plan
import casa.nerds.homie.config.Planner
import casa.nerds.homie.dns.Block
import casa.nerds.homie.dns.Forwarder
import casa.nerds.homie.dns.IpPacket
import casa.nerds.homie.dns.QueryLog
import casa.nerds.homie.dns.Totals
import casa.nerds.homie.dns.TotalsFile
import casa.nerds.homie.dns.Refusal
import casa.nerds.homie.dns.Upstream
import casa.nerds.homie.net.AndroidNet
import casa.nerds.homie.net.NetworkWatcher
import casa.nerds.homie.net.Underlying
import casa.nerds.homie.net.Vpns
import casa.nerds.homie.slot.OtherVpn
import casa.nerds.homie.slot.Turn
import casa.nerds.homie.slot.VpnLink
import casa.nerds.homie.ui.MainActivity
import java.io.File
import java.io.FileDescriptor
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A VPN that carries DNS only. The system is told to use a virtual DNS server inside the tunnel;
 * only that address is routed into it, so every other packet stays on the normal network. Each
 * query read from the tunnel is sent to the chosen server from a socket bound to the physical
 * network, and the answer is written back.
 *
 * Runs in its own process (":vpn"), so the screen's memory is given back once it closes.
 */
class DnsVpnService : VpnService() {
  private val main = Handler(Looper.getMainLooper())
  private val log = QueryLog()

  @Volatile private var upstream: Upstream? = null
  private val forwarder = Forwarder(log, { upstream })

  private var config = Config()
  private var underlying: Underlying? = null
  private var watcher: NetworkWatcher? = null
  private var tun: ParcelFileDescriptor? = null
  private var wake: Array<FileDescriptor>? = null
  private var workers: ThreadPoolExecutor? = null
  private var state = State.OFF
  private var message = ""
  private var label = ""
  private var scope = ""
  private var local = false
  private var noticed = ""

  /** While paused: follows the VPN networks, and whether another app's VPN was seen since the pause began. */
  private var vpns: Vpns.Watcher? = null
  private var seen = false

  private val totals by lazy { totals(this) }
  private var saved = Totals()
  private val savePending = AtomicBoolean(false)

  private val clients = mutableListOf<Messenger>()
  private val pushPending = AtomicBoolean(false)
  private val incoming =
    Messenger(
      Handler(Looper.getMainLooper()) { msg ->
        when (msg.what) {
          MSG_REGISTER -> msg.replyTo?.let { clients += it; push() }
          MSG_UNREGISTER -> clients.remove(msg.replyTo)
          MSG_CLEAR -> {
            log.clear()
            push()
          }
        }
        true
      }
    )

  override fun onCreate() {
    super.onCreate()
    saved = totals.read()
    log.restore(saved)
  }

  override fun onBind(intent: Intent?): IBinder? =
    if (intent?.action == ACTION_BIND) incoming.binder else super.onBind(intent)

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stop()
        return START_NOT_STICKY
      }
      ACTION_RELOAD ->
        when {
          tun != null -> reload()
          state == State.PAUSED -> config = ConfigStore.read(this)
          else -> stopSelf()
        }
      // The user chose to take the slot from the VPN that holds it.
      ACTION_TAKE -> start(take = true)
      // A VPN app that connects at boot may have taken the slot without being up yet; a tunnel
      // set up now would cut it. Starting a little later finds it up, and waits for it.
      ACTION_BOOT ->
        if (tun == null && state != State.PAUSED) {
          main.removeCallbacks(bootStart)
          state = State.STARTING
          goForeground()
          push()
          main.postDelayed(bootStart, BOOT_DELAY_MS)
        }
      // ACTION_START, always-on VPN (android.net.VpnService) and a restart after the process died.
      else -> start()
    }
    return START_STICKY
  }

  private val bootStart = Runnable { if (state == State.STARTING && tun == null) start() }

  private fun start(take: Boolean = false) {
    main.removeCallbacks(bootStart)
    if (tun != null) {
      goForeground()
      reload()
      return
    }
    config = ConfigStore.read(this)
    if (!take) {
      Vpns.other(this)?.let {
        pause(it)
        return
      }
    }
    unpause()
    state = State.STARTING
    goForeground()
    push()
    // Makes this app the VPN's owner again after another one was; it asks nothing once consented.
    if (prepare(this) != null) {
      ConfigStore.write(this, config.copy(enabled = false, halt = Halt.NO_CONSENT))
      stop()
      return
    }
    val fd =
      try {
        Builder()
          .setSession(getString(R.string.app_name))
          .setBlocking(false)
          .setMtu(MTU)
          .addAddress(TUN4, 32)
          .addRoute(DNS4, 32)
          .addDnsServer(DNS4)
          .addAddress(TUN6, 128)
          .addRoute(DNS6, 128)
          .addDnsServer(DNS6)
          .also { b ->
            // The app's own sockets bypass the tunnel: upstream queries can never loop.
            try {
              b.addDisallowedApplication(packageName)
            } catch (_: PackageManager.NameNotFoundException) {}
            if (Build.VERSION.SDK_INT >= 29) b.setMetered(false)
            b.setConfigureIntent(openApp())
          }
          .establish()
      } catch (e: Exception) {
        Log.w(TAG, "establish failed", e)
        null
      }
    if (fd == null) {
      // Consent is missing (revoked, or never given on this device).
      ConfigStore.write(this, config.copy(enabled = false, halt = Halt.NO_CONSENT))
      stop()
      return
    }
    tun = fd
    val pipe = Os.pipe()
    wake = pipe
    workers = ThreadPoolExecutor(1, 4, 30, TimeUnit.SECONDS, ArrayBlockingQueue(64), ThreadPoolExecutor.DiscardOldestPolicy())
    // The upstream first, then the reader: the first queries arrive as soon as the tunnel is up.
    watcher = NetworkWatcher(this, main, useNames = { config.wifiNames }) { u ->
      underlying = u
      rebuild()
    }.also { it.start() }
    rebuild()
    Thread({ readLoop(fd.fileDescriptor, pipe[0]) }, "tun-reader").start()
  }

  private fun reload() {
    config = ConfigStore.read(this)
    // A permission granted meanwhile may reveal the Wi-Fi name, which picks the network's entry.
    watcher?.restart()
    rebuild()
  }

  /** Picks the upstream again after a change of choice or of network. */
  private fun rebuild() {
    if (tun == null) return
    val u = underlying
    val rule = config.ruleFor(u?.info)
    val plan = if (u == null) Plan.Unavailable("No network connection") else Planner.plan(config.choiceFor(u.info), u.dns)
    scope = rule?.label.orEmpty()
    local = plan.local
    log.forgive()
    val old = upstream
    upstream = u?.let { plan.upstream(AndroidNet(it.network)) }
    old?.close()
    setUnderlyingNetworks(u?.let { arrayOf(it.network) })
    state =
      when {
        u == null -> State.OFFLINE
        plan is Plan.Unavailable -> State.ERROR
        else -> State.ON
      }
    label = if (state == State.ON) plan.label else ""
    message = if (state == State.ERROR) plan.label else ""
    showNotice()
    push()
  }

  private fun readLoop(fd: FileDescriptor, wakeFd: FileDescriptor) {
    val buf = ByteArray(MTU)
    val polls = arrayOf(StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() }, StructPollfd().apply { this.fd = wakeFd; events = OsConstants.POLLIN.toShort() })
    while (true) {
      try {
        Os.poll(polls, -1)
        if (polls[1].revents.toInt() != 0) return
        if (polls[0].revents.toInt() and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL) != 0) return
        if (polls[0].revents.toInt() and OsConstants.POLLIN == 0) continue
        val n = Os.read(fd, buf, 0, buf.size)
        if (n <= 0) continue
        val packet = IpPacket.parseUdp(buf, n) ?: continue
        if (packet.dstPort != 53) continue
        val pool = workers ?: return
        pool.execute {
          val answer = forwarder.answer(packet.payload)
          val out = IpPacket.reply(packet, answer)
          synchronized(this) {
            try {
              Os.write(fd, out, 0, out.size)
            } catch (_: ErrnoException) {}
          }
          schedulePush()
          scheduleSave()
        }
      } catch (e: ErrnoException) {
        if (e.errno == OsConstants.EINTR || e.errno == OsConstants.EAGAIN) continue
        return
      } catch (_: java.util.concurrent.RejectedExecutionException) {
        return
      }
    }
  }

  /** Closes the tunnel and what forwards through it; the service itself stays. */
  private fun close() {
    val pipe = wake
    wake = null
    pipe?.let { quietly { Os.write(it[1], byteArrayOf(1), 0, 1) } }
    workers?.shutdownNow()
    workers = null
    // The reader leaves on the wake byte; its pipe is closed once it has.
    pipe?.let { main.postDelayed({ it.forEach { fd -> quietly { Os.close(fd) } } }, 200) }
    quietly { tun?.close() }
    tun = null
    upstream?.close()
    upstream = null
    watcher?.stop()
    watcher = null
    underlying = null
    label = ""
    scope = ""
    save()
  }

  private fun stop() {
    close()
    unpause()
    state = State.OFF
    message = ""
    log.reset()
    push()
    if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
    stopSelf()
  }

  /**
   * Waits, with no tunnel, while another app's VPN holds the slot: [other] is that VPN, or null
   * right after a revoke, before the VPN that took the slot is up. The service stays in the
   * foreground to notice when the slot is free again.
   */
  private fun pause(other: VpnLink?) {
    Log.i(TAG, if (other != null) "paused: another app's VPN is up" else "paused: revoked")
    state = State.PAUSED
    seen = other != null
    message = other?.let { Vpns.name(this, it) }.orEmpty()
    goForeground()
    if (vpns == null) vpns = Vpns.Watcher(this, main) { lookSoon() }.also { it.start() }
    main.removeCallbacks(lookAgain)
    main.postDelayed(lookAgain, if (seen) POLL_MS else SETTLE_MS)
    main.removeCallbacks(giveUp)
    if (!seen) main.postDelayed(giveUp, GRACE_MS)
    push()
  }

  private fun unpause() {
    vpns?.stop()
    vpns = null
    main.removeCallbacks(lookAgain)
    main.removeCallbacks(giveUp)
    seen = false
  }

  /** Looks once the VPN networks have settled: a VPN that reconnects is gone only for a moment. */
  private fun lookSoon() {
    main.removeCallbacks(lookAgain)
    main.postDelayed(lookAgain, SETTLE_MS)
  }

  private val lookAgain = Runnable { look() }

  private fun look() {
    if (state != State.PAUSED) return
    val other = Vpns.other(this)
    when (OtherVpn.turn(other != null, seen)) {
      Turn.PAUSE -> {
        if (!seen) {
          seen = true
          main.removeCallbacks(giveUp)
        }
        val name = other?.let { Vpns.name(this, it) }.orEmpty()
        if (name != message) {
          message = name
          showNotice()
          push()
        }
      }
      Turn.RESUME -> {
        Log.i(TAG, "resuming: the other VPN is gone")
        start()
        return
      }
      Turn.WAIT -> Unit
    }
    // Callbacks miss a VPN that leaves this app out of its routes: look again now and then, and
    // often while the VPN that took the slot is not seen yet.
    main.postDelayed(lookAgain, if (seen) POLL_MS else SETTLE_MS)
  }

  /** Revoked, and no other VPN came up: the user or Android turned HomieDNS off. */
  private val giveUp = Runnable {
    if (state == State.PAUSED && !seen) {
      ConfigStore.write(this, ConfigStore.read(this).copy(enabled = false, halt = Halt.REVOKED))
      stop()
    }
  }

  override fun onRevoke() {
    // Another app's VPN took the slot, or the user turned this one off in Android's settings.
    // Called on a binder thread.
    main.post {
      if (tun != null) {
        close()
        pause(Vpns.other(this))
      }
    }
  }

  override fun onDestroy() {
    if (tun != null || state == State.PAUSED) stop()
    super.onDestroy()
  }

  /** Why the latest queries were refused by the system, if they were. */
  private fun block(): Block {
    val allowed = Build.VERSION.SDK_INT < 37 || checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    return Refusal.cause(log.refused, local, allowed)
  }

  private fun notice() = Status(state, message, block = block()).notice

  private fun status() = Status(state, message, label, log.total, log.failed, log.recent(), scope, block(), log.totalSinceClear, log.failedSinceClear, log.allTime.queries, log.allTime.failed)

  private fun schedulePush() {
    if (pushPending.compareAndSet(false, true)) {
      main.postDelayed({
        pushPending.set(false)
        showNotice()
        push()
      }, PUSH_DELAY_MS)
    }
  }

  /** While queries flow, the all-time totals are written at most every [SAVE_DELAY_MS]. */
  private fun scheduleSave() {
    if (savePending.compareAndSet(false, true)) {
      main.postDelayed({
        savePending.set(false)
        save()
      }, SAVE_DELAY_MS)
    }
  }

  private fun save() {
    val now = log.allTime
    if (now != saved && totals.write(now)) saved = now
  }

  private fun push() {
    if (clients.isEmpty()) return
    val text = status().encode()
    for (c in clients.toList()) {
      try {
        c.send(Message.obtain(null, MSG_STATUS).apply { data = Bundle().apply { putString(KEY_STATUS, text) } })
      } catch (_: RemoteException) {
        clients.remove(c)
      }
    }
  }

  private fun goForeground() {
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CHANNEL, "Status", NotificationManager.IMPORTANCE_MIN))
    val n = notification()
    if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    else startForeground(NOTIFICATION_ID, n)
  }

  /** The notification says what the home screen says: starting, on, no network, or what is wrong. */
  private fun notification(): Notification {
    noticed = notice()
    return Notification.Builder(this, CHANNEL)
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle(getString(R.string.app_name))
      .setContentText(noticed)
      .setContentIntent(openApp())
      .setOngoing(true)
      .build()
  }

  private fun showNotice() {
    if (notice() != noticed) getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
  }

  private fun openApp() =
    PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

  companion object {
    private const val TAG = "Homie"
    const val ACTION_START = "casa.nerds.homie.START"
    const val ACTION_STOP = "casa.nerds.homie.STOP"
    const val ACTION_RELOAD = "casa.nerds.homie.RELOAD"
    const val ACTION_TAKE = "casa.nerds.homie.TAKE"
    const val ACTION_BOOT = "casa.nerds.homie.BOOT"
    const val ACTION_BIND = "casa.nerds.homie.STATUS"
    const val MSG_REGISTER = 1
    const val MSG_UNREGISTER = 2
    const val MSG_STATUS = 3
    const val MSG_CLEAR = 4
    const val KEY_STATUS = "status"

    private const val CHANNEL = "status"
    private const val NOTIFICATION_ID = 1
    private const val PUSH_DELAY_MS = 500L

    /** While paused: how long the VPN networks stay unchanged before a look, and how often to look anyway. */
    private const val SETTLE_MS = 1_500L
    private const val POLL_MS = 30_000L

    /** After a revoke, how long the VPN that took the slot has to come up before HomieDNS counts as turned off. */
    private const val GRACE_MS = 20_000L

    /** After a reboot, how long other VPN apps get to come up before HomieDNS looks. */
    private const val BOOT_DELAY_MS = 10_000L
    private const val SAVE_DELAY_MS = 10_000L

    /** Large enough for any DNS answer over UDP; only DNS ever enters the tunnel. */
    private const val MTU = 16384

    // Private addresses unlikely to clash with a home network.
    private const val TUN4 = OtherVpn.OWN4
    const val DNS4 = "10.111.222.1"
    private const val TUN6 = OtherVpn.OWN6
    const val DNS6 = "fd00:c0c4:d25::1"

    /** Where the VPN process keeps the all-time totals; the screen reads them there when it opens. */
    fun totals(context: Context) = TotalsFile(File(context.filesDir, "stats.txt"))

    fun intent(context: Context, action: String) = Intent(context, DnsVpnService::class.java).setAction(action)
  }
}
