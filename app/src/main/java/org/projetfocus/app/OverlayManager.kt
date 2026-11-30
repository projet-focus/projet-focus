package org.projetfocus.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Caches noirs posés par-dessus les autres applis.
 *
 * Un service d'accessibilité a le droit d'afficher ses propres fenêtres « superposées »
 * (TYPE_ACCESSIBILITY_OVERLAY), sans autorisation supplémentaire. C'est ce que fait Curbox.
 * Chaque cache a une clé : on le crée, le déplace ou le retire selon ce qui est à l'écran.
 */
class OverlayManager(private val service: AccessibilityService) {

    private val windowManager = service.getSystemService(AccessibilityService.WINDOW_SERVICE) as WindowManager
    private val views = mutableMapOf<String, Pair<TextView, WindowManager.LayoutParams>>()

    /**
     * Affiche exactement les caches demandés (clé → rectangle à l'écran) et retire les autres.
     * @param blockTouch true = on ne peut pas toucher ce qui est dessous (ex. bouton télécharger)
     */
    fun showOnly(rects: Map<String, Rect>, blockTouch: Boolean, label: String) {
        (views.keys - rects.keys).toList().forEach { remove(it) }
        for ((key, r) in rects) {
            if (r.width() <= 0 || r.height() <= 0) continue
            val existing = views[key]
            if (existing == null) {
                val view = TextView(service).apply {
                    setBackgroundColor(Color.BLACK)
                    setTextColor(Color.GRAY)
                    textSize = 13f
                    gravity = Gravity.CENTER
                    text = label
                }
                val params = params(r, blockTouch)
                runCatching { windowManager.addView(view, params) }.onSuccess { views[key] = view to params }
            } else {
                val (view, params) = existing
                if (params.x != r.left || params.y != r.top || params.width != r.width() || params.height != r.height()) {
                    params.x = r.left; params.y = r.top; params.width = r.width(); params.height = r.height()
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
            }
        }
    }

    fun clear() = views.keys.toList().forEach { remove(it) }

    private fun remove(key: String) {
        views.remove(key)?.let { (view, _) -> runCatching { windowManager.removeView(view) } }
    }

    private fun params(r: Rect, blockTouch: Boolean) = WindowManager.LayoutParams(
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
}
