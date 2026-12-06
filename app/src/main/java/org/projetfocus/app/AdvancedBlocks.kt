package org.projetfocus.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Fonctions avancées : bloquer une SECTION d'une appli (un onglet, un fil…)
 * tout en gardant le reste utilisable.
 *
 * Chaque blocage décrit :
 * - comment repérer la section indésirable à l'écran ;
 * - où renvoyer l'utilisateur (ex. l'onglet Discussions).
 *
 * Les applis changent souvent leur interface : ces descriptions sont faites pour être
 * faciles à corriger, idéalement par la communauté, grâce à l'outil de capture d'écran.
 */
data class SectionBlock(
    val id: String,
    val packageName: String,
    val title: String,
    val description: String,
    /** Renvoie true si la section indésirable est affichée. */
    val detect: (Context, AccessibilityNodeInfo) -> Boolean,
    /** Textes (ou descriptions) de l'élément sur lequel cliquer pour sortir de la section. */
    val escapeTo: List<String> = emptyList(),
    /** Identifiants internes de l'élément sur lequel cliquer (essayés en premier). */
    val escapeIds: List<String> = emptyList(),
    /** Autres versions de la même appli (ex. Telegram téléchargé sur telegram.org). */
    val extraPackages: List<String> = emptyList(),
    /**
     * Liens à ouvrir dès qu'on entre dans l'appli, pour arriver directement sur la partie utile
     * (ex. la messagerie d'Instagram) sans jamais passer par l'accueil. Essayés dans l'ordre.
     */
    val openWith: List<String> = emptyList(),
)

object AdvancedBlocks {

