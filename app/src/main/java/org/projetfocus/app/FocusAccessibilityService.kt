package org.projetfocus.app

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.ConcurrentHashMap

/**
 * Le « gardien » de l'appli.
 *
 * Android le prévient chaque fois qu'une nouvelle fenêtre passe à l'écran.
 * - Si le temps du jour est écoulé : retour à l'accueil + panneau de blocage (niveau 2 et plus).
 * - Au niveau 3 : écran d'attente quand on OUVRE l'appli (pas à chaque pop-up).
 *
 * Notion de session (niveau 3) : après avoir passé l'écran d'attente, on est « dans l'appli »
 * jusqu'à ce qu'on revienne à l'écran d'accueil, qu'on éteigne l'écran, ou qu'on passe
 * plus de [SESSION_GAP_MS] ailleurs. Une page de connexion dans le navigateur, une fenêtre
 * de notification ou un partage vers une autre appli ne mettent donc pas fin à la session.
 */
class FocusAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var currentPackage: String? = null

    private val periodicCheck = object : Runnable {
        override fun run() {
            currentPackage?.let { pkg ->
                if (sessions.containsKey(pkg)) sessions[pkg] = now()
                checkTimeLimit(pkg)
            }
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    /** Écran éteint = fin de toutes les sessions. */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            sessions.clear()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.postDelayed(periodicCheck, CHECK_INTERVAL_MS)
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Ce qui s'affiche par-dessus une appli sans la remplacer (volet, clavier) : on ignore.
        if (pkg in ignoredPackages()) return

        currentPackage = pkg
        if (pkg == packageName) return   // nos propres écrans

        // Retour à l'écran d'accueil : la prochaine ouverture d'une appli est une vraie ouverture.
        if (pkg == launcherPackage()) {
            sessions.clear()
            return
        }

        if (checkTimeLimit(pkg)) return

        val rule = RuleStore.find(this, pkg) ?: return
        if (rule.level < Levels.FRICTION) return

        if (isInSession(pkg)) {
            sessions[pkg] = now()   // toujours dans l'appli : on prolonge la session
        } else {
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
        if (rule.level < Levels.BLOCK) return false   // niveau 1 : on ne bloque rien
        val limitMs = rule.minutesPerDay * 60_000L
        if (UsageTracker.usedTodayMs(this, pkg) < limitMs) return false

        currentPackage = null
        sessions.remove(pkg)
        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(
            Intent(this, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockActivity.EXTRA_LABEL, rule.label)
                .putExtra(BlockActivity.EXTRA_MINUTES, rule.minutesPerDay)
        )
        return true
    }

    private fun isInSession(pkg: String): Boolean {
        val lastSeen = sessions[pkg] ?: return false
        return now() - lastSeen < SESSION_GAP_MS
    }

    private fun launcherPackage(): String? =
        packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        )?.activityInfo?.packageName

    private fun ignoredPackages(): Set<String> {
        val keyboard = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        return setOfNotNull("com.android.systemui", keyboard)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(periodicCheck)
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val CHECK_INTERVAL_MS = 15_000L

        /** Temps passé hors de l'appli au-delà duquel la session se termine. */
        private const val SESSION_GAP_MS = 5 * 60_000L

        /** Applis ouvertes après l'écran d'attente → dernier moment où on les a vues. */
        private val sessions = ConcurrentHashMap<String, Long>()

        /** Appelé quand l'utilisateur choisit d'entrer dans l'appli depuis l'écran d'attente. */
        fun approve(pkg: String) {
            sessions[pkg] = now()
        }

        private fun now() = System.currentTimeMillis()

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
