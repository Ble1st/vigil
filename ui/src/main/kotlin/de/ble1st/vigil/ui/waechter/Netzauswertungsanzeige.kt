package de.ble1st.vigil.ui.waechter

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.auswertung.Netzauswertung
import de.ble1st.vigil.kern.auswertung.Netzbilanz
import de.ble1st.vigil.kern.auswertung.Netzmeldemarke
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Netzauswertungstexte
import de.ble1st.vigil.ui.gemeinsam.erkennungsliste

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Lage des Wächters** – aus `waechter/netzverkehr.json` (nicht aus den
 * Grundlinien): `network_logging` im Soll ([imSoll], `null` = nicht lesbar), Schalter „Domains aufzeichnen“ wirksam,
 * die Zahlen der Auswertung ([bilanz], `null` = nicht lesbar; nur Pakete, Zeiten, Zähler – nie Domains), App-Namen.
 */
data class Netzauswertungslage(
    val imSoll: Boolean?,
    val aufzeichnen: Boolean,
    val bilanz: Netzbilanz?,
    val namen: Map<String, String> = emptyMap(),
    val jetztMs: Long = 0L,
)

/**
 * Wege aus dem Wächter-Detail zu anderen Seiten (F-Netzprotokoll-Auswertung): Netzverkehr (Domains je App), eine
 * Richtlinie (Katalog-ID: Netzprotokoll, Privates DNS), Apps (prüfen, pausieren). **F-WLAN-Standortrecht (1.1.11):**
 * dazu die beiden Schalter der WLAN-Seite – „Netznamen prüfen“ einschalten ([wlanEin], nach dem Android-Dialog, ohne
 * PIN) und ausschalten ([wlanAus], mit frischer PIN). **F-WLAN-Hintergrund (1.1.14):** dazu die zweite Stufe „Auch im
 * Hintergrund prüfen“ ([hintergrundEin] nach „Immer zulassen“, ohne PIN; [hintergrundAus] mit frischer PIN) und das
 * Ergebnis ihrer Anfrage ([hintergrundAnfrage]).
 */
class Waechterwege(
    val netzverkehr: () -> Unit = {},
    val richtlinie: (String) -> Unit = {},
    val apps: () -> Unit = {},
    val wlanEin: () -> Unit = {},
    val wlanAus: () -> Unit = {},
    /** Y-B5 (1.1.12): Ergebnis der Standortrecht-Anfrage (`null` = nicht abgelehnt) an das ViewModel. */
    val wlanAnfrage: (Wlanablehnung?) -> Unit = {},
    val hintergrundEin: () -> Unit = {},
    val hintergrundAus: () -> Unit = {},
    val hintergrundAnfrage: (Wlanablehnung?) -> Unit = {},
) {
    /** Dieselben Wege mit den WLAN-Schaltern und dem Anfrage-Ergebnis des ViewModels. */
    fun mitWlan(ein: () -> Unit, aus: () -> Unit, anfrage: (Wlanablehnung?) -> Unit = wlanAnfrage): Waechterwege =
        Waechterwege(
            netzverkehr, richtlinie, apps, ein, aus, anfrage, hintergrundEin, hintergrundAus, hintergrundAnfrage,
        )

    /** F-WLAN-Hintergrund (1.1.14): dieselben Wege mit den Schaltern der zweiten Stufe des ViewModels. */
    fun mitHintergrund(ein: () -> Unit, aus: () -> Unit, anfrage: (Wlanablehnung?) -> Unit): Waechterwege =
        Waechterwege(netzverkehr, richtlinie, apps, wlanEin, wlanAus, wlanAnfrage, ein, aus, anfrage)
}

/** **F-Netzprotokoll-Auswertung (1.1.0): Zustand und Detail des Wächters „Netzprotokoll-Auswertung“.** */
object Netzauswertungsanzeige {
    /** Katalog-ID des Netzprotokolls (Experte) – „Weg dorthin“ bei inaktivem Wächter. */
    const val NETZPROTOKOLL: String = "network_logging"

    /** Katalog-ID „Privates DNS erzwingen“ (Was tun bei DNS-Umgehung). */
    const val PRIVATES_DNS: String = "private_dns_enforced"

