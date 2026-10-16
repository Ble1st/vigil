package de.ble1st.vigil.laufzeit.kachel

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelschritt
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.laufzeit.R

/**
 * Was eine Kachel von der App braucht (`:app/Kacheldienst` über `Dienste`): die Logik liegt in
 * `kern/aenderung/Kachelschalter`, gearbeitet wird auf dem einen Strang, die Rückrufe kommen auf dem Hauptfaden.
 */
interface Kachelbedienung {
    fun stand(art: Kachelart, fertig: (Kachelstand) -> Unit)

    fun antippen(art: Kachelart, fertig: (Kachelschritt) -> Unit)

    /** Intent auf die `KachelEntschaerfenActivity` (in `:app`) für [art]. */
    fun entschaerfen(art: Kachelart): Intent

    /** M6: nach erfolgreichem Verschärfen zu öffnen (Kiosk-Kachel ⇒ `KioskActivity`), sonst `null`. */
    fun nachVerschaerfen(art: Kachelart): Intent? = null

    /** Leihnutzer-Kachel: Intent auf die Seite „Leihnutzer“ der App (Start dort mit PIN); `null` = nicht verfügbar. */
    fun leihnutzer(): Intent? = null
}

/** Die Application stellt die [Kachelbedienung] bereit (Verdrahtung von Hand, Plan §2.2). */
interface KachelWirt {
    val kacheln: Kachelbedienung
}

/**
 * Schnelleinstellungs-Kachel von Vigil (M3 Dl. 3, Warden `ui/tile/PolicyTileService`): Antippen bei „aus“
 * verschärft sofort ohne PIN (Herkunft KACHEL); Antippen bei „an“ bzw. die Neustart-Kachel öffnet die
 * Entschärfen-Activity, die einen frischen Nachweis verlangt. Ohne Device Owner „nicht verfügbar“. Bei gesperrtem
 * Gerät erst entsperren ([unlockAndRun]). Keine Logik hier – nur Anzeige und Weitergabe.
 */
abstract class VigilKachel(private val art: Kachelart) : TileService() {
    private val bedienung: Kachelbedienung? get() = (applicationContext as? KachelWirt)?.kacheln
    private var hoert = false

    override fun onStartListening() {
        super.onStartListening()
        hoert = true
        auffrischen()
    }

    override fun onStopListening() {
        hoert = false
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { tippen() } else tippen()
    }

    private fun tippen() {
        val b = bedienung ?: return
        b.antippen(art) { schritt ->
            val danach = (schritt as? Kachelschritt.Verschaerft)?.takeIf { it.ergebnis is Ergebnis.Ausgefuehrt }
                ?.let { b.nachVerschaerfen(art) }
            when {
                schritt == Kachelschritt.Entschaerfen -> oeffnen(b.entschaerfen(art))
                danach != null -> oeffnen(danach)
                else -> auffrischen()
            }
        }
    }

    private fun oeffnen(ziel: Intent) {
        val intent = ziel.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(
            this,
            art.ordinal,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        startActivityAndCollapse(pending)
    }

    private fun auffrischen() {
        val b = bedienung ?: return
        b.stand(art) { stand ->
            // Zwischen onStartListening und onStopListening kann qsTile null werden.
            val tile = qsTile ?: return@stand
            if (!hoert) return@stand
            tile.state = when (stand) {
                Kachelstand.AKTIV -> Tile.STATE_ACTIVE
                Kachelstand.INAKTIV -> Tile.STATE_INACTIVE
                Kachelstand.NICHT_VERFUEGBAR -> Tile.STATE_UNAVAILABLE
            }
            tile.subtitle = getString(untertitel(stand))
            tile.updateTile()
        }
    }

    private fun untertitel(stand: Kachelstand): Int = when {
        stand == Kachelstand.NICHT_VERFUEGBAR -> R.string.kachel_nicht_verfuegbar
        art == Kachelart.NEUSTART -> R.string.kachel_neustart_untertitel
        art == Kachelart.KIOSK && stand == Kachelstand.AKTIV -> R.string.kachel_kiosk_an
        art == Kachelart.KIOSK -> R.string.kachel_kiosk_aus
        stand == Kachelstand.AKTIV -> R.string.kachel_usb_gesperrt
        else -> R.string.kachel_usb_erlaubt
    }
}

/** Kachel „USB-Übertragung“ (`usb_file_transfer`): sperren ohne PIN, erlauben nur mit Nachweis. */
class UsbUebertragungKachel : VigilKachel(Kachelart.USB_UEBERTRAGUNG)

/** Kachel „Neustart“: BFU-Neustart nach Rückfrage mit PIN; bei Anruf verweigert. */
class NeustartKachel : VigilKachel(Kachelart.NEUSTART)

/**
 * Kachel „Kiosk“ (M6, Warden `SentinelTileService`): aus ⇒ Vigil-Kiosk sofort ein (Strenge aus der Einstellung, L2
 * ohne Rückfrage; verweigert ⇒ Meldung mit Grund) und der Kiosk-Bildschirm öffnet; an ⇒ beenden nur in der
 * Entschärfen-Activity mit PIN oder Code (E-23). Im laufenden Kiosk ist die Kachel meist nicht erreichbar.
 */
class KioskKachel : VigilKachel(Kachelart.KIOSK)
