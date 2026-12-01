package de.hubiplan.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView

/**
 * Nach dem Abmelden: was die eingebettete Webansicht (Standmodus) gespeichert hat, löschen.
 * [server]: Adresse der Instanz des abgemeldeten Kontos; [othersOnServer]: Ein weiteres Konto
 * nutzt dieselbe Instanz, dann bleibt deren Speicher (dort kann noch etwas Ungesendetes
 * liegen). [anyLeft]: Es gibt noch irgendein Konto; ohne Konto wird alles geleert.
 */
fun clearWebData(context: Context, server: String, othersOnServer: Boolean, anyLeft: Boolean) {
    val app = context.applicationContext
    val work = Runnable {
        runCatching {
            if (!anyLeft) {
                WebStorage.getInstance().deleteAllData()
            } else if (!othersOnServer) {
                WebStorage.getInstance().deleteOrigin(server.trimEnd('/'))
            }
        }
        // Sitzung des Standmodus und Zwischenspeicher nie über die Abmeldung hinaus behalten,
        // auch wenn noch andere Konten verbunden sind (Sicherheitsprüfung 26.11.2026,
        // SEC-04). Die Webansicht dient nur dem Standmodus; ein Konto auf derselben Instanz
        // öffnet ihn mit seinem Zugang neu.
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        runCatching { WebView(app).apply { clearCache(true); destroy() } }
    }
    // Die Webansicht verlangt den Hauptfaden; der Abgleich im Hintergrund ruft von woanders
    if (Looper.myLooper() == Looper.getMainLooper()) work.run() else Handler(Looper.getMainLooper()).post(work)
}
