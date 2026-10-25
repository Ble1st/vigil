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
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.waechter.Bluetoothkennung
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Herkunftsbefund
import de.ble1st.vigil.kern.waechter.Herkunftsmerkmal
import de.ble1st.vigil.kern.waechter.Scanstatus
import de.ble1st.vigil.kern.waechter.Trackerbilanz
import de.ble1st.vigil.kern.waechter.Trackerliste
import de.ble1st.vigil.kern.waechter.Trackermerkmal
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung

/**
 * Reine Auswertung der Grundlinien von Installer-Herkunft, Bluetooth-Kopplung und Tracker-Scan für Zustand und
 * Detail (16.10.2026) – die Merkmale stehen in `Grundlinie.namen` (`:kern`, `Herkunftsmerkmal`/`Trackermerkmal`).
 */
object Herkunftsanzeige {
    /**
     * Wächter mit eigener Zustandsauswertung statt „n gemeldet / n bekannt“ – seit 1.1.0 auch die Eingriffswerkzeuge
     * (`Eingriffsanzeige`).
     */
    val EIGENE_LAGE: Set<Waechter> =
        setOf(Waechter.INSTALLER_HERKUNFT, Waechter.TRACKER_SCAN, Waechter.EINGRIFFSWERKZEUGE)

    fun zustand(w: Waechter, g: Grundlinie): Waechterzustand = when (w) {
        Waechter.TRACKER_SCAN -> trackerZustand(g)
        Waechter.EINGRIFFSWERKZEUGE -> Eingriffsanzeige.zustand(g)
        else -> installerZustand(g)
    }

    /** Offene Apps der Installer-Herkunft: Paket → Merkmal (nur gültige Merkmale), sortiert. */
    fun offen(g: Grundlinie): List<Pair<String, Herkunftsmerkmal>> =
        g.gemeldet.sorted().mapNotNull { p -> g.namen[p]?.let(Herkunftsmerkmal::lesen)?.let { p to it } }

    fun alle(g: Grundlinie): List<Pair<String, Herkunftsmerkmal>> =
        g.namen.toSortedMap().mapNotNull { (p, t) -> Herkunftsmerkmal.lesen(t)?.let { p to it } }

    /** Offener Wechsel ⇒ WARNUNG, nur fremde Herkunft ⇒ HINWEIS, sonst in Ordnung (Zahl der Apps). */
    fun installerZustand(g: Grundlinie): Waechterzustand {
        val offen = offen(g)
        val wechsel = offen.count { Herkunftsbefund.GEWECHSELT in it.second.offen }
        return when {
            wechsel > 0 -> Waechterzustand.gezaehlt(StatusStufe.WARNUNG, R.plurals.w_zustand_installer_wechsel, wechsel)
            offen.isNotEmpty() ->
                Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_installer_fremd, offen.size)
            else -> Waechterzustand(StatusStufe.OK, R.string.w_zustand_ok, g.namen.size)
        }
    }

    /** Apps mit Trackern ⇒ HINWEIS (nie WARNUNG: ein Fund ist kein Angriff); Ausstehendes/Ungeprüftes sichtbar. */
    fun trackerZustand(g: Grundlinie): Waechterzustand {
        val b = Trackerbilanz.aus(g)
        return when {
            b.mitTrackern > 0 ->
                Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_tracker, b.mitTrackern)
            b.ausstehend > 0 -> Waechterzustand(StatusStufe.HINWEIS, R.string.w_zustand_tracker_laeuft, b.ausstehend)
            b.nichtGeprueft > 0 ->
                Waechterzustand.gezaehlt(StatusStufe.HINWEIS, R.plurals.w_zustand_tracker_ungeprueft, b.nichtGeprueft)
            else -> Waechterzustand.gezaehlt(StatusStufe.OK, R.plurals.w_zustand_tracker_keine, b.apps)
        }
    }

    /** Tracker-Merkmale je Paket, sortiert. */
    fun tracker(g: Grundlinie): List<Pair<String, Trackermerkmal>> =
        g.namen.toSortedMap().mapNotNull { (p, t) -> Trackermerkmal.lesen(t)?.let { p to it } }
}

