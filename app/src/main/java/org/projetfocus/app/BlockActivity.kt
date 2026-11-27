package org.projetfocus.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Panneau affiché quand le temps du jour est écoulé (niveau 2 : blocage). */
class BlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render(intent)
    }

    private fun render(intent: Intent) {
        val label = intent.getStringExtra(EXTRA_LABEL) ?: "cette appli"
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)
        val pad = dp(32)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }

        layout.addView(TextView(this).apply {
            text = "⏳"
            textSize = 56f
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "Temps écoulé"
            textSize = 28f
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(8))
        })
        layout.addView(TextView(this).apply {
            text = "Tu as utilisé tes $minutes min de $label pour aujourd'hui.\nOn se retrouve demain."
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(32))
        })
        layout.addView(Button(this).apply {
            text = "Retour à l'accueil"
            setOnClickListener { goHome() }
        })

        setContentView(layout)
    }

    @Deprecated("Remplacé par OnBackInvokedCallback, mais toujours appelé ici.")
    override fun onBackPressed() {
        goHome()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_LABEL = "label"
        const val EXTRA_MINUTES = "minutes"
    }
}
