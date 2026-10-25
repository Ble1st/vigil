@file:Suppress("MatchingDeclarationName") // Seite Wochenbericht + ViewModel + Abhängigkeiten

package de.ble1st.vigil.ui.protokoll

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.bericht.Berichtsform
import de.ble1st.vigil.kern.bericht.Berichtsformen
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kernaltform
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.kernText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Was die Seite „Wochenbericht“ (#54, M6 Dl. 3) von außen braucht; `:app` implementiert es. Nur lesen – „Jetzt
 * erstellen“ verlangt keine PIN (der Bericht ändert nichts am Gerät; keine Benachrichtigung, die Zähler bleiben).
 */
interface WochenberichtAbhaengigkeiten {
    /** Gespeicherte Berichte, neueste zuerst; `null` = nicht lesbar. */
    suspend fun wochenberichte(): List<Berichtsform>?

    /** Jetzt einen Bericht über die letzten 7 Tage erstellen und ablegen; `null` = gescheitert. */
    suspend fun wochenberichtErstellen(): Berichtsform?
}

/** Zustand der Seite. */
data class WochenberichtZustand(
    val berichte: List<Berichtsform>? = null,
    val gelesen: Boolean = false,
    val laeuft: Boolean = false,
    @param:StringRes val meldung: Int? = null,
)

class WochenberichtViewModel(private val abh: WochenberichtAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(WochenberichtZustand())
    val stand: StateFlow<WochenberichtZustand> = zustand.asStateFlow()

    fun laden() {
        viewModelScope.launch { zustand.update { it.copy(berichte = abh.wochenberichte(), gelesen = true) } }
    }

    fun jetztErstellen() {
        if (zustand.value.laeuft) return
        zustand.update { it.copy(laeuft = true, meldung = null) }
        viewModelScope.launch {
            val neu = abh.wochenberichtErstellen()
            val meldung = if (neu != null) R.string.wb_erstellt else R.string.wb_fehler
            zustand.update { it.copy(laeuft = false, meldung = meldung, berichte = abh.wochenberichte()) }
        }
    }
}

/** Seite „Wochenbericht“ mit ViewModel. */
@Composable
fun WochenberichtSeite(vm: WochenberichtViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    WochenberichtInhalt(z, zurueck, vm::jetztErstellen)
}

/**
 * Wochenbericht (Plan §4.4, #54): der aktuelle Bericht vollständig (Ereignisse, **Hinweise der Woche** – die einzige
 * Sammelstelle für alles ohne Benachrichtigung –, nur Gezähltes, Wächter, Protokoll/Export/Änderungen, Kiosk), darunter
 * der Verlauf (Kopfzeilen der älteren Berichte).
 */
@Composable
fun WochenberichtInhalt(z: WochenberichtZustand, zurueck: (() -> Unit)?, erstellen: () -> Unit) {
    VigilSeite(
        titel = stringResource(R.string.seite_wochenbericht),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
        rueckmeldungTag = "wb_meldung",
    ) {
        Text(stringResource(R.string.wb_einleitung), style = MaterialTheme.typography.bodyLarge)
        Button(
            onClick = erstellen,
            enabled = !z.laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("wb_erstellen"),
        ) { Text(stringResource(if (z.laeuft) R.string.wb_laeuft else R.string.wb_erstellen)) }
        val b = z.berichte
        when {
            !z.gelesen -> Text(stringResource(R.string.prot_laedt), style = MaterialTheme.typography.bodyLarge)
            b == null -> Text(stringResource(R.string.wb_unlesbar), style = MaterialTheme.typography.bodyLarge)
            b.isEmpty() -> Text(stringResource(R.string.wb_keiner), style = MaterialTheme.typography.bodyLarge)
            else -> {
                Bericht(b.first())
                if (b.size > 1) Verlauf(b.drop(1))
            }
        }
    }
}

@Composable
private fun Bericht(b: Berichtsform) {
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s), modifier = Modifier.testTag("wb_aktuell")) {
        Text(
            stringResource(R.string.wb_zeitraum, datum(b.vonWandMs), datum(b.bisWandMs)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        StatusBadge(if (b.auffaellig) StatusStufe.WARNUNG else StatusStufe.OK, text = kernText(b.kopfzeile))
        if (b.vonHand) Text(stringResource(R.string.wb_von_hand), style = MaterialTheme.typography.bodyMedium)
    }
    val k = Kernuebersetzung.uebersetzer()
    b.abschnitte.forEach { a ->
        ListenAbschnitt(titel = k(a.titel)) {
            a.zeilen.forEach { zeile ->
                Text(
                    Berichttexte.zeile(zeile, a.titel, k),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = VigilAbstand.xs),
                )
            }
        }
    }
}

