package de.ble1st.vigil.ui.einstellungen

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.nutzer.Leihnutzerergebnis
import de.ble1st.vigil.kern.nutzer.Leihnutzerhindernis
import de.ble1st.vigil.kern.nutzer.Leihnutzerregel
import de.ble1st.vigil.kern.nutzer.Leihnutzerschritt
import de.ble1st.vigil.kern.nutzer.Leihnutzerstart
import de.ble1st.vigil.kern.nutzer.Leihnutzerstatus
import de.ble1st.vigil.kern.nutzer.Leihnutzerurteil
import de.ble1st.vigil.kern.nutzer.Nutzerlage
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Antwort auf „Leihnutzer starten“: die PIN-Prüfung und – nur bei bestandener PIN – das Ergebnis des Starts. */
data class Leihnutzerantwort(val antwort: Pinantwort, val ergebnis: Leihnutzerergebnis?)

/**
 * Was die Seite „Leihnutzer“ braucht; `:app` implementiert es (`Leihnutzerdienst`). Gestartet wird nur mit frischer
 * PIN im selben Vorgang (`Nachweisstelle.mitPin`) – ohne Biometrie und ohne Code: wer das Gerät hält, soll nicht in
 * einen Nutzer wechseln können, in dem Vigil nichts mehr sieht.
 */
interface LeihnutzerAbhaengigkeiten : NachweisAbhaengigkeiten {
    /** Vorgabe (nicht verdrahtet): nicht lesbar – die Seite bietet dann keinen Start an (fail-closed). */
    suspend fun leihnutzerlage(): Nutzerlage = Leihnutzerstart.UNLESBAR

    /** Vorgabe (nicht verdrahtet): nicht prüfbar, nichts gestartet; [pin] wird überschrieben. */
    suspend fun leihnutzerMitPin(pin: CharArray, name: String): Leihnutzerantwort {
        pin.fill('\u0000')
        return Leihnutzerantwort(Pinantwort.NichtPruefbar, null)
    }
}

/** Zustand der Seite: [lage] `null` = wird gelesen; [ergebnis] des letzten Starts (bis zum nächsten Versuch). */
data class LeihnutzerZustand(
    val lage: Nutzerlage? = null,
    val name: String = Leihnutzerregel.NAME_VORGABE,
    val ergebnis: Leihnutzerergebnis? = null,
) {
    /** Das Urteil zu Lage und Name (der Knopf ist nur bei [Leihnutzerurteil.Erlaubt] aktiv). */
    val urteil: Leihnutzerurteil? get() = lage?.let { Leihnutzerregel.pruefen(it, name) }
}

/** Seite „Leihnutzer“: liest die Lage, startet mit PIN, zeigt das Ergebnis. */
class LeihnutzerViewModel(private val abh: LeihnutzerAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(LeihnutzerZustand())
    val stand: StateFlow<LeihnutzerZustand> = zustand.asStateFlow()
    val schutz: Boolean get() = abh.bildschirmschutz

    val fluss = Nachweisfluss(abh, viewModelScope) { laden() }

    fun laden() {
        viewModelScope.launch {
            val l = abh.leihnutzerlage()
            zustand.update { it.copy(lage = l) }
        }
    }

    fun name(neu: String) {
        zustand.update { it.copy(name = neu.take(EINGABE_MAX), ergebnis = null) }
    }

    /** Nur bei erlaubtem Urteil: PIN-Dialog, dann der Start im selben Vorgang. */
    fun starten() {
        val z = zustand.value
        if (z.urteil !is Leihnutzerurteil.Erlaubt) return
        zustand.update { it.copy(ergebnis = null) }
        fluss.mitPin { pin ->
            val a = abh.leihnutzerMitPin(pin, z.name)
            a.ergebnis?.let { e -> zustand.update { it.copy(ergebnis = e) } }
            a.antwort
        }
    }

    private companion object {
        /** Eingabe begrenzen (das Urteil meldet „zu lang“ schon ab [Leihnutzerregel.NAME_MAX] + 1). */
        const val EINGABE_MAX = Leihnutzerregel.NAME_MAX * 2
    }
}

/** Route `Leihnutzer` mit ViewModel. */
@Composable
fun LeihnutzerSeite(vm: LeihnutzerViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    LeihnutzerInhalt(z, zurueck, vm::name, vm::starten)
    NachweisDialoge(vm.fluss, vm.schutz)
}

/**
 * „Leihnutzer“: Erklärung, Stand (keiner/vorhanden/aktiv), Name (Vorgabe „Gast“), Knopf „Leihnutzer starten“ mit PIN,
 * Hinweis zum Rückweg. Was nicht geht, steht als „Nicht möglich – Vigil änderte nichts: …“ da, der Knopf bleibt aus.
 */
