package de.ble1st.vigil.kern.selbsttest

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.ports.Massnahmen
import de.ble1st.vigil.kern.ports.Massnahmenluecken
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle

/** Ein eingebauter Goldfall: Anfrage und Fakten mit dem einzig richtigen Urteil (aus den Warden-Vektoren). */
data class Goldfall(val name: String, val anfrage: Anfrage, val fakten: Fakten, val erwartet: Urteil)

/** Ergebnis des Selbsttests. */
sealed interface Selbsttestergebnis {
    data object Bestanden : Selbsttestergebnis

    data class Gescheitert(val gruende: List<String>) : Selbsttestergebnis
}

/**
 * Port: Stand des Selbsttests für den Änderungspfad (`:laufzeit` führt ihn beim Start aus, M4/M6). `false` =
 * gescheitert **oder noch nicht gelaufen** – dann verweigert der Pfad jede Verschärfung am Gerät (fail-closed),
 * Lockerungen bleiben möglich (Plan §5.4 #64).
 */
fun interface SelbsttestStand {
    fun bestanden(): Boolean
}

/**
 * Prüfstellen-Selbsttest (Plan §5.4 #64, Rest von Warden `Guard.NATIVE_KERN`): beim Start alle [GOLDFAELLE]
 * (mindestens einer je Code, 19 Codes, dazu zwei Erlaubt-Fälle gegen eine Prüfstelle, die alles verweigert)
 * und der Katalog↔Maßnahmen-Abgleich über den Port [Massnahmen]. Scheitert er: Ausfall-Meldung (M6) und
 * fail-closed im Änderungspfad ([SelbsttestStand]). Kein zweiter Kern, kein Notbetrieb.
 */
object Selbsttest {
    private const val JETZT = 1_800_000_000_000L
    private const val TAG = 86_400_000L
    private const val GBOARD = "com.google.android.inputmethod.latin"
    private const val SWIFTKEY = "com.touchtype.swiftkey"
    private const val NOTFALL = "com.android.emergency"
    private const val FREMD = "org.example.spiel"
    private const val ZWEI = 2
    private val TRIO = ids("debugging", "factory_reset", "safe_boot")
    private val KIOSK_SETZT = ids("factory_reset", "safe_boot")

    /** Grundfakten der Goldfälle (wie die Warden-Vektoren: PIN + Codes, frischer Export, Gboard). */
    val GRUND: Fakten = Fakten(
        katalogAktiv = emptySet(), kioskEigene = emptySet(), codesUebrig = 3, letzterExportWandMs = JETZT - TAG,
        jetztWandMs = JETZT, pinGesetzt = true, pinSpeicherLesbar = true, biometrieKlasse3 = false,
        displaysperre = true, aktiveIme = GBOARD, imeAllowlist = setOf(GBOARD),
        launcher = "com.sec.android.app.launcher", dialer = "com.samsung.android.dialer",
        eigenesPaket = "de.ble1st.vigil", installer = "com.google.android.packageinstaller",
        notrufBestaetigt = false, apm = null, komplexitaetNeueSperre = null, notfallPakete = emptySet(),
        systemImes = setOf(GBOARD), mobileDatenAn = true, flugmodusAn = false, simBereit = true,
        notfallRechteFehlen = emptySet(), frpKonten = null,
        // keine Selbstupdate-Session offen (sonst verweigert L7 jede Installationssperre)
        selbstupdateOffen = false,
    )

    private fun neu(vararg werte: String) = Aenderung(emptySet(), ids(*werte))

    private fun verweigert(c: List<Pruefcode>, b: Set<String>, a: Int = ZWEI) = Urteil.Verweigert(c, b, a)

    private fun bestaetigt(c: Pruefcode, b: Set<String>, a: Int = ZWEI, wort: String? = null) =
        Urteil.Bestaetigung(listOf(c), wort, b, a)

    private fun namen(vararg werte: String) = werte.toSortedSet()

    private fun kiosk(strenge: KioskStrenge, fremd: String? = null, kachel: Boolean = false) =
        Anfrage.KioskScharf(strenge, KIOSK_SETZT, fremd, kachel)

    private val TRIO_NAMEN = TRIO.mapTo(sortedSetOf()) { it.wert }
    private val TRIO_EINZELN = Anfrage.Einzeln(Aenderung(ids("factory_reset", "safe_boot"), TRIO))

