package de.ble1st.vigil.ui.nachweis

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelschalter
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.reaktion.Handneustart
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lage einer Kachel für die Entschärfen-Seite; [anrufAktiv] `null` = nicht lesbar (zählt wie ein Anruf). */
data class Kachellage(val stand: Kachelstand, val anrufAktiv: Boolean?)

/** Antwort auf „Neustart mit PIN“: die PIN-Prüfung und – nur bei bestandener PIN – der Neustart-Versuch. */
data class Neustartantwort(val antwort: Pinantwort, val neustart: Handneustart?)

/**
 * Was die Entschärfen-Seite (Plan §3.3 `KachelEntschaerfenActivity`, Inhalt aus `ui.nachweis`) von außen braucht;
 * `:app` implementiert es. Lockern geht nur über den Nachweisfluss mit Herkunft OBERFLAECHE, der Neustart nur mit
 * frischer PIN im selben Vorgang (`Nachweisstelle.mitPin`).
 */
interface KachelAbhaengigkeiten : NachweisAbhaengigkeiten {
    /** Displaysperre aktiv (Keyguard)? Dann nur der Hinweis „Erst Gerät entsperren“ – nie eine PIN-Abfrage. */
    fun geraetGesperrt(): Boolean

    suspend fun kachellage(art: Kachelart): Kachellage

    /** PIN prüfen und nur bei Erfolg `Reaktionen.neustartVonHand` (Anruf-Regel, Merker, Protokoll). */
    suspend fun neustartMitPin(pin: CharArray): Neustartantwort

    /**
     * E-55: Class-3-Biometrie statt PIN – [kryptoProbe] rechnet mit dem Mac aus dem `CryptoObject`
     * (`Nachweisstelle.biometrieBestanden`), nur dann derselbe Neustart-Weg wie [neustartMitPin].
     */
    suspend fun neustartMitBiometrie(kryptoProbe: () -> Unit): Neustartantwort
}

/** Was die Seite gerade zeigt. */
enum class KachelPhase {
    LAEDT,
    GESPERRT,
    NICHT_VERFUEGBAR,
    USB,
    NEUSTART,
    ANRUF,
    NEUSTART_LAEUFT,
    NEUSTART_FEHLER,

    /** M6: Kiosk beenden – nur PIN oder Code (keine Biometrie), Auftrag `Kiosk(aus)` als OBERFLAECHE. */
    KIOSK,
}

/** Ende der Activity; [text] = kurze Rückmeldung (Toast), `null` = still schließen. */
data class KachelEnde(@param:StringRes val text: Int?)

/**
 * Entschärfen aus einer Kachel (M3 Dl. 3, Warden Kachel-PIN-Fix f5e4d24): **eine Sitzung ist nie Nachweis**. USB:
 * der Auftrag „aus“ (OBERFLAECHE) geht durch den [Nachweisfluss], der Pfad verlangt den frischen Nachweis (PIN,
 * Code oder Biometrie) und bekommt das an genau diesen Auftrag gebundene Token. Neustart: Rückfrage, dann frische
 * PIN oder Class-3-Biometrie im selben Vorgang (E-55, kein Code). Bei gesperrtem Gerät nur der Hinweis. Nach
 * Erfolg oder Abbruch [ende].
 */
class KachelEntschaerfenViewModel(private val abh: KachelAbhaengigkeiten, val art: Kachelart) : ViewModel() {
    private val zustand = MutableStateFlow(KachelPhase.LAEDT)
    val phase: StateFlow<KachelPhase> = zustand.asStateFlow()
    private val beenden = MutableStateFlow<KachelEnde?>(null)
    val ende: StateFlow<KachelEnde?> = beenden.asStateFlow()
    val schutz: Boolean get() = abh.bildschirmschutz

    val fluss = Nachweisfluss(abh, viewModelScope) { e -> fertig(e) }
    private var begonnen = false
    private var neustart: Handneustart? = null

    /** Bei jedem Fortsetzen: gesperrt ⇒ Hinweis; sonst einmal die Lage lesen und (USB) den Nachweis starten. */
    fun pruefen() {
        if (abh.geraetGesperrt()) {
            if (!begonnen) zustand.value = KachelPhase.GESPERRT
            return
        }
        if (begonnen) return
        begonnen = true
        zustand.value = KachelPhase.LAEDT
        viewModelScope.launch {
            val l = abh.kachellage(art)
            val id = art.id
            zustand.value = when {
                l.stand == Kachelstand.NICHT_VERFUEGBAR -> KachelPhase.NICHT_VERFUEGBAR
                art == Kachelart.KIOSK ->
                    KachelPhase.KIOSK.also { fluss.ausfuehren(Auftrag.Kiosk.beenden(), ohneBiometrie = true) }
                id != null -> KachelPhase.USB.also { fluss.ausfuehren(Kachelschalter.entschaerfen(id)) }
                l.anrufAktiv != false -> KachelPhase.ANRUF
                else -> KachelPhase.NEUSTART
            }
        }
    }

