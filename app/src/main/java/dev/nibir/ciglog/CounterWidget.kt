package dev.nibir.ciglog

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

internal const val PIN_INSTRUCTIONS = "Touch and hold an empty space on your home screen, open Widgets and choose CigLog."

internal fun requestWidget(context: Context, widget: Class<out CounterWidget>): Boolean = runCatching {
    val manager = AppWidgetManager.getInstance(context)
    manager.isRequestPinAppWidgetSupported &&
        manager.requestPinAppWidget(ComponentName(context, widget), null, null)
}.getOrDefault(false)

class WideWidget : CounterWidget()

open class CounterWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        when (intent.action) {
            LOG, REFRESH, Intent.ACTION_MY_PACKAGE_REPLACED,
            AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED, AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending = goAsync()
                val app = context.applicationContext as CigLog
                app.tasks.launch {
                    try {
                        if (intent.action == LOG) {
                            app.journal.add(now, live = true)
                            app.feedback.light()
                        } else {
                            app.journal.refresh()
                        }
                    } catch (error: Exception) {
                        android.util.Log.e("CigLog", "Widget action failed", error)
                        if (intent.action == LOG) withContext(Dispatchers.Main) {
                            Toast.makeText(app, "Couldn’t save. Open CigLog to retry.", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        if (listOf(CounterWidget::class.java, WideWidget::class.java).all {
                manager.getAppWidgetIds(ComponentName(context, it)).isEmpty()
            }) context.getSystemService(AlarmManager::class.java).cancel(operation(context, REFRESH))
    }

    companion object {
        private const val LOG = "dev.nibir.ciglog.LOG"
        private const val REFRESH = "dev.nibir.ciglog.REFRESH"

        private fun operation(context: Context, action: String) = PendingIntent.getBroadcast(
            context, 0, Intent(context, CounterWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE
        )

        fun update(app: CigLog, animate: Boolean = false) {
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, CounterWidget::class.java))
            val wideIds = manager.getAppWidgetIds(ComponentName(app, WideWidget::class.java))
            if (ids.isEmpty() && wideIds.isEmpty()) return

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val events = app.journal.entries.value.orEmpty().filter { it.millis in start until end }
            val count = events.size
            fun publish(targets: IntArray, wide: Boolean) {
                if (targets.isEmpty()) return
                val views = RemoteViews(app.packageName, if (wide) R.layout.widget_wide else R.layout.widget)
                // The launcher runs three finite transitions, without an app timer
                // or a stream of bitmap updates while the screen is asleep.
                val smoke = Smoke(dark = true).widget(wide, 1.9f + (count % 7) * .49f)
                val child = count % 2
                val motion = android.animation.ValueAnimator.areAnimatorsEnabled()
                if (!animate || child == 0 || !motion) {
                    views.setImageViewBitmap(R.id.smoke, smoke)
                    views.setTextViewText(R.id.count, count.toString())
                }
                if (!animate || child == 1 || !motion) {
                    views.setImageViewBitmap(R.id.smoke_second, smoke)
                    views.setTextViewText(R.id.count_second, count.toString())
                }
                if (motion) {
                    views.setDisplayedChild(R.id.count_transition, child)
                    views.setDisplayedChild(R.id.stick_transition, child)
                    views.setDisplayedChild(R.id.smoke_transition, child)
                }
                if (wide) {
                    val time = events.firstOrNull()?.let {
                        android.text.format.DateFormat.getTimeFormat(app).format(java.util.Date(it.millis))
                    }
                    views.setTextViewText(R.id.latest, time?.let { "Last at $it" } ?: "No entries yet")
                }
                views.setOnClickPendingIntent(android.R.id.background, operation(app, LOG))
                views.setOnClickPendingIntent(R.id.open, PendingIntent.getActivity(
                    app, 0, Intent(app, MainActivity::class.java).setAction(OPEN_TODAY), PendingIntent.FLAG_IMMUTABLE
                ))
                manager.updateAppWidget(targets, views)
            }
            publish(ids, false)
            publish(wideIds, true)
            // No exact-alarm permission. The launcher also requests periodic updates.
            app.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC, end, operation(app, REFRESH))
        }
    }
}
