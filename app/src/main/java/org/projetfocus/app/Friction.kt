package org.projetfocus.app

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.os.Handler
import android.os.Looper

/**
 * Boîte de dialogue avec compte à rebours :
 * le bouton de confirmation ne devient actif qu'après quelques secondes.
 * Sert à rendre coûteux tout assouplissement d'une règle.
 */
object Friction {

    fun confirm(
        activity: Activity,
        title: String,
        message: String,
        seconds: Int,
        confirmLabel: String,
        onConfirm: () -> Unit,
    ) {
        val handler = Handler(Looper.getMainLooper())

        val dialog = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(confirmLabel) { _, _ -> onConfirm() }
            .setNegativeButton("Garder ma règle", null)
            .create()

        dialog.setOnShowListener {
            val button = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            var remaining = seconds
            button.isEnabled = false

            val tick = object : Runnable {
                override fun run() {
                    if (remaining > 0) {
                        button.text = "$confirmLabel ($remaining)"
                        remaining--
                        handler.postDelayed(this, 1_000)
                    } else {
                        button.text = confirmLabel
                        button.isEnabled = true
                    }
                }
            }
            tick.run()
            dialog.setOnDismissListener { handler.removeCallbacksAndMessages(null) }
        }

        dialog.show()
    }
}