/** Ein Abschnitt mit höchstens [Waechterlogik.GRUNDLINIE_KURZ] Zeilen und „… und n weitere“. */
@Composable
private fun <T> GekuerzteListe(titel: String, eintraege: List<T>, tag: String, zeile: @Composable (T) -> Unit) {
    ListenAbschnitt(titel = titel, modifier = Modifier.testTag(tag)) {
        eintraege.take(Waechterlogik.GRUNDLINIE_KURZ).forEachIndexed { i, e ->
            if (i > 0) Trennlinie()
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) { zeile(e) }
        }
        if (eintraege.size > Waechterlogik.GRUNDLINIE_KURZ) {
            Text(
                stringResource(R.string.w_weitere, eintraege.size - Waechterlogik.GRUNDLINIE_KURZ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun installer(paket: String?): String = paket ?: stringResource(R.string.w_installer_keiner)

/** Installer-Herkunft: offene Apps mit „Als bekannt bestätigen“ (PIN) und alle Nutzer-Apps mit Installer. */
@Composable
fun InstallerDetail(z: WaechterZustand, bestaetigen: (Waechter, String) -> Unit) {
    val g = z.lage?.grundlinien?.von(Waechter.INSTALLER_HERKUNFT) ?: return
    val offen = Herkunftsanzeige.offen(g)
    val tag = Modifier.testTag("installer_offen")
    ListenAbschnitt(titel = stringResource(R.string.w_installer_offen), modifier = tag) {
        if (offen.isEmpty()) {
            Text(stringResource(R.string.w_installer_offen_keine), style = MaterialTheme.typography.bodyMedium)
        }
        offen.forEachIndexed { i, (paket, m) ->
            if (i > 0) Trennlinie()
            Column(Modifier.fillMaxWidth().padding(vertical = VigilAbstand.xs)) {
                Text(paket, style = VigilTypo.code)
                val text = if (Herkunftsbefund.GEWECHSELT in m.offen) {
                    stringResource(R.string.w_installer_wechsel, installer(m.grundlinie), installer(m.jetzt))
                } else {
                    stringResource(R.string.w_installer_fremd, installer(m.grundlinie))
                }
                Text(text, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = { bestaetigen(Waechter.INSTALLER_HERKUNFT, paket) },
                    enabled = !z.laeuft,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)
                        .testTag("bestaetigen_$paket"),
                ) { Text(stringResource(R.string.w_installer_bestaetigen)) }
            }
        }
        if (offen.isNotEmpty()) {
            Text(stringResource(R.string.w_installer_bestaetigen_hinweis), style = MaterialTheme.typography.bodySmall)
        }
    }
    val alle = Herkunftsanzeige.alle(g)
    GekuerzteListe(stringResource(R.string.w_installer_alle, alle.size), alle, "installer_alle") { (paket, m) ->
        val i = installer(m.jetzt ?: m.grundlinie)
        Text(
            stringResource(
                if (m.bestaetigt) R.string.w_installer_bestaetigt_eintrag else R.string.w_installer_eintrag,
                paket,
                i,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Bluetooth-Kopplung: Anzahl und Kurzkennungen – nie Name oder Adresse (die stehen nirgends in Vigil). */
@Composable
fun BluetoothDetail(z: WaechterZustand) {
    val g = z.lage?.grundlinien?.von(Waechter.BLUETOOTH_KOPPLUNG) ?: return
    val geraete = g.gemeldet.sorted().map { it to true } + g.bekannt.sorted().map { it to false }
    val titel = stringResource(R.string.w_bt_titel, geraete.size, zeit(g.gesetztWandMs))
    GekuerzteListe(titel, geraete, "bt_geraete") { (schluessel, neu) ->
        val kurz = Bluetoothkennung.kurz(schluessel)
        Text(
            stringResource(if (neu) R.string.w_bt_geraet_neu else R.string.w_bt_geraet, kurz),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (geraete.isEmpty()) Text(stringResource(R.string.w_bt_keine), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.w_bt_erklaerung), style = MaterialTheme.typography.bodySmall)
}

/** Tracker-Scan: Bilanz, Apps mit Tracker-Namen und Kategorien, nicht geprüfte Apps, Quelle der Liste. */
@Composable
fun TrackerDetail(z: WaechterZustand) {
    val g = z.lage?.grundlinien?.von(Waechter.TRACKER_SCAN) ?: return
    val b = Trackerbilanz.aus(g)
    val alle = Herkunftsanzeige.tracker(g)
    ListenAbschnitt(titel = stringResource(R.string.w_tk_bilanz_titel), modifier = Modifier.testTag("tracker_bilanz")) {
        Text(
            stringResource(
                R.string.w_tk_bilanz,
                b.mitTrackern,
                pluralStringResource(R.plurals.w_tk_nutzerapps, b.apps, b.apps),
                pluralStringResource(R.plurals.w_tk_signaturen, b.signaturen, b.signaturen),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (b.nichtGeprueft > 0) {
            Text(
                stringResource(R.string.w_tk_nicht_geprueft, b.zuGross, b.unlesbar, b.ausstehend),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    val mit = alle.filter { it.second.status == Scanstatus.GEPRUEFT && it.second.ids.isNotEmpty() }
    if (mit.isNotEmpty()) {
        GekuerzteListe(stringResource(R.string.w_tk_apps), mit, "tracker_apps") { (paket, m) ->
            val signaturen = m.ids.mapNotNull(Trackerliste::zu).sortedBy { it.name }
            val k = Kernuebersetzung.uebersetzer()
            Text(paket, style = VigilTypo.code)
            Text(signaturen.joinToString(" · ") { k(it.name) }, style = MaterialTheme.typography.bodyMedium)
            val kategorien = signaturen.map { it.kategorie }.distinct().sorted()
            Text(
                kategorien.map { stringResource(Kerntexte.trackerkategorie(it)) }.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val ohne = alle.filter { it.second.status != Scanstatus.GEPRUEFT }
    if (ohne.isNotEmpty()) {
        GekuerzteListe(stringResource(R.string.w_tk_ungeprueft_titel), ohne, "tracker_ungeprueft") { (paket, m) ->
            val grund = when (m.status) {
                Scanstatus.ZU_GROSS, Scanstatus.ZEITLIMIT -> R.string.w_tk_zu_gross
                Scanstatus.UNLESBAR -> R.string.w_tk_unlesbar
                Scanstatus.AUSSTEHEND, Scanstatus.GEPRUEFT -> R.string.w_tk_ausstehend
            }
            Text("$paket – ${stringResource(grund)}", style = MaterialTheme.typography.bodyMedium)
        }
    }
    Text(
        pluralStringResource(R.plurals.w_tk_quelle, Trackerliste.ALLE.size, Trackerliste.ALLE.size),
        style = MaterialTheme.typography.bodySmall,
    )
}
