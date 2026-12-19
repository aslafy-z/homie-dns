package casa.nerds.homie.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import casa.nerds.homie.BuildConfig
import casa.nerds.homie.dns.quietly
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

sealed interface UpdateState {
  /** No newer release is known. */
  data object Idle : UpdateState

  data object Checking : UpdateState

  /** A newer release exists and is not downloaded yet. */
  data class Available(val release: ReleaseManifest) : UpdateState

  data class Downloading(val release: ReleaseManifest, val progress: Float) : UpdateState

  /** The APK is on the device and matched its SHA-256. */
  data class Ready(val release: ReleaseManifest) : UpdateState

  data class Installing(val release: ReleaseManifest) : UpdateState
}

/**
 * Finds, downloads and installs newer releases of the installed build's channel, from GitHub.
 *
 * With automatic updates on, [auto] runs when the screen opens and once a day from [UpdateJob]:
 * it asks GitHub at most every [CHECK_EVERY_MS], downloads a newer APK only on an unmetered
 * network, and installs it without a prompt when Android allows that (Android 12 or later, the
 * app installed the running build itself) and nobody is looking. Otherwise the screen offers the
 * install, and Android asks to confirm. Only builds made by CI and installed outside a store
 * update this way; a local build follows no channel.
 */
class Updater private constructor(private val app: Context) {
  private val prefs = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
  private val dir = File(app.cacheDir, "updates")
  private val releaseFile = File(dir, "release.json")
  private val client = UpdateClient("https://github.com/${BuildConfig.REPO}/releases")
  private val worker = Executors.newSingleThreadExecutor()
  private val listeners = CopyOnWriteArrayList<() -> Unit>()

  val installedName: String = BuildConfig.VERSION_NAME
  private val installedCode: Long = BuildConfig.VERSION_CODE.toLong()
  private val channel: Channel? = Channel.of(installedName)

  /** Whether this build updates itself: made by CI, and not installed by an app store. */
  val available: Boolean = channel != null && isSideload(installerOf(app.packageName), app.packageName)

  @Volatile var state: UpdateState = UpdateState.Idle
    private set

  /** Why the last check, download or install failed. */
  @Volatile var error: String? = null
    private set

  /** The screen is open: an install then asks, instead of going ahead unattended. */
  @Volatile var visible = false

  /** The last install session committed; only its result counts. */
  @Volatile private var session: Int? = null

  var automatic: Boolean
    get() = prefs.getBoolean(KEY_AUTO, true)
    set(value) {
      prefs.edit().putBoolean(KEY_AUTO, value).apply()
      if (value) UpdateJob.schedule(app) else UpdateJob.cancel(app)
      changed()
    }

  /** When GitHub was last asked, in epoch milliseconds; 0 when never. */
  val lastCheck: Long
    get() = prefs.getLong(KEY_LAST_CHECK, 0)

  init {
    restore()
  }

  /** Calls [l] on a background thread whenever something changes; returns the way to stop. */
  fun listen(l: () -> Unit): () -> Unit {
    listeners += l
    return { listeners -= l }
  }

  fun autoLater() = worker.execute { auto() }

  fun checkLater() = worker.execute { check() }

  fun downloadLater() = worker.execute { (state as? UpdateState.Available)?.let { download(it.release) } }

  fun installLater() = worker.execute { (state as? UpdateState.Ready)?.let { install(it.release, unattended = false) } }

  /** The automatic pass; see the class comment for its rule. Blocks: run it off the main thread. */
  @Synchronized
  fun auto() {
    if (!available || !automatic) return
    val last = lastCheck
    if (last == 0L || System.currentTimeMillis() - last !in 0 until CHECK_EVERY_MS) check()
    (state as? UpdateState.Available)?.let { if (!metered()) download(it.release) }
    (state as? UpdateState.Ready)?.let { if (!visible && installsSilently()) install(it.release, unattended = true) }
  }

  @Synchronized
  fun check() {
    if (!available) return
    val channel = channel ?: return
    val before = state
    set(UpdateState.Checking, null)
    prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    try {
      val release = client.latest(channel)
      if (release != null && release.isNewerThan(installedCode)) {
        dir.mkdirs()
        releaseFile.writeText(release.encode())
        dir.listFiles()?.filter { it != apkOf(release) && it != releaseFile }?.forEach { it.delete() }
        settle(release)
      } else {
        forget()
      }
    } catch (e: UpdateException) {
      set(before, e.message)
    }
  }

  @Synchronized
  fun download(release: ReleaseManifest) {
    set(UpdateState.Downloading(release, 0f), null)
    try {
      dir.mkdirs()
      var shown = 0
      client.download(release, apkOf(release)) { p ->
        // A change per percent is plenty for the screen.
        val percent = (p * 100).toInt()
        if (percent != shown) {
          shown = percent
          set(UpdateState.Downloading(release, p), null)
        }
      }
      settle(release)
    } catch (e: UpdateException) {
      settle(release)
      set(state, e.message)
    }
  }

  /** Whether the next install needs no confirmation: the app is the installer on record and may install apps. */
  fun installsSilently(): Boolean =
    Build.VERSION.SDK_INT >= 31 &&
      app.packageManager.canRequestPackageInstalls() &&
      installerOf(app.packageName) == app.packageName