    val all = listOf(
        SectionBlock(
            id = "whatsapp_updates",
            packageName = "com.whatsapp",
            title = "WhatsApp sans l'onglet Actus",
            description = "Statuts, chaînes et canaux de diffusion inaccessibles. " +
                "Discussions, communautés et appels restent utilisables.",
            detect = { _, root -> selectedTab(root, listOf("Actus", "Updates")) },
            escapeTo = listOf("Discussions", "Chats"),
        ),
        SectionBlock(
            id = "instagram_messages_only",
            packageName = "com.instagram.android",
            title = "Instagram : messagerie seulement",
            description = "Accueil, Explorer et Reels renvoient vers la messagerie. " +
                "Messages, profils (s'abonner, se désabonner) et reels reçus en message " +
                "restent accessibles.",
            detect = { _, root ->
                instagramFeedShown(root) || selectedTab(root, listOf(
                    "Home", "Accueil",
                    "Search and explore", "Rechercher et explorer", "Search", "Rechercher",
                    "Reels",
                ))
            },
            escapeIds = listOf("com.instagram.android:id/direct_tab"),
            escapeTo = listOf("Messages", "Message", "Direct"),
            openWith = listOf("instagram://direct-inbox", "https://www.instagram.com/direct/inbox/"),
        ),
        SectionBlock(
            id = "tiktok_inbox_only",
            packageName = "com.zhiliaoapp.musically",
            title = "TikTok : messagerie seulement",
            description = "Le lecteur de vidéos plein écran (le fil) est fermé et renvoie vers " +
                "la boîte de réception. Messages et profil restent accessibles.",
            // Repérage repris de Curbox (open source, GPL v3) : lecteur vidéo plein écran.
            detect = { _, root ->
                val screen = screenBounds(root)
                val viewer = visibleById(root, "com.zhiliaoapp.musically:id/view_pager_layout_wrapper")
                val video = root.findAccessibilityNodeInfosByViewId(
                    "com.zhiliaoapp.musically:id/long_press_layout"
                ).isNotEmpty()
                viewer != null && video &&
                    viewer.width() >= screen.width() * 0.9 && viewer.height() >= screen.height() * 0.75
            },
            escapeTo = listOf("Inbox", "Boîte de réception"),
        ),
        SectionBlock(
            id = "snapchat_chat_camera_only",
            packageName = "com.snapchat.android",
            title = "Snapchat : caméra et chat seulement",
            description = "Spotlight et Stories renvoient vers le chat. " +
                "Caméra, messages et appels restent accessibles.",
            // Repérage repris de Curbox (open source, GPL v3) :
            // - Spotlight : son lecteur « spotlight_container » est affiché ;
            // - Stories : le titre de l'onglet, lu dans les textes de l'appli Snapchat elle-même
            //   (donc dans la langue du téléphone).
            detect = { context, root ->
                val spotlight = visibleById(root, "com.snapchat.android:id/spotlight_container") != null
                val storiesTitle = appString(context, "com.snapchat.android", "plus_default_tab_stories_title")
                val stories = storiesTitle != null && root.findAccessibilityNodeInfosByText(storiesTitle).any {
                    it.text?.toString() == storiesTitle && it.isVisibleToUser &&
                        Rect().also { r -> it.getBoundsInScreen(r) }.top < screenBounds(root).height() * 0.2
                }
                spotlight || stories
            },
            escapeIds = listOf("com.snapchat.android:id/ngs_chat_icon_container"),
            escapeTo = listOf("Chat"),
        ),
        SectionBlock(
            id = "linkedin_useful_only",
            packageName = "com.linkedin.android",
            title = "LinkedIn : utile seulement",
            description = "Fil d'accueil, onglet Vidéo et jeux bloqués : renvoi vers les offres " +
                "d'emploi. Réseau, messages, notifications et profils restent accessibles.",
            // Repérage repris des scripts Curbox de Corentin.
            detect = { _, root -> linkedInFeed(root) || linkedInGame(root) },
            escapeTo = listOf("Jobs", "Emplois", "Offres d'emploi", "My Network", "Réseau"),
        ),
        SectionBlock(
            id = "youtube_no_shorts",
            packageName = "com.google.android.youtube",
            title = "YouTube sans Shorts",
            description = "L'onglet Shorts et le lecteur de Shorts sont fermés. " +
                "Les vidéos classiques restent accessibles.",
            // Repérage du lecteur repris de Curbox (open source, GPL v3) : « reel_recycler ».
            detect = { _, root ->
                visibleById(root, "com.google.android.youtube:id/reel_recycler") != null ||
                    selectedTab(root, listOf("Shorts"))
            },
            escapeTo = listOf("Home", "Accueil"),
        ),
        SectionBlock(
            id = "youtube_long_only",
            packageName = "com.google.android.youtube",
            title = "YouTube : vidéos longues seulement (20 min et plus)",
            description = "Une vidéo de moins de 20 minutes est fermée dès que sa durée " +
                "s'affiche. Expérimental : la durée n'est lisible que quand les commandes " +
                "du lecteur apparaissent. Active aussi « YouTube sans Shorts ».",
            detect = { _, root ->
                val minutes = youtubeVideoMinutes(root)
                minutes != null && minutes < 20
            },
        ),
        SectionBlock(
            id = "telegram_channels_text_only",
            packageName = "org.telegram.messenger",
            extraPackages = listOf("org.telegram.messenger.web", "org.telegram.messenger.beta"),
            title = "Telegram : chaînes sans médias",
            description = "Dans les chaînes, photos et vidéos ne s'ouvrent plus et ne se " +
                "téléchargent plus. Les médias des conversations privées et des groupes restent " +
                "accessibles. Conseil : coupe aussi le téléchargement automatique dans Telegram.",
            detect = { context, root ->
                val viewer = telegramMediaOpen(context, root)
                if (telegramInChannel) cancelTelegramDownloads(root)
                viewer && telegramInChannel
            },
        ),
        SectionBlock(
            id = "telegram_text_only",
            packageName = "org.telegram.messenger",
            extraPackages = listOf("org.telegram.messenger.web", "org.telegram.messenger.beta"),
            title = "Telegram : texte seul",
            description = "Photos et vidéos ne s'ouvrent et ne se téléchargent plus nulle part, " +
                "et les menus d'enregistrement sont fermés. Les messages restent lisibles. " +
                "Conseil : coupe aussi le téléchargement automatique dans Telegram.",
            // Repérage repris du script Curbox « texte seul » de Corentin.
            detect = { context, root ->
                cancelTelegramDownloads(root)
                telegramMediaOpen(context, root) || telegramSaveMenu(root)
            },
        ),
        SectionBlock(
            id = "discord_servers_text_only",
            packageName = "com.discord",
            title = "Discord : serveurs sans médias",
            description = "Dans les salons des serveurs, chaque image, GIF ou vidéo est recouvert " +
                "d'un cache : impossible de le voir, l'ouvrir ou l'enregistrer. Les messages restent " +
                "lisibles. Les conversations privées gardent leurs médias.",
            // Le masquage se fait par caches (voir FocusAccessibilityService.updateMediaOverlays).
            detect = { _, _ -> false },
        ),
    )

