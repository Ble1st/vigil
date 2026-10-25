package de.ble1st.vigil.ui.waechter

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Ohnemeldung
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.UebertragungWaechter
import de.ble1st.vigil.kern.waechter.Uebertragungsstand
import de.ble1st.vigil.kern.waechter.Vertrauensmerkmal
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Zielsitzung
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.einstellungen.einstellungenOeffnen
import de.ble1st.vigil.ui.gemeinsam.Uebertragungstexte

/**
 * **F-Bildschirmübertragung (1.1.0): Zustand und Detail des Wächters** aus seiner Grundlinie (offene und beendete
 * Sitzungen `Zielsitzung`, vertraute Displays `Vertrauensmerkmal`, Lage `Uebertragungsstand`; beendete bleiben
 * 30 Tage).
 */
object Uebertragungsanzeige {
    /**
     * Gemeldete Sitzung (Warnung/Gefahr) in den gespeicherten 30 Tagen ⇒ **WARNUNG** (nie GEFAHR: es kann die eigene
     * Präsentation gewesen sein); ein fremdes Ziel ist gerade aktiv ⇒ HINWEIS; sonst in Ordnung.
     */
    fun zustand(g: Grundlinie?): Waechterzustand {
        if (g == null) return Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_keine_grundlinie)
        val alle = UebertragungWaechter.sitzungen(g)
        val gemeldet = alle.count { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }
        val aktiv = alle.count { it.offen }
        return when {
            gemeldet > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_bu_gemeldet, gemeldet)
            aktiv > 0 -> Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_bu_aktiv, aktiv)
            else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_bu_keine)
        }
    }
}

/**
 * Detail: aktive Displays und Übertragungen (mit „Vertrauen (mit PIN)“), Lage (eingebaute Displays, Entwickleroption,
 * N5), vertraute Displays, letzte Ereignisse, „Was tun“ mit Knöpfen zu den Übertragungs- und Entwickler-Einstellungen
 * und die Grenzen – ehrlich auch in der Oberfläche.
 */
