package de.ble1st.vigil.ui.schutz.apps

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.kern.waechter.AppBewerter
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appregelzeile
import de.ble1st.vigil.kern.waechter.Appregister
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Rechtetexte
import de.ble1st.vigil.ui.schutz.Appzeile

/** Setzt [regel] (bei Rechten mit [parameter] = Rechtename) auf den Zielzustand; der Pfad entscheidet über die PIN. */
typealias Regelsetzer = (regel: Appregel, parameter: String?, ziel: Appzustand) -> Unit

/**
 * Die dynamische Detailseite einer App **aus dem Register** (`kern/waechter/Appregister`): je Regel eine Zeile mit
 * Zustand (Erlaubt/Verboten/Standard, Wort + Form), Quelle (Geerbt/Überschrieben), Konflikt-Chip bei Abweichung und
 * den Aktionen, die jetzt möglich sind. Geschützte Apps (L3) bekommen keine Verschärfung angeboten. Seit dem
 * Pro-App-Menü auch **Mobilfunkdaten** (jede App) und **Browser härten** (nur Chromium-Browser).
 */
@Composable
fun Regelabschnitte(app: Appzeile, laeuft: Boolean, setzen: Regelsetzer) {
    val zeilen = Appregister.zeilen(app.alsSicht())
    ListenAbschnitt(titel = stringResource(R.string.apps_aktivitaet)) {
        zeilen.filter { it.regel == Appregel.AUSFUEHREN }.forEach { z ->
            Regelzeile(z, stringResource(R.string.apps_regel_ausfuehren), laeuft, setzen)
            Ausfuehrenhinweise(app, z)
        }
    }
    ListenAbschnitt(titel = stringResource(R.string.apps_rechte)) {
        val rechte = zeilen.filter { it.regel == Appregel.RECHT }
        if (rechte.isEmpty()) {
            Text(stringResource(R.string.apps_rechte_keine), style = MaterialTheme.typography.bodyMedium)
        }
        rechte.forEachIndexed { i, z ->
            if (i > 0) Trennlinie()
            val recht = z.parameter.orEmpty()
            val stand = when (recht) {
                in app.entzogen -> R.string.apps_recht_entzogen
                in app.gewaehrt -> R.string.apps_recht_gewaehrt
                in app.zurueckgegeben -> R.string.apps_recht_zurueckgegeben
                else -> R.string.apps_recht_angefordert
            }
            // K-1 (Feature-Test 3, 1.1.3): das Recht mit Namen („Kamera“), die Android-Kennung („CAMERA“) als Zusatz.
            Regelzeile(z, Rechtetexte.name(recht), laeuft, setzen, kennung = AppBewerter.kurz(recht), info = stand)
        }
        if (app.vertraut) Hinweis(R.string.apps_vertraut_rechte)
        if (app.system) Hinweis(R.string.proapp_system_rechte, "system_rechte")
        if (rechte.isNotEmpty()) Hinweis(R.string.apps_regel_recht_hinweis)
    }
    ListenAbschnitt(titel = stringResource(R.string.apps_regel_vertrauen)) {
        zeilen.filter { it.regel == Appregel.VERTRAUEN }.forEach { z ->
            Regelzeile(z, stringResource(R.string.apps_regel_vertrauen), laeuft, setzen)
        }
        Hinweis(R.string.apps_regel_vertrauen_hinweis)
    }
    ProAppAbschnitte(zeilen, laeuft, setzen)
}