@Composable
private fun Verlauf(alt: List<Berichtsform>) {
    ListenAbschnitt(titel = stringResource(R.string.wb_verlauf), modifier = Modifier.testTag("wb_verlauf")) {
        alt.forEach { b ->
            Text(
                stringResource(R.string.wb_verlauf_zeile, datum(b.bisWandMs), kernText(b.kopfzeile)),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(vertical = VigilAbstand.xs),
            )
        }
    }
}

/**
 * **B-7 (Emulatortest 23.10.2026): Zeilen des gespeicherten Wochenberichts übersetzen.** `zustand/berichte.json`
 * hält fertigen deutschen Klartext (`kern/bericht/Berichtsform`). Ganze Zeilen gehen über die Kern-Übersetzung;
 * Zählzeilen „Titel: n“ und Hinweiszeilen „Quelle: Text (n×)“ werden an ihren festen Trennern zerlegt und je Teil
 * übersetzt – G-2 (Emulator-Nachtest 5, 24.10.2026): sind Quelle und Text je für sich bekannt, **vor** der ganzen
 * Zeile (sonst „Datenträger: Datenträger mounted“). In der deutschen Oberfläche ist [k] die Identität – die Zeile
 * bleibt wörtlich.
 */
object Berichttexte {
    private val ZAEHLZEILE = Regex("""(.+): (\d+)""")
    private val ANZAHL = Regex(""" \((\d+)×\)$""")

    /** Die Zeile [t] in der Sprache von [k], ohne Abschnitt (jede Zeilenform möglich). */
    fun zeile(t: String, k: (String) -> String): String = zeile(t, null, k)

    /**
     * Die Zeile [roh] in der Sprache von [k]. [abschnitt] (Überschrift, deutsch): im Abschnitt „Wächter“ gibt es keine
     * Zählzeilen – „Zustand – Quelle: Grundlinie gesetzt: 3“ endet nur zufällig auf eine Zahl (G-2).
     */
    @Suppress("ReturnCount") // je Zeilenform (Zustand, Entprellt, Zählzeile, ganz, Quelle: Text) ein eigener Ausgang
    fun zeile(roh: String, abschnitt: String?, k: (String) -> String): String {
        val t = altform(wirkung(roh))
        val anzahl = ANZAHL.find(t)
        val rumpf = anzahl?.let { t.substring(0, it.range.first) } ?: t
        val rest = anzahl?.value.orEmpty()
        // „Quelle (Zustand): Text“ – an diesem Trenner zerlegen, bevor eine Vorlage den Text samt Quelle greift.
        val zustand = rumpf.indexOf(ZUSTAND)
        if (zustand > 0) {
            val quelle = k(rumpf.substring(0, zustand))
            return "$quelle (${k(ZUSTAND_WORT)}): ${k(rumpf.substring(zustand + ZUSTAND.length))}$rest"
        }
        // J-2 (Feature-Test 2, 1.1.2): „Entprellt (Titel; Titel): n“ – der Rahmen über die Vorlage, jeder Einzeltitel
        // für sich (sonst griff „{}; {}“ die ganze Zeile und ließ „Entprellt“ und den ersten Titel deutsch).
        ENTPRELLT.matchEntire(rumpf)?.let { m ->
            val vorlage = Berichtsformen.ENTPRELLT.replaceFirst(PLATZHALTER, PLATZ)
            val rahmen = k(vorlage.replace(PLATZHALTER, m.groupValues[2]))
            if (PLATZ in rahmen) return rahmen.replace(PLATZ, titel(m.groupValues[1], k)) + rest
        }
        // Zählzeile „Titel: n“ zuerst, wenn der Titel bekannt ist; sonst die ganze Zeile („Protokollzeilen: 181“).
        ZAEHLZEILE.matchEntire(rumpf)?.takeIf { abschnitt != Berichtsformen.WAECHTER }?.let { z ->
            val titel = titel(z.groupValues[1], k)
            if (titel != z.groupValues[1]) return "$titel: ${z.groupValues[2]}$rest"
        }
        // G-2: Hinweiszeile „Quelle: Titel“ mit bekannter Quelle (ein ganzer Kern-Text, etwa ein Wächtername) und
        // übersetzbarem Titel („Datenträger: Datenträger eingehängt“) – je Teil übersetzen, bevor eine Vorlage des
        // Titels („{} eingehängt“) die Quelle als Wert verschluckt.
        val trenner = rumpf.indexOf(": ")
        val teile = if (trenner > 0) rumpf.substring(0, trenner) to rumpf.substring(trenner + 2) else null
        if (teile != null && Kernuebersetzung.bekannt(teile.first)) {
            val t = titel(teile.second, k)
            if (t != teile.second) return "${k(teile.first)}: $t$rest"
        }
        val ganz = k(rumpf)
        if (ganz != rumpf) return ganz + rest
        if (teile == null) return rumpf + rest
        return "${k(teile.first)}: ${k(teile.second)}$rest"
    }

