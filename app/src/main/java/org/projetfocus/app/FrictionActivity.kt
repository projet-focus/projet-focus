package org.projetfocus.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Niveau 3 : écran d'attente affiché à chaque ouverture d'une appli limitée.
 * Le bouton « Continuer » ne s'active qu'après quelques secondes,
 * le bouton pour renoncer est toujours disponible.
 */
class FrictionActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handler.removeCallbacksAndMessages(null)
        render(intent)
    }

    private fun render(intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: run { finish(); return }
        val rule = RuleStore.find(this, pkg) ?: run { finish(); return }
        val usedMin = UsageTracker.usedTodayMs(this, pkg) / 60_000
        val leftMin = (rule.minutesPerDay - usedMin).coerceAtLeast(0)
        val pad = dp(32)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }

        layout.addView(TextView(this).apply {
            text = "🫁"
            textSize = 56f
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "Tu ouvres ${rule.label}"
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(8))
        })
        layout.addView(TextView(this).apply {
            text = "Il te reste $leftMin min aujourd'hui sur ${rule.minutesPerDay}.\n" +
                "Respire. Tu l'ouvres pour une raison précise ?"
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(32))
        })

        layout.addView(Button(this).apply {
            text = "Non, je reviens à l'accueil"
            setOnClickListener { goHome() }
        })

        val continueButton = Button(this).apply {
            isEnabled = false
            setOnClickListener {
                FocusAccessibilityService.approvedPackage = pkg
                packageManager.getLaunchIntentForPackage(pkg)?.let {
                    startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                finish()
            }
        }
        layout.addView(continueButton)
        setContentView(layout)

        var remaining = Levels.OPEN_DELAY_SECONDS
        val tick = object : Runnable {
            override fun run() {
                if (remaining > 0) {
                    continueButton.text = "Oui, ouvrir ${rule.label} ($remaining)"
                    remaining--
                    handler.postDelayed(this, 1_000)
                } else {
                    continueButton.text = "Oui, ouvrir ${rule.label}"
                    continueButton.isEnabled = true
                }
            }
        }
        tick.run()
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

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_PACKAGE = "package"
    }
}
