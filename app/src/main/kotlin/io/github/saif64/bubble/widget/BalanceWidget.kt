package io.github.saif64.bubble.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import io.github.saif64.bubble.AppGraph
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.MainActivity
import io.github.saif64.bubble.R
import io.github.saif64.bubble.design.initialOf
import io.github.saif64.bubble.design.listTime
import io.github.saif64.bubble.design.taka
import io.github.saif64.bubble.inbox.InboxTab
import io.github.saif64.bubble.smart.Balance
import io.github.saif64.bubble.smart.BalanceText
import io.github.saif64.bubble.smart.Balances
import kotlinx.coroutines.launch

/**
 * The home-screen balances widget (v2.5.1): each bank account's and wallet's last balance, in the inbox's frosted look,
 * light or dark with the phone. It never polls: it's drawn when placed or resized, and again when a text that states a
 * balance arrives, a text is deleted or a chat is hidden. A tap opens the Money tab. Hidden chats never show here.
 */
class BalanceWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = drawLater(context) { draw(context, it, manager, ids) }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        options: Bundle,
    ) = drawLater(context) { draw(context, it, manager, intArrayOf(id)) }

    private fun drawLater(
        context: Context,
        work: suspend (AppGraph) -> Unit,
    ) {
        val graph = (context.applicationContext as BubbleApp).graph
        val pending = goAsync()
        graph.scope.launch {
            try {
                work(graph)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Rows drawn in a widget of this height; a tall widget shows more accounts. */
        private const val ROW_DP = 46
        private const val HEADER_DP = 52
        private const val MAX_ROWS = 6

        /** Whether a text from [sender] states a balance, so the widget should be drawn again. */
        fun states(
            sender: String,
            body: String,
        ): Boolean = Balances.read(listOf(BalanceText(sender, body, 0, 0))).isNotEmpty()

        /** Draws every balances widget on the home screen again; does nothing when there's none. */
        suspend fun refresh(
            context: Context,
            graph: AppGraph,
        ) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, BalanceWidget::class.java))
            if (ids.isNotEmpty()) draw(context, graph, manager, ids)
        }

        private suspend fun draw(
            context: Context,
            graph: AppGraph,
            manager: AppWidgetManager,
            ids: IntArray,
        ) {
            // Not the default SMS app (yet, or any more): the texts can't be read, so the widget says to open Bubble.
            val lines = runCatching { graph.balances() }.getOrNull()
            val open =
                PendingIntent.getActivity(
                    context,
                    0,
                    MainActivity.openTab(context, InboxTab.Money),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            ids.forEach { id ->
                val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                val rows = if (height <= 0) 2 else ((height - HEADER_DP) / ROW_DP).coerceIn(1, MAX_ROWS)
                manager.updateAppWidget(id, views(context, lines, rows, open))
            }
        }

        private fun views(
            context: Context,
            lines: List<Balance>?,
            rows: Int,
            open: PendingIntent,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_balances)
            views.setOnClickPendingIntent(android.R.id.background, open)
            views.removeAllViews(R.id.widget_rows)
            val yesterday = context.getString(R.string.time_yesterday)
            lines.orEmpty().take(rows).forEach { b ->
                val row = RemoteViews(context.packageName, R.layout.widget_balance_row)
                row.setTextViewText(R.id.widget_initial, initialOf(b.sender))
                row.setTextViewText(R.id.widget_name, b.sender)
                row.setTextViewText(
                    R.id.widget_detail,
                    listOfNotNull(b.account?.let(Balances::masked), listTime(b.date, yesterday = yesterday)).joinToString(" · "),
                )
                row.setTextViewText(R.id.widget_amount, taka(b.amountMinor))
                views.addView(R.id.widget_rows, row)
            }
            val empty = lines.isNullOrEmpty()
            views.setViewVisibility(R.id.widget_empty, if (empty) View.VISIBLE else View.GONE)
            views.setTextViewText(
                R.id.widget_empty,
                context.getString(if (lines == null) R.string.widget_balances_open else R.string.widget_balances_none),
            )
            return views
        }
    }
}
