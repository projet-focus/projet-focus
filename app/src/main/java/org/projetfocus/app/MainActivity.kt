package org.projetfocus.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/**
 * Écran principal de l'appli.
 *
 * Pour l'instant il affiche seulement un message de bienvenue :
 * c'est le « squelette » qui sert à vérifier que toute la chaîne
 * (code → fabrication sur GitHub → installation sur le téléphone) fonctionne.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val message = TextView(this).apply {
            text = getString(R.string.welcome)
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        setContentView(message)
    }
}
