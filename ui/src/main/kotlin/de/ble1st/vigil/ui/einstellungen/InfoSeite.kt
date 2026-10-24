package de.ble1st.vigil.ui.einstellungen

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.StatusBadge
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.betrieb.ErweiterterSchutz
import de.ble1st.vigil.kern.betrieb.Signaturstatus
import de.ble1st.vigil.kern.waechter.Schluesselattestierung
import de.ble1st.vigil.kern.waechter.Schluesselstufe
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.kernText
import de.ble1st.vigil.ui.schutz.Wertzeile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Betriebslage für die Seite `Info` (M7): Signatur-Selbstprüfung #59 (E-98), Backup-Dienst, Erweiterter Schutz
 * (Android 16, nur gelesen), Keystore-Stufe,
 * Selbstschutz #62 (beide Teile zurückgelesen), letzte auffällige Prozessenden #60. Ohne Geheimnis.
 *
 * @property fingerabdruckKurz eigener Signatur-SHA-256, gekürzt; [releaseKurz] der hinterlegte (E-98), `null` = keiner.
 * @property backup `isBackupServiceEnabled`: `false` = aus (gut), `true` = an (prüfen), `null` = nicht lesbar.
 * @property selbstschutz (Stopp erzwingen gesperrt, Deinstallation gesperrt), `null` = nicht lesbar.
 * @property keystoreStufe Keystore-Stufe des Protokollschlüssels (`TEE`/`STRONGBOX`/`SOFTWARE`/…).
 * @property attestierung V-02: gespeicherter Attestierungszustand aus der Attestierungsablage (schlägt die
 *   Ableitung aus [keystoreStufe]); `null`/UNBEKANNT = kein Datensatz (V1-Schlüssel) bzw. nicht gelesen – dann
 *   Ableitung (siehe [Schluesselattestierung.ausStufeText]).
 */
data class Betriebsbild(
    val signatur: Signaturstatus,
    val integritaet: List<String>,
    val fingerabdruckKurz: String,
    val releaseKurz: String?,
    val backup: Boolean?,
    val keystoreStufe: String?,
    val selbstschutz: Pair<Boolean, Boolean>?,
    val selbstschutzImSoll: Boolean,
    val prozessenden: List<String>,
    /** Android 16: Erweiterter Schutz (nur gelesen, M7 Dl. 2). */
    val erweiterterSchutz: ErweiterterSchutz = ErweiterterSchutz.UNLESBAR,
    /** V-02: gespeicherter Attestierungszustand (Attestierungsablage); `null` = nicht gelesen. */
    val attestierung: Schluesselattestierung? = null,
    /** Speicher-Tagging (MTE), nur gelesen (`MteLeser` in `:waechter`); Vorgabe: nicht lesbar. */
    val mte: Speichertagging = Speichertagging.UNLESBAR,
)

/**
 * Speicher-Tagging (MTE) für die Seite Info – gleiche Namen wie `Mtestand` in `:waechter` (`:app` übersetzt per
 * Name). Vigil setzt `setMtePolicy` nie (feature-recherche C-06: der Core-M6 hat kein MTE).
 */
enum class Speichertagging { ERZWUNGEN, UNTERSTUETZT, NICHT_UNTERSTUETZT, UNLESBAR }

/** Was die Seite `Info` braucht; `:app` implementiert es. */
interface InfoAbhaengigkeiten : EinstellungenAbhaengigkeiten {
    suspend fun betriebsbild(): Betriebsbild?
}

/** Zustand der Seite Info: [lage] Version/Commit/Build, [betrieb] Betriebslage; `null` = wird gelesen/unlesbar. */
data class InfoZustand(val lage: Einstellungslage? = null, val betrieb: Betriebsbild? = null)

/** Seite `Info`: liest beides beim Öffnen und bei jeder Rückkehr. */
class InfoViewModel(private val abh: InfoAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(InfoZustand())
    val stand: StateFlow<InfoZustand> = zustand.asStateFlow()

    fun laden() {
        viewModelScope.launch { zustand.value = InfoZustand(abh.einstellungslage(), abh.betriebsbild()) }
    }
}

/** Route `Info` (Plan §3.4; M3 Dl. 3 Grundfassung, M7 Selbstprüfung, Backup, Keystore, Selbstschutz, Prozessenden). */
@Composable
fun InfoSeite(vm: InfoViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    InfoInhalt(z.lage, zurueck, z.betrieb)
}

