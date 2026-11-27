package org.projetfocus.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import java.util.concurrent.ConcurrentHashMap

/** Réglages des filtres (enregistrés sur le téléphone). */
object Filters {

    private const val PREFS = "filters"
    private const val KEY_GAME_APPS = "block_game_apps"
    private const val KEY_WEB = "web_filter"

    fun blockGameApps(context: Context) = prefs(context).getBoolean(KEY_GAME_APPS, false)
    fun setBlockGameApps(context: Context, on: Boolean) =
        prefs(context).edit().putBoolean(KEY_GAME_APPS, on).apply()

    fun webFilter(context: Context) = prefs(context).getBoolean(KEY_WEB, false)
    fun setWebFilter(context: Context, on: Boolean) =
        prefs(context).edit().putBoolean(KEY_WEB, on).apply()

    private const val KEY_NEXTDNS = "nextdns_profile"

    /**
     * Identifiant du profil NextDNS à utiliser comme serveur de filtrage (ex. « abc123 »),
     * ou null pour utiliser Cloudflare for Families.
     */
    fun nextDnsProfile(context: Context): String? =
        prefs(context).getString(KEY_NEXTDNS, null)?.takeIf { it.isNotBlank() }

    fun setNextDnsProfile(context: Context, id: String?) =
        prefs(context).edit().putString(KEY_NEXTDNS, id?.trim()?.lowercase()).apply()

    /** Un identifiant NextDNS valide : 6 caractères, lettres minuscules et chiffres. */
    fun isValidNextDnsId(id: String) = Regex("^[a-z0-9]{6}$").matches(id.trim().lowercase())

    // --- Listes personnelles (comme les listes noire et blanche de NextDNS) ---

    private const val KEY_DENY = "deny_list"
    private const val KEY_ALLOW = "allow_list"

    @Volatile private var denyCache: Set<String>? = null
    @Volatile private var allowCache: Set<String>? = null

    fun denyList(context: Context): Set<String> =
        denyCache ?: readList(context, KEY_DENY).also { denyCache = it }

    fun allowList(context: Context): Set<String> =
        allowCache ?: readList(context, KEY_ALLOW).also { allowCache = it }

    fun setLists(context: Context, deny: Set<String>, allow: Set<String>) {
        prefs(context).edit()
            .putString(KEY_DENY, deny.sorted().joinToString("\n"))
            .putString(KEY_ALLOW, allow.sorted().joinToString("\n"))
            .apply()
        denyCache = deny
        allowCache = allow
    }

    private fun readList(context: Context, key: String): Set<String> =
        prefs(context).getString(key, "")!!.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /**
     * Transforme un texte collé (un domaine par ligne, ou séparés par des espaces / virgules)
     * en liste de domaines propres. Accepte aussi des adresses complètes
     * (« https://www.site.com/page » → « www.site.com »).
     */
    fun parseDomains(text: String): Set<String> =
        text.split(Regex("[\\s,;]+"))
            .map { raw ->
                raw.trim().lowercase()
                    .substringAfter("://")
                    .substringBefore('/')
                    .substringBefore('?')
                    .removePrefix("*.")
                    .trimEnd('.')
            }
            .filter { it.contains('.') && Regex("^[a-z0-9.-]+$").matches(it) }
            .toSet()

    /** Le domaine (ou l'un de ses domaines parents) est-il dans la liste ? */
    fun matches(domain: String, list: Set<String>): Boolean {
        if (list.isEmpty()) return false
        var d = domain.lowercase().trimEnd('.')
        while (true) {
            if (d in list) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }

    /** Secondes d'attente pour désactiver un filtre. */
    const val DISABLE_DELAY_SECONDS = 30

    private val gameCache = ConcurrentHashMap<String, Boolean>()

    /** L'appli est-elle classée comme jeu par Android (ou par son développeur) ? */
    fun isGame(context: Context, packageName: String): Boolean =
        gameCache.getOrPut(packageName) {
            try {
                val info = context.packageManager.getApplicationInfo(packageName, 0)
                @Suppress("DEPRECATION")
                info.category == ApplicationInfo.CATEGORY_GAME ||
                    (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/**
 * Sites bloqués par le filtre web, en plus du filtrage adulte de Cloudflare for Families.
 * Un domaine bloque aussi tous ses sous-domaines (ex. « roblox.com » bloque « www.roblox.com »).
 * Liste volontairement courte et facile à compléter par la communauté.
 */
object BlockedSites {

    val games = setOf(
        // Plateformes et boutiques de jeux
        "steampowered.com", "steamcommunity.com", "epicgames.com", "fortnite.com",
        "gog.com", "itch.io", "battle.net", "blizzard.com", "ea.com", "ubisoft.com",
        "rockstargames.com", "riotgames.com", "leagueoflegends.com", "playvalorant.com",
        "minecraft.net", "roblox.com", "rbxcdn.com", "supercell.com", "king.com",
        "garena.com", "xbox.com", "playstation.com", "nintendo.com",
        // Jeux en ligne dans le navigateur
        "poki.com", "crazygames.com", "miniclip.com", "y8.com", "friv.com",
        "kongregate.com", "armorgames.com", "addictinggames.com", "coolmathgames.com",
        "agame.com", "jeux.fr", "jeu.fr", "jeuxvideo.com", "gameflare.com",
        // Streaming de jeux
        "twitch.tv",
    )

    fun isBlocked(domain: String): Boolean {
        var d = domain.lowercase().trimEnd('.')
        while (true) {
            if (d in games) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }
}