    /** Die Goldfälle (Quelle: Warden `testvectors/gate`, Name in Klammern). */
    val GOLDFAELLE: List<Goldfall> = listOf(
        Goldfall(
            "L1 Trio ohne Codes (l1_katalog_ohne_codes_verweigert)", TRIO_EINZELN, GRUND.copy(codesUebrig = 0),
            verweigert(listOf(Pruefcode.L1_TRIO_KEINE_CODES), TRIO_NAMEN, 1),
        ),
        Goldfall(
            "L1 Trio nie exportiert (l1_katalog_nie_exportiert_verweigert)", TRIO_EINZELN,
            GRUND.copy(letzterExportWandMs = null), verweigert(listOf(Pruefcode.L1_TRIO_EXPORT_ALT), TRIO_NAMEN),
        ),
        Goldfall(
            "L1 Profil vervollständigt Trio (l1_profil_vervollstaendigt_wort)",
            Anfrage.Profil(Aenderung(ids("camera_dpm"), TRIO)), GRUND,
            bestaetigt(Pruefcode.L1_TRIO_BESTAETIGEN, TRIO_NAMEN, wort = BESTAETIGUNGSWORT),
        ),
        Goldfall(
            "L1 ADB als Reaktion (l1_adb_regel_verweigert)", Anfrage.Reaktion(neu("debugging")), GRUND,
            verweigert(listOf(Pruefcode.L1_ADB_BESTAETIGEN), namen("debugging")),
        ),
        Goldfall(
            "L2A ohne PIN (l2_ohne_pin_verweigert)", kiosk(KioskStrenge.SCHNELL), GRUND.copy(pinGesetzt = false),
            verweigert(listOf(Pruefcode.L2A_PIN_SPEICHER, Pruefcode.L2B_ZU_WENIG_AUSSTIEGE), emptySet(), 1),
        ),
        Goldfall(
            "L2B nur PIN (l2_fast_nur_pin_bestaetigen)", kiosk(KioskStrenge.SCHNELL), GRUND.copy(codesUebrig = 0),
            bestaetigt(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, emptySet(), 1),
        ),
        Goldfall(
            "L2C streng ohne Notruf (l2_streng_ohne_notruf_bestaetigen)", kiosk(KioskStrenge.STRENG), GRUND,
            bestaetigt(Pruefcode.L2C_NOTRUF_UNBESTAETIGT, emptySet()),
        ),
        Goldfall(
            "L2D fremde App (l2_fremde_app_unzulaessig)", kiosk(KioskStrenge.STANDARD, FREMD), GRUND,
            verweigert(listOf(Pruefcode.L2D_FREMD_APP), emptySet()),
        ),
        Goldfall(
            "L3 Notfallpaket (l3_notfall_paket_pausieren_verweigert)", Anfrage.PaketeSperren(setOf(NOTFALL)),
            GRUND.copy(notfallPakete = setOf(NOTFALL)),
            verweigert(listOf(Pruefcode.L3_KRITISCHES_PAKET), namen(NOTFALL)),
        ),
        Goldfall(
            "L4 Tastatur fehlt (l4_tastatur_fehlt_verweigert)", Anfrage.Einzeln(neu("accessibility_ime_allowlist")),
            GRUND.copy(aktiveIme = SWIFTKEY),
            verweigert(listOf(Pruefcode.L4_IME_FEHLT), namen("accessibility_ime_allowlist")),
        ),
        Goldfall(
            "L4 keine System-IME (l4_regel_ohne_system_ime_verweigert)",
            Anfrage.Reaktion(neu("accessibility_ime_allowlist")),
            GRUND.copy(aktiveIme = SWIFTKEY, imeAllowlist = setOf(SWIFTKEY), systemImes = emptySet()),
            verweigert(listOf(Pruefcode.L4_KEINE_SYSTEM_IME), namen("accessibility_ime_allowlist")),
        ),
        Goldfall(
            "L5 Netzweg unbelegt (l5_wlan_schalter_fakten_fehlen_verweigert)", Anfrage.Einzeln(neu("wifi_state")),
            GRUND.copy(mobileDatenAn = null), verweigert(listOf(Pruefcode.L5_KEIN_NETZWEG), namen("wifi_state")),
        ),
        Goldfall(
            "L6 neue Sperre nötig (l6_komplexitaet_neue_sperre_noetig)",
            Anfrage.Einzeln(neu("required_password_complexity")), GRUND.copy(komplexitaetNeueSperre = true),
            bestaetigt(Pruefcode.L6_KOMPLEXITAET, namen("required_password_complexity")),
        ),
        Goldfall(
            "L7 Selbstschutz zur Installsperre (l7_selbstschutz_zur_installsperre_bestaetigen)",
            Anfrage.Einzeln(Aenderung(ids("install_apps"), ids("install_apps", "self_protection"))),
            GRUND.copy(katalogAktiv = ids("install_apps")),
            bestaetigt(Pruefcode.L7_UPDATE_WEG, namen("install_apps", "self_protection")),
        ),
        Goldfall(
            "L7 Installsperre als Reaktion (l7_install_regel_verweigert)", Anfrage.Reaktion(neu("install_apps")),
            GRUND, verweigert(listOf(Pruefcode.L7_INSTALL_SPERRE), namen("install_apps")),
        ),
        Goldfall(
            "L8 Uhr als Reaktion (l8_regel_uhr_verweigert)", Anfrage.Reaktion(neu("config_date_time")), GRUND,
            verweigert(listOf(Pruefcode.L8_UHR), namen("config_date_time")),
        ),
        Goldfall(
            "L11 Notfall-App ohne Recht (l11_regel_verweigert)", Anfrage.Reaktion(neu("permission_policy_auto_deny")),
            GRUND.copy(notfallRechteFehlen = setOf("com.crosscall.xtrack")),
            verweigert(listOf(Pruefcode.L11_NOTFALL_OHNE_FREIGABE), namen("permission_policy_auto_deny")),
        ),
        Goldfall(
            "Fakten unlesbar (l3_notfall_pakete_fehlen_verweigert)", Anfrage.PaketeSperren(setOf(FREMD)),
            GRUND.copy(notfallPakete = null), verweigert(listOf(Pruefcode.FAKTEN_UNLESBAR), emptySet()),
        ),
        Goldfall(
            "Kachel ohne Rückfrage (l2_kachel_bestaetigen_wird_verweigern)",
            kiosk(KioskStrenge.SCHNELL, kachel = true), GRUND.copy(codesUebrig = 0),
            verweigert(listOf(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Pruefcode.KACHEL_NUR_IN_APP), emptySet(), 1),
        ),
        Goldfall(
            "Lockerung immer erlaubt", Anfrage.Einzeln(Aenderung(TRIO, emptySet())),
            GRUND.copy(codesUebrig = null, notfallPakete = null, systemImes = null), Urteil.Erlaubt(1),
        ),
        Goldfall(
            "Abgleich ohne L1-Frische (E-24)", Anfrage.Abgleich(Aenderung(ids("factory_reset", "safe_boot"), TRIO)),
            GRUND.copy(codesUebrig = 0, letzterExportWandMs = null), Urteil.Erlaubt(1),
        ),
    )

