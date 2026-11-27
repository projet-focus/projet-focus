package org.projetfocus.app

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Le « gardien » de l'appli.
 *
 * Android le prévient chaque fois qu'une nouvelle appli passe à l'écran.
 * - Si le temps du jour est écoulé : retour à l'accueil + panneau de blocage (niveau 2).
 * - Sinon, au niveau 3 : écran d'attente avant d'entrer dans l'appli.
 * Tant qu'une appli limitée reste ouverte, il revérifie régulièrement le temps.
 */
class FocusAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var currentPackage: String? = null

    private val periodicCheck = object : Runnable {
        override fun run() {
            currentPackage?.let { checkTimeLimit(it) }
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.postDelayed(periodicCheck, CHECK_INTERVAL_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Ce qui s'affiche par-dessus une appli sans la remplacer (volet, clavier) : on ignore.
        if (pkg in ignoredPackages()) return

        currentPackage = pkg
        if (pkg == packageName) return   // nos propres écrans

        // On a quitté l'appli autorisée : la prochaine ouverture repassera par l'attente.
        if (pkg != approvedPackage) approvedPackage = null

        if (checkTimeLimit(pkg)) return

        val rule = RuleStore.find(this, pkg) ?: return
        if (rule.level >= Levels.FRICTION && approvedPackage != pkg) {
            startActivity(
                Intent(this, FrictionActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(FrictionActivity.EXTRA_PACKAGE, pkg)
            )
        }
    }

    /** Bloque l'appli si son temps du jour est écoulé. Renvoie true si elle a été bloquée. */
    private fun checkTimeLimit(pkg: String): Boolean {
        if (pkg == packageName) return false
        val rule = RuleStore.find(this, pkg) ?: return false
        val limitMs = rule.minutesPerDay * 60_000L
        if (UsageTracker.usedTodayMs(this, pkg) < limitMs) return false

        currentPackage = null
        approvedPackage = null
        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(
            Intent(this, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockActivity.EXTRA_LABEL, rule.label)
                .putExtra(BlockActivity.EXTRA_MINUTES, rule.minutesPerDay)
        )
        return true
    }

    private fun ignoredPackages(): Set<String> {
        val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        return setOfNotNull("com.android.systemui", keyboard)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(periodicCheck)
        super.onDestroy()
    }

    companion object {
        private const val CHECK_INTERVAL_MS = 15_000L

        /** Appli que l'utilisateur a choisi d'ouvrir après l'écran d'attente (niveau 3). */
        @Volatile
        var approvedPackage: String? = null

        /** Le service est-il activé dans les paramètres d'accessibilité ? */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(context, FocusAccessibilityService::class.java)
            return enabled.split(':').any {
                ComponentName.unflattenFromString(it) == me
            }
        }
    }
}
