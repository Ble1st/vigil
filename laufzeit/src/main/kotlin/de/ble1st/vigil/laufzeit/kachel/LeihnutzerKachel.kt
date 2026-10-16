package de.ble1st.vigil.laufzeit.kachel

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import de.ble1st.vigil.laufzeit.R

/**
 * Kachel „Leihnutzer“: eine Aktion, kein Schalter. Antippen öffnet die Seite „Leihnutzer“ der App – der Start selbst
 * verlangt dort die frische PIN (eine Kachel ist nie Nachweis). Bei gesperrtem Gerät erst entsperren. Im Leihnutzer
 * selbst (und ohne verdrahtete App) „nicht verfügbar“. Keine Logik hier.
 */
class LeihnutzerKachel : TileService() {
    private val ziel: Intent? get() = (applicationContext as? KachelWirt)?.kacheln?.leihnutzer()

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        val da = ziel != null
        tile.state = if (da) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
        tile.subtitle = getString(if (da) R.string.kachel_leihnutzer_untertitel else R.string.kachel_nicht_verfuegbar)
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { oeffnen() } else oeffnen()
    }

    private fun oeffnen() {
        // Emulatortest Runde 2, B-4: nur NEW_TASK bringt bei laufender App die Aufgabe nach vorn und verwirft
        // den Intent („current task has been brought to the front“) – deshalb wie der Melder CLEAR_TOP +
        // SINGLE_TOP, damit `onNewIntent` das Ziel erhält.
        val intent = ziel?.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        ) ?: return
        val pending = PendingIntent.getActivity(
            this,
            ANFRAGE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        startActivityAndCollapse(pending)
    }

    private companion object {
        /** Eigener Request-Code (die anderen Kacheln nutzen `Kachelart.ordinal`, 0–2). */
        const val ANFRAGE = 100
    }
}
