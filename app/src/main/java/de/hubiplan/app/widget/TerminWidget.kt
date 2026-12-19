package de.hubiplan.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import de.hubiplan.app.MainActivity
import de.hubiplan.app.R
import de.hubiplan.app.logik.formatWhen
import de.hubiplan.app.sync.Notifications
import de.hubiplan.app.sync.RsvpActionReceiver
import de.hubiplan.app.tr

/**
 * Widget „Nächster Termin“ (V7): Titel, Zeit und Ort des nächsten Termins aus dem gewählten
 * Zugang; ist eine Rückmeldung erbeten, stehen „Zusagen“ und „Absagen“ darunter. Ein Tipp auf den
 * Termin öffnet ihn in der App. Die Antwort geht wie aus der Benachrichtigung über
 * [RsvpActionReceiver], auch ohne Netz (später).
 */
class TerminWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = ansicht(context, WidgetSpeicher.lesen(context))
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_ANTWORT) {
            // Der Empfänger ist für das System offen: nur Antworten aus dem eigenen Widget zählen
            if (!Notifications.fromOwnNotification(intent.getStringExtra(Notifications.EXTRA_KEY), Notifications.launchKey(context))) return
            val key = intent.getStringExtra(EXTRA_KEY) ?: return
            val status = intent.getStringExtra(RsvpActionReceiver.EXTRA_STATUS) ?: return
            val stand = WidgetSpeicher.lesen(context)
            val t = stand.termin?.takeIf { it.key == key && it.antworten } ?: return
            // Gleich zeigen, was gewählt wurde; gesendet wird im Hintergrund
            WidgetSpeicher.schreiben(context, WidgetRegeln.beantwortet(stand, key, status))
            RsvpActionReceiver().onReceive(
                context,
                RsvpActionReceiver.intent(context, t.slot, t.konto, t.zugang, t.termin, status, 0),
            )
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_ANTWORT = "de.hubiplan.app.WIDGET_ANTWORT"
        const val ACTION_TERMIN = "de.hubiplan.app.TERMIN_ZEIGEN"
        const val EXTRA_KEY = "termin_schluessel"
        const val EXTRA_KONTO = "termin_konto"

        /** Alle Widgets „Nächster Termin“ neu zeichnen. */
        fun aktualisieren(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TerminWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, ansicht(context, WidgetSpeicher.lesen(context)))
        }

        private fun antwortText(antwort: String?): String? = when (antwort) {
            "yes" -> tr("Zugesagt")
            "no" -> tr("Abgesagt")
            "maybe" -> tr("Vielleicht")
            else -> null
        }

        private fun ansicht(context: Context, stand: WidgetStand): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_termin)
            val t = stand.termin
            views.setTextViewText(R.id.widget_kopf, listOfNotNull(tr("Nächster Termin"), antwortText(t?.antwort)).joinToString(" · "))
            val oeffnen = Intent(context, MainActivity::class.java).setAction(ACTION_TERMIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (t == null) {
                views.setTextViewText(R.id.widget_titel, tr("Keine anstehenden Termine."))
                views.setViewVisibility(R.id.widget_wann, View.GONE)
                views.setViewVisibility(R.id.widget_ort, View.GONE)
                views.setViewVisibility(R.id.widget_knoepfe, View.GONE)
            } else {
                oeffnen.putExtra(EXTRA_KEY, t.key).putExtra(EXTRA_KONTO, t.konto)
                    .putExtra(Notifications.EXTRA_KEY, Notifications.launchKey(context))
                views.setTextViewText(R.id.widget_titel, t.titel)
                views.setViewVisibility(R.id.widget_wann, View.VISIBLE)
                views.setTextViewText(R.id.widget_wann, runCatching { formatWhen(t.beginn, t.ende, t.ganztags) }.getOrDefault(""))
                views.setViewVisibility(R.id.widget_ort, if (t.ort.isBlank()) View.GONE else View.VISIBLE)
                views.setTextViewText(R.id.widget_ort, t.ort)
                views.setViewVisibility(R.id.widget_knoepfe, if (t.antworten) View.VISIBLE else View.GONE)
                views.setTextViewText(R.id.widget_zusagen, tr("Zusagen"))
                views.setTextViewText(R.id.widget_absagen, tr("Absagen"))
                fun antwort(status: String, nummer: Int) = PendingIntent.getBroadcast(
                    context,
                    nummer,
                    Intent(context, TerminWidget::class.java).setAction(ACTION_ANTWORT)
                        .putExtra(EXTRA_KEY, t.key)
                        .putExtra(Notifications.EXTRA_KEY, Notifications.launchKey(context))
                        .putExtra(RsvpActionReceiver.EXTRA_STATUS, status),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.widget_zusagen, antwort("yes", 1))
                views.setOnClickPendingIntent(R.id.widget_absagen, antwort("no", 2))
            }
            views.setOnClickPendingIntent(
                R.id.widget_termin,
                PendingIntent.getActivity(context, 0, oeffnen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            return views
        }
    }
}

/** Widget „Ausweis“ (V7): öffnet den Ausweis wie die App-Verknüpfung; ohne Namen und Nummer. */
class AusweisWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = ansicht(context, WidgetSpeicher.lesen(context))
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        fun aktualisieren(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AusweisWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, ansicht(context, WidgetSpeicher.lesen(context)))
        }

        private fun ansicht(context: Context, stand: WidgetStand): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_ausweis)
            views.setTextViewText(R.id.widget_ausweis_titel, tr("Ausweis zeigen"))
            views.setTextViewText(R.id.widget_ausweis_verein, stand.verein)
            views.setViewVisibility(R.id.widget_ausweis_verein, if (stand.verein.isBlank()) View.GONE else View.VISIBLE)
            val oeffnen = Intent(context, MainActivity::class.java).setAction(de.hubiplan.app.shortcut.CardShortcut.ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(
                R.id.widget_ausweis,
                PendingIntent.getActivity(context, 1, oeffnen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            return views
        }
    }
}
