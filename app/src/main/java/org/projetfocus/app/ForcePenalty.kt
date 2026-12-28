package org.projetfocus.app

import android.content.Context
import java.util.Calendar

/**
 * Punition si « Forcer l'arrêt » réussit malgré tout.
 *
 * Un arrêt forcé tue Projet Focus d'un coup : impossible de réagir sur le moment. Alors on
 * laisse des traces : l'heure où « Forcer » a été vu dans les Réglages, et un « signe de vie »
 * chaque seconde. Au redémarrage du service, si la dernière trace de vie suit de près le mot
 * « Forcer », c'est que l'appli a été arrêtée de force : les Réglages sont bloqués jusqu'à minuit.
 */
object ForcePenalty {
    private const val PREFS = "force_penalty"
    private const val SEEN = "force_seen_at"
    private const val ALIVE = "alive_at"
    private const val UNTIL = "settings_blocked_until"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** « Forcer » vient de s'afficher dans les Réglages (écrit tout de suite sur le disque). */
    fun forceSeen(c: Context) {
        prefs(c).edit().putLong(SEEN, System.currentTimeMillis()).commit()
    }

    /** Signe de vie, appelé chaque seconde par le service. */
    fun alive(c: Context) {
        prefs(c).edit().putLong(ALIVE, System.currentTimeMillis()).apply()
    }

    /** Au démarrage du service : l'arrêt précédent était-il un arrêt forcé ? */
    fun checkOnStart(c: Context) {
        val p = prefs(c)
        val seen = p.getLong(SEEN, 0)
        val alive = p.getLong(ALIVE, 0)
        // Mort dans les 10 s qui ont suivi l'affichage de « Forcer » : arrêt forcé.
        if (seen > 0 && alive >= seen && alive - seen < 10_000 && Locks.protectionActive(c)) {
            p.edit().putLong(UNTIL, endOfToday()).putLong(SEEN, 0).apply()
        }
    }

    /** Bloque les Réglages jusqu'à minuit, tout de suite. */
    fun blockToday(c: Context) {
        prefs(c).edit().putLong(UNTIL, endOfToday()).commit()
    }

    fun settingsBlocked(c: Context): Boolean =
        prefs(c).getLong(UNTIL, 0) > System.currentTimeMillis()

    private fun endOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59)
    }.timeInMillis
}
