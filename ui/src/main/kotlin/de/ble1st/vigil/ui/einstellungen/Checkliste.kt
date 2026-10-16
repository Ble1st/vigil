package de.ble1st.vigil.ui.einstellungen

import android.provider.Settings
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.ble1st.vigil.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * N20: ein Punkt der **Selbstauskunft** – nicht lesbar für eine App (`isIccLockEnabled` ist `@SystemApi`, die
 * Diebstahlschutz-Funktionen und Play Protect sind Google-Dienste ohne DPM-API). [schluessel] steht so in
 * `checkliste.json` und ändert sich nie; [aktion] ist ein Standard-Intent der Einstellungen (`null` = kein Knopf).
 */
enum class Pruefpunkt(
    val schluessel: String,
    @param:StringRes val titel: Int,
    @param:StringRes val text: Int,
    val aktion: String?,
) {
    SIM_PIN(
        "sim_pin",
        R.string.checkliste_sim_pin,
        R.string.checkliste_sim_pin_text,
        Settings.ACTION_SECURITY_SETTINGS,
    ),
    DIEBSTAHL(
        "theft_detection_lock",
        R.string.checkliste_diebstahl,
        R.string.checkliste_diebstahl_text,
        Settings.ACTION_SECURITY_SETTINGS,
    ),
    OFFLINE(
        "offline_device_lock",
        R.string.checkliste_offline,
        R.string.checkliste_offline_text,
        Settings.ACTION_SECURITY_SETTINGS,
    ),
    IDENTITAET(
        "identity_check",
        R.string.checkliste_identitaet,
        R.string.checkliste_identitaet_text,
        Settings.ACTION_SECURITY_SETTINGS,
    ),
    PLAY_PROTECT(
        "play_protect",
        R.string.checkliste_play_protect,
        R.string.checkliste_play_protect_text,
        Settings.ACTION_SECURITY_SETTINGS,
    ),
    CODES("codes_verwahrt", R.string.checkliste_codes, R.string.checkliste_codes_text, null),
}

/**
 * Lage der Checkliste „Gerät prüfen“ (N20). Befunde: `true` = an (Befund), `false` = aus, `null` = nicht lesbar.
 *
 * @property erledigt Selbstauskunft: [Pruefpunkt.schluessel] → Zeitpunkt (Wanduhr) des Abhakens, nur erledigte Punkte;
 *   `null` = Speicher nicht lesbar (alle Punkte gelten als offen).
 */
data class Checklistenlage(
    val passwoerterSichtbar: Boolean?,
    val entwickleroptionen: Boolean?,
    val usbDebugging: Boolean?,
    val erledigt: Map<String, Long>?,
) {
    fun erledigtAm(p: Pruefpunkt): Long? = erledigt?.get(p.schluessel)

    /**
     * Offene Punkte (fail-closed: „nicht lesbar“ zählt als offen). USB-Debugging zählt nicht – das meldet schon der
     * Wächter USB-Debugging, die Checkliste erinnert nicht doppelt.
     */
    val offen: Int
        get() = listOf(passwoerterSichtbar, entwickleroptionen).count { it != false } +
            Pruefpunkt.entries.count { erledigtAm(it) == null }
}

/**
 * Was die Seite „Gerät prüfen“ braucht; `:app` implementiert es (Leser `GeraetepruefungLeser` in `:waechter`,
 * Speicher `Checklistenspeicher` in `:daten`). Die Vorgaben antworten „nicht lesbar“ bzw. „nicht gespeichert“, bis
 * `:app` verdrahtet ist.
 */
interface ChecklisteAbhaengigkeiten {
    /** `null` = gar nicht lesbar. */
    suspend fun checklistenlage(): Checklistenlage? = null

    /** Einen Punkt der Selbstauskunft abhaken bzw. zurücknehmen (ohne PIN: keine Sicherheitswirkung). */
    suspend fun checklisteAbhaken(schluessel: String, erledigt: Boolean): Boolean = false
}

/** Zustand der Seite „Gerät prüfen“; [gelesen] = mindestens einmal gelesen ([lage] `null` danach = nicht lesbar). */
data class ChecklisteZustand(
    val lage: Checklistenlage? = null,
    val gelesen: Boolean = false,
    @param:StringRes val meldung: Int? = null,
)

/** Seite „Gerät prüfen“: liest beim Öffnen und bei jeder Rückkehr (etwa aus den Einstellungen) neu. */
class ChecklisteViewModel(private val abh: ChecklisteAbhaengigkeiten) : ViewModel() {
    private val zustand = MutableStateFlow(ChecklisteZustand())
    val stand: StateFlow<ChecklisteZustand> = zustand.asStateFlow()

    fun laden() {
        viewModelScope.launch { neuLesen() }
    }

    fun abhaken(p: Pruefpunkt, erledigt: Boolean) {
        viewModelScope.launch {
            val ok = abh.checklisteAbhaken(p.schluessel, erledigt)
            zustand.update { it.copy(meldung = if (ok) null else R.string.checkliste_speichern_fehler) }
            neuLesen()
        }
    }

    /** Der Einstellungs-Intent ließ sich nicht starten (keine passende Activity, gesperrt). */
    fun oeffnenFehlgeschlagen() = zustand.update { it.copy(meldung = R.string.checkliste_oeffnen_fehler) }

    private suspend fun neuLesen() {
        val l = abh.checklistenlage()
        zustand.update { it.copy(lage = l, gelesen = true) }
    }
}
