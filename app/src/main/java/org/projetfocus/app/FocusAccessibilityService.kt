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

    /** Dernière appli (hors accueil et hors nos écrans) qui était au premier plan. */
    private var lastAppPackage: String? = null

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

        val className = event.className?.toString().orEmpty()
        val isRecents = className.contains("recents", ignoreCase = true)

        // Ce qui s'affiche par-dessus une appli sans la remplacer (volet, clavier) : on ignore.
        // (L'écran des applis récentes, parfois affiché par l'interface système, est traité à part.)
        if (!isRecents && pkg in ignoredPackages()) return

        // Retour à l'écran d'accueil ou passage par les applis récentes (où l'on peut fermer
        // une appli) : seule l'appli qu'on vient de quitter perd sa session.
        // Exemple : appli → lien ouvert dans le navigateur → accueil → appli :
        // c'est le navigateur qu'on a quitté, l'appli garde sa session.
        if (isRecents || pkg in launcherPackages()) {
            lastAppPackage?.let { sessions.remove(it) }
            lastAppPackage = null
            currentPackage = null
            return
        }

        currentPackage = pkg
        if (pkg == packageName) return   // nos propres écrans
        lastAppPackage = pkg

        if (Filters.blockGameApps(this) && Filters.isGame(this, pkg)) {
            showBlock(pkg, "Les jeux sont bloqués",
                "Tu as choisi de bloquer les applis de jeux.\nFais autre chose de ta soirée 🙂")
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

        showBlock(pkg, "Temps écoulé",
            "Tu as utilisé tes ${rule.minutesPerDay} min de ${rule.label} pour aujourd'hui.\n" +
                "On se retrouve demain.")
        return true
    }

    /** Retour à l'accueil + panneau de blocage. */
    private fun showBlock(pkg: String, title: String, message: String) {
        currentPackage = null
        lastAppPackage = null
        sessions.remove(pkg)
        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(
            Intent(this, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockActivity.EXTRA_TITLE, title)
                .putExtra(BlockActivity.EXTRA_MESSAGE, message)
        )
    }

    private fun isInSession(pkg: String): Boolean {
        val lastSeen = sessions[pkg] ?: return false
        return now() - lastSeen < SESSION_GAP_MS
    }

    /**
     * Tous les écrans d'accueil installés (celui du fabricant, un éventuel launcher
     * alternatif…). On ne demande pas « le » launcher par défaut : quand il y en a
     * plusieurs, Android peut répondre par un écran de choix au lieu du bon.
     */
    private fun launcherPackages(): Set<String> {
        cachedLaunchers?.let { return it }
        val found = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        ).map { it.activityInfo.packageName }
            .filter { it != "com.android.settings" && it != "android" }   // écrans de secours
            .toSet()
        cachedLaunchers = found
        return found
    }

    private var cachedLaunchers: Set<String>? = null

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
