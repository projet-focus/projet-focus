package org.projetfocus.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import android.telecom.TelecomManager
import android.widget.ArrayAdapter
import android.widget.ListView

/** Liste des applis installées : on en choisit une, puis on règle sa limite. */
class AppPickerActivity : Activity() {

    private data class AppEntry(val packageName: String, val label: String) {
        override fun toString() = label
    }

    /**
     * Applis qui ne peuvent pas recevoir de règle : Projet Focus lui-même, et ce qui doit
     * toujours rester accessible (téléphone pour les urgences, SMS, Réglages).
     */
    private fun excludedPackages(): Set<String> {
        val dialer = (getSystemService(TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        val sms = Telephony.Sms.getDefaultSmsPackage(this)
        return setOfNotNull(packageName, dialer, sms, "com.android.settings")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcherIntent, 0)
            .map { AppEntry(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
            .filter { it.packageName !in excludedPackages() }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        val list = ListView(this)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, apps)
        list.setOnItemClickListener { _, _, position, _ ->
            val app = apps[position]
            RuleEditor.show(this, app.packageName, app.label) { finish() }
        }
        setContentView(list)
    }
}
