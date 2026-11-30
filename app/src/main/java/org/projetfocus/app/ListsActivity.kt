package org.projetfocus.app

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Listes noire et blanche personnelles, comme sur NextDNS.
 * - Liste noire : le domaine et tous ses sous-domaines sont bloqués.
 * - Liste blanche : toujours autorisé, même si le domaine est bloqué ailleurs.
 * Un domaine par ligne ; on peut coller une liste entière d'un coup.
 */
class ListsActivity : Activity() {

    private lateinit var denyInput: EditText
    private lateinit var allowInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(20)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(24), pad, dp(24))
        }

        content.addView(text("Mes listes", 26f, bold = true))
        content.addView(text(
            "Un domaine par ligne (ex. reddit.com). Bloquer un domaine bloque aussi tous ses " +
                "sous-domaines. La liste blanche passe avant tout le reste.\n" +
                "Ces listes servent quand le filtre web est activé.",
            14f, alpha = 0.7f,
        ))

        val deny = Filters.denyList(this)
        val allow = Filters.allowList(this)

        content.addView(section("⛔ Liste noire (${deny.size})"))
        denyInput = listInput(deny)
        content.addView(denyInput)

        content.addView(section("✅ Liste blanche (${allow.size})"))
        allowInput = listInput(allow)
        content.addView(allowInput)

        content.addView(Button(this).apply {
            text = "Enregistrer"
            setOnClickListener { save() }
        })

        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun save() {
        val oldDeny = Filters.denyList(this)
        val oldAllow = Filters.allowList(this)
        val newDeny = Filters.parseDomains(denyInput.text.toString())
        val newAllow = Filters.parseDomains(allowInput.text.toString())

        val removedFromDeny = oldDeny - newDeny
        val addedToAllow = newAllow - oldAllow

        val apply = {
            Filters.setLists(this, newDeny, newAllow)
            Toast.makeText(
                this,
                "Enregistré : ${newDeny.size} bloqués, ${newAllow.size} autorisés.",
                Toast.LENGTH_SHORT,
            ).show()
            finish()
        }

        // Filtre web verrouillé : on peut seulement durcir les listes.
        if ((removedFromDeny.isNotEmpty() || addedToAllow.isNotEmpty()) &&
            Locks.isLocked(this, Locks.WEB_FILTER)
        ) {
            Locks.showLockedDialog(this, Locks.WEB_FILTER, "Filtre web verrouillé")
            return
        }

        // Retirer de la liste noire ou ajouter à la liste blanche = assouplir : compte à rebours.
        if (removedFromDeny.isNotEmpty() || addedToAllow.isNotEmpty()) {
            val details = buildString {
                if (removedFromDeny.isNotEmpty()) {
                    append("Débloqués : ${preview(removedFromDeny)}\n")
                }
                if (addedToAllow.isNotEmpty()) {
                    append("Autorisés : ${preview(addedToAllow)}\n")
                }
            }
            Friction.confirm(
                activity = this,
                title = "Assouplir tes listes ?",
                message = details + "\nPrends quelques secondes pour y réfléchir : est-ce une " +
                    "vraie nécessité, ou une envie du moment ?",
                seconds = Filters.DISABLE_DELAY_SECONDS,
                confirmLabel = "Enregistrer",
                onConfirm = apply,
            )
        } else {
            apply()
        }
    }

    private fun preview(domains: Set<String>): String {
        val shown = domains.sorted().take(5).joinToString(", ")
        return if (domains.size > 5) "$shown… (+${domains.size - 5})" else shown
    }

    private fun listInput(domains: Set<String>) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        minLines = 6
        maxLines = 14
        gravity = Gravity.TOP or Gravity.START
        hint = "exemple.com"
        textSize = 14f
        setText(domains.sorted().joinToString("\n"))
    }

    private fun section(title: String) =
        text(title, 18f, bold = true).apply { setPadding(0, dp(24), 0, dp(4)) }

    private fun text(value: String, size: Float, bold: Boolean = false, alpha: Float = 1f) =
        TextView(this).apply {
            text = value
            textSize = size
            if (bold) setTypeface(typeface, Typeface.BOLD)
            this.alpha = alpha
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
