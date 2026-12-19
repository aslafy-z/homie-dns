package casa.nerds.homie.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import casa.nerds.homie.config.ConfigStore
import casa.nerds.homie.update.UpdateJob
import casa.nerds.homie.update.Updater

/** Turns the VPN back on after a reboot or an app update, if it was on and consent still holds. */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    // The daily update check, for builds that update themselves (a no-op when already set).
    if (Updater.get(context).let { it.available && it.automatic }) UpdateJob.schedule(context)
    if (!ConfigStore.read(context).enabled) return
    if (VpnService.prepare(context) != null) return
    context.startForegroundService(DnsVpnService.intent(context, DnsVpnService.ACTION_START))
  }
}
