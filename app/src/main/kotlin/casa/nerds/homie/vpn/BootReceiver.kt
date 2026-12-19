package casa.nerds.homie.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import casa.nerds.homie.config.ConfigStore
import casa.nerds.homie.update.UpdateJob
import casa.nerds.homie.update.Updater

/**
 * Turns the VPN back on after a reboot or an app update, if it was on. The service checks the
 * consent itself, and waits while another app's VPN is up; after a reboot it first gives VPN
 * apps that connect at boot a moment to come up.
 */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    // The daily update check, for builds that update themselves (a no-op when already set).
    if (Updater.get(context).let { it.available && it.automatic }) UpdateJob.schedule(context)
    if (!ConfigStore.read(context).enabled) return
    val action = if (intent.action == Intent.ACTION_BOOT_COMPLETED) DnsVpnService.ACTION_BOOT else DnsVpnService.ACTION_START
    context.startForegroundService(DnsVpnService.intent(context, action))
  }
}