/** Version, versionCode, Commit, Build-Typ, Betriebslage, Module, Lizenzen – ohne Geheimnis. */
@Composable
fun InfoInhalt(l: Einstellungslage?, zurueck: (() -> Unit)?, b: Betriebsbild? = null) {
    VigilSeite(titel = stringResource(R.string.seite_info), zurueck = zurueck) {
        if (l == null) {
            Text(stringResource(R.string.einst_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        ListenAbschnitt(titel = stringResource(R.string.einst_info)) {
            Wertzeile(stringResource(R.string.info_version_name), l.versionName.ifEmpty { l.version })
            Trennlinie()
            Wertzeile(stringResource(R.string.info_version_code), l.versionCode.toString())
            Trennlinie()
            Wertzeile(stringResource(R.string.einst_commit), l.commit, code = true)
            Trennlinie()
            Wertzeile(stringResource(R.string.info_build), buildtypText(l.buildTyp))
        }
        ListenAbschnitt(titel = stringResource(R.string.info_datenschutz)) {
            Text(stringResource(R.string.info_datenschutz_text), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.info_datenschutz_loeschen), style = MaterialTheme.typography.bodyMedium)
        }
        if (b != null) {
            SignaturAbschnitt(b)
            BetriebAbschnitt(b)
            ListenAbschnitt(titel = stringResource(R.string.info_enden)) {
                if (b.prozessenden.isEmpty()) {
                    Text(stringResource(R.string.info_enden_keine), style = MaterialTheme.typography.bodyMedium)
                }
                b.prozessenden.forEach { Text(kernText(it), style = MaterialTheme.typography.bodyMedium) }
            }
        }
        ListenAbschnitt(titel = stringResource(R.string.info_module)) {
            Text(stringResource(R.string.info_module_text), style = MaterialTheme.typography.bodyMedium)
        }
        ListenAbschnitt(titel = stringResource(R.string.info_lizenzen)) {
            Text(stringResource(R.string.info_lizenzen_text), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SignaturAbschnitt(b: Betriebsbild) {
    ListenAbschnitt(titel = stringResource(R.string.info_signatur)) {
        val stufe = when (b.signatur) {
            Signaturstatus.PASST -> StatusStufe.OK
            Signaturstatus.FREMD -> StatusStufe.GEFAHR
            Signaturstatus.NICHT_GEPRUEFT, Signaturstatus.KEIN_FINGERABDRUCK -> StatusStufe.HINWEIS
            Signaturstatus.UNGUELTIG_HINTERLEGT, Signaturstatus.UNLESBAR -> StatusStufe.WARNUNG
        }
        StatusBadge(stufe, text = kernText(b.signatur.text), modifier = Modifier.testTag("info_signatur"))
        Wertzeile(stringResource(R.string.info_fingerabdruck), b.fingerabdruckKurz, code = true)
        Trennlinie()
        Wertzeile(
            stringResource(R.string.info_release_fingerabdruck),
            b.releaseKurz ?: stringResource(R.string.info_release_keiner),
            code = b.releaseKurz != null,
        )
        b.integritaet.forEach { Text(kernText(it), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun BetriebAbschnitt(b: Betriebsbild) {
    ListenAbschnitt(titel = stringResource(R.string.info_betrieb)) {
        Wertzeile(
            stringResource(R.string.info_backup),
            stringResource(
                when (b.backup) {
                    false -> R.string.info_backup_aus
                    true -> R.string.info_backup_an
                    null -> R.string.nicht_lesbar
                },
            ),
        )
        Trennlinie()
        // B-3: Zustand in der Sprache der Oberfläche (vorher „nicht verfügbar (Android 15)“ in Englisch).
        Wertzeile(stringResource(R.string.info_erweiterter_schutz), kernText(b.erweiterterSchutz.text))
        Trennlinie()
        Wertzeile(
            stringResource(R.string.info_mte),
            stringResource(
                when (b.mte) {
                    Speichertagging.ERZWUNGEN -> R.string.info_mte_erzwungen
                    Speichertagging.UNTERSTUETZT -> R.string.info_mte_unterstuetzt
                    Speichertagging.NICHT_UNTERSTUETZT -> R.string.info_mte_nicht
                    Speichertagging.UNLESBAR -> R.string.nicht_lesbar
                },
            ),
        )
        Text(stringResource(R.string.info_mte_text), style = MaterialTheme.typography.bodyMedium)
        Trennlinie()
        Wertzeile(stringResource(R.string.info_keystore), keystoreStufeText(b.keystoreStufe))
        Trennlinie()
        Wertzeile(stringResource(R.string.info_attestierung), attestierungsText(b))
        Trennlinie()
        Wertzeile(
            stringResource(R.string.info_selbstschutz),
            when (val s = b.selbstschutz) {
                null -> stringResource(R.string.nicht_lesbar)
                else -> stringResource(
                    R.string.info_selbstschutz_wert,
                    stringResource(if (s.first) R.string.info_gesperrt else R.string.info_frei),
                    stringResource(if (s.second) R.string.info_gesperrt else R.string.info_frei),
                    stringResource(if (b.selbstschutzImSoll) R.string.info_im_soll else R.string.info_nicht_im_soll),
                )
            },
        )
    }
}

/**
 * V-02: Anzeige des Attestierungszustands des Protokollschlüssels. **Gespeicherter Datensatz zuerst** (bei der
 * Erzeugung gegen den Google Hardware Attestation Root verifiziert, in der Attestierungsablage gespeichert) –
 * erst ohne Datensatz (V1-Schlüssel) oder unlesbar die Ableitung aus der Keystore-Stufe: Software (Emulator,
 * Geräte ohne TEE/StrongBox) ist „nicht attestierbar“, TEE/StrongBox „attestiert“. Nicht attestierbar bei
 * TEE/StrongBox heißt: das Gerät liefert keine Attestierungskette (Core-M6: HMAC-Schlüssel, gemessen 10.10.2026).
 */
@Composable
private fun attestierungsText(b: Betriebsbild): String {
    val zustand = when (b.attestierung) {
        Schluesselattestierung.ATTESTIERT, Schluesselattestierung.NICHT_ATTESTIERBAR -> b.attestierung
        Schluesselattestierung.UNBEKANNT, null -> Schluesselattestierung.ausStufeText(b.keystoreStufe)
    }
    return when (zustand) {
        Schluesselattestierung.ATTESTIERT -> stringResource(R.string.info_attest_attestiert)
        Schluesselattestierung.NICHT_ATTESTIERBAR -> if (b.keystoreStufe == "SOFTWARE") {
            stringResource(R.string.info_attest_nicht)
        } else {
            stringResource(R.string.info_attest_nicht_tee, stufeKurz(b.keystoreStufe))
        }
        Schluesselattestierung.UNBEKANNT -> stringResource(R.string.nicht_lesbar)
    }
}

/**
 * D-3 (Emulator-Nachtest 2, 24.10.2026): Keystore-Stufe in der Sprache der Oberfläche statt des rohen Werts aus
 * `:daten` (`TEE`/`STRONGBOX`/`SOFTWARE`/`UNBEKANNT(n)`, [Schluesselstufe]); `null` = nicht lesbar. Vollständiges
 * `when` ohne `else`: eine neue Stufe bricht den Bau, bis sie einen Text hat.
 */
@Composable
fun keystoreStufeText(stufe: String?): String {
    if (stufe == null) return stringResource(R.string.nicht_lesbar)
    return when (Schluesselstufe.entries.firstOrNull { it.name == stufe } ?: Schluesselstufe.UNBEKANNT) {
        Schluesselstufe.STRONGBOX -> stringResource(R.string.info_stufe_strongbox)
        Schluesselstufe.TEE -> stringResource(R.string.info_stufe_tee)
        Schluesselstufe.SOFTWARE -> stringResource(R.string.info_stufe_software)
        Schluesselstufe.UNBEKANNT ->
            stringResource(R.string.info_stufe_unbekannt, stufe.substringAfter('(', "").removeSuffix(")").ifEmpty {
                "?"
            })
    }
}

/**
 * Kurzname der Stufe im Satz „nicht attestierbar (Stufe …)“ – dort nur TEE/StrongBox/unbekannt, als Kennung wie im
 * Datenblatt („TEE“, „StrongBox“), nie der Enum-Name `STRONGBOX` (D-3).
 */
fun stufeKurz(stufe: String?): String = when (stufe) {
    null -> "–"
    Schluesselstufe.STRONGBOX.name -> "StrongBox"
    else -> stufe
}

/**
 * C-5 (Emulator-Nachtest 24.10.2026): Build-Typ der Seite Info in der Sprache der Oberfläche. `:app` liefert nur den
 * Namen (`BuildConfig.BUILD_TYPE`); die Prüfbauten tragen ihren Warnhinweis hier (vorher deutscher Klartext aus
 * `:app`). `debug` und `release` bleiben der Name, Unbekanntes geht durch die Übersetzung der Kern-Texte.
 */
@Composable
fun buildtypText(typ: String): String = when (typ) {
    "r8test" -> stringResource(R.string.info_build_r8test)
    "updateProbe" -> stringResource(R.string.info_build_probe)
    else -> kernText(typ)
}