    /**
     * **Stufenzuordnung des Zustands:** inaktiv (Netzprotokoll nicht im Soll bzw. Aufzeichnung aus) ⇒ HINWEIS wie ein
     * nicht eingeschalteter Wächter – kein Fehler, eine Expertenwahl; offener Befund ab WARNUNG (7 Tage, nicht
     * vertraut) ⇒ WARNUNG – seit 1.1.5 (O-3) auch in der Lernphase, denn DoT meldet ohne Grundlinie; Lernphase ⇒
     * HINWEIS; nur Hinweise ⇒ HINWEIS; sonst in Ordnung. Nie GEFAHR: kein Befund dieses Wächters belegt allein einen
     * Angriff.
     */
    fun zustand(l: Netzauswertungslage?): Waechterzustand {
        val b = l?.bilanz
        return when {
            l?.imSoll == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_unbekannt)
            !l.imSoll -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_na_aus_soll)
            !l.aufzeichnen -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_na_aus_aufzeichnen)
            b == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_unbekannt)
            b.stufe != null && b.stufe != Meldestufe.HINWEIS ->
                Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_na_auffaellig, b.offen.size)
            b.grundlinieMs == null -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_na_lernt)
            b.stufe == Meldestufe.HINWEIS ->
                Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_na_hinweise, b.offen.size)
            else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_na_ok)
        }
    }
}

/** App-Name zur Anzeige (unbekannt ⇒ der Schlüssel; ohne Paket ⇒ „ohne Paketnamen“). */
@Composable
private fun appName(l: Netzauswertungslage?, paket: String): String =
    if (paket == "?") stringResource(R.string.nv_ohne_paket) else l?.namen?.get(paket) ?: paket

/**
 * Detail: inaktiv mit Weg dorthin, Stand (Grundlinie, Lernzeit, letzter Stapel), offene Befunde je App mit „Der App
 * vertrauen (mit PIN)“, vertraute Apps, „Was tun“ mit Wegen zu Netzverkehr, Apps und Privatem DNS, Grenzen – ehrlich
 * auch in der Oberfläche.
 */
@Composable
fun NetzauswertungDetail(z: WaechterZustand, bestaetigen: (Waechter, String) -> Unit, wege: Waechterwege) {
    val l = z.lage?.netz
    Inaktiv(l, wege)
    val b = l?.bilanz
    if (b != null) {
        Stand(b, l.jetztMs)
        Offen(l, b, z.laeuft, bestaetigen)
        Vertraut(l, b)
    }
    ListenAbschnitt(titel = stringResource(R.string.w_na_tun_titel), modifier = Modifier.testTag("na_tun")) {
        Text(stringResource(R.string.w_na_tun), style = MaterialTheme.typography.bodyMedium)
        Weg(R.string.w_na_zu_netzverkehr, "na_zu_netzverkehr", wege.netzverkehr)
        Weg(R.string.w_na_zu_apps, "na_zu_apps", wege.apps)
        Weg(R.string.w_na_zu_dns, "na_zu_dns") { wege.richtlinie(Netzauswertungsanzeige.PRIVATES_DNS) }
    }
    ListenAbschnitt(titel = stringResource(R.string.w_na_grenzen_titel), modifier = Modifier.testTag("na_grenzen")) {
        GRENZEN.forEach { t ->
            Text(
                stringResource(t),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = VigilAbstand.s),
            )
        }
    }
}

/** Die Grenzen (Teilbericht §5), je ein Absatz. */
private val GRENZEN = listOf(
    R.string.w_na_grenze_verzoegert, R.string.w_na_grenze_sichtbar, R.string.w_na_grenze_vpn,
    R.string.w_na_grenze_liste, R.string.w_na_grenze_bewertung, R.string.w_na_grenze_sperre,
    R.string.w_na_grenze_fenster, R.string.w_na_grenze_root,
)

@Composable
private fun Weg(text: Int, tag: String, aktion: () -> Unit) {
    OutlinedButton(
        onClick = aktion,
        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag(tag),
    ) { Text(stringResource(text)) }
}

/** Inaktiv: Netzprotokoll nicht im Soll (Weg: Richtlinie) bzw. Aufzeichnung aus (Weg: Seite Netzverkehr). */
@Composable
private fun Inaktiv(l: Netzauswertungslage?, wege: Waechterwege) {
    when {
        l?.imSoll == false -> {
            StatusBanner(
                stufe = StatusStufe.HINWEIS,
                titel = stringResource(R.string.w_na_aus_soll_titel),
                text = stringResource(R.string.w_na_aus_soll),
                modifier = Modifier.testTag("na_aus_soll"),
            )
            Weg(R.string.w_na_zu_richtlinie, "na_zu_richtlinie") {
                wege.richtlinie(Netzauswertungsanzeige.NETZPROTOKOLL)
            }
        }
        l?.aufzeichnen == false -> {
            StatusBanner(
                stufe = StatusStufe.HINWEIS,
                titel = stringResource(R.string.w_na_aus_aufzeichnen_titel),
                text = stringResource(R.string.w_na_aus_aufzeichnen),
                modifier = Modifier.testTag("na_aus_aufzeichnen"),
            )
            Weg(R.string.w_na_zu_schalter, "na_zu_schalter", wege.netzverkehr)
        }
    }
}