    /** Neustart nach der Rückfrage: frische PIN oder Class-3-Biometrie im selben Vorgang, ohne Code (E-55). */
    fun neustarten() {
        if (zustand.value != KachelPhase.NEUSTART) return
        neustart = null
        fluss.mitPinOderBiometrie(
            { pin -> abh.neustartMitPin(pin).also { neustart = it.neustart }.antwort },
            { probe ->
                val a = abh.neustartMitBiometrie(probe).also { neustart = it.neustart }
                a.antwort == Pinantwort.Bestanden
            },
        )
    }

    fun schliessen() {
        beenden.value = KachelEnde(null)
    }

    private fun fertig(e: Ergebnis?) {
        when {
            art == Kachelart.KIOSK ->
                beenden.value = KachelEnde(R.string.kachel_kiosk_beendet.takeIf { e is Ergebnis.Ausgefuehrt })
            art.id != null ->
                beenden.value = KachelEnde(R.string.kachel_usb_erlaubt.takeIf { e is Ergebnis.Ausgefuehrt })
            !fluss.zuletztBestanden -> Unit // PIN abgebrochen: die Rückfrage bleibt stehen
            else -> zustand.update {
                when (neustart) {
                    Handneustart.AUSGELOEST -> KachelPhase.NEUSTART_LAEUFT
                    Handneustart.ANRUF -> KachelPhase.ANRUF
                    else -> KachelPhase.NEUSTART_FEHLER
                }
            }
        }
    }
}

/** Die Entschärfen-Seite mit ViewModel; [onEnde] schließt die Activity (mit optionaler Rückmeldung). */
@Composable
fun KachelEntschaerfenSeite(vm: KachelEntschaerfenViewModel, onEnde: (KachelEnde) -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.pruefen()
        onPauseOrDispose { }
    }
    val phase by vm.phase.collectAsStateWithLifecycle()
    val ende by vm.ende.collectAsStateWithLifecycle()
    LaunchedEffect(ende) { ende?.let(onEnde) }
    KachelEntschaerfenInhalt(vm.art, phase, vm.schutz, vm::neustarten, vm::schliessen)
    NachweisDialoge(vm.fluss, vm.schutz)
}

/** Inhalt je [phase]; schlicht, mit Geheimnis-Bereich (die PIN-Abfrage liegt meist darüber). */
@Composable
fun KachelEntschaerfenInhalt(
    art: Kachelart,
    phase: KachelPhase,
    schutz: Boolean,
    neustarten: () -> Unit,
    schliessen: () -> Unit,
) {
    val titel = when (art) {
        Kachelart.NEUSTART -> R.string.kachel_neustart_titel
        Kachelart.KIOSK -> R.string.kachel_kiosk_titel
        Kachelart.USB_UEBERTRAGUNG -> R.string.kachel_usb_titel
    }
    VigilSeite(titel = stringResource(titel), zurueck = schliessen) {
        SichererBereich(schutz)
        Text(stringResource(text(phase)), style = MaterialTheme.typography.bodyLarge)
        when (phase) {
            KachelPhase.NEUSTART -> {
                // Gefahr-Aktion: nie gefüllt, nie vorausgewählt (Plan §3.3 VigilDialog).
                OutlinedButton(
                    onClick = neustarten,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("neustart"),
                ) { Text(stringResource(R.string.kachel_neustart_knopf)) }
                TextButton(onClick = schliessen) { Text(stringResource(R.string.abbrechen)) }
            }
            KachelPhase.LAEDT, KachelPhase.USB, KachelPhase.KIOSK, KachelPhase.NEUSTART_LAEUFT -> Unit
            else -> Button(
                onClick = schliessen,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
            ) { Text(stringResource(R.string.kachel_schliessen)) }
        }
    }
}

@StringRes
private fun text(p: KachelPhase): Int = when (p) {
    KachelPhase.LAEDT -> R.string.kachel_laedt
    KachelPhase.GESPERRT -> R.string.kachel_gesperrt
    KachelPhase.NICHT_VERFUEGBAR -> R.string.kachel_nicht_verfuegbar
    KachelPhase.USB -> R.string.kachel_usb_text
    KachelPhase.NEUSTART -> R.string.kachel_neustart_text
    KachelPhase.ANRUF -> R.string.kachel_neustart_anruf
    KachelPhase.NEUSTART_LAEUFT -> R.string.kachel_neustart_laeuft
    KachelPhase.NEUSTART_FEHLER -> R.string.kachel_neustart_fehler
    KachelPhase.KIOSK -> R.string.kachel_kiosk_text
}