    /**
     * Führt den Selbsttest aus. [bewerten] ist nur für Tests austauschbar (eine absichtlich falsche Prüfstelle
     * muss scheitern). Wirft nie: jede Ausnahme ist ein Grund.
     */
    fun ausfuehren(
        massnahmen: Massnahmen,
        bewerten: (Anfrage, Fakten) -> Urteil = Pruefstelle::bewerten,
    ): Selbsttestergebnis {
        val gruende = GOLDFAELLE.mapNotNull { g ->
            val ist = runCatching { bewerten(g.anfrage, g.fakten) }
            when {
                ist.isFailure -> "${g.name}: Ausnahme ${ist.exceptionOrNull()?.javaClass?.simpleName}"
                ist.getOrNull() != g.erwartet -> "${g.name}: ${ist.getOrNull()} statt ${g.erwartet}"
                else -> null
            }
        } + abdeckung() + massnahmen(massnahmen)
        return if (gruende.isEmpty()) Selbsttestergebnis.Bestanden else Selbsttestergebnis.Gescheitert(gruende)
    }

    private fun abdeckung(): List<String> {
        val fehlt = Pruefcode.entries - GOLDFAELLE.flatMap { it.erwartet.codes }.toSet()
        return if (fehlt.isEmpty()) emptyList() else listOf("Codes ohne Goldfall: ${fehlt.sorted()}")
    }

    private fun massnahmen(m: Massnahmen): List<String> {
        val l = runCatching { Massnahmenluecken.pruefen(m) }.getOrElse {
            return listOf("Maßnahmen nicht lesbar (${it.javaClass.simpleName})")
        }
        return listOfNotNull(
            l.ohneMassnahme.takeIf { it.isNotEmpty() }?.let { "Katalog-IDs ohne Maßnahme: ${it.sorted()}" },
            l.ohneKatalog.takeIf { it.isNotEmpty() }?.let { "Maßnahmen ohne Katalog-ID: ${it.sorted()}" },
            l.doppelt.takeIf { it.isNotEmpty() }?.let { "doppelte Maßnahmen: ${it.sorted()}" },
            l.falscheWirkung.takeIf { it.isNotEmpty() }?.let { "falsche Wirkungsart: ${it.sorted()}" },
        )
    }
}
