package org.projetfocus.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date

/**
 * Verrous des filtres et des fonctions avancées (niveaux 4 et 5 appliqués à un interrupteur).
 * Un interrupteur verrouillé ne peut plus être désactivé ni assoupli :
 * - jusqu'à une date choisie (niveau 4) ;
 * - pour toujours (niveau 5, valeur [PERMANENT]).
 * Un verrou ne peut qu'être prolongé, jamais raccourci.
 */
object Locks {

    const val PERMANENT = Long.MAX_VALUE
    private const val PREFS = "locks"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    // Clés des interrupteurs verrouillables
    const val GAME_APPS = "filter:game_apps"
    const val WEB_FILTER = "filter:web"
    fun blockKey(block: SectionBlock) = "block:${block.id}"

    fun until(context: Context, key: String): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key, 0L)

    fun isLocked(context: Context, key: String): Boolean =
        System.currentTimeMillis() < until(context, key)

    fun isPermanent(context: Context, key: String): Boolean = until(context, key) == PERMANENT

    /** Pose ou prolonge un verrou (jamais de raccourcissement). */
    fun lock(context: Context, key: String, newUntil: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getLong(key, 0L)
        if (newUntil > current) prefs.edit().putLong(key, newUntil).apply()
    }

    /** Au moins un interrupteur est-il verrouillé ? */
    fun anyActive(context: Context): Boolean {
        val now = System.currentTimeMillis()
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.values
            .any { (it as? Long ?: 0L) > now }
    }

    /** Faut-il protéger Projet Focus contre la désinstallation (règle ou interrupteur verrouillé) ? */
    fun protectionActive(context: Context): Boolean =
        RuleStore.anyLocked(context) || anyActive(context)

    fun lockText(context: Context, key: String): String {
        val u = until(context, key)
        return if (u == PERMANENT) "Verrouillé définitivement"
        else "Verrouillé jusqu'au " +
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(u))
    }

    /** Message affiché quand on essaie d'assouplir quelque chose de verrouillé. */
    fun showLockedDialog(activity: Activity, key: String, what: String) {
        AlertDialog.Builder(activity)
            .setTitle("🔒 $what")
            .setMessage("${lockText(activity, key)}.\n\nTu ne peux pas le désactiver ni l'assouplir.")
            .setPositiveButton("Compris", null)
            .show()
    }

    /** Fenêtre de verrouillage : durée en jours (niveau 4) ou définitif (niveau 5). */
    fun showLockDialog(activity: Activity, key: String, title: String, onDone: () -> Unit) {
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val daysInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Nombre de jours (ex. 7)"
            setText("7")
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(TextView(activity).apply {
                text = "Une fois verrouillé, « $title » ne pourra plus être désactivé. " +
                    "Tu pourras seulement prolonger le verrou."
            })
            addView(daysInput)
        }

        AlertDialog.Builder(activity)
            .setTitle("Verrouiller « $title »")
            .setView(box)
            .setPositiveButton("Verrouiller (niveau 4)") { _, _ ->
                val days = daysInput.text.toString().toIntOrNull()
                if (days == null || days < 1) {
                    Toast.makeText(activity, "Entre une durée d'au moins 1 jour.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                lock(activity, key, System.currentTimeMillis() + days * DAY_MS)
                onDone()
            }
            .setNeutralButton("Définitif (niveau 5)…") { _, _ ->
                AlertDialog.Builder(activity)
                    .setTitle("⚠️ ATTENTION : verrou définitif")
                    .setMessage(
                        "« $title » restera activé POUR TOUJOURS.\n\n" +
                            "• C'est SANS RETOUR depuis l'appli.\n" +
                            "• Les réglages Android qui permettraient de désinstaller ou de " +
                            "désactiver Projet Focus seront bloqués.\n" +
                            "• Le seul moyen de revenir en arrière sera de réinitialiser complètement " +
                            "ton téléphone (toutes tes données non sauvegardées seront perdues)."
                    )
                    .setPositiveButton("Je verrouille définitivement") { _, _ ->
                        lock(activity, key, PERMANENT)
                        onDone()
                    }
                    .setNegativeButton("Annuler", null)
                    .show()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
}
