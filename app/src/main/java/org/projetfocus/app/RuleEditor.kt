package org.projetfocus.app

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date

/**
 * Fenêtre de création ou de modification d'une règle :
 * minutes par jour + niveau de restriction (+ durée du verrou au niveau 4).
 * - Durcir une règle est immédiat.
 * - L'assouplir passe par un compte à rebours (niveaux 2 et 3).
 * - Une règle verrouillée (niveau 4 en cours, niveau 5) ne peut pas être assouplie du tout.
 */
object RuleEditor {

    private const val DAY_MS = 24 * 60 * 60 * 1000L

    fun show(activity: Activity, packageName: String, label: String, onSaved: () -> Unit) {
        val existing = RuleStore.find(activity, packageName)
        val now = System.currentTimeMillis()
        val pad = (20 * activity.resources.displayMetrics.density).toInt()

        val minutesInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Minutes par jour (0 = bloquée)"
            existing?.let { setText(it.minutesPerDay.toString()) }
        }

        val radios = RadioGroup(activity)
        Levels.available.forEach { level ->
            radios.addView(RadioButton(activity).apply {
                id = level
                text = "${Levels.name(level)}\n${Levels.description(level)}"
                setPadding(0, pad / 4, 0, pad / 4)
                // Règle verrouillée : impossible de choisir un niveau plus bas.
                if (existing != null && existing.isLocked(now) && level < existing.level) {
                    isEnabled = false
                    alpha = 0.4f
                }
            })
        }
        radios.check(existing?.effectiveLevel(now) ?: Levels.BLOCK)