/** Stand: Grundlinie bzw. Lernphase, Lernzeit „Verkehr bei Sperre“, letzter Stapel, beobachtete Apps. */
@Composable
private fun Stand(b: Netzbilanz, jetzt: Long) {
    ListenAbschnitt(titel = stringResource(R.string.w_na_stand_titel), modifier = Modifier.testTag("na_stand")) {
        val g = b.grundlinieMs
        val ab = b.automatischAbMs
        val grundlinie = when {
            g != null && b.vonHand -> stringResource(R.string.w_na_grundlinie_hand, zeit(g))
            g != null -> stringResource(R.string.w_na_grundlinie_auto, zeit(g))
            ab != null -> stringResource(R.string.w_na_lernphase, zeit(ab))
            else -> stringResource(R.string.w_na_lernphase_offen)
        }
        Text(grundlinie, style = MaterialTheme.typography.bodyLarge)
        // O-3 (Feature-Test 5, 1.1.5): was in der Lernphase schon meldet (DoT) und was erst nach der Grundlinie.
        if (g == null) {
            Text(
                stringResource(R.string.w_na_lernphase_dot),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("na_lernphase_dot"),
            )
        }
        b.sperreLernBisMs?.takeIf { it > jetzt }?.let { bis ->
            Text(stringResource(R.string.w_na_sperre_lernt, zeit(bis)), style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            b.letzterLaufMs?.let { stringResource(R.string.w_na_letzter, zeit(it)) }
                ?: stringResource(R.string.w_na_letzter_keiner),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(pluralStringResource(R.plurals.w_na_apps, b.apps, b.apps), style = MaterialTheme.typography.bodyMedium)
        val n = Netzauswertung.LERNZEIT_APP_TAGE
        Text(pluralStringResource(R.plurals.w_na_lernzeit_app, n, n), style = MaterialTheme.typography.bodySmall)
    }
}

/** Offene Befunde je App (7 Tage, nicht vertraut) mit Vertrauen (PIN). */
@Composable
private fun Offen(l: Netzauswertungslage, b: Netzbilanz, laeuft: Boolean, bestaetigen: (Waechter, String) -> Unit) {
    val n = Netzauswertung.OFFEN_TAGE
    ListenAbschnitt(
        titel = pluralStringResource(R.plurals.w_na_offen_titel, n, n),
        modifier = Modifier.testTag("na_offen"),
    ) {
        if (b.offen.isEmpty()) {
            Text(stringResource(R.string.w_na_offen_keine), style = MaterialTheme.typography.bodyMedium)
        }
        b.offen.entries.forEachIndexed { i, (paket, befunde) ->
            if (i > 0) Trennlinie()
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                Text(appName(l, paket), style = MaterialTheme.typography.titleSmall)
                Text(paket, style = VigilTypo.code)
                befunde.values.sortedByDescending { it.wandMs }.forEach { m ->
                    Text(befundzeile(m), style = MaterialTheme.typography.bodyMedium)
                }
                if (paket != "?") {
                    OutlinedButton(
                        onClick = { bestaetigen(Waechter.NETZ_AUSWERTUNG, paket) },
                        enabled = !laeuft,
                        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                            .testTag("na_vertrauen_$paket"),
                    ) { Text(stringResource(R.string.w_na_vertrauen)) }
                }
            }
        }
        if (b.offen.isNotEmpty()) {
            Text(stringResource(R.string.w_na_vertrauen_hinweis), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** „Befund · Zeit · Stufe · Anzahl“ einer Meldung (übersetzt). */
@Composable
private fun befundzeile(m: Netzmeldemarke): String = stringResource(
    R.string.w_na_befund_zeile,
    stringResource(Netzauswertungstexte.befund(m.befund)),
    zeit(m.wandMs),
    stringResource(Netzauswertungstexte.stufe(m.stufe)),
    m.anzahl,
)

/** Vertraute Apps mit ihren Erkennungen. */
@Composable
private fun Vertraut(l: Netzauswertungslage, b: Netzbilanz) {
    ListenAbschnitt(titel = stringResource(R.string.w_na_vertraut_titel), modifier = Modifier.testTag("na_vertraut")) {
        if (b.vertraut.isEmpty()) {
            Text(stringResource(R.string.w_na_vertraut_keine), style = MaterialTheme.typography.bodyMedium)
        }
        b.vertraut.entries.forEachIndexed { i, (paket, erkennungen) ->
            if (i > 0) Trennlinie()
            Text(
                stringResource(R.string.w_na_vertraut_eintrag, appName(l, paket), erkennungsliste(erkennungen)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
