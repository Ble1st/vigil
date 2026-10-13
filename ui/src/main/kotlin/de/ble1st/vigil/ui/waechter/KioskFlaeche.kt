package de.ble1st.vigil.ui.waechter

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zustand der Kiosk-Fläche; [zurueck] = eben wurde Zurück verschluckt (Hinweis statt Snackbar); [fehler] = String-
 * Ressource des Grundes, warum Beenden nicht ging (lokalisiert, nie ein Klassenname).
 */
data class KioskFlaechenZustand(
    val bild: Kioskbild? = null,
    val uhrzeit: String = "",
    val zurueck: Boolean = false,
    val beendet: Boolean = false,
    @param:StringRes val fehler: Int? = null,
)

/**
 * Die Fläche der `KioskActivity` (M6, Warden `SentinelActivity`): Status, Uhrzeit, **Notruf-Knopf** (ohne PIN, nie
 * gesperrt), „Beenden“ nur über den Nachweis **PIN oder Wiederherstellungscode** – Biometrie wird im Kiosk nicht
 * angeboten (ein Angreifer mit dem Gerät könnte einen Finger erzwingen; Entscheidungsvorschlag). Der Auftrag
 * `Kiosk(aus)` geht durch den einen Pfad; erst danach löst die Activity den Lock Task.
 */
class KioskFlaechenModell(
    private val abh: KioskAbhaengigkeiten,
    private val jetzt: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val zustand = MutableStateFlow(KioskFlaechenZustand())
    val stand: StateFlow<KioskFlaechenZustand> = zustand.asStateFlow()
    val bildschirmschutz: Boolean get() = abh.bildschirmschutz

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }

    /**
     * Die Uhr der Fläche: alle [UHR_TAKT_MS] neu setzen, bis der Aufrufer abbricht. Läuft nur, solange die Fläche
     * sichtbar ist ([KioskFlaeche] ruft das unter `repeatOnLifecycle(RESUMED)`), nicht mehr im Hintergrund.
     */
    suspend fun uhrLaufen() {
        while (true) {
            zustand.update { it.copy(uhrzeit = Zeitformat.uhrzeit(jetzt())) }
            delay(UHR_TAKT_MS)
        }
    }

    fun laden() {
        viewModelScope.launch { zustand.update { it.copy(bild = abh.kioskbild()) } }
    }

    /** Zurück-Taste/-Geste im Kiosk: verschluckt, nur ein Hinweis. */
    fun zurueckVerschluckt() = zustand.update { it.copy(zurueck = true) }

    /** Beenden: PIN oder Code (nie Biometrie), dann `Kiosk(aus)` durch den Pfad. */
    fun beenden() {
        zustand.update { it.copy(zurueck = false, fehler = null) }
        fluss.ausfuehren(Auftrag.Kiosk.beenden(), ohneBiometrie = true)
    }

    private fun fertig(e: Ergebnis?) {
        when (e) {
            is Ergebnis.Ausgefuehrt -> zustand.update { it.copy(beendet = true) }
            null -> Unit // abgebrochen: der Kiosk bleibt
            else -> zustand.update { it.copy(fehler = fehlertext(e)) }
        }
    }

    companion object {
        const val UHR_TAKT_MS = 15_000L

        /** Verständlicher, lokalisierter Grund für ein Ergebnis, das den Kiosk nicht beendet hat. */
        @StringRes
        fun fehlertext(e: Ergebnis): Int = when (e) {
            is Ergebnis.Verweigert -> R.string.kf_fehler_verweigert
            is Ergebnis.Abgebrochen -> R.string.kf_fehler_abgebrochen
            is Ergebnis.BrauchtBestaetigung, is Ergebnis.BrauchtFrischePin -> R.string.kf_fehler_nachweis
            is Ergebnis.Ausgefuehrt -> R.string.kf_fehler_unbekannt
        }
    }
}

/**
 * Kiosk-Fläche mit Modell. [notruf] öffnet den Notruf-Weg (Activity), [beendet] löst danach den Lock Task und
 * schließt den Kiosk – nur nach einem ausgeführten `Kiosk(aus)`.
 */
@Composable
fun KioskFlaeche(m: KioskFlaechenModell, notruf: () -> Unit, beendet: () -> Unit) {
    LifecycleResumeEffect(m) {
        m.laden()
        onPauseOrDispose { }
    }
    val lebenszyklus = LocalLifecycleOwner.current.lifecycle
    // Die Uhr tickt nur im Vordergrund (RESUMED) und wird beim Zurückkehren sofort neu gesetzt.
    LaunchedEffect(m, lebenszyklus) {
        lebenszyklus.repeatOnLifecycle(Lifecycle.State.RESUMED) { m.uhrLaufen() }
    }
    val z by m.stand.collectAsStateWithLifecycle()
    LaunchedEffect(z.beendet) { if (z.beendet) beendet() }
    KioskFlaechenInhalt(z, notruf, m::beenden)
    NachweisDialoge(m.fluss, m.bildschirmschutz)
}

/** Inhalt ohne Modell (Vorschau, Tests). Der Notruf-Knopf ist immer bedienbar. */
@Composable
fun KioskFlaechenInhalt(z: KioskFlaechenZustand, notruf: () -> Unit, beenden: () -> Unit) {
    VigilSeite(titel = stringResource(R.string.kf_titel)) {
        Text(
            z.uhrzeit,
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.semantics { heading() }.testTag("kf_uhr"),
        )
        val b = z.bild
        Text(
            if (b == null) {
                stringResource(R.string.kf_aktiv_unbekannt)
            } else {
                stringResource(R.string.kf_aktiv, strengeName(b.strenge))
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("kf_status"),
        )
        Button(
            onClick = notruf,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("kf_notruf"),
        ) { Text(stringResource(R.string.kf_notruf)) }
        Text(stringResource(R.string.kf_notruf_text), style = MaterialTheme.typography.bodyMedium)
        if (z.zurueck) {
            Text(stringResource(R.string.kf_zurueck), modifier = Modifier.testTag("kf_zurueck_hinweis"))
        }
        z.fehler?.let { Text(stringResource(it), modifier = Modifier.testTag("kf_fehler")) }
        ListenAbschnitt(titel = stringResource(R.string.kf_beenden_titel)) {
            Text(stringResource(R.string.kf_beenden_text), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = beenden,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("kf_beenden"),
            ) { Text(stringResource(R.string.kf_beenden)) }
        }
    }
}
