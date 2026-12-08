package org.projetfocus.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Récepteur exigé par Android pour le mode « propriétaire de l'appareil ». */
class FocusDeviceAdmin : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) = DeviceOwner.apply(context, force = true)
}