/** Pro-App-Menü: Mobilfunkdaten (jede App) und „Browser härten“ (nur wenn das Register eine Browser-Zeile liefert). */
@Composable
private fun ProAppAbschnitte(zeilen: List<Appregelzeile>, laeuft: Boolean, setzen: Regelsetzer) {
    ListenAbschnitt(titel = stringResource(R.string.proapp_mobildaten)) {
        zeilen.filter { it.regel == Appregel.MOBILDATEN }.forEach { z ->
            Regelzeile(z, stringResource(R.string.proapp_mobildaten_regel), laeuft, setzen)
        }
        Hinweis(R.string.proapp_mobildaten_hinweis, "mobildaten_hinweis")
    }
    // Nur bei unterstützten Chromium-Browsern liefert das Register eine Browser-Zeile.
    val browser = zeilen.filter { it.regel == Appregel.BROWSER }
    if (browser.isNotEmpty()) {
        ListenAbschnitt(titel = stringResource(R.string.proapp_browser)) {
            browser.forEach { z -> Regelzeile(z, stringResource(R.string.proapp_browser_regel), laeuft, setzen) }
            Hinweis(R.string.proapp_browser_hinweis)
            Hinweis(R.string.proapp_browser_hinweis_wirkung, "browser_hinweis")
        }
    }
}

/** Hinweise unter „Ausführen“: geschützt (L3), System-App (Warnung vor dem Pausieren), fremd pausiert. */
@Composable
private fun Ausfuehrenhinweise(app: Appzeile, z: Appregelzeile) {
    if (app.geschuetzt) Hinweis(R.string.apps_geschuetzt, "geschuetzt")
    if (app.system && !app.geschuetzt) Hinweis(R.string.proapp_system_pausieren, "system_hinweis")
    if (z.zustand == Appzustand.VERBOTEN && !app.vonVigilPausiert) Hinweis(R.string.apps_fremd_pausiert)
    Hinweis(R.string.apps_regel_ausfuehren_hinweis)
}

@Composable
private fun Hinweis(@StringRes text: Int, tag: String? = null) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(vertical = VigilAbstand.xs).let { m -> if (tag != null) m.testTag(tag) else m },
    )
}

@Composable
private fun Regelzeile(
    z: Appregelzeile,
    titel: String,
    laeuft: Boolean,
    setzen: Regelsetzer,
    kennung: String? = null,
    @StringRes info: Int? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = VigilAbstand.s).testTag(Appregeltexte.zeilenTag(z)),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        Text(titel, style = MaterialTheme.typography.titleSmall)
        kennung?.let { Text(it, style = VigilTypo.code) }
        StatusBadge(stufe = stufe(z.zustand), text = stringResource(Appregeltexte.zustand(z.regel, z.zustand)))
        Text(stringResource(Appregeltexte.quelle(z)), style = MaterialTheme.typography.bodySmall)
        // Rechte: was Android meldet (von Vigil entzogen, gewährt, nur angefordert) – getrennt vom Soll-Zustand.
        info?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        if (z.abweichend) {
            StatusBadge(
                stufe = StatusStufe.WARNUNG,
                text = stringResource(R.string.apps_filter_abweichung),
                modifier = Modifier.testTag("abweichung_${Appregeltexte.zeilenTag(z)}"),
            )
            Text(stringResource(R.string.apps_abweichung), style = MaterialTheme.typography.bodySmall)
        }
        z.waehlbar.sorted().forEach { ziel -> Aktion(z, ziel, titel, laeuft, setzen) }
    }
}

@Composable
private fun Aktion(z: Appregelzeile, ziel: Appzustand, titel: String, laeuft: Boolean, setzen: Regelsetzer) {
    val text = Appregeltexte.aktion(z, ziel) ?: return
    val beschreibung = stringResource(R.string.apps_aktion_beschreibung, titel, stringResource(text))
    OutlinedButton(
        onClick = { setzen(z.regel, z.parameter, ziel) },
        enabled = !laeuft,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.trefferMin)
            .semantics { contentDescription = beschreibung }
            .testTag(Appregeltexte.aktionsTag(z, ziel)),
    ) { Text(stringResource(text)) }
}

private fun stufe(z: Appzustand): StatusStufe = when (z) {
    Appzustand.ERLAUBT -> StatusStufe.OK
    Appzustand.VERBOTEN -> StatusStufe.GESPERRT
    Appzustand.STANDARD -> StatusStufe.HINWEIS
}
