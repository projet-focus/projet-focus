package org.projetfocus.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

/**
 * Calcule le temps passé aujourd'hui dans une appli, à partir des
 * statistiques d'utilisation d'Android (remises à zéro chaque jour à minuit).
 */
object UsageTracker {

    /** L'utilisateur a-t-il autorisé l'accès aux statistiques d'utilisation ? */
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Temps passé aujourd'hui (depuis minuit) dans l'appli, en millisecondes. */
    @Suppress("DEPRECATION")
    fun usedTodayMs(context: Context, packageName: String): Long {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val dayStart = startOfToday()

        val events = manager.queryEvents(dayStart, now)
        val event = UsageEvents.Event()

        var total = 0L
        var openedAt: Long? = null
        var sawAnyEvent = false

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName != packageName) continue

            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (openedAt == null) openedAt = event.timeStamp
                    sawAnyEvent = true
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    // L'appli était déjà ouverte avant minuit : on compte depuis minuit.
                    val start = openedAt ?: if (!sawAnyEvent) dayStart else null
                    if (start != null) total += event.timeStamp - start
                    openedAt = null
                    sawAnyEvent = true
                }
            }
        }

        // L'appli est encore à l'écran en ce moment.
        openedAt?.let { total += now - it }

        return total
    }

    private fun startOfToday(): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
