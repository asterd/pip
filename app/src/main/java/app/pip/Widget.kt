package app.pip

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews

/** Pip nella schermata Home: il prossimo promemoria o la spesa, e un tocco per parlare o aggiungere. Lo disegna il sistema: non tiene acceso niente. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { m.updateAppWidget(it, make(c)) }

    companion object {
        private fun ids(c: Context) = c.getSystemService(AppWidgetManager::class.java)?.getAppWidgetIds(ComponentName(c, Widget::class.java)) ?: IntArray(0)
        fun any(c: Context) = ids(c).isNotEmpty()
        /** Solo se il widget c'è: altrimenti non costa nulla. */
        fun refresh(c: Context) { val l = ids(c); if (l.isNotEmpty()) c.getSystemService(AppWidgetManager::class.java).updateAppWidget(l, make(c)) }

        private var face: Pair<String, Bitmap>? = null
        /** Pip con l'aspetto scelto, disegnato una volta e tenuto finché non cambia. */
        private fun face(c: Context): Bitmap {
            val o = Outfit.current(c); val key = "${Skin.current(c)} $o"; face?.let { if (it.first == key) return it.second }
            val s = c.dp(72); val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            PipView(c, false, still = true).apply { measure(View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY)); layout(0, 0, s, s); draw(Canvas(b)) }
            face = key to b; return b
        }
        fun make(c: Context) = RemoteViews(c.packageName, R.layout.widget).apply {
            val next = Reminders.all(c).firstOrNull { it.waiting }; val shop = Shop.left(c)
            setTextViewText(R.id.w_head, next?.text ?: c.tr(if (shop > 0) R.string.shop else R.string.widget_hello))
            setTextViewText(R.id.w_sub, if (next != null) next.line(c) else if (shop > 0) c.tr(R.string.shop_left, shop) else c.tr(R.string.widget_tap)); setImageViewBitmap(R.id.w_pip, face(c))
            fun open(n: Int, i: Intent) = PendingIntent.getActivity(c, n, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            setOnClickPendingIntent(android.R.id.background, open(21, Intent(c, PanelActivity::class.java)))
            setOnClickPendingIntent(R.id.w_mic, open(22, Intent(c, PanelActivity::class.java).setAction("app.pip.TALK").putExtra(PanelActivity.LISTEN, true)))
            setOnClickPendingIntent(R.id.w_add, open(23, RemindActivity.edit(c)))
        }
    }
}
