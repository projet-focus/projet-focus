package org.projetfocus.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Une règle = une appli + une durée maximale par jour + un niveau de restriction.
 *
 * @param packageName identifiant technique de l'appli (ex. « com.whatsapp »)
 * @param label nom affiché (ex. « WhatsApp »)
 * @param minutesPerDay temps autorisé par jour, en minutes (0 = bloquée toute la journée)
 * @param level niveau de restriction (voir [Levels])
 */
data class Rule(
    val packageName: String,
    val label: String,
    val minutesPerDay: Int,
    val level: Int = Levels.BLOCK,
) {
    /**
     * Cette règle est-elle plus souple que [other] ?
     * (plus de minutes ou niveau plus bas)
     * Assouplir une règle doit coûter un effort ; la durcir est immédiat.
     */
    fun isLooserThan(other: Rule): Boolean =
        minutesPerDay > other.minutesPerDay || level < other.level
}

/** Les niveaux de restriction, tels que définis dans le cahier des charges. */
object Levels {
    /** Niveau 1 : rien n'est bloqué, on voit simplement le temps passé. */
    const val FREE = 1

    /** Niveau 2 : un panneau de blocage s'affiche quand le temps du jour est écoulé. */
    const val BLOCK = 2

    /** Niveau 3 : en plus, un temps d'attente à chaque ouverture de l'appli. */
    const val FRICTION = 3

    /** Niveaux qu'on peut choisir aujourd'hui. */
    val available = listOf(FREE, BLOCK, FRICTION)

    /** Niveaux prévus mais pas encore construits (affichés grisés). */
    val upcoming = listOf(4, 5)

    fun name(level: Int): String = when (level) {
        FREE -> "Niveau 1 · Libre"
        BLOCK -> "Niveau 2 · Blocage"
        FRICTION -> "Niveau 3 · Friction"
        4 -> "Niveau 4 · Verrou temporaire"
        5 -> "Niveau 5 · Verrou définitif"
        else -> "Niveau $level"
    }

    fun description(level: Int): String = when (level) {
        FREE -> "Rien n'est bloqué : tu vois simplement ton temps passé."
        BLOCK -> "Panneau de blocage quand le temps du jour est écoulé."
        FRICTION -> "En plus, un temps d'attente à chaque ouverture de l'appli."
        4 -> "Règle impossible à modifier jusqu'à une date choisie. (bientôt)"
        5 -> "Règle impossible à modifier, sans date de fin. (bientôt)"
        else -> ""
    }

    /** Secondes d'attente avant de pouvoir ouvrir une appli au niveau 3. */
    const val OPEN_DELAY_SECONDS = 10

    /** Secondes d'attente pour assouplir ou supprimer une règle, selon son niveau. */
    fun loosenDelaySeconds(level: Int): Int = when {
        level >= FRICTION -> 30
        level == BLOCK -> 10
        else -> 0
    }
}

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
                level = o.optInt("level", Levels.BLOCK),   // règles créées avant la v0.3.0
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
                    .put("level", r.level)
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
