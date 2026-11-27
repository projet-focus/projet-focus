package org.projetfocus.app

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.net.VpnService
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
 * 2. la liste des limites, avec le temps déjà utilisé aujourd'hui ;
 * 3. les filtres (applis de jeux, sites adultes et de jeux).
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
        // Si le filtre web est activé mais que le VPN s'est arrêté, on le relance.
        if (Filters.webFilter(this) && VpnService.prepare(this) == null) {
            FilterVpnService.start(this)
        }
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

        // --- Filtres ---
        content.addView(section("Filtres"))

        content.addView(filterRow(
            on = Filters.blockGameApps(this),
            title = "Bloquer les applis de jeux",
            why = "Toutes les applis classées « Jeux » sont bloquées dès leur ouverture.",
            enable = {
                Filters.setBlockGameApps(this, true)
                render()
            },
            disable = {
                Filters.setBlockGameApps(this, false)
                render()
            },
        ))

        content.addView(filterRow(
            on = Filters.webFilter(this),
            title = "Filtre web anti-porno et anti-jeux",
            why = "Bloque les sites adultes et les sites de jeux dans toutes les applis, " +
                "grâce à un VPN local : rien ne quitte ton téléphone, à part les demandes " +
                "d'adresse envoyées au service de filtrage Cloudflare for Families.",
            enable = { enableWebFilter() },
            disable = {
                Filters.setWebFilter(this, false)
                FilterVpnService.stop(this)
                render()
            },
        ))

        if (Filters.webFilter(this)) {
            content.addView(text(
                "Si un site adulte passe quand même : vérifie que le « DNS privé » d'Android " +
                    "est sur « Automatique » ou « Désactivé » (Paramètres → Réseau), et que " +
                    "le « DNS sécurisé » de ton navigateur est désactivé. Pour que le filtre " +
                    "redémarre tout seul, active « VPN permanent » pour Projet Focus " +
                    "dans les paramètres VPN d'Android.",
                13f, alpha = 0.7f,
            ))
        }
    }

    private fun filterRow(
        on: Boolean,
        title: String,
        why: String,
        enable: () -> Unit,
        disable: () -> Unit,
    ): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            addView(text((if (on) "🛡️ " else "⚪ ") + title, 16f, bold = true))
            addView(text(why, 14f, alpha = 0.7f))
            addView(Button(this@MainActivity).apply {
                text = if (on) "Désactiver" else "Activer"
                setOnClickListener {
                    if (!on) {
                        enable()   // activer : immédiat
                    } else {
                        Friction.confirm(
                            activity = this@MainActivity,
                            title = "Désactiver le filtre ?",
                            message = "Tu veux désactiver « $title ».\n\n" +
                                "Prends quelques secondes pour y réfléchir : est-ce une vraie " +
                                "nécessité, ou une envie du moment ?",
                            seconds = Filters.DISABLE_DELAY_SECONDS,
                            confirmLabel = "Désactiver",
                            onConfirm = disable,
                        )
                    }
                }
            })
        }

    private fun enableWebFilter() {
        // Android demande l'accord de l'utilisateur la première fois qu'une appli crée un VPN.
        val consent = VpnService.prepare(this)
        if (consent != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(consent, REQUEST_VPN)
        } else {
            startWebFilter()
        }
    }

    private fun startWebFilter() {
        Filters.setWebFilter(this, true)
        FilterVpnService.start(this)
        render()
    }

    @Deprecated("Toujours fonctionnel pour une Activity simple.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_VPN && resultCode == RESULT_OK) startWebFilter()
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

    companion object {
        private const val REQUEST_VPN = 1
    }
}
