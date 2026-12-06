package org.projetfocus.app

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Outil de développement : enregistre la structure de l'écran affiché
 * (types d'éléments, identifiants, textes, onglets sélectionnés…).
 * Sert à repérer comment une appli construit ses écrans, pour pouvoir bloquer
 * une section précise (ex. l'onglet Actus de WhatsApp).
 * La capture reste sur le téléphone ; l'utilisateur choisit de la copier.
 */
object ScreenInspector {

    private const val FILE = "capture_ecran.txt"
    private const val MAX_NODES = 1500

    /**
     * Capture toutes les fenêtres affichées (certaines applis, comme Telegram, ouvrent leur
     * visionneuse dans une fenêtre séparée posée par-dessus).
     */
    fun saveAll(context: Context, windows: List<AccessibilityWindowInfo>, active: AccessibilityNodeInfo?) {
        val out = StringBuilder()
        out.append("Projet Focus · capture du ")
            .append(DateFormat.getDateTimeInstance().format(Date()))
            .append("\nFenêtre active : ").append(active?.packageName).append("\n")
        windows.forEachIndexed { i, w ->
            val r = Rect().also { w.getBoundsInScreen(it) }
            val root = runCatching { w.root }.getOrNull()
            out.append("\n===== Fenêtre ").append(i + 1)
                .append(" · type=").append(w.type)
                .append(" · couche=").append(w.layer)
                .append(if (w.isActive) " · ACTIVE" else "")
                .append(" · appli=").append(root?.packageName)
                .append(" · ").append("(${r.left},${r.top})-(${r.right},${r.bottom})")
                .append(" =====\n")
            if (root != null) out.append(dump(root))
        }
        File(context.filesDir, FILE).writeText(out.toString())
    }

    fun save(context: Context, root: AccessibilityNodeInfo) {
        val out = StringBuilder()
        out.append("Projet Focus · capture du ")
            .append(DateFormat.getDateTimeInstance().format(Date()))
            .append("\nAppli : ").append(root.packageName).append("\n\n")
        out.append(dump(root))
        File(context.filesDir, FILE).writeText(out.toString())
    }

    private fun dump(root: AccessibilityNodeInfo): String {
        val out = StringBuilder()
        var count = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || count >= MAX_NODES || depth > 40) return
            count++
            out.append("  ".repeat(depth)).append(runCatching { describe(node) }.getOrDefault("?")).append('\n')
            val children = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until children) walk(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
        }
        walk(root, 0)
        if (count >= MAX_NODES) out.append("… (capture tronquée)\n")
        return out.toString()
    }

    fun read(context: Context): String? =
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    private fun describe(n: AccessibilityNodeInfo): String {
        val parts = mutableListOf(n.className?.toString()?.substringAfterLast('.') ?: "?")
        n.viewIdResourceName?.let { parts += "id=$it" }
        n.text?.takeIf { it.isNotBlank() }?.let { parts += "text=\"${it.toString().take(60)}\"" }
        n.contentDescription?.takeIf { it.isNotBlank() }
            ?.let { parts += "desc=\"${it.toString().take(60)}\"" }
        val flags = buildString {
            if (n.isSelected) append("[sélectionné]")
            if (n.isClickable) append("[cliquable]")
            if (n.isChecked) append("[coché]")
            if (n.isScrollable) append("[défilant]")
        }
        if (flags.isNotEmpty()) parts += flags
        val r = Rect().also { n.getBoundsInScreen(it) }
        parts += "(${r.left},${r.top})-(${r.right},${r.bottom})"
        return parts.joinToString(" ")
    }
}
