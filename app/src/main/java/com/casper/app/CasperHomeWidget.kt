package com.casper.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.casper.app.search.CasperSearchActivity
import com.casper.app.workspace.CasperWorkspaceActivity

class CasperHomeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.casper_widget)
            fun action(target: Class<*>, requestCode: Int) =
                PendingIntent.getActivity(
                    context, requestCode, Intent(context, target),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            views.setOnClickPendingIntent(R.id.casper_widget_root, action(MainActivity::class.java, 0))
            views.setOnClickPendingIntent(R.id.casper_widget_open, action(MainActivity::class.java, 1))
            views.setOnClickPendingIntent(R.id.casper_widget_chat, action(MainActivity::class.java, 2))
            views.setOnClickPendingIntent(R.id.casper_widget_search, action(CasperSearchActivity::class.java, 3))
            views.setOnClickPendingIntent(R.id.casper_widget_space, action(CasperWorkspaceActivity::class.java, 4))
            manager.updateAppWidget(id, views)
        }
    }
}