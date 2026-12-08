package org.projetfocus.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager

/**
 * Mode « propriétaire de l'appareil » (celui des téléphones d'entreprise).
 *
 * Il s'active une seule fois depuis un ordinateur (commande adb). Ensuite, TANT QU'UN VERROU EST
 * ACTIF, c'est Android lui-même qui protège Projet Focus :
 *  - « Désinstaller » est refusé ;
 *  - « Forcer l'arrêt » et « Vider le stockage » sont grisés ;
 *  - le mode sans échec est désactivé (il coupait toutes les protections) ;
 *  - si le filtre web est verrouillé, son VPN devient permanent et ne peut plus être coupé.
 * Quand plus aucun verrou n'est actif, tout est relâché automatiquement.
 * La réinitialisation d'usine reste toujours possible (sécurité : le téléphone n'est jamais bloqué).
 */
object DeviceOwner {

    const val ADB_COMMAND =
        "adb shell dpm set-device-owner org.projetfocus.app/.FocusDeviceAdmin"

    private fun dpm(context: Context) =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    private fun admin(context: Context) = ComponentName(context, FocusDeviceAdmin::class.java)

    fun isOwner(context: Context): Boolean =
        dpm(context).isDeviceOwnerApp(context.packageName)

    private var lastApplied: String? = null

    /** Applique ou relâche les protections selon les verrous. Sans effet si pas propriétaire. */
    fun apply(context: Context, force: Boolean = false) {
        if (!isOwner(context)) return
        val dpm = dpm(context)
        val admin = admin(context)
        val pkg = context.packageName
        val locked = Locks.protectionActive(context)
        val webLockedNow = Filters.webFilter(context) && Locks.isLocked(context, Locks.WEB_FILTER)
        // Appelé souvent (toutes les 15 s) : on ne touche à Android que si quelque chose a changé.
        val state = "$locked/$webLockedNow"
        if (!force && state == lastApplied) return
        lastApplied = state

        runCatching { dpm.setUninstallBlocked(admin, pkg, locked) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { dpm.setUserControlDisabledPackages(admin, if (locked) listOf(pkg) else emptyList()) }
        }
        runCatching {
            if (locked) dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            else dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
        }
        // Filtre web verrouillé : VPN permanent, impossible à désactiver dans les Réglages.
        val webLocked = Filters.webFilter(context) && Locks.isLocked(context, Locks.WEB_FILTER)
        runCatching { dpm.setAlwaysOnVpnPackage(admin, if (webLocked) pkg else null, false) }
    }

    /** Sortir du mode propriétaire : seulement quand aucun verrou n'est actif. */
    fun release(context: Context): Boolean {
        if (!isOwner(context) || Locks.protectionActive(context)) return false
        apply(context, force = true)   // relâche tout d'abord
        runCatching { dpm(context).clearDeviceOwnerApp(context.packageName) }
        return !isOwner(context)
    }
}
