package org.projetfocus.app

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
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

    fun save(context: Context, root: AccessibilityNodeInfo) {
        val out = StringBuilder()
        out.append("Projet Focus · capture du ")
            .append(DateFormat.getDateTimeInstance().format(Date()))
            .append("\nAppli : ").append(root.packageName).append("\n\n")
        var count = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || count >= MAX_NODES || depth > 40) return
            count++
            out.append("  ".repeat(depth)).append(describe(node)).append('\n')
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        if (count >= MAX_NODES) out.append("… (capture tronquée)\n")
        File(context.filesDir, FILE).writeText(out.toString())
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
