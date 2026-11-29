package com.example.hisaab

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.room.InvalidationTracker
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.util.Money
import com.example.hisaab.util.Months
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the widget says. [percent] is null when there is no bar to draw. */
data class WidgetContent(val label: String, val amount: String, val caption: String, val percent: Int? = null, val over: Boolean = false)

/**
 * With app lock on, nothing about money is shown: the home screen can be seen by anyone holding the phone.
 */
fun widgetContent(setUp: Boolean, locked: Boolean, month: String, spent: Long, budget: Long?, showPaisa: Boolean): WidgetContent {
    if (!setUp) return WidgetContent("Hisaab", "Not set up", "Tap to set it up")
    if (locked) return WidgetContent("Hisaab", "Locked", "Open to see your spending")
    val label = "Spent in $month"
    val amount = Money.format(spent, showPaisa)
    if (budget == null || budget <= 0) return WidgetContent(label, amount, "No budget set")
    val over = spent > budget
    val caption =
        if (over) "${Money.format(spent - budget, showPaisa)} over your ${Money.format(budget, showPaisa)} budget"
        else "${Money.format(budget - spent, showPaisa)} left of ${Money.format(budget, showPaisa)}"
    return WidgetContent(label, amount, caption, (spent * 100 / budget).coerceIn(0, 100).toInt(), over)
}

/** Home-screen widget: this month's spending against the budget, and a button that opens the add menu. */
class QuickAddWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as HisaabApplication
        val pending = goAsync()
        app.applicationScope.launch {
            try {
                refresh(app)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        /** Keeps any widget current while the app's process is alive: after a payment, a budget change or a setting. */
        fun watch(app: HisaabApplication) {
            app.applicationScope.launch {
                var watching = false
                combine(app.settings.onboardingComplete, app.settings.appLockEnabled, app.settings.showPaisa, app.settings.look) { setUp, _, _, _ -> setUp }
                    .collect { setUp ->
                        if (setUp && !watching) {
                            watching = runCatching {
                                app.database.invalidationTracker.addObserver(object : InvalidationTracker.Observer("transactions", "budgets") {
                                    override fun onInvalidated(tables: Set<String>) {
                                        app.applicationScope.launch { refresh(app) }
                                    }
                                })
                            }.isSuccess
                        }
                        refresh(app)
                    }
            }
        }

        suspend fun refresh(app: HisaabApplication) {
            runCatching {
                val manager = AppWidgetManager.getInstance(app) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(app, QuickAddWidget::class.java))
                if (ids.isEmpty()) return
                manager.updateAppWidget(ids, views(app, read(app)))
            }
        }

        private suspend fun read(app: HisaabApplication): WidgetContent {
            val setUp = app.settings.onboardingComplete.value
            val locked = app.settings.appLockEnabled.value
            val showPaisa = app.settings.showPaisa.value
            val now = System.currentTimeMillis()
            val name = SimpleDateFormat("LLLL", Locale.getDefault()).format(Date(now))
            if (!setUp || locked) return widgetContent(setUp, locked, name, 0, null, showPaisa)
            val month = Months.containing(now)
            val spent = app.database.transactionDao().observeSpent(month.start, month.end).first()
            val dao = app.database.budgetDao()
            // A budget carries into a new month, also before the app has been opened in that month.
            val budgets = dao.getForMonth(month.key).ifEmpty { dao.latestMonthBefore(month.key)?.let { dao.getForMonth(it) }.orEmpty() }
            val overall = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
            return widgetContent(setUp, locked, name, spent, overall, showPaisa)
        }

        /** The same look as inside Hisaab: Settings > Appearance, which by default follows the phone. */
        private fun layout(app: HisaabApplication): Int {
            val phoneDark = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return if (app.settings.look.value.isDark(phoneDark)) R.layout.widget_quick_add_dark else R.layout.widget_quick_add
        }

        private fun views(context: HisaabApplication, content: WidgetContent) = RemoteViews(context.packageName, layout(context)).apply {
            // Text grows with the phone's font size, but only as far as one row of the home screen holds.
            val scale = context.resources.configuration.fontScale.coerceAtMost(1.3f)
            fun size(id: Int, dp: Float) = setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, dp * scale)
            size(R.id.widget_label, 12f)
            size(R.id.widget_amount, 22f)
            size(R.id.widget_caption, 11f)
            size(R.id.widget_caption_over, 11f)
            setTextViewText(R.id.widget_label, content.label)
            setTextViewText(R.id.widget_amount, content.amount)
            // Two bars and two captions, so that each keeps the colour of the phone's own light or dark setting.
            val bar = if (content.over) R.id.widget_bar_over else R.id.widget_bar
            val caption = if (content.over) R.id.widget_caption_over else R.id.widget_caption
            listOf(R.id.widget_bar, R.id.widget_bar_over, R.id.widget_caption, R.id.widget_caption_over).forEach { setViewVisibility(it, View.GONE) }
            content.percent?.let {
                setViewVisibility(bar, View.VISIBLE)
                setProgressBar(bar, 100, it, false)
            }
            setViewVisibility(caption, View.VISIBLE)
            setTextViewText(caption, content.caption)
            setOnClickPendingIntent(R.id.widget_root, launch(context, null, 0))
            setOnClickPendingIntent(R.id.widget_add, launch(context, MainActivity.OPEN_ADD, 1))
        }

        private fun launch(context: Context, target: String?, code: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (target != null) intent.putExtra(MainActivity.EXTRA_OPEN, target)
            return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