  @Synchronized
  fun install(release: ReleaseManifest, unattended: Boolean) {
    val apk = apkOf(release)
    if (!apk.exists()) return settle(release)
    // Edge and stable are separate apps: never hand Android an APK of the other one.
    val pkg = app.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName
    if (pkg != app.packageName) {
      settle(release)
      return set(state, "Version ${release.versionName} is for ${pkg ?: "an unreadable package"}, not ${app.packageName}")
    }
    set(UpdateState.Installing(release), null)
    val installer = app.packageManager.packageInstaller
    // A session left at its confirmation would wait there next to the new one.
    session?.let { quietly { installer.abandonSession(it) } }
    session = null
    val params =
      PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(app.packageName)
        setSize(apk.length())
        // Honoured only when installsSilently(); otherwise Android still asks.
        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
      }
    try {
      val id = installer.createSession(params)
      session = id
      installer.openSession(id).use { s ->
        s.openWrite("app.apk", 0, apk.length()).use { out ->
          apk.inputStream().use { it.copyTo(out) }
          s.fsync(out)
        }
        val result = Intent(app, InstallReceiver::class.java).putExtra(EXTRA_UNATTENDED, unattended)
        // Mutable: Android adds the session's status to it.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        s.commit(PendingIntent.getBroadcast(app, id, result, flags).intentSender)
      }
    } catch (e: Exception) {
      // The installer refuses with more than I/O errors (a session limit, a bad size).
      settle(release)
      set(state, "Version ${release.versionName} was not installed: ${e.message ?: "no reason given"}")
    }
  }

  /** What Android answered to the committed session. A successful install ends the process instead. */
  internal fun onInstallResult(result: Intent) {
    if (result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != session) return
    val release = (state as? UpdateState.Installing)?.release ?: return
    when (result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
      PackageInstaller.STATUS_SUCCESS -> Unit
      PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        @Suppress("DEPRECATION")
        val confirm = result.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        if (confirm != null && visible && !result.getBooleanExtra(EXTRA_UNATTENDED, false)) {
          app.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
          // Nobody is there to confirm: drop the session; the screen offers the install.
          quietly { app.packageManager.packageInstaller.abandonSession(result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) }
          settle(release)
        }
      }
      PackageInstaller.STATUS_FAILURE_ABORTED -> settle(release)
      else -> {
        settle(release)
        set(state, "Version ${release.versionName} was not installed: ${result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "no reason given"}")
      }
    }
  }

  private fun apkOf(release: ReleaseManifest) = File(dir, "${release.sha256}.apk")

  private fun settle(release: ReleaseManifest) =
    set(if (apkOf(release).exists()) UpdateState.Ready(release) else UpdateState.Available(release), error)

  /** Picks up the release found by an earlier process, unless it is the one now running. */
  private fun restore() {
    val channel = channel
    val release =
      if (channel == null) null
      else runCatching { ReleaseManifest.parse(releaseFile.readText(), channel) }.getOrNull()
    if (available && release != null && release.isNewerThan(installedCode)) settle(release) else forget()
  }

  private fun forget() {
    dir.deleteRecursively()
    set(UpdateState.Idle, null)
  }

  private fun set(s: UpdateState, why: String?) {
    state = s
    error = why
    changed()
  }

  private fun changed() = listeners.forEach { it() }

  private fun metered() = app.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

  private fun installerOf(pkg: String): String? =
    runCatching {
        if (Build.VERSION.SDK_INT >= 30) app.packageManager.getInstallSourceInfo(pkg).installingPackageName
        else @Suppress("DEPRECATION") app.packageManager.getInstallerPackageName(pkg)
      }
      .getOrNull()

  companion object {
    /** Each opening of the screen checks again after this long: one small file, no API call. */
    const val CHECK_EVERY_MS = 10 * 60 * 1000L
    private const val KEY_AUTO = "auto"
    private const val KEY_LAST_CHECK = "last-check"
    private const val EXTRA_UNATTENDED = "unattended"

    @SuppressLint("StaticFieldLeak") // the application context
    @Volatile private var instance: Updater? = null

    fun get(context: Context): Updater =
      instance ?: synchronized(this) { instance ?: Updater(context.applicationContext).also { instance = it } }
  }
}

/** Receives the result of an install session. */
class InstallReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) = Updater.get(context).onInstallResult(intent)
}

/** The daily automatic pass, on an unmetered network, kept across reboots. */
class UpdateJob : JobService() {
  override fun onStartJob(params: JobParameters): Boolean {
    Thread({
        Updater.get(this).auto()
        jobFinished(params, false)
      }, "update-job")
      .start()
    return true
  }

  override fun onStopJob(params: JobParameters) = true

  companion object {
    private const val ID = 1

    fun schedule(context: Context) {
      val scheduler = context.getSystemService(JobScheduler::class.java)
      if (scheduler.getPendingJob(ID) != null) return
      scheduler.schedule(
        JobInfo.Builder(ID, ComponentName(context, UpdateJob::class.java))
          .setPeriodic(TimeUnit.DAYS.toMillis(1))
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
          .setPersisted(true)
          .build()
      )
    }

    fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(ID)
  }
}
