package org.projetfocus.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast

/** Liste des applis installées : on en choisit une, puis sa limite en minutes. */
class AppPickerActivity : Activity() {

    private data class AppEntry(val packageName: String, val label: String) {
        override fun toString() = label
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcherIntent, 0)
            .map { AppEntry(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        val list = ListView(this)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, apps)
        list.setOnItemClickListener { _, _, position, _ -> askMinutes(apps[position]) }
        setContentView(list)
    }

    private fun askMinutes(app: AppEntry) {
        val existing = RuleStore.find(this, app.packageName)
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Minutes par jour (0 = bloquée)"
            existing?.let { setText(it.minutesPerDay.toString()) }
        }

        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setMessage("Combien de minutes par jour autoriser ?")
            .setView(input)
            .setPositiveButton("Enregistrer") { _, _ ->
                val minutes = input.text.toString().toIntOrNull()
                if (minutes == null || minutes < 0) {
                    Toast.makeText(this, "Entre un nombre de minutes.", Toast.LENGTH_SHORT).show()
                } else {
                    RuleStore.save(this, Rule(app.packageName, app.label, minutes))
                    finish()
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }
}
