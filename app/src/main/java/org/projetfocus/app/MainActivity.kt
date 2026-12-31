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
        DeviceOwner.apply(this)   // verrous ajoutés ou expirés : protections Android à jour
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
        if (ForcePenalty.settingsBlocked(this)) {
            content.addView(text("🔒 Réglages bloqués jusqu'à minuit (page « Forcer l'arrêt » ouverte pendant un verrou).",
                14f, bold = true))
        }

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

        // --- Fonctions avancées ---
        content.addView(section("Fonctions avancées"))
        content.addView(text(
            "Bloquer seulement une partie d'une appli, en gardant le reste utilisable. " +
                "Expérimental : les applis changent souvent leur interface.",
            13f, alpha = 0.7f,
        ))
        AdvancedBlocks.all.forEach { block ->
            content.addView(filterRow(
                on = AdvancedBlocks.isEnabled(this, block),
                title = block.title,
                why = block.description,
                lockKey = Locks.blockKey(block),
                enable = {
                    AdvancedBlocks.setEnabled(this, block, true)
                    render()
                },
                disable = {
                    AdvancedBlocks.setEnabled(this, block, false)
                    render()
                },
            ))
        }

        // --- Filtres ---
        content.addView(section("Filtres"))

        content.addView(filterRow(
            on = Filters.blockGameApps(this),
            title = "Bloquer les applis de jeux",
            why = "Toutes les applis classées « Jeux » sont bloquées dès leur ouverture. " +
                "Une fois activé, impossible de le désactiver.",
            lockKey = Locks.GAME_APPS,
            enable = {
                Filters.setBlockGameApps(this, true)
                render()
            },
            disable = {
                Filters.setBlockGameApps(this, false)
                render()
            },
            permanentOnEnable = true,
        ))

        content.addView(filterRow(
            on = Filters.webFilter(this),
            title = "Filtre web anti-porno et anti-jeux",
            why = "Bloque les sites adultes et les sites de jeux dans toutes les applis, " +
                "grâce à un VPN local : rien ne quitte ton téléphone, à part les demandes " +
                "d'adresse envoyées au service de filtrage Cloudflare for Families. " +
                "Une fois activé, impossible de le désactiver.",
            lockKey = Locks.WEB_FILTER,
            enable = { enableWebFilter() },
            disable = {
                Filters.setWebFilter(this, false)
                FilterVpnService.stop(this)
                render()
            },
            permanentOnEnable = true,
        ))

        val denyCount = Filters.denyList(this).size
        val allowCount = Filters.allowList(this).size
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
            addView(text("Mes listes noire et blanche", 15f, bold = true))
            addView(text("$denyCount bloqués · $allowCount autorisés", 14f, alpha = 0.7f))
            addView(Button(this@MainActivity).apply {
                text = "Gérer"
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, ListsActivity::class.java))
                }
            })
        })

        val nextDns = Filters.nextDnsProfile(this)
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
            addView(text("Serveur de filtrage", 15f, bold = true))
            addView(text(
                if (nextDns == null) "Cloudflare for Families (bloque les sites adultes)"
                else "Ton profil NextDNS « $nextDns » (tes listes et catégories NextDNS)",
                14f, alpha = 0.7f,
            ))
            addView(Button(this@MainActivity).apply {
                text = "Changer"
                setOnClickListener { chooseFilterServer() }
            })
        })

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

        protectionSection()
        toolsSection()
    }

    /** Mode « propriétaire de l'appareil » : la protection solide contre la désinstallation. */
    private fun protectionSection() {
        content.addView(section("Protection renforcée"))
        if (DeviceOwner.isOwner(this)) {
            val locked = Locks.protectionActive(this)
            content.addView(text(
                if (locked) "✅ Active. Tant qu'un verrou dure, Android refuse la désinstallation, " +
                    "grise « Forcer l'arrêt » et « Vider le stockage », et désactive le mode sans échec."
                else "✅ Installée. Elle s'enclenche dès que tu verrouilles une règle ou un filtre.",
                14f,
            ))
            content.addView(Button(this).apply {
                text = "Retirer la protection renforcée"
                setOnClickListener {
                    if (Locks.protectionActive(this@MainActivity)) {
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle("Verrou actif")
                            .setMessage("Impossible tant qu'une règle ou un filtre est verrouillé.")
                            .setPositiveButton("OK", null).show()
                        return@setOnClickListener
                    }
                    Friction.confirm(this@MainActivity, "Retirer la protection renforcée ?",
                        "Projet Focus redeviendra désinstallable.", 30, "Retirer") {
                        DeviceOwner.release(this@MainActivity)
                        render()
                    }
                }
            })
        } else {
            content.addView(text(
                "Sans elle, la protection contre la désinstallation repose sur le service " +
                    "d'accessibilité et peut être contournée (arrêt forcé, mode sans échec). " +
                    "Elle s'installe une fois depuis un ordinateur : voir « Protection renforcée » " +
                    "dans le guide du projet sur GitHub.",
                13f, alpha = 0.7f,
            ))
            content.addView(Button(this).apply {
                text = "📋 Copier la commande à taper sur l'ordinateur"
                setOnClickListener {
                    val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("adb", DeviceOwner.ADB_COMMAND))
                    android.widget.Toast.makeText(this@MainActivity, "Commande copiée", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    private fun toolsSection() {
        content.addView(section("Outils (développement)"))
        content.addView(text(
            "Capture la structure d'un écran (boutons, onglets, identifiants) pour aider à créer " +
                "de nouveaux blocages. ⚠️ La capture contient le texte affiché : évite un écran " +
                "avec des messages privés.",
            13f, alpha = 0.7f,
        ))
        content.addView(Button(this).apply {
            text = "⬛ Tester le cache noir (5 s)"
            setOnClickListener {
                val service = FocusAccessibilityService.instance
                if (service == null) {
                    android.widget.Toast.makeText(
                        this@MainActivity, "Active d'abord le service d'accessibilité.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                } else {
                    service.testOverlay()
                }
            }
        })
        content.addView(Button(this).apply {
            text = "📸 Capturer l'écran suivant (dans 8 s)"
            setOnClickListener {
                val service = FocusAccessibilityService.instance
                if (service == null) {
                    android.widget.Toast.makeText(
                        this@MainActivity, "Active d'abord le service d'accessibilité.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                } else {
                    service.scheduleCapture(8_000)
                    android.widget.Toast.makeText(
                        this@MainActivity, "Ouvre l'écran à capturer. Capture dans 8 secondes…",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        })
        content.addView(Button(this).apply {
            text = "📋 Copier la dernière capture"
            setOnClickListener {
                // Lue au moment du clic : toujours la plus récente.
                val capture = ScreenInspector.read(this@MainActivity)
                if (capture == null) {
                    android.widget.Toast.makeText(
                        this@MainActivity, "Aucune capture pour l'instant.", android.widget.Toast.LENGTH_LONG,
                    ).show()
                    return@setOnClickListener
                }
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Capture", capture))
                android.widget.Toast.makeText(
                    this@MainActivity,
                    "Capture copiée : " + capture.lines().getOrNull(1).orEmpty() +
                        " (${capture.lines().size} lignes)",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        })
    }

    private fun filterRow(
        on: Boolean,
        title: String,
        why: String,
        lockKey: String,
        enable: () -> Unit,
        disable: () -> Unit,
        permanentOnEnable: Boolean = false,
    ): View =
        LinearLayout(this).apply {
            // Filtre « sans retour » déjà actif (versions précédentes) : on le verrouille pour toujours.
            if (permanentOnEnable && on && !Locks.isPermanent(this@MainActivity, lockKey)) {
                Locks.lock(this@MainActivity, lockKey, Locks.PERMANENT)
            }
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            val locked = Locks.isLocked(this@MainActivity, lockKey)
            addView(text((if (on) "🛡️ " else "⚪ ") + title, 16f, bold = true))
            addView(text(why, 14f, alpha = 0.7f))
            if (on && locked) addView(text("🔒 " + Locks.lockText(this@MainActivity, lockKey), 14f, bold = true))

            val buttons = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            if (!on) {
                buttons.addView(Button(this@MainActivity).apply {
                    text = "Activer"
                    setOnClickListener {
                        if (!permanentOnEnable) { enable(); return@setOnClickListener }   // activer : immédiat
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle("⚠️ ATTENTION")
                            .setMessage("« $title » sera activé DÉFINITIVEMENT.\n\n" +
                                "Une fois activé, ce filtre ne pourra plus jamais être désactivé " +
                                "depuis l'appli. Il n'y a pas de retour en arrière.")
                            .setNegativeButton("Annuler", null)
                            .setPositiveButton("Activer pour toujours") { _, _ ->
                                Locks.lock(this@MainActivity, lockKey, Locks.PERMANENT)
                                enable()
                            }
                            .show()
                    }
                })
            } else {
                if (!locked) buttons.addView(Button(this@MainActivity).apply {
                    text = "Désactiver"
                    setOnClickListener {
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
                })
                if (!Locks.isPermanent(this@MainActivity, lockKey)) buttons.addView(Button(this@MainActivity).apply {
                    text = if (locked) "🔒 Prolonger" else "🔒 Verrouiller"
                    setOnClickListener {
                        Locks.showLockDialog(this@MainActivity, lockKey, title) { render() }
                    }
                })
            }
            addView(buttons)
        }

    /** Choix du serveur de filtrage : Cloudflare for Families ou un profil NextDNS. */
    private fun chooseFilterServer() {
        if (Locks.isLocked(this, Locks.WEB_FILTER)) {
            Locks.showLockedDialog(this, Locks.WEB_FILTER, "Filtre web verrouillé")
            return
        }
        val current = Filters.nextDnsProfile(this)
        val input = android.widget.EditText(this).apply {
            hint = "ID NextDNS (ex. abc123), vide = Cloudflare"
            setText(current ?: "")
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(text(
                "Laisse vide pour utiliser Cloudflare for Families.\n\n" +
                    "Si tu as un compte NextDNS, entre l'ID de ton profil (6 caractères, " +
                    "visible dans l'onglet « Configuration » de NextDNS) : tes listes noire et " +
                    "blanche et tes catégories bloquées s'appliqueront, en plus des sites de " +
                    "jeux bloqués par Projet Focus.",
                14f,
            ))
            addView(input)
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("Serveur de filtrage")
            .setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                val value = input.text.toString().trim().lowercase()
                if (value.isNotEmpty() && !Filters.isValidNextDnsId(value)) {
                    android.widget.Toast.makeText(
                        this, "ID NextDNS invalide : 6 lettres ou chiffres.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                    return@setPositiveButton
                }
                val newValue = value.ifEmpty { null }
                if (newValue == current) return@setPositiveButton

                val save = {
                    Filters.setNextDnsProfile(this, newValue)
                    render()
                }
                // Filtre actif : changer de serveur peut l'affaiblir, donc compte à rebours.
                if (Filters.webFilter(this)) {
                    Friction.confirm(
                        activity = this,
                        title = "Changer de serveur de filtrage ?",
                        message = "Le nouveau serveur peut bloquer moins de choses que l'actuel.\n\n" +
                            "Prends quelques secondes pour y réfléchir.",
                        seconds = Filters.DISABLE_DELAY_SECONDS,
                        confirmLabel = "Changer",
                        onConfirm = save,
                    )
                } else {
                    save()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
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
            addView(text(Levels.name(rule.effectiveLevel()), 14f, alpha = 0.7f))
            if (rule.isLocked()) addView(text("🔒 " + RuleEditor.lockText(rule), 14f, bold = true))

            val buttons = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            buttons.addView(Button(this@MainActivity).apply {
                text = "Modifier"
                setOnClickListener {
                    RuleEditor.show(this@MainActivity, rule.packageName, rule.label) { render() }
                }
            })
            if (!rule.isLocked()) buttons.addView(Button(this@MainActivity).apply {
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