    /**
     * **J-2 (Feature-Test 2, 1.1.2): ein Titel oder ein Sammeltitel** („Titel; Titel“, `Wochenberichte.sammeltitel`)
     * – jeder Einzeltitel für sich übersetzt, in allen Abschnitten (Ereignisse, Nur gezählt, Entprellt, Hinweise).
     */
    fun titel(t: String, k: (String) -> String): String =
        if (SEMIKOLON in t) t.split(SEMIKOLON).joinToString(SEMIKOLON) { k(it) } else k(t)

    /**
     * **J-3 (Feature-Test 2, 1.1.2):** gespeicherte Berichte bis 1.1.1 tragen rohe Namen („Entprellt (UHR_VERSTELLT):
     * 4“, „Stufe: FESTUNG“) – in beiden Sprachen auf die Anzeigenamen eines neuen Berichts umschreiben
     * ([Ereignisnamen], [Stufe.anzeigename]), wie H-3 die Laufzeitwirkungen.
     */
    private fun altform(roh: String): String {
        // K-1/K-3 (Feature-Test 3, 1.1.3): Kanal-IDs, BOOT_COUNT, Kennungen der Rechte – in beiden Sprachen.
        val t = Kernaltform.umschreiben(roh)
        STUFE_ALT.matchEntire(t)?.let { m ->
            Stufe.entries.firstOrNull { it.name == m.groupValues[1] }?.let { return "Stufe: ${it.anzeigename}" }
        }
        return ROH.replace(t) { m ->
            Ereignisart.entries.firstOrNull { it.name == m.value }?.let(Ereignisnamen::von) ?: m.value
        }
    }

    /**
     * **H-3 (Emulator-Nachtest 6, 24.10.2026):** gespeicherte Berichte bis 1.0.9 tragen den Zählschlüssel der
     * Laufzeitwirkung („Laufzeitwirkung diebstahl_sperre setzen: 2“) – in beiden Sprachen auf den Anzeigenamen
     * umschreiben wie ein neuer Bericht ([Besitzer.wirkung]: „Laufzeitwirkung Diebstahl-Sperre gesetzt: 2“).
     */
    private fun wirkung(t: String): String = WIRKUNG_ALT.matchEntire(t)?.let { m ->
        "Laufzeitwirkung ${Besitzer.wirkung(m.groupValues[1])}: ${m.groupValues[2]}"
    } ?: t

    private val WIRKUNG_ALT =
        Regex("""Laufzeitwirkung ([a-z_]+ (?:${Besitzer.SETZEN}|${Besitzer.ZURUECKNEHMEN})): (\d+)""")
    private const val ZUSTAND = " (Zustand): "
    private const val ZUSTAND_WORT = "Zustand"
    private const val PLATZHALTER = "{}"
    private const val SEMIKOLON = "; "

    /** J-2: steht im Rahmen für den Titel (keine Vorlage greift ihn, die Übersetzung lässt ihn stehen). */
    private const val PLATZ = "\u0002"
    private val ENTPRELLT = Regex("""Entprellt \((.+)\): (\d+)""")
    private val STUFE_ALT = Regex("""Stufe: ([A-Z]+)""")

    /** J-3: ein Wort aus Großbuchstaben (mit „_“) – ist es der Name einer Ereignisart, steht ihr Anzeigename dort. */
    private val ROH = Regex("""\b[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)*\b""")
}

private fun datum(wandMs: Long): String =
    DateTimeFormatter.ofPattern("dd.MM.yyyy").format(Instant.ofEpochMilli(wandMs).atZone(ZoneId.systemDefault()))
