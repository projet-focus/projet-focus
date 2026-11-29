package org.projetfocus.app

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo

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
    val detect: (AccessibilityNodeInfo) -> Boolean,
    /** Textes (ou descriptions) de l'élément sur lequel cliquer pour sortir de la section. */
    val escapeTo: List<String> = emptyList(),
    /** Identifiants internes de l'élément sur lequel cliquer (essayés en premier). */
    val escapeIds: List<String> = emptyList(),
)

object AdvancedBlocks {

    val all = listOf(
        SectionBlock(
            id = "whatsapp_updates",
            packageName = "com.whatsapp",
            title = "WhatsApp sans l'onglet Actus",
            description = "Statuts, chaînes et canaux de diffusion inaccessibles. " +
                "Discussions, communautés et appels restent utilisables.",
            detect = { root -> selectedTab(root, listOf("Actus", "Updates")) },
            escapeTo = listOf("Discussions", "Chats"),
        ),
        SectionBlock(
            id = "instagram_messages_only",
            packageName = "com.instagram.android",
            title = "Instagram : messagerie seulement",
            description = "Accueil, Explorer et Reels renvoient vers la messagerie. " +
                "Messages, profils (s'abonner, se désabonner) et reels reçus en message " +
                "restent accessibles.",
            detect = { root ->
                selectedTab(root, listOf(
                    "Home", "Accueil",
                    "Search and explore", "Rechercher et explorer", "Search", "Rechercher",
                    "Reels",
                ))
            },
            escapeIds = listOf("com.instagram.android:id/direct_tab"),
            escapeTo = listOf("Messages", "Message", "Direct"),
        ),
        SectionBlock(
            id = "tiktok_inbox_only",
            packageName = "com.zhiliaoapp.musically",
            title = "TikTok : messagerie seulement",
            description = "Le fil (Pour toi, Abonnements, Amis) renvoie vers la boîte de " +
                "réception. Messages et profil restent accessibles.",
            // Repérage repris du script Curbox de Corentin : fil = « Home » ou « Friends »
            // sélectionné, ou « For You » affiché, avec la barre du bas visible.
            detect = { root ->
                val navVisible = hasExact(root, listOf("Inbox", "Boîte de réception"))
                navVisible && (
                    selectedTab(root, listOf("Home", "Accueil", "Friends", "Amis")) ||
                        hasExact(root, listOf("For You", "Pour toi"))
                    )
            },
            escapeTo = listOf("Inbox", "Boîte de réception"),
        ),
        SectionBlock(
            id = "snapchat_chat_camera_only",
            packageName = "com.snapchat.android",
            title = "Snapchat : caméra et chat seulement",
            description = "Spotlight et Stories renvoient vers le chat. " +
                "Caméra, messages et appels restent accessibles.",
            detect = { root ->
                selectedTab(root, listOf("Spotlight", "Stories")) ||
                    selectedById(root, listOf(
                        "com.snapchat.android:id/ngs_spotlight_icon_container",
                        "com.snapchat.android:id/ngs_community_icon_container",
                    ))
            },
            escapeIds = listOf("com.snapchat.android:id/ngs_chat_icon_container"),
            escapeTo = listOf("Chat"),
        ),
    )

    // --- Réglages (activé / désactivé) ---

    private const val PREFS = "advanced_blocks"

    fun isEnabled(context: Context, block: SectionBlock) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(block.id, false)

    fun setEnabled(context: Context, block: SectionBlock, on: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(block.id, on).apply()

    fun enabledFor(context: Context, packageName: String): List<SectionBlock> =
        all.filter { it.packageName == packageName && isEnabled(context, it) }

    // --- Outils de repérage à l'écran ---

    /** Un onglet dont le texte ou la description est l'un des [names] est-il sélectionné ? */
    fun selectedTab(root: AccessibilityNodeInfo, names: List<String>): Boolean =
        names.any { name ->
            root.findAccessibilityNodeInfosByText(name).any { node ->
                node.matches(name) && (node.isSelected || node.parent?.isSelected == true)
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