@Composable
fun UebertragungDetail(z: WaechterZustand, bestaetigen: (Waechter, String) -> Unit) {
    val g = z.lage?.grundlinien?.von(Waechter.BILDSCHIRM_UEBERTRAGUNG)
    val vertraut = Vertrauensmerkmal.alle(g)
    val vertrauen: (Zielsitzung) -> (() -> Unit)? = { s ->
        if (s.art == Displayart.AUFNAHME || s.schluessel in vertraut || s.grund == Ohnemeldung.VERTRAUT) {
            null
        } else {
            { bestaetigen(Waechter.BILDSCHIRM_UEBERTRAGUNG, s.schluessel) }
        }
    }
    ListenAbschnitt(titel = stringResource(R.string.w_bu_aktiv_titel), modifier = Modifier.testTag("bu_aktiv")) {
        val offen = UebertragungWaechter.offene(g)
        if (offen.isEmpty()) {
            Text(stringResource(R.string.w_bu_aktiv_keine), style = MaterialTheme.typography.bodyMedium)
        }
        offen.forEachIndexed { i, s ->
            if (i > 0) Trennlinie()
            Zielzeile(s, aktiv = true, vertrauen(s), z.laeuft)
        }
        Uebertragungsstand.aus(g)?.let { Lage(it) }
    }
    if (vertraut.isNotEmpty()) {
        val tag = Modifier.testTag("bu_vertraut")
        ListenAbschnitt(titel = stringResource(R.string.w_bu_vertraut_titel), modifier = tag) {
            vertraut.values.sortedBy { it.name }.forEach { v ->
                val art = stringResource(Uebertragungstexte.art(v.art))
                val teile = listOfNotNull(v.name, art, groesse(v.breite, v.hoehe)).joinToString(" · ")
                Text(teile, style = MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.w_bu_vertraut_hinweis), style = MaterialTheme.typography.bodySmall)
        }
    }
    val titel = stringResource(R.string.w_bu_liste_titel, zeit(g?.gesetztWandMs))
    ListenAbschnitt(titel = titel, modifier = Modifier.testTag("bu_liste")) {
        val liste = UebertragungWaechter.sitzungen(g).filterNot { it.offen }
        if (liste.isEmpty()) {
            Text(stringResource(R.string.w_bu_liste_keine), style = MaterialTheme.typography.bodyMedium)
        }
        liste.forEachIndexed { i, s ->
            if (i > 0) Trennlinie()
            // Vergangene Ziele: Vertrauen nur, wo es gemeldet wurde (der eigene Fernseher, der gestern warnte).
            val gemeldet = (s.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS
            Zielzeile(s, aktiv = false, vertrauen(s)?.takeIf { gemeldet }, z.laeuft)
        }
    }
    WasTun()
    ListenAbschnitt(titel = stringResource(R.string.w_bu_grenzen_titel), modifier = Modifier.testTag("bu_grenzen")) {
        Text(stringResource(R.string.w_bu_grenzen), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Eine Zeile je Ziel: Kopf (Zeit · Art · Dauer bzw. „läuft“), Name (Fremdtext), Umstände, ggf. Vertrauen-Knopf. */
@Composable
private fun Zielzeile(s: Zielsitzung, aktiv: Boolean, vertrauen: (() -> Unit)?, laeuft: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
        val art = stringResource(Uebertragungstexte.art(s.art))
        // I-5 (1.1.1): über einen Geräteneustart nicht sicher bestimmbar ⇒ „mindestens …“.
        val d = SensorWaechter.dauer(s.sekunden)
        val dauer = if (s.mindestens) stringResource(R.string.w_bu_mindestens, d) else d
        val kopf = stringResource(R.string.w_bu_zeile, zeit(s.beginnWandMs), art, dauer)
        val zeile = if (aktiv) stringResource(R.string.w_bu_laeuft, kopf) else kopf
        Text(zeile, style = MaterialTheme.typography.titleSmall)
        if (s.art != Displayart.AUFNAHME) {
            val name = listOfNotNull(s.name, s.aufloesung).joinToString(" · ")
            Text(name, style = VigilTypo.code)
        }
        Text(umstaende(s), style = MaterialTheme.typography.bodyMedium)
        if (vertrauen != null) {
            OutlinedButton(
                onClick = vertrauen,
                enabled = !laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                    .testTag("vertrauen_${s.schluessel}"),
            ) { Text(stringResource(R.string.w_bu_vertrauen)) }
        }
    }
}

/** Eingebaute Displays, Entwickleroption „Sekundäre Displays simulieren“ und N5 – zuletzt gelesen. */
@Composable
private fun Lage(st: Uebertragungsstand) {
    Text(stringResource(R.string.w_bu_eingebaut, st.eingebaut), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.w_bu_simulation, an(st.simulation)), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.w_bu_n5, an(st.n5)), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun WasTun() {
    ListenAbschnitt(titel = stringResource(R.string.w_bu_tun_titel), modifier = Modifier.testTag("bu_tun")) {
        Text(stringResource(R.string.mx_tun_bildschirm_uebertragung), style = MaterialTheme.typography.bodyMedium)
        val kontext = LocalContext.current
        val knopf = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
        OutlinedButton(
            onClick = { oeffnen(kontext, Settings.ACTION_CAST_SETTINGS) },
            modifier = knopf.testTag("bu_uebertragung"),
        ) { Text(stringResource(R.string.w_bu_uebertragung_oeffnen)) }
        OutlinedButton(
            onClick = { oeffnen(kontext, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) },
            modifier = knopf.testTag("bu_entwickler"),
        ) { Text(stringResource(R.string.w_bu_entwickler_oeffnen)) }
    }
}

/** Die Einstellungsseite [aktion]; fehlt sie (Hersteller), die Einstellungen. */
private fun oeffnen(kontext: Context, aktion: String) {
    if (!einstellungenOeffnen(kontext, aktion)) einstellungenOeffnen(kontext, Settings.ACTION_SETTINGS)
}

/** „bei gesperrtem Gerät · Bildschirm aus · sichere Ausgabe: nein · Bildschirmaufnahme gesperrt · …“. */
@Composable
private fun umstaende(s: Zielsitzung): String {
    val teile = listOfNotNull(
        when (s.gesperrt) {
            true -> stringResource(R.string.w_bu_gesperrt)
            false -> stringResource(R.string.w_bu_entsperrt)
            null -> null
        },
        stringResource(R.string.w_bu_bildschirm_aus).takeIf { s.gesperrt == true && s.aus == true },
        if (s.art == Displayart.AUFNAHME) null else stringResource(R.string.w_bu_sicher, ja(s.sicher)),
        stringResource(R.string.w_bu_n5_kurz).takeIf { s.n5 == true },
        stringResource(ergebnis(s)),
    )
    return teile.joinToString(" · ")
}

private fun ergebnis(s: Zielsitzung): Int = when (s.stufe) {
    Meldestufe.GEFAHR -> R.string.w_bu_gemeldet_gefahr
    Meldestufe.WARNUNG -> R.string.w_bu_gemeldet_warnung
    Meldestufe.HINWEIS -> R.string.w_bu_hinweis
    null -> when (s.grund) {
        Ohnemeldung.GRUNDLINIE -> R.string.w_bu_grundlinie
        Ohnemeldung.VERTRAUT -> R.string.w_bu_ist_vertraut
        Ohnemeldung.SCHON_GEMELDET -> R.string.w_bu_schon_gemeldet
        Ohnemeldung.KURZ -> R.string.w_bu_kurz
        null -> R.string.w_bu_nicht
    }
}

private fun groesse(b: Int?, h: Int?): String? = if (b != null && h != null) "$b × $h" else null

@Composable
private fun ja(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_bu_ja
        false -> R.string.w_bu_nein
        null -> R.string.w_bu_unbekannt
    },
)

@Composable
private fun an(b: Boolean?): String = stringResource(
    when (b) {
        true -> R.string.w_bu_an
        false -> R.string.w_bu_aus
        null -> R.string.w_bu_nicht_lesbar
    },
)