        // Durée du verrou (niveau 4 uniquement).
        val daysLabel = TextView(activity).apply {
            text = "Durée du verrou (en jours)"
            setPadding(0, pad / 2, 0, 0)
        }
        val daysInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Ex. 7"
            val remainingDays = existing
                ?.takeIf { it.level == Levels.TEMPORARY_LOCK && it.isLocked(now) }
                ?.let { ((it.lockUntil - now + DAY_MS - 1) / DAY_MS).toInt() }
            setText((remainingDays ?: 7).toString())
        }
        fun updateDaysVisibility() {
            val visible = radios.checkedRadioButtonId == Levels.TEMPORARY_LOCK
            daysLabel.visibility = if (visible) View.VISIBLE else View.GONE
            daysInput.visibility = if (visible) View.VISIBLE else View.GONE
        }
        radios.setOnCheckedChangeListener { _, _ -> updateDaysVisibility() }
        updateDaysVisibility()

        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            if (existing != null && existing.isLocked(now)) {
                addView(TextView(activity).apply {
                    text = "🔒 ${lockText(existing)}. Tu peux seulement la durcir."
                    setPadding(0, 0, 0, pad / 2)
                })
            }
            addView(TextView(activity).apply { text = "Minutes autorisées par jour" })
            addView(minutesInput)
            addView(TextView(activity).apply {
                text = "Niveau de restriction"
                setPadding(0, pad, 0, 0)
            })
            addView(radios)
            addView(daysLabel)
            addView(daysInput)
        }

        AlertDialog.Builder(activity)
            .setTitle(label)
            .setView(ScrollView(activity).apply { addView(layout) })
            .setPositiveButton("Enregistrer") { _, _ ->
                val minutes = minutesInput.text.toString().toIntOrNull()
                if (minutes == null || minutes < 0) {
                    toast(activity, "Entre un nombre de minutes.")
                    return@setPositiveButton
                }
                val level = radios.checkedRadioButtonId
                val lockUntil = when (level) {
                    Levels.TEMPORARY_LOCK -> {
                        val days = daysInput.text.toString().toIntOrNull()
                        if (days == null || days < 1) {
                            toast(activity, "Entre une durée d'au moins 1 jour.")
                            return@setPositiveButton
                        }
                        System.currentTimeMillis() + days * DAY_MS
                    }
                    Levels.PERMANENT_LOCK -> Long.MAX_VALUE
                    else -> 0L
                }
                val rule = Rule(packageName, label, minutes, level, lockUntil)
                save(activity, existing, rule, onSaved)
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun save(activity: Activity, existing: Rule?, rule: Rule, onSaved: () -> Unit) {
        val now = System.currentTimeMillis()
        val doSave = {
            RuleStore.save(activity, rule)
            onSaved()
        }

        // 1. Règle verrouillée : aucun assouplissement possible.
        if (existing != null && existing.isLocked(now) && rule.isLooserThan(existing)) {
            AlertDialog.Builder(activity)
                .setTitle("🔒 Règle verrouillée")
                .setMessage(
                    "${lockText(existing)}.\n\nTu ne peux pas ajouter de minutes, baisser le " +
                        "niveau ou raccourcir le verrou. Tu peux seulement durcir la règle."
                )
                .setPositiveButton("Compris", null)
                .show()
            return
        }

        // 2. Passage au niveau 5 : avertissement « ATTENTION », puis activation immédiate.
        if (rule.level == Levels.PERMANENT_LOCK && existing?.level != Levels.PERMANENT_LOCK) {
            confirmPermanentLock(activity, rule, doSave)
            return
        }

        // 3. Assouplir une règle non verrouillée : compte à rebours.
        if (existing != null && rule.isLooserThan(existing)) {
            val delay = Levels.loosenDelaySeconds(existing.effectiveLevel(now))
            if (delay > 0) {
                Friction.confirm(
                    activity = activity,
                    title = "Assouplir la règle ?",
                    message = "Tu veux rendre la règle de ${rule.label} plus souple.\n\n" +
                        "Prends quelques secondes pour y réfléchir : est-ce une vraie nécessité, " +
                        "ou une envie du moment ?",
                    seconds = delay,
                    confirmLabel = "Assouplir",
                    onConfirm = doSave,
                )
                return
            }
        }

        doSave()
    }

    private fun confirmPermanentLock(activity: Activity, rule: Rule, onConfirm: () -> Unit) {
        val limit = if (rule.minutesPerDay == 0) "bloquée toute la journée"
        else "limitée à ${rule.minutesPerDay} min par jour"

        AlertDialog.Builder(activity)
            .setTitle("⚠️ ATTENTION : verrou définitif")
            .setMessage(
                "${rule.label} sera $limit, avec friction à chaque ouverture.\n\n" +
                    "• C'est SANS RETOUR depuis l'appli : tu ne pourras plus jamais assouplir " +
                    "ni supprimer cette règle.\n" +
                    "• Les réglages Android qui permettraient de désinstaller ou de désactiver " +
                    "Projet Focus seront bloqués.\n" +
                    "• Le seul moyen de revenir en arrière sera de réinitialiser complètement " +
                    "ton téléphone (toutes tes données non sauvegardées seront perdues).\n\n" +
                    "Tu peux encore la durcir plus tard (moins de minutes)."
            )
            .setPositiveButton("Je verrouille définitivement") { _, _ -> onConfirm() }
            .setNegativeButton("Annuler", null)
            .show()
    }

    /** Supprimer une règle, c'est l'assouplir au maximum. */
    fun confirmDelete(activity: Activity, rule: Rule, onDeleted: () -> Unit) {
        val now = System.currentTimeMillis()
        if (rule.isLocked(now)) {
            AlertDialog.Builder(activity)
                .setTitle("🔒 Règle verrouillée")
                .setMessage("${lockText(rule)}. Elle ne peut pas être supprimée.")
                .setPositiveButton("Compris", null)
                .show()
            return
        }
        val delay = Levels.loosenDelaySeconds(rule.effectiveLevel(now))
        if (delay == 0) {
            RuleStore.delete(activity, rule.packageName)
            onDeleted()
            return
        }
        Friction.confirm(
            activity = activity,
            title = "Supprimer la règle ?",
            message = "Tu veux supprimer la limite de ${rule.label}.\n\n" +
                "Prends quelques secondes pour y réfléchir : est-ce une vraie nécessité, " +
                "ou une envie du moment ?",
            seconds = delay,
            confirmLabel = "Supprimer",
        ) {
            RuleStore.delete(activity, rule.packageName)
            onDeleted()
        }
    }

    /** « Verrouillée jusqu'au 6 déc. 2026 » ou « Verrouillée définitivement ». */
    fun lockText(rule: Rule): String =
        if (rule.level == Levels.PERMANENT_LOCK) "Verrouillée définitivement"
        else "Verrouillée jusqu'au " +
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(rule.lockUntil))

    private fun toast(activity: Activity, message: String) =
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
