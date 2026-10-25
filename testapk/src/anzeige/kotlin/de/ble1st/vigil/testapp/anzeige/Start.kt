package de.ble1st.vigil.testapp.anzeige

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * **Vigil-Testapp Anzeige – Start (nur Emulatortest, F-Bildschirmübertragung 1.1.0).** Startet aus dem Vordergrund den
 * [Anzeigedienst] und schließt sich wieder:
 * * `--es art virtuell` (Standard): sofort den Dienst (öffentliches virtuelles Display nach `verzoegerung`);
 * * `--es art aufnahme`: erst der System-Zustimmungsdialog für eine Bildschirmaufnahme – nur „ganzer Bildschirm“
 *   (`MediaProjectionConfig.createConfigForDefaultDisplay`), der Tester bestätigt ihn per uiautomator („Start“ bzw.
 *   „Jetzt starten“); danach der Dienst mit dem Ergebnis.
 *
 * Weitere Extras reicht die Activity durch: `--ei verzoegerung <s>` (Standard 3), `--ei sekunden <s>` (Standard 30),
 * `--es name <n>`, `--ei breite/hoehe/dpi`, `--ez praesentation <b>` (nur virtuell, Standard false).
 */
class Start : Activity() {
    private var gestartet = false

    override fun onResume() {
        super.onResume()
        if (gestartet) return
        gestartet = true
        val art = intent.getStringExtra(Anzeigedienst.ART) ?: Anzeigedienst.VIRTUELL
        if (art == Anzeigedienst.AUFNAHME) {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val anfrage = mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            Log.i(Anzeigedienst.TAG, "Start: Zustimmungsdialog für die Bildschirmaufnahme angefordert")
            startActivityForResult(anfrage, ANFRAGE)
        } else {
            startForegroundService(Intent(this, Anzeigedienst::class.java).putExtras(intent))
            Log.i(Anzeigedienst.TAG, "Start: Vordergrunddienst angefordert (art=$art)")
            // Noch kurz sichtbar bleiben: der Dienst ruft startForeground, solange die App im Vordergrund ist.
            Handler(Looper.getMainLooper()).postDelayed({ finish() }, SCHLIESSEN_MS)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ANFRAGE && resultCode == RESULT_OK && data != null) {
            val dienst = Intent(this, Anzeigedienst::class.java).putExtras(intent)
                .putExtra(Anzeigedienst.ERGEBNIS, resultCode).putExtra(Anzeigedienst.DATEN, data)
            startForegroundService(dienst)
            Log.i(Anzeigedienst.TAG, "Start: Aufnahme erlaubt – Vordergrunddienst angefordert")
        } else {
            Log.w(Anzeigedienst.TAG, "Start: Aufnahme abgelehnt oder abgebrochen (resultCode=$resultCode)")
        }
        finish()
    }

    private companion object {
        const val SCHLIESSEN_MS = 1_000L
        const val ANFRAGE = 4_712
    }
}