    // --- Discord ---

    /** Identifiants des médias dans une conversation Discord (repérés par capture, déc. 2026). */
    private val discordMediaIds = listOf(
        "com.discord:id/media_view",
        "com.discord:id/embed_image",
        "com.discord:id/embed_thumbnail",
        "com.discord:id/sticker_view",
    )

    /**
     * Dans un salon de serveur ? (en-tête « nom (salon) », ou barre d'envoi « … dans #nom »).
     * Une conversation privée n'a ni l'un ni l'autre.
     */
    fun discordInServer(root: AccessibilityNodeInfo): Boolean {
        for (input in root.findAccessibilityNodeInfosByViewId("com.discord:id/chat_input_edit_text")) {
            val hint = listOfNotNull(input.text, input.hintText).joinToString(" ")
            if (hint.contains("#")) return true
        }
        var found = false
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || found || depth > 6) return
            val desc = node.contentDescription?.toString().orEmpty()
            if (desc.endsWith("(salon)") || desc.endsWith("(channel)") ||
                desc.endsWith("(fil)") || desc.endsWith("(thread)")
            ) { found = true; return }
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        return found
    }

    /** Rectangles des médias visibles dans un salon de serveur Discord (vide ailleurs). */
    fun discordMediaRects(context: Context, root: AccessibilityNodeInfo): List<Rect> {
        if (root.packageName?.toString() != "com.discord") return emptyList()
        if (!discordInServer(root)) return emptyList()
        // Zone de la conversation : on ne recouvre jamais l'en-tête ni la barre d'envoi.
        val list = findScrollableList(root)
        val area = list?.let { Rect().also { r -> it.getBoundsInScreen(r) } } ?: screenBounds(root)
        val rects = mutableListOf<Rect>()

        // 1. Repérage général : dans la conversation, tout bloc assez grand qui ne contient
        //    aucun texte est un visuel (photo, GIF, vidéo, aperçu de lien…), quel que soit
        //    son identifiant. Les avatars, petits, ne sont pas concernés.
        val density = context.resources.displayMetrics.density
        val minW = 100 * density
        val minH = 70 * density
        fun hasText(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (!node.text.isNullOrBlank()) return true
            if (depth > 6) return false
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                if (hasText(c, depth + 1)) return true
            }
            return false
        }
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 12) return
            val r = Rect().also { node.getBoundsInScreen(it) }
            if (depth > 0 && r.width() >= minW && r.height() >= minH && !hasText(node, 0)) {
                if (node.isVisibleToUser && r.intersect(area) && !r.isEmpty) rects += r
                return   // tout le bloc est couvert : inutile de regarder dedans
            }
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        if (list != null) walk(list, 0)

        for (id in discordMediaIds) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                if (!node.isVisibleToUser) continue
                val r = Rect().also { node.getBoundsInScreen(it) }
                if (r.isEmpty || !r.intersect(area) || r.isEmpty) continue
                // 2. Identifiants connus, au cas où un média contiendrait du texte (légende).
                if (rects.none { it.contains(r) }) rects += r
            }
        }
        return rects
    }

    private fun findScrollableList(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 8) return
            if (node.isScrollable && node.className?.toString()?.endsWith("RecyclerView") == true) {
                val r = Rect().also { node.getBoundsInScreen(it) }
                val a = r.width() * r.height()
                if (a > bestArea) { best = node; bestArea = a }
            }
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        return best
    }

    // --- YouTube ---

    private val durationPair = Regex("""(\d{1,2}(?::\d{2}){1,2})\s*/\s*(\d{1,2}(?::\d{2}){1,2})""")

    /**
     * Durée totale de la vidéo en cours, en minutes, ou null si elle n'est pas lisible.
     * Sources : le compteur « 0:12 / 5:30 » du lecteur, ou l'élément « time_bar_total_time ».
     */
    private fun youtubeVideoMinutes(root: AccessibilityNodeInfo): Int? {
        root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/time_bar_total_time")
            .firstNotNullOfOrNull { it.text?.toString()?.let(::toMinutes) }
            ?.let { return it }
        val text = subtreeText(root, 1500)
        val match = durationPair.find(text) ?: return null
        return toMinutes(match.groupValues[2])
    }

    /** « 1:02:03 » → 62 ; « 5:30 » → 5. */
    private fun toMinutes(value: String): Int? {
        val parts = value.trim().split(':').map { it.toIntOrNull() ?: return null }
        return when (parts.size) {
            2 -> parts[0]
            3 -> parts[0] * 60 + parts[1]
            else -> null
        }
    }

    // --- Telegram ---

    /** Dernier type de conversation vu : true si c'était une chaîne. */
    @Volatile private var telegramInChannel = false

    /**
     * Textes et descriptions visibles à l'écran, avec leur position verticale.
     * Telegram dessine lui-même son interface : la recherche rapide d'Android ne trouve pas
     * toujours ses descriptions, il faut parcourir tout l'écran (comme le fait Curbox).
     */
    private fun visibleLabels(root: AccessibilityNodeInfo): List<Pair<String, Int>> {
        val out = mutableListOf<Pair<String, Int>>()
        var count = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || count >= 3000 || depth > 50) return
            count++
            if (n.isVisibleToUser) {
                val top = Rect().also { n.getBoundsInScreen(it) }.top
                n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it to top }
                n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it to top }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return out
    }

    /**
     * Visionneuse photo/vidéo plein écran ouverte ? (repérage du script Curbox de Corentin)
     * Met aussi à jour [telegramInChannel] quand une conversation est affichée.
     */
    private fun telegramMediaOpen(context: Context, root: AccessibilityNodeInfo): Boolean {
        val labels = visibleLabels(root)
        fun has(vararg names: String) = labels.any { (l, _) -> names.any { l.equals(it, ignoreCase = true) } }

        val viewer = telegramOverlayWindow(context) ||
            has("Photo editor", "Éditeur de photos", "Switch to fullscreen", "Plein écran") ||
            (has("Forward", "Transférer") && has("Go back", "Retour") &&
                has("More options", "Plus d'options") && !has("Reply", "Répondre"))
        if (!viewer) {
            // En-tête d'une chaîne : « 1 234 subscribers » / « 1 234 abonnés ».
            val headerLimit = screenBounds(root).height() * 0.2
            telegramInChannel = labels.any { (l, top) ->
                top < headerLimit && listOf("subscriber", "abonné").any { l.contains(it, ignoreCase = true) }
            }
        }
        return viewer
    }

    /**
     * La visionneuse photo/vidéo (et celle des stories) de Telegram s'ouvre dans une fenêtre
     * séparée, plein écran, posée par-dessus la fenêtre principale (code source de Telegram :
     * PhotoViewer, fenêtre de type LAST_APPLICATION_WINDOW). Deux fenêtres Telegram plein écran
     * en même temps = une visionneuse est ouverte. Les menus, eux, sont de petites fenêtres.
     */
    private fun telegramOverlayWindow(context: Context): Boolean {
        val service = context as? AccessibilityService ?: return false
        val fullScreen = service.windows.count { w ->
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) return@count false
            val pkg = w.root?.packageName?.toString() ?: return@count false
            if (!pkg.startsWith("org.telegram.messenger")) return@count false
            val screen = screenBounds(w.root ?: return@count false)
            val r = Rect().also { w.getBoundsInScreen(it) }
            r.width() >= screen.width() * 0.9 && r.height() >= screen.height() * 0.8
        }
        return fullScreen >= 2
    }

    /**
     * Annule tout téléchargement de média en cours dans la conversation affichée.
     *
     * D'après le code source de Telegram (ChatMessageAccessibilityNodeProvider), chaque message
     * média annonce l'action de son bouton central : « Download » avant téléchargement,
     * « Cancel download » pendant. Déclencher cette action « Cancel download » annule le
     * téléchargement : la photo reste floue, quelle que soit sa position dans le message.
     */
    private fun cancelTelegramDownloads(root: AccessibilityNodeInfo) {
        val cancelLabels = listOf("Cancel download", "Annuler le téléchargement")
        var count = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || count >= 3000 || depth > 50) return
            count++
            val cancel = n.actionList.any { action ->
                action.id == AccessibilityNodeInfo.ACTION_CLICK &&
                    cancelLabels.any { it.equals(action.label?.toString(), ignoreCase = true) }
            }
            if (cancel) {
                n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
    }

    /**
     * Rectangles à masquer dans une conversation Telegram : chaque message média.
     *
     * D'après le code source de Telegram, un message média annonce l'action de son bouton
     * central : « Download », « Cancel download », « Play »… (photos avec ou sans légende,
     * vidéos, GIF). On masque toute la bulle : Telegram ne donne pas la position de l'image
     * seule. Les rectangles sont coupés pour ne pas recouvrir l'en-tête ni la barre du bas.
     * Renvoie une liste vide si on n'est pas dans une conversation à filtrer.
     */
    /**
     * Morceau de cache : [rect] à recouvrir ; sur le plus grand morceau de chaque message,
     * [text] est le texte du message (légende), à afficher à partir de [textTop]
     * (position à l'écran du haut du message, pour que le texte défile avec lui).
     */
    data class MediaPiece(val rect: Rect, val text: String?, val textTop: Int)

    /**
     * Texte lisible d'un message Telegram, sans les mentions techniques
     * (« Photo », réactions, nombre de vues, heure de réception…).
     */
    private fun cleanTelegramText(raw: String): String =
        raw.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !Regex("^(Photo|Video|GIF|Album|Vidéo|Reactions|Réactions|Received at|Sent at|Reçu|Envoyé)\\b").containsMatchIn(line) &&
                    !Regex("^[\\d.,KkMm ]+ (views?|vues?)$").matches(line) &&
                    !Regex("^\\d+ (comments?|commentaires?|replies|réponses)$").matches(line)
            }
            .joinToString("\n")
            .replace(Regex("Reactions?: .*$", RegexOption.MULTILINE), "")
            .trim()

    fun telegramMediaRects(context: Context, root: AccessibilityNodeInfo, channelsOnly: Boolean): List<MediaPiece> {
        val pkg = root.packageName?.toString() ?: return emptyList()
        if (!pkg.startsWith("org.telegram.messenger")) return emptyList()
        if (channelsOnly && !telegramInChannel) return emptyList()

        val screen = screenBounds(root)
        // On ne recouvre jamais la barre d'état d'Android (heure, batterie).
        val statusId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (statusId > 0) context.resources.getDimensionPixelSize(statusId) else 0
        val topBand = screen.top + screen.height() * 0.15
        val bottomBand = screen.bottom - screen.height() * 0.13

        val mediaLabels = listOf("Download", "Cancel download", "Play", "Pause", "Télécharger",
            "Annuler le téléchargement", "Lire")
        val media = mutableListOf<Pair<Rect, String>>()
        // Boutons flottants de Telegram (en-tête, barre de saisie) : ils restent visibles et
        // utilisables, le cache est découpé autour d'eux.
        val buttons = mutableListOf<Rect>()
        var count = 0

        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || count >= 3000 || depth > 50) return
            count++
            val r = Rect().also { n.getBoundsInScreen(it) }
            val text = n.text?.toString().orEmpty()

            // Les messages vocaux ont aussi un bouton « Play » : on les laisse visibles.
            val isVoice = listOf("Voice message", "Message vocal", "Audio").any { text.startsWith(it) } ||
                Regex(", \\d{1,2}:\\d{2}, ").containsMatchIn(text)
            val isMedia = !isVoice && (n.actionList.any { a ->
                a.id == AccessibilityNodeInfo.ACTION_CLICK &&
                    mediaLabels.any { it.equals(a.label?.toString(), ignoreCase = true) }
            } || Regex("^(Photo|Video|GIF|Album|Vidéo)\\b").containsMatchIn(text))
            if (isMedia && n.isVisibleToUser) {
                media += r to cleanTelegramText(text)
                return
            }

            val isButton = (n.isClickable || n.className?.toString()?.endsWith("EditText") == true) &&
                n.isVisibleToUser && r.width() < screen.width() * 0.98 &&
                (r.bottom <= topBand || r.top >= bottomBand)
            if (isButton) buttons += r

            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)

        val result = mutableListOf<MediaPiece>()
        for ((m, text) in media) {
            val clipped = Rect(m.left, maxOf(m.top, screen.top + statusBar), m.right, minOf(m.bottom, screen.bottom))
            if (clipped.height() <= 20 || clipped.width() <= 20) continue
            val region = android.graphics.Region(clipped)
            for (b in buttons) region.op(b, android.graphics.Region.Op.DIFFERENCE)
            val iterator = android.graphics.RegionIterator(region)
            val pieces = mutableListOf<Rect>()
            val piece = Rect()
            while (iterator.next(piece)) if (piece.height() > 4 && piece.width() > 4) pieces += Rect(piece)
            val largest = pieces.maxByOrNull { it.width() * it.height() }
            for (p in pieces) {
                result += MediaPiece(p, if (p === largest && text.isNotBlank()) text else null, m.top)
            }
        }
        return result
    }

    /** Menu proposant d'enregistrer un média dans la galerie ou les téléchargements. */
    private fun telegramSaveMenu(root: AccessibilityNodeInfo): Boolean =
        visibleLabels(root).any { (l, _) ->
            listOf(
                "Save to gallery", "Save to downloads",
                "Enregistrer dans la galerie", "Enregistrer dans les téléchargements",
            ).any { l.equals(it, ignoreCase = true) }
        }

    /** Fil LinkedIn : premier onglet (Accueil) sélectionné, ou onglet Vidéo sélectionné. */
    private fun linkedInFeed(root: AccessibilityNodeInfo): Boolean {
        val screen = screenBounds(root)
        val homeIconSelected = root.findAccessibilityNodeInfosByViewId(
            "com.linkedin.android:id/slim_notification_badge_icon"
        ).any { node ->
            node.isSelected && node.isVisibleToUser &&
                Rect().also { node.getBoundsInScreen(it) }.left < screen.width() / 5
        }
        return homeIconSelected ||
            selectedTab(root, listOf("Home", "Accueil", "Video", "Vidéo", "Vidéos"))
    }

    /** Jeu LinkedIn ouvert (Queens, Tango, Zip…) : page web avec ses boutons de jeu. */
    private fun linkedInGame(root: AccessibilityNodeInfo): Boolean {
        val web = findByClass(root, "android.webkit.WebView") ?: return false
        if (!web.isVisibleToUser) return false
        val text = subtreeText(web, 2000)
        return text.contains("linkedin", ignoreCase = true) &&
            listOf("Settings", "Tutorial", "Hint", "Reset", "Paramètres", "Tutoriel", "Indice", "Réinitialiser")
                .any { text.contains(it, ignoreCase = true) }
    }

    /** Premier élément de la classe [className] dans l'arbre de l'écran. */
    fun findByClass(root: AccessibilityNodeInfo, className: String, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 40) return null
        if (root.className?.toString() == className) return root
        for (i in 0 until root.childCount) {
            val found = root.getChild(i)?.let { findByClass(it, className, depth + 1) }
            if (found != null) return found
        }
        return null
    }

    /** Tous les textes et descriptions sous [node], limités à [maxNodes] éléments. */
    fun subtreeText(node: AccessibilityNodeInfo, maxNodes: Int): String {
        val out = StringBuilder()
        var count = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || count >= maxNodes || depth > 40) return
            count++
            n.text?.let { out.append(it).append(' ') }
            n.contentDescription?.let { out.append(it).append(' ') }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(node, 0)
        return out.toString()
    }

    // --- Réglages (activé / désactivé) ---

    private const val PREFS = "advanced_blocks"

    fun isEnabled(context: Context, block: SectionBlock) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(block.id, false)

    fun setEnabled(context: Context, block: SectionBlock, on: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(block.id, on).apply()

    fun enabledFor(context: Context, packageName: String): List<SectionBlock> =
        all.filter {
            (it.packageName == packageName || packageName in it.extraPackages) && isEnabled(context, it)
        }

    // --- Outils de repérage à l'écran ---

    /** Un onglet dont le texte ou la description est l'un des [names] est-il sélectionné ? */
    fun selectedTab(root: AccessibilityNodeInfo, names: List<String>): Boolean =
        names.any { name ->
            root.findAccessibilityNodeInfosByText(name).any { node ->
                node.matches(name) && (node.isSelected || node.parent?.isSelected == true)
            }
        }

    /**
     * Accueil, Explorer ou lecteur de Reels d'Instagram affiché ?
     * Repères repris de Curbox (open source, GPL v3) : Instagram marque parfois comme
     * sélectionné seulement l'icône de l'onglet, pas l'onglet lui-même (c'est le cas à l'ouverture).
     */
    fun instagramFeedShown(root: AccessibilityNodeInfo): Boolean {
        val ig = "com.instagram.android:id/"
        // Bandeau des stories en haut du fil d'accueil.
        if (visibleById(root, ig + "reels_tray_container") != null) return true
        // Grille d'Explorer.
        if (visibleById(root, ig + "grid_card_layout_container") != null) return true
        // Lecteur de Reels, sauf un reel ouvert depuis un message (barre de réponse présente).
        if (visibleById(root, ig + "clips_viewer_view_pager") != null &&
            visibleById(root, ig + "reply_bar_container_scroll_view") == null
        ) return true
        // Onglet Accueil (ou son icône) sélectionné.
        for (tab in root.findAccessibilityNodeInfosByViewId(ig + "feed_tab")) {
            if (!tab.isVisibleToUser) continue
            if (tab.isSelected) return true
            if (tab.findAccessibilityNodeInfosByViewId(ig + "tab_icon").any { it.isSelected }) return true
        }
        return false
    }

    /** Rectangle de l'écran (celui de la fenêtre affichée). */
    fun screenBounds(root: AccessibilityNodeInfo): Rect = Rect().also { root.getBoundsInScreen(it) }

    /** Rectangle de l'élément portant l'identifiant [id], s'il est réellement visible à l'écran. */
    fun visibleById(root: AccessibilityNodeInfo, id: String): Rect? {
        val screen = screenBounds(root)
        for (node in root.findAccessibilityNodeInfosByViewId(id)) {
            if (!node.isVisibleToUser) continue
            val r = Rect().also { node.getBoundsInScreen(it) }
            if (r.right > screen.left && r.left < screen.right && r.bottom > screen.top && r.top < screen.bottom) {
                return r
            }
        }
        return null
    }

    private val appStringCache = mutableMapOf<String, String?>()

    /**
     * Lit un texte dans les ressources d'une autre appli (ex. le titre « Stories » de Snapchat),
     * dans la langue du téléphone. Renvoie null si introuvable.
     */
    fun appString(context: Context, packageName: String, name: String): String? =
        appStringCache.getOrPut("$packageName/$name") {
            try {
                val res = context.packageManager.getResourcesForApplication(packageName)
                val id = res.getIdentifier(name, "string", packageName)
                if (id == 0) null else res.getString(id)
            } catch (e: Exception) {
                null
            }
        }

    /** Un élément portant exactement l'un des [names] (texte ou description) est-il affiché ? */
    fun hasExact(root: AccessibilityNodeInfo, names: List<String>): Boolean =
        names.any { name ->
            root.findAccessibilityNodeInfosByText(name).any { it.matches(name) && it.isVisibleToUser }
        }

    /** Un élément portant l'un des identifiants internes [ids] est-il sélectionné ? */
    fun selectedById(root: AccessibilityNodeInfo, ids: List<String>): Boolean =
        ids.any { id ->
            root.findAccessibilityNodeInfosByViewId(id).any { node ->
                node.isSelected || (0 until node.childCount).any { node.getChild(it)?.isSelected == true }
            }
        }

    /** Clique sur l'élément portant l'un des identifiants internes [ids]. */
    fun clickOnId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                var target: AccessibilityNodeInfo? = node
                while (target != null && !target.isClickable) target = target.parent
                if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
            }
        }
        return false
    }

    /** Clique sur l'élément portant l'un des [names] (ou sur son parent cliquable). */
    fun clickOn(root: AccessibilityNodeInfo, names: List<String>): Boolean {
        for (name in names) {
            for (node in root.findAccessibilityNodeInfosByText(name)) {
                if (!node.matches(name)) continue
                var target: AccessibilityNodeInfo? = node
                while (target != null && !target.isClickable) target = target.parent
                if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
            }
        }
        return false
    }

    /** Le texte ou la description correspond exactement (sans tenir compte de la casse). */
    private fun AccessibilityNodeInfo.matches(name: String): Boolean =
        text?.toString()?.trim().equals(name, ignoreCase = true) ||
            contentDescription?.toString()?.trim().equals(name, ignoreCase = true)
}
