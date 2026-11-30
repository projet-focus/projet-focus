package org.projetfocus.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

/** Au redémarrage du téléphone : relance le filtre web s'il était activé. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Filters.webFilter(context) && VpnService.prepare(context) == null) {
            FilterVpnService.start(context)
        }
    }
}
