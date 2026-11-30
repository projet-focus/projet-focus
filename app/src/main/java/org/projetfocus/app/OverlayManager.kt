package org.projetfocus.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Caches posés par-dessus les autres applis.
 *
 * Un service d'accessibilité a le droit d'afficher ses propres fenêtres « superposées »
 * (TYPE_ACCESSIBILITY_OVERLAY), sans autorisation supplémentaire. C'est ce que fait Curbox.
 * Un cache peut afficher un texte (ex. la légende d'une photo masquée) : on garde le texte,
 * on retire le visuel.
 */
class OverlayManager(private val service: AccessibilityService) {

    /** Un cache : rectangle à l'écran, texte facultatif, et position du haut du texte. */
    data class Item(val rect: Rect, val text: String? = null, val textTop: Int = rect.top)

    private class Shown(val root: FrameLayout, val label: TextView, val params: WindowManager.LayoutParams)

    private val windowManager = service.getSystemService(AccessibilityService.WINDOW_SERVICE) as WindowManager
    private val views = mutableMapOf<String, Shown>()
    private val density = service.resources.displayMetrics.density

    /** Affiche exactement les caches demandés et retire les autres. */
    fun showOnly(items: Map<String, Item>, blockTouch: Boolean) {
        (views.keys - items.keys).toList().forEach { remove(it) }
        for ((key, item) in items) {
            val r = item.rect
            if (r.width() <= 0 || r.height() <= 0) continue
            val shown = views[key] ?: create(r, blockTouch)?.also { views[key] = it } ?: continue
            val p = shown.params
            if (p.x != r.left || p.y != r.top || p.width != r.width() || p.height != r.height()) {
                p.x = r.left; p.y = r.top; p.width = r.width(); p.height = r.height()
                runCatching { windowManager.updateViewLayout(shown.root, p) }
            }
            shown.label.text = item.text.orEmpty()
            // Le texte part du haut du message (parfois au-dessus de l'écran) : il défile avec lui.
            shown.label.translationY = (item.textTop - r.top).toFloat()
        }
    }

    /** Ancienne forme : même libellé partout, centré. */
    fun showOnly(rects: Map<String, Rect>, blockTouch: Boolean, label: String) {
        showOnly(rects.mapValues { Item(it.value, label.ifEmpty { null }) }, blockTouch)
        views.values.forEach {
            it.label.gravity = Gravity.CENTER
            it.label.translationY = 0f
            (it.label.layoutParams as FrameLayout.LayoutParams).height = FrameLayout.LayoutParams.MATCH_PARENT
        }
    }

    fun clear() = views.keys.toList().forEach { remove(it) }

    private fun create(r: Rect, blockTouch: Boolean): Shown? {
        val label = TextView(service).apply {
            setTextColor(Color.rgb(225, 225, 225))
            textSize = 16f
            setLineSpacing(0f, 1.15f)
            val pad = (16 * density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val root = FrameLayout(service).apply {
            setBackgroundColor(Color.BLACK)
            clipChildren = true
            addView(label, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            ))
        }
        val params = WindowManager.LayoutParams(
            r.width(), r.height(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (blockTouch) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = r.left
            y = r.top
        }
        return runCatching { windowManager.addView(root, params) }.map { Shown(root, label, params) }.getOrNull()
    }

    private fun remove(key: String) {
        views.remove(key)?.let { runCatching { windowManager.removeView(it.root) } }
    }
}
