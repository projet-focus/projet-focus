package org.projetfocus.app

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/**
 * Fenêtre de création ou de modification d'une règle :
 * minutes par jour + niveau de restriction.
 * Durcir une règle est immédiat ; l'assouplir passe par un compte à rebours.
 */
object RuleEditor {

    fun show(activity: Activity, packageName: String, label: String, onSaved: () -> Unit) {
        val existing = RuleStore.find(activity, packageName)
        val pad = (20 * activity.resources.displayMetrics.density).toInt()

        val minutesInput = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Minutes par jour (0 = bloquée)"
            existing?.let { setText(it.minutesPerDay.toString()) }
        }

        val radios = RadioGroup(activity)
        (Levels.available + Levels.upcoming).forEach { level ->
            radios.addView(RadioButton(activity).apply {
                id = level
                text = "${Levels.name(level)}\n${Levels.description(level)}"
                setPadding(0, pad / 4, 0, pad / 4)
                if (level in Levels.upcoming) {
                    isEnabled = false
                    alpha = 0.5f
                }
            })
        }
        radios.check(existing?.level ?: Levels.BLOCK)

        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(TextView(activity).apply { text = "Minutes autorisées par jour" })
            addView(minutesInput)
            addView(TextView(activity).apply {
                text = "Niveau de restriction"
                setPadding(0, pad, 0, 0)
            })
            addView(radios)
        }

        AlertDialog.Builder(activity)
            .setTitle(label)
            .setView(android.widget.ScrollView(activity).apply { addView(layout) })
            .setPositiveButton("Enregistrer") { _, _ ->
                val minutes = minutesInput.text.toString().toIntOrNull()
                if (minutes == null || minutes < 0) {
                    Toast.makeText(activity, "Entre un nombre de minutes.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val rule = Rule(packageName, label, minutes, radios.checkedRadioButtonId)

                if (existing != null && rule.isLooserThan(existing) &&
                    Levels.loosenDelaySeconds(existing.level) > 0
                ) {
                    Friction.confirm(
                        activity = activity,
                        title = "Assouplir la règle ?",
                        message = "Tu veux rendre la règle de $label plus souple.\n\n" +
                            "Prends quelques secondes pour y réfléchir : est-ce une vraie nécessité, " +
                            "ou une envie du moment ?",
                        seconds = Levels.loosenDelaySeconds(existing.level),
                        confirmLabel = "Assouplir",
                    ) {
                        RuleStore.save(activity, rule)
                        onSaved()
                    }
                } else {
                    RuleStore.save(activity, rule)
                    onSaved()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    /** Supprimer une règle, c'est l'assouplir au maximum : toujours avec compte à rebours. */
    fun confirmDelete(activity: Activity, rule: Rule, onDeleted: () -> Unit) {
        if (Levels.loosenDelaySeconds(rule.level) == 0) {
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
            seconds = Levels.loosenDelaySeconds(rule.level),
            confirmLabel = "Supprimer",
        ) {
            RuleStore.delete(activity, rule.packageName)
            onDeleted()
        }
    }
}