@Composable
fun LeihnutzerInhalt(z: LeihnutzerZustand, zurueck: (() -> Unit)?, name: (String) -> Unit, starten: () -> Unit) {
    VigilSeite(titel = stringResource(R.string.seite_leihnutzer), zurueck = zurueck) {
        Text(stringResource(R.string.ln_text), style = MaterialTheme.typography.bodyLarge)
        val l = z.lage
        if (l == null) {
            Text(stringResource(R.string.ln_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        StatusBanner(
            if (l.status == Leihnutzerstatus.KEINER) StatusStufe.OK else StatusStufe.HINWEIS,
            stringResource(statusText(l.status)),
            modifier = Modifier.testTag("ln_status"),
        )
        Ergebnis(z.ergebnis)
        val urteil = z.urteil
        OutlinedTextField(
            value = z.name,
            onValueChange = name,
            label = { Text(stringResource(R.string.ln_name)) },
            singleLine = true,
            isError = (urteil as? Leihnutzerurteil.Nicht)?.hindernis == Leihnutzerhindernis.NAME_UNGUELTIG,
            supportingText = {
                val max = Leihnutzerregel.NAME_MAX
                Text(pluralStringResource(R.plurals.ln_name_hinweis, max, max))
            },
            modifier = Modifier.fillMaxWidth().testTag("ln_name"),
        )
        if (urteil is Leihnutzerurteil.Nicht) {
            StatusBanner(
                StatusStufe.WARNUNG,
                stringResource(R.string.ln_nicht_moeglich, stringResource(hindernisText(urteil.hindernis))),
                modifier = Modifier.testTag("ln_hindernis"),
            )
        }
        Button(
            onClick = starten,
            enabled = urteil is Leihnutzerurteil.Erlaubt,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("ln_starten"),
        ) {
            val wechseln = (urteil as? Leihnutzerurteil.Erlaubt)?.schritt == Leihnutzerschritt.WECHSELN
            Text(stringResource(if (wechseln) R.string.ln_knopf_wechseln else R.string.ln_knopf))
        }
        VigilKarte {
            Text(stringResource(R.string.ln_rueckweg_titel), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.ln_rueckweg), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.ln_schutz), style = MaterialTheme.typography.bodyMedium)
            if (l.addUserImSoll == true) {
                Text(stringResource(R.string.ln_add_user), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Rückmeldung zum letzten Start. */
@Composable
private fun Ergebnis(e: Leihnutzerergebnis?) {
    when (e) {
        null -> Unit
        is Leihnutzerergebnis.Gestartet -> StatusBanner(
            StatusStufe.OK,
            stringResource(if (e.angelegt) R.string.ln_gestartet_neu else R.string.ln_gestartet),
            modifier = Modifier.testTag("ln_ergebnis"),
        )
        Leihnutzerergebnis.AngelegtOhneWechsel -> StatusBanner(
            StatusStufe.WARNUNG,
            stringResource(R.string.ln_ohne_wechsel),
            modifier = Modifier.testTag("ln_ergebnis"),
        )
        is Leihnutzerergebnis.NichtMoeglich -> StatusBanner(
            StatusStufe.WARNUNG,
            stringResource(R.string.ln_nicht_moeglich, stringResource(hindernisText(e.hindernis))),
            modifier = Modifier.testTag("ln_ergebnis"),
            text = e.detail?.let { stringResource(R.string.ln_detail, it) },
        )
    }
}

@StringRes
private fun statusText(s: Leihnutzerstatus?): Int = when (s) {
    Leihnutzerstatus.KEINER -> R.string.ln_status_keiner
    Leihnutzerstatus.VORHANDEN -> R.string.ln_status_vorhanden
    Leihnutzerstatus.AKTIV -> R.string.ln_status_aktiv
    Leihnutzerstatus.FREMD -> R.string.ln_status_fremd
    null -> R.string.ln_status_unlesbar
}

@StringRes
internal fun hindernisText(h: Leihnutzerhindernis): Int = when (h) {
    Leihnutzerhindernis.LAGE_UNLESBAR -> R.string.ln_h_unlesbar
    Leihnutzerhindernis.KEIN_DEVICE_OWNER -> R.string.ln_h_kein_do
    Leihnutzerhindernis.NICHT_HAUPTNUTZER -> R.string.ln_h_nicht_hauptnutzer
    Leihnutzerhindernis.KEIN_MEHRNUTZER -> R.string.ln_h_kein_mehrnutzer
    Leihnutzerhindernis.NUTZERLIMIT -> R.string.ln_h_limit
    Leihnutzerhindernis.ANDERER_NUTZER -> R.string.ln_h_anderer
    Leihnutzerhindernis.NUTZERWECHSEL_GESPERRT -> R.string.ln_h_wechsel_gesperrt
    Leihnutzerhindernis.KIOSK_AKTIV -> R.string.ln_h_kiosk
    Leihnutzerhindernis.NAME_UNGUELTIG -> R.string.ln_h_name
    Leihnutzerhindernis.SYSTEM_ABGELEHNT -> R.string.ln_h_system
    Leihnutzerhindernis.WECHSEL_ABGELEHNT -> R.string.ln_h_wechsel
}

/**
 * Was Vigil **im Leihnutzer selbst** zeigt (dort ist Vigil nur Profile Owner und läuft ohne Betrieb): kurz, was dieser
 * Nutzer ist und wie man zurückkommt. Keine Schalter, keine Daten des Hauptnutzers.
 */
@Composable
fun LeihnutzerGastSeite() {
    VigilSeite(titel = stringResource(R.string.seite_leihnutzer)) {
        StatusBanner(
            StatusStufe.HINWEIS,
            stringResource(R.string.ln_gast_titel),
            text = stringResource(R.string.ln_gast_text),
        )
        Text(stringResource(R.string.ln_rueckweg), style = MaterialTheme.typography.bodyLarge)
    }
}
