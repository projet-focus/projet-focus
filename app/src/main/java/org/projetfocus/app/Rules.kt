package org.projetfocus.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Une règle = une appli + une durée maximale par jour.
 *
 * @param packageName identifiant technique de l'appli (ex. « com.whatsapp »)
 * @param label nom affiché (ex. « WhatsApp »)
 * @param minutesPerDay temps autorisé par jour, en minutes
 */
data class Rule(
    val packageName: String,
    val label: String,
    val minutesPerDay: Int,
)

/** Enregistre les règles sur le téléphone (rien n'est envoyé ailleurs). */
object RuleStore {

    private const val PREFS = "rules"
    private const val KEY = "rules_json"

    fun all(context: Context): List<Rule> {
        val json = prefs(context).getString(KEY, "[]") ?: "[]"
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Rule(
                packageName = o.getString("package"),
                label = o.getString("label"),
                minutesPerDay = o.getInt("minutes"),
            )
        }
    }

    fun find(context: Context, packageName: String): Rule? =
        all(context).firstOrNull { it.packageName == packageName }

    /** Ajoute la règle, ou remplace celle qui existait déjà pour cette appli. */
    fun save(context: Context, rule: Rule) {
        val rules = all(context).filter { it.packageName != rule.packageName } + rule
        write(context, rules)
    }

    fun delete(context: Context, packageName: String) {
        write(context, all(context).filter { it.packageName != packageName })
    }

    private fun write(context: Context, rules: List<Rule>) {
        val array = JSONArray()
        rules.sortedBy { it.label.lowercase() }.forEach { r ->
            array.put(
                JSONObject()
                    .put("package", r.packageName)
                    .put("label", r.label)
                    .put("minutes", r.minutesPerDay)
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
