package org.projetfocus.app

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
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
            DeviceOwner.apply(this@FocusAccessibilityService)   // un verrou a pu expirer
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    /** Écran éteint = fin de toutes les sessions. */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            sessions.clear()
        }
    }

    private var overlays: OverlayManager? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ForcePenalty.checkOnStart(this)
        overlays = OverlayManager(this) { points, duration -> replaySwipe(points, duration) }
        // On (re)déclare nos besoins au démarrage du service : ainsi une mise à jour qui ajoute
        // un besoin n'exige plus de redémarrer le téléphone.
        serviceInfo = serviceInfo.apply {
            eventTypes = eventTypes or AccessibilityEvent.TYPE_VIEW_SCROLLED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            // Événements transmis sans attendre (avant : regroupés par paquets de 100 ms).
            notificationTimeout = 0
        }
        handler.postDelayed(periodicCheck, CHECK_INTERVAL_MS)
        handler.postDelayed(sectionPoll, 1_000)
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return

        // Protection des verrous : on surveille les Réglages et l'écran de désinstallation.
        // Punition après un arrêt forcé : Réglages bloqués jusqu'à minuit.
        // (Vérifié à chaque événement des Réglages, pas seulement à l'ouverture d'une page.)
        if (pkg in settingsPackages() && ForcePenalty.settingsBlocked(this)) {
            showShield()
            if (now() - lastSettingsBlock < 1_000) return
            lastSettingsBlock = now()
            showBlock(pkg, "Réglages bloqués jusqu'à demain",
                "Une page « Forcer l'arrêt » a été ouverte alors qu'un verrou était actif.\n" +
                    "Les Réglages restent fermés jusqu'à minuit. Le volet rapide (Wi-Fi, " +
                    "Bluetooth, mode avion) et les appels d'urgence restent disponibles.")
            return
        }
        if (pkg in protectedSystemPackages && Locks.protectionActive(this)) {
            if (pkg in settingsPackages() && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                preShield(event)
                return
            }
            if (forceShield(pkg)) return
            if (guardSystemScreen(pkg)) return
        }

        // Fonctions avancées : sections bloquées dans certaines applis (ex. Actus de WhatsApp).
        val sectionBlocks = AdvancedBlocks.enabledFor(this, pkg)
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            pkg !in ignoredPackages() && pkg != "com.android.systemui"
        ) {
            if (pkg != lastForeground && sectionBlocks.isNotEmpty()) onEnterApp(pkg, sectionBlocks)
            lastForeground = pkg
        }
        if (sectionBlocks.isNotEmpty()) checkSections(pkg, sectionBlocks)
        if (pkg != packageName) updateTelegramOverlays()

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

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

        // Navigateur intégré à une autre appli (onglet de connexion, lien ouvert « dans l'appli ») :
        // c'est l'appli d'origine qui s'en sert, pas une navigation libre. On le laisse passer,
        // même si le navigateur lui-même est bloqué (ex. Chrome au niveau 5).
        if (pkg != currentPackage) inAppBrowser = false
        if (isInAppBrowser(className)) inAppBrowser = true
        else if (className.endsWith("Activity")) inAppBrowser = false

        currentPackage = pkg
        if (pkg == packageName) return   // nos propres écrans
        lastAppPackage = pkg
        if (inAppBrowser) return

        if (Filters.blockGameApps(this) && Filters.isGame(this, pkg)) {
            showBlock(pkg, "Les jeux sont bloqués",
                "Tu as choisi de bloquer les applis de jeux.\nFais autre chose de ta soirée 🙂")
            return
        }

        if (checkTimeLimit(pkg)) return

        val rule = RuleStore.find(this, pkg) ?: return
        if (rule.effectiveLevel() < Levels.FRICTION) return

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

    /** Onglet de navigateur ouvert par une autre appli (Custom Tab) : Chrome, Edge, Brave, Firefox… */
    private var inAppBrowser = false

    private fun isInAppBrowser(className: String): Boolean {
        val c = className.lowercase()
        return "customtab" in c || "externalappbrowser" in c || "authtab" in c
    }

    /** Bloque l'appli si son temps du jour est écoulé. Renvoie true si elle a été bloquée. */
    private fun checkTimeLimit(pkg: String): Boolean {
        if (pkg == packageName) return false
        if (inAppBrowser && pkg == currentPackage) return false
        val rule = RuleStore.find(this, pkg) ?: return false
        if (rule.effectiveLevel() < Levels.BLOCK) return false   // niveau 1 : on ne bloque rien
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

    /**
     * Quand une règle est verrouillée, empêche d'atteindre les écrans Android qui permettraient
     * d'annuler le verrou : infos de l'appli Projet Focus (désinstaller, forcer l'arrêt,
     * effacer les données), réglage de son service d'accessibilité, confirmation de désinstallation.
     * Renvoie true si l'écran a été bloqué.
     */
    private fun guardSystemScreen(pkg: String): Boolean {
        val now = now()
        // Pour économiser la batterie, on ne vérifie pas plus de 3 fois par seconde. Mais on
        // programme toujours une vérification juste après : l'écran final n'échappe jamais
        // au contrôle (avant, une page encore en chargement pouvait passer à travers).
        if (now - lastGuardCheck < 300) {
            if (!guardRecheckPending) {
                guardRecheckPending = true
                handler.postDelayed({
                    guardRecheckPending = false
                    rootInActiveWindow?.packageName?.toString()
                        ?.takeIf { it in protectedSystemPackages }
                        ?.let { guardSystemScreen(it) }
                }, 320)
            }
            return false
        }
        lastGuardCheck = now

        val root = rootInActiveWindow ?: return false
        val appName = getString(R.string.app_name)
        fun has(text: String) = root.findAccessibilityNodeInfosByText(text).isNotEmpty()

        // Règle radicale : dans les Réglages, dès que « Forcer » / « Force » s'affiche
        // (bouton « Forcer l'arrêt » de n'importe quelle appli, ou sa confirmation),
        // on quitte l'écran et on éteint l'écran. Plus besoin de reconnaître la bonne page.
        if (pkg !in installerPackages && (has("Forcer") || has("Force"))) {
            ForcePenalty.blockToday(this)
            performGlobalAction(GLOBAL_ACTION_HOME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }, 150)
            }
            if (now - lastForceToast > 5_000) {
                lastForceToast = now
                Toast.makeText(this, "« Forcer » à l'écran : Réglages bloqués jusqu'à minuit",
                    Toast.LENGTH_LONG).show()
            }
            return true
        }

        val showsOurApp = has(appName)
        val dangerous = when {
            // Écran d'installation : une MISE À JOUR officielle est autorisée (elle garde les
            // règles et les verrous) ; une désinstallation est bloquée.
            pkg in installerPackages -> showsOurApp && uninstallWords.any { has(it) }
            // Page d'infos de Projet Focus, ou réglage de son service d'accessibilité.
            showsOurApp -> dangerousWords.any { has(it) } ||
                has(getString(R.string.accessibility_description).take(40))
            // Fenêtre de confirmation (« Forcer l'arrêt ? », « Effacer les données ? ») qui ne
            // contient pas le nom de l'appli : bloquée si on sortait juste de sa page d'infos.
            else -> now - ourAppInfoSeenAt < 15_000 && dangerousWords.any { has(it) }
        }
        if (showsOurApp && dangerousWords.any { has(it) }) ourAppInfoSeenAt = now
        if (!dangerous) return false

        // Toute tentative d'atteindre ces pages (désinstaller, forcer l'arrêt, vider le stockage)
        // ferme aussi les Réglages jusqu'à minuit.
        if (pkg !in installerPackages) ForcePenalty.blockToday(this)
        performGlobalAction(GLOBAL_ACTION_BACK)
        showBlock(pkg, "Verrou actif",
            "Tu as verrouillé au moins une règle ou un filtre.\nLes réglages qui permettraient de " +
                "désinstaller ou de désactiver Projet Focus sont bloqués jusqu'à la fin du verrou.")
        return true
    }

    /**
     * Voie express contre « Forcer l'arrêt » : vérifiée à CHAQUE événement des Réglages, sans
     * limite de fréquence. Dès que le mot s'affiche :
     *  1. un écran opaque recouvre tout et avale les touchers (instantané : plus le temps d'appuyer) ;
     *  2. l'écran s'éteint, puis retour à l'accueil.
     */
    private fun forceShield(pkg: String): Boolean {
        if (pkg in installerPackages) return false
        val root = rootInActiveWindow ?: return false
        // « Force » couvre aussi « Forcer » (la recherche Android trouve le mot dans le texte).
        if (root.findAccessibilityNodeInfosByText("Force").isEmpty()) return false
        punishForce()
        return true
    }

    /** « Forcer l'arrêt » à l'écran : écran opaque, écran éteint, Réglages fermés jusqu'à minuit. */
    private fun punishForce() {
        showShield()
        ForcePenalty.forceSeen(this)
        // Afficher une page « Forcer l'arrêt » suffit : Réglages fermés jusqu'à minuit.
        ForcePenalty.blockToday(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = now()
        if (now - lastForceToast > 5_000) {
            lastForceToast = now
            Toast.makeText(this, "« Forcer » à l'écran : Réglages bloqués jusqu'à minuit",
                Toast.LENGTH_LONG).show()
        }
    }

    /** Un écran des Réglages contient-il « Force » / « Forcer », dans n'importe quelle fenêtre ? */
    private fun forceVisible(): Boolean {
        val roots = runCatching { windows.mapNotNull { it.root } }.getOrDefault(emptyList()) +
            listOfNotNull(rootInActiveWindow)
        return roots.any { root ->
            root.packageName?.toString() in settingsPackages() &&
                root.findAccessibilityNodeInfosByText("Force").isNotEmpty()
        }
    }

    /**
     * Pendant un verrou, CHAQUE nouvelle page des Réglages est d'abord recouverte d'un écran opaque
     * (instantané, avant même son affichage complet), puis vérifiée pendant 0,6 s :
     * « Forcer » présent → punition ; sinon l'écran opaque disparaît.
     * Le titre « Infos sur l'appli » suffit à déclencher la punition sans attendre.
     */
    private fun preShield(event: AccessibilityEvent) {
        val title = (event.text.joinToString(" ") + " " + (event.className ?: "")).lowercase()
        val appInfo = listOf("app info", "infos sur l'appli", "informations sur l'appli",
            "infos de l'appli", "application info", "installedappdetails", "appinfodashboard",
            "appinfo")
        if (appInfo.any { it in title }) { punishForce(); return }
        showShield(durationMs = 1_500)
        val started = now()
        val check = object : Runnable {
            override fun run() {
                if (forceVisible()) { punishForce(); return }
                if (now() - started < 600) handler.postDelayed(this, 60) else hideShield()
            }
        }
        handler.post(check)
    }

    private var shield: android.view.View? = null
    private var lastSettingsBlock = 0L

    /** Écran opaque plein écran qui bloque tous les touchers pendant 2 secondes. */
    private fun hideShield() {
        val view = shield ?: return
        runCatching { (getSystemService(WINDOW_SERVICE) as android.view.WindowManager).removeView(view) }
        shield = null
    }

    private fun showShield(durationMs: Long = 2_000) {
        if (shield != null) return
        val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
        val view = android.widget.FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(20, 24, 31))
            setOnTouchListener { _, _ -> true }
        }
        val params = android.view.WindowManager.LayoutParams(
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.OPAQUE,
        )
        if (runCatching { wm.addView(view, params) }.isFailure) return
        shield = view
        handler.postDelayed({
            if (shield === view) hideShield()
        }, durationMs)
    }

    private var lastGuardCheck = 0L
    private var lastForceToast = 0L
    private var guardRecheckPending = false
    private var ourAppInfoSeenAt = 0L

    private val uninstallWords = listOf("Désinstaller", "Uninstall")

    /** Si une section bloquée est à l'écran, on en sort (ex. clic sur l'onglet Discussions). */
    private fun checkSections(pkg: String, blocks: List<SectionBlock>) {
        val now = now()
        if (now - lastSectionCheck < 400) {
            // Limite de fréquence atteinte : on programme quand même une vérification juste après,
            // pour que l'écran final ne passe jamais à travers.
            if (!sectionRecheckPending) {
                sectionRecheckPending = true
                handler.postDelayed({
                    sectionRecheckPending = false
                    val current = rootInActiveWindow?.packageName?.toString() ?: return@postDelayed
                    val list = AdvancedBlocks.enabledFor(this, current)
                    if (list.isNotEmpty()) checkSections(current, list)
                }, 420)
            }
            return
        }
        lastSectionCheck = now

        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        for (block in blocks) {
            if (!block.detect(this, root)) continue
            val escaped = openUsefulPart(pkg, block) ||
                AdvancedBlocks.clickOnId(root, block.escapeIds) ||
                AdvancedBlocks.clickOn(root, block.escapeTo)
            if (!escaped) performGlobalAction(GLOBAL_ACTION_BACK)
            if (now - lastSectionToast > 5_000) {
                lastSectionToast = now
                Toast.makeText(this, "Bloqué par Projet Focus : ${block.title}", Toast.LENGTH_SHORT).show()
            }
            return
        }
    }

    private var lastSectionCheck = 0L
    private var lastForeground: String? = null
    private var lastOpenWith = 0L

    /**
     * Ouvre directement la partie utile de l'appli par un lien interne (ex. messagerie
     * d'Instagram) : plus rapide et plus sûr qu'un clic sur un onglet pas encore affiché.
     * Au plus une fois toutes les 3 s, ensuite on retombe sur le clic.
     */
    private fun openUsefulPart(pkg: String, block: SectionBlock): Boolean {
        if (block.openWith.isEmpty() || now() - lastOpenWith < 3_000) return false
        for (link in block.openWith) {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))
                .setPackage(pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(packageManager) == null) continue
            if (runCatching { startActivity(intent) }.isSuccess) {
                lastOpenWith = now()
                return true
            }
        }
        return false
    }

    /**
     * On vient d'entrer dans une appli qui a des blocages avancés :
     * on vérifie l'écran tout de suite puis plusieurs fois pendant le chargement,
     * sans attendre la vérification régulière, pour que l'accueil ne reste jamais affiché.
     * (Pas de renvoi aveugle : ouvrir Instagram depuis une notification de message doit
     * mener à la conversation.)
     */
    private fun onEnterApp(pkg: String, blocks: List<SectionBlock>) {
        for (delay in listOf(0L, 150L, 400L, 800L, 1_500L, 2_500L, 4_000L)) {
            handler.postDelayed({
                val current = rootInActiveWindow?.packageName?.toString()
                if (current == pkg) {
                    lastSectionCheck = 0L
                    checkSections(pkg, AdvancedBlocks.enabledFor(this, pkg))
                }
            }, delay)
        }
    }
    private var lastOverlayUpdate = 0L
    private var overlayRecheckPending = false

    /**
     * Caches noirs sur les messages médias de Telegram (filtres « Texte seul » ou
     * « Chaînes sans médias »). Recalculés à chaque défilement pour suivre les messages.
     */
    private fun updateTelegramOverlays() {
        val manager = overlays ?: return
        val now = now()
        if (now - lastOverlayUpdate < 60) {
            if (!overlayRecheckPending) {
                overlayRecheckPending = true
                handler.postDelayed({ overlayRecheckPending = false; updateTelegramOverlays() }, 70)
            }
            return
        }
        lastOverlayUpdate = now

        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        if (root != null && pkg == "com.discord") {
            if ("discord_servers_text_only" !in AdvancedBlocks.enabledFor(this, pkg).map { it.id }) {
                manager.clear()
                return
            }
            manager.showOnly(
                AdvancedBlocks.discordMediaRects(this, root).mapIndexed { i, r ->
                    "dc-$i" to OverlayManager.Item(r, "🖼  Média masqué")
                }.toMap(),
                blockTouch = true,
            )
            return
        }
        if (root == null || pkg == null || !pkg.startsWith("org.telegram.messenger")) {
            manager.clear()
            return
        }
        val blocks = AdvancedBlocks.enabledFor(this, pkg).map { it.id }
        val textOnly = "telegram_text_only" in blocks
        val channels = "telegram_channels_text_only" in blocks
        if (!textOnly && !channels) {
            manager.clear()
            return
        }
        val pieces = AdvancedBlocks.telegramMediaRects(this, root, channelsOnly = !textOnly)
        manager.showOnly(
            pieces.mapIndexed { i, p -> "tg-$i" to OverlayManager.Item(p.rect, p.text, p.textTop) }.toMap(),
            blockTouch = true,
        )
    }

    /**
     * Rejoue dans l'appli en dessous un glissement fait sur un cache : les caches deviennent
     * traversables le temps du geste, puis redeviennent bloquants.
     * La durée est raccourcie (max 300 ms) pour garder l'élan d'un lancer rapide.
     */
    private fun replaySwipe(points: List<Pair<Float, Float>>, durationMs: Long) {
        val manager = overlays ?: return
        if (points.size < 2) return
        val path = android.graphics.Path().apply {
            moveTo(points.first().first, points.first().second)
            points.drop(1).forEach { (x, y) -> lineTo(x, y) }
        }
        val duration = durationMs.coerceIn(60, 300)
        val gesture = android.accessibilityservice.GestureDescription.Builder()
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        manager.setTouchable(false)
        val restore = { handler.postDelayed({ manager.setTouchable(true) }, 80) }
        val sent = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: android.accessibilityservice.GestureDescription?) { restore() }
            override fun onCancelled(gestureDescription: android.accessibilityservice.GestureDescription?) { restore() }
        }, null)
        if (!sent) restore()
    }

    /** Outil : affiche un cache noir en haut de l'écran pendant 5 secondes (preuve visuelle). */
    fun testOverlay() {
        val manager = overlays ?: return
        val screen = android.graphics.Rect().also { rootInActiveWindow?.getBoundsInScreen(it) }
        val width = if (screen.width() > 0) screen.width() else resources.displayMetrics.widthPixels
        val rect = android.graphics.Rect(0, 300, width, 900)
        manager.showOnly(mapOf("test" to rect), blockTouch = false, label = "Cache noir de test · Projet Focus")
        handler.postDelayed({ manager.showOnly(emptyMap(), false, "") }, 5_000)
    }
    private var sectionRecheckPending = false

    /**
     * Tant qu'une appli avec un blocage avancé est à l'écran, on revérifie chaque seconde :
     * certaines applis (ex. Snapchat) ne signalent pas tous leurs changements d'écran,
     * notamment quand on fait défiler des vidéos ou qu'on retouche un onglet déjà ouvert.
     */
    private val sectionPoll = object : Runnable {
        override fun run() {
            ForcePenalty.alive(this@FocusAccessibilityService)
            val pkg = rootInActiveWindow?.packageName?.toString()
            if (pkg != null) {
                val list = AdvancedBlocks.enabledFor(this@FocusAccessibilityService, pkg)
                if (list.isNotEmpty()) checkSections(pkg, list)
                if (pkg != packageName) updateTelegramOverlays()
            }
            handler.postDelayed(this, 1_000)
        }
    }
    private var lastSectionToast = 0L

    /** Outil de capture : enregistre la structure de l'écran affiché dans [delayMs] ms. */
    fun scheduleCapture(delayMs: Long) {
        handler.postDelayed({
            val root = rootInActiveWindow
            val all = windows
            if (root == null && all.isEmpty()) {
                Toast.makeText(this, "Capture impossible : écran illisible.", Toast.LENGTH_LONG).show()
            } else {
                val result = runCatching { ScreenInspector.saveAll(this, all, root) }
                val message = if (result.isSuccess) {
                    "📸 Capture enregistrée (${all.size} fenêtres, ${root?.packageName})"
                } else {
                    "Capture ratée : ${result.exceptionOrNull()?.javaClass?.simpleName}"
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                // Petite vibration : on sait que c'est fait sans regarder l'écran.
                runCatching {
                    (getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator)
                        .vibrate(android.os.VibrationEffect.createOneShot(120, 180))
                }
            }
        }, delayMs)
    }

    private val installerPackages = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
    )

    private val protectedSystemPackages by lazy { settingsPackages() + installerPackages }

    /** Mots des boutons dangereux sur la page d'infos d'une appli (français et anglais). */
    private val dangerousWords = listOf(
        "Désinstaller", "Uninstall",
        "Forcer l'arrêt", "Force stop",
        "Vider le stockage", "Effacer les données", "Clear storage", "Clear data",
        "Archiver", "Archive",
        // Page VPN de Projet Focus (filtre web)
        "Oublier le VPN", "Forget VPN", "Déconnecter", "Disconnect",
    )

    private fun isInSession(pkg: String): Boolean {
        val lastSeen = sessions[pkg] ?: return false
        return now() - lastSeen < SESSION_GAP_MS
    }

    /**
     * Tous les écrans d'accueil installés (celui du fabricant, un éventuel launcher
     * alternatif…). On ne demande pas « le » launcher par défaut : quand il y en a
     * plusieurs, Android peut répondre par un écran de choix au lieu du bon.
     */
    /** Appli(s) des Réglages sur ce téléphone (certains fabricants ont la leur). */
    private fun settingsPackages(): Set<String> {
        cachedSettings?.let { return it }
        val found = setOf("com.android.settings") + listOfNotNull(
            packageManager.resolveActivity(Intent(android.provider.Settings.ACTION_SETTINGS), 0)
                ?.activityInfo?.packageName,
            packageManager.resolveActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:$packageName")), 0,
            )?.activityInfo?.packageName,
        ).filter { it != "android" }
        cachedSettings = found
        return found
    }
    private var cachedSettings: Set<String>? = null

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
        if (instance === this) instance = null
        overlays?.clear()
        handler.removeCallbacks(periodicCheck)
        handler.removeCallbacks(sectionPoll)
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val CHECK_INTERVAL_MS = 15_000L

        /** Service en cours d'exécution (pour l'outil de capture), ou null s'il est coupé. */
        @Volatile
        var instance: FocusAccessibilityService? = null
            private set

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
