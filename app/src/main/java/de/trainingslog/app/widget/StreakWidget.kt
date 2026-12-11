package de.trainingslog.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import de.trainingslog.app.MainActivity
import de.trainingslog.app.R
import de.trainingslog.app.data.StreakSource
import de.trainingslog.app.domain.StreakInfo
import de.trainingslog.app.domain.Streaks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Home-screen widget: days with the streak, or days since it was lost. */
class StreakWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            try { render(context, manager, ids) } finally { pending.finish() }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, StreakWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val (info, names) = StreakSource.load(context)
            manager.updateAppWidget(ids, views(context, info, names))
        }

        data class Content(val count: String, val label: String, val sub: String, val active: Boolean)

        fun content(info: StreakInfo, names: Map<Long, String>): Content {
            val week = when {
                info.required.isEmpty() -> ""
                info.thisWeekComplete -> "Diese Woche geschafft"
                else -> "Noch offen: " + Streaks.join(info.missing.mapNotNull { names[it] })
            }
            return when {
                info.alive -> Content(
                    info.daysActive.toString(), if (info.daysActive == 1) "Tag Serie" else "Tage Serie",
                    Streaks.weeks(info.weeks) + " · " + week, true,
                )
                info.lost -> Content(
                    info.lostDays.toString(), if (info.lostDays == 1) "Tag ohne Serie" else "Tage ohne Serie",
                    "Letzte Serie: " + Streaks.weeks(info.lastStreakWeeks), false,
                )
                else -> Content("0", "Tage Serie", "Beide Trainings in einer Woche starten die Serie", false)
            }
        }

        fun views(context: Context, info: StreakInfo, names: Map<Long, String>): RemoteViews {
            val c = content(info, names)
            return RemoteViews(context.packageName, R.layout.widget_streak).apply {
                setImageViewResource(R.id.flame, if (c.active) R.drawable.ic_flame else R.drawable.ic_flame_off)
                setTextViewText(R.id.count, c.count)
                setTextViewText(R.id.label, c.label)
                setTextViewText(R.id.sub, c.sub)
                setContentDescription(R.id.root, "Trainingslog: ${c.count} ${c.label}. ${c.sub}")
                setOnClickPendingIntent(
                    R.id.root,
                    PendingIntent.getActivity(
                        context, 1,
                        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        }
    }
}
