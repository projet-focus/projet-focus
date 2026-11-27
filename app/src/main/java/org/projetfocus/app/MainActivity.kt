package org.projetfocus.app

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Écran principal :
 * 1. les deux autorisations nécessaires, avec un bouton pour les activer ;
 * 2. la liste des limites, avec le temps déjà utilisé aujourd'hui.
 */
class MainActivity : Activity() {

    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onResume() {
        super.onResume()
        render()   // on rafraîchit à chaque retour sur l'écran
    }

    private fun render() {
        content.removeAllViews()

        content.addView(text("Projet Focus", 28f, bold = true))
        content.addView(text("Version ${versionName()}", 14f, alpha = 0.6f))

        // --- Autorisations ---
        val usageOk = UsageTracker.hasUsageAccess(this)
        val accessibilityOk = FocusAccessibilityService.isEnabled(this)

        content.addView(section("Autorisations"))
        content.addView(permissionRow(
            ok = usageOk,
            title = "Accès aux statistiques d'utilisation",
            why = "Pour savoir combien de temps tu passes dans chaque appli.",
        ) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })

        content.addView(permissionRow(
            ok = accessibilityOk,
            title = "Service d'accessibilité",
            why = "Pour repérer l'appli ouverte et afficher le panneau de blocage.",
        ) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })

        if (!accessibilityOk) {
            content.addView(text(
                "Si Android affiche « Paramètre restreint » : ouvre les infos de l'appli, " +
                    "touche ⋮ en haut à droite, puis « Autoriser les paramètres restreints ».",
                13f, alpha = 0.7f,
            ))
            content.addView(Button(this).apply {
                text = "Ouvrir les infos de l'appli"
                setOnClickListener {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:$packageName"))
                    )
                }
            })
        }

        // --- Limites ---
        content.addView(section("Mes limites de temps"))
        val rules = RuleStore.all(this)
        if (rules.isEmpty()) {
            content.addView(text("Aucune limite pour l'instant.", 15f, alpha = 0.7f))
        }
        rules.forEach { content.addView(ruleRow(it, usageOk)) }

        content.addView(Button(this).apply {
            text = "+ Ajouter une limite"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, AppPickerActivity::class.java))
            }
        })
    }

    private fun permissionRow(ok: Boolean, title: String, why: String, open: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            addView(text((if (ok) "✅ " else "⚠️ ") + title, 16f, bold = true))
            addView(text(why, 14f, alpha = 0.7f))
            if (!ok) addView(Button(this@MainActivity).apply {
                text = "Activer"
                setOnClickListener { open() }
            })
        }

    private fun ruleRow(rule: Rule, canMeasure: Boolean): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))

            val usage = if (canMeasure) {
                val usedMin = UsageTracker.usedTodayMs(this@MainActivity, rule.packageName) / 60_000
                "$usedMin min utilisées sur ${rule.minutesPerDay} min aujourd'hui"
            } else {
                "${rule.minutesPerDay} min par jour"
            }
            val limitText =
                if (rule.minutesPerDay == 0 && rule.level >= Levels.BLOCK) "Bloquée toute la journée"
                else usage

            addView(text(rule.label, 17f, bold = true))
            addView(text(limitText, 14f, alpha = 0.7f))
            addView(text(Levels.name(rule.level), 14f, alpha = 0.7f))

            val buttons = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            buttons.addView(Button(this@MainActivity).apply {
                text = "Modifier"
                setOnClickListener {
                    RuleEditor.show(this@MainActivity, rule.packageName, rule.label) { render() }
                }
            })
            buttons.addView(Button(this@MainActivity).apply {
                text = "Supprimer"
                setOnClickListener {
                    RuleEditor.confirmDelete(this@MainActivity, rule) { render() }
                }
            })
            addView(buttons)
        }

    private fun section(title: String) =
        text(title, 20f, bold = true).apply { setPadding(0, dp(28), 0, dp(4)) }

    private fun text(value: String, size: Float, bold: Boolean = false, alpha: Float = 1f) =
        TextView(this).apply {
            text = value
            textSize = size
            if (bold) setTypeface(typeface, Typeface.BOLD)
            this.alpha = alpha
        }

    private fun versionName(): String =
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
