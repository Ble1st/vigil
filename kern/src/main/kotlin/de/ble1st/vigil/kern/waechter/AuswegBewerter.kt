package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle

/** Die Auswege aus einer Aussperrung (Warden `sentinel/ExitHealthWatch.kt`, Inventur #67). */
enum class Ausweg(val titel: String, val gezaehlt: Boolean) {
    PIN("Vigil-PIN", true),
    CODES("Wiederherstellungscodes", true),
    BIOMETRIE("Biometrie (Klasse 3)", true),
    DISPLAYSPERRE_NOTWEG("Displaysperre-Notweg", true),

    /** Kein Ausstieg, aber Voraussetzung des L1-Trios (Export ≤ 7 Tage) – angezeigt, nicht gezählt. */
    EXPORT("Export der letzten 7 Tage (für das L1-Trio)", false),
}

/** Zustand eines Auswegs. */
enum class Auswegzustand { OK, FEHLT, UNLESBAR }

/** Keystore-Stufe des Protokollschlüssels (E-45). */
enum class Schluesselstufe { STRONGBOX, TEE, SOFTWARE, UNBEKANNT }

/**
 * **V-02: Attestierungszustand der App-Schlüssel** (Android Key Attestation gegen den Google Hardware
 * Attestation Root, verifiziert und gespeichert in `:daten`):
 * * [ATTESTIERT] – die Zertifikatskette des Schlüssels endet bei einer gepinnten Google-Wurzel und echoet
 *   die Challenge (TEE/StrongBox, bei der Erzeugung verifiziert).
 * * [NICHT_ATTESTIERBAR] – keine Hardware-Attestierung möglich oder Prüfung fehlgeschlagen (Software-Schlüssel,
 *   Emulator, Geräte ohne TEE/StrongBox) ⇒ bestehende WARNUNG-Stufe, kein Absturz, kein Ausfall.
 * * [UNBEKANNT] – kein gespeicherter Datensatz (V1-Schlüssel, vor V-02 ohne Challenge erzeugt) oder unlesbar.
 */
enum class Schluesselattestierung {
    ATTESTIERT,
    NICHT_ATTESTIERBAR,
    UNBEKANNT;

    companion object {
        /**
         * Aus der Keystore-Stufe als Text (`:daten` `AndroidSchluesselquelle.stufe`): `SOFTWARE` ⇒ nicht
         * attestierbar, `TEE`/`STRONGBOX` ⇒ attestiert (bei der Erzeugung mit Challenge verifiziert), sonst
         * unbekannt.
         */
        fun ausStufeText(stufe: String?): Schluesselattestierung = when (stufe) {
            "TEE", "STRONGBOX" -> ATTESTIERT
            "SOFTWARE" -> NICHT_ATTESTIERBAR
            else -> UNBEKANNT
        }
    }
}

/**
 * V-02: Ableitung des Attestierungszustands aus der Keystore-Stufe – Software-Schlüssel können keine
 * Google-Wurzel-Kette liefern, TEE/StrongBox-Schlüssel werden seit V-02 bei der Erzeugung verifiziert.
 * `null` (Stufe unlesbar) und [Schluesselstufe.UNBEKANNT] ⇒ [Schluesselattestierung.UNBEKANNT].
 */
fun Schluesselstufe?.attestierung(): Schluesselattestierung = when (this) {
    Schluesselstufe.TEE, Schluesselstufe.STRONGBOX -> Schluesselattestierung.ATTESTIERT
    Schluesselstufe.SOFTWARE -> Schluesselattestierung.NICHT_ATTESTIERBAR
    Schluesselstufe.UNBEKANNT, null -> Schluesselattestierung.UNBEKANNT
}

/**
 * Was der Ausweg-Bewerter liest (gesammelt in `:app`, alles darf unlesbar sein = `null`).
 *
 * @property biometrieSchluessel Vigils Biometrie-Schlüssel gültig (Nachweis eingerichtet und nicht durch eine neue
 *   Biometrie entwertet); `false` nimmt den Biometrie-Ausweg weg, `null` = keine Aussage (zählt wie L2).
 * @property protokollSchreibbar E-29: ohne schreibbares Protokoll keine Änderung.
 * @property protokollSchluessel E-38/E-45: `vigil_protokoll_sig` signiert (vor 0.9.3 HMAC ⇒ nach dem Update
 *   „veraltet“, bis der Ausweg die Kette migriert).
 * @property attestierung V-02: gespeicherter Attestierungszustand (aus der Attestierungsablage); `null` = nicht
 *   gelesen, dann leitet der Bewerter den Zustand aus [schluesselstufe] ab.
 */
data class Auswegfakten(
    val fakten: Fakten?,
    val biometrieSchluessel: Boolean?,
    val protokollSchreibbar: Boolean?,
    val protokollSchluessel: Boolean?,
    val schluesselstufe: Schluesselstufe?,
    val attestierung: Schluesselattestierung? = null,
)

/**
 * Ergebnis: Zustand je Ausweg, die Zahl der **prüfbaren Ausstiege** (gleiche Zählung wie L2), die Mängel und
 * der V-02-Attestierungszustand. [stufe] `WARNUNG` = Wächter „rot“ (ein **Zustand**, kein Ausfall – der Bewerter
 * selbst lief).
 */
data class Auswegbefund(
    val je: Map<Ausweg, Auswegzustand>,
    val pruefbar: Int,
    val maengel: List<String>,
    val attestierung: Schluesselattestierung = Schluesselattestierung.UNBEKANNT,
    /**
     * Anzeige-Gründe je Ausweg, wo „fehlt“ allein täuscht (nur bei FEHLT): Biometrie ohne Klasse 3 ist eine
     * Geräte-Eigenschaft, der Displaysperre-Notweg zählt erst bei beschädigtem PIN-Speicher (Core-M6, 10.10.2026).
     */
    val gruende: Map<Ausweg, String> = emptyMap(),
) {
    val stufe: Meldestufe? get() = if (maengel.isEmpty()) null else Meldestufe.WARNUNG

    /** Merkmal für „einmal je Verschlechterung melden“ (sortierte Mängel). */
    val merkmal: String get() = maengel.sorted().joinToString(" | ")

    /** Lage-Zeile der Startseite (nur bei zu wenig Auswegen), sonst `null`. */
    val lagezeile: String? get() = if (pruefbar < AuswegBewerter.MINDESTENS) "Ausweg: nur $pruefbar prüfbar" else null

    val text: String
        get() = "$pruefbar Auswege prüfbar" + if (maengel.isEmpty()) "" else " – " + maengel.joinToString("; ")
}

/**
 * **Ausweg-Bewerter #67** (Plan §4.5, §5.4, Review §1.4) – rein. Zählt die prüfbaren Ausstiege **wie die Prüfstelle
 * L2** ([Pruefstelle.ausstiege]: PIN gesetzt + Speicher lesbar, Codes ≥ 1, Biometrie Klasse 3, Displaysperre-Notweg
 * nur bei beschädigtem PIN-Speicher ohne Biometrie); Vigils Biometrie-Schlüssel fließt als Fakt ein (ungültig ⇒ kein
 * Biometrie-Ausweg, dieselbe Zählung mit dem angepassten Fakt). Der Export ≤ 7 Tage wird gezeigt, nicht gezählt.
 *
 * Befund ab **WARNUNG** (Zustand, nie Ausfall, keine Ereignisart), wenn weniger als [MINDESTENS] Auswege prüfbar sind,
 * das Protokoll nicht schreibbar ist (E-29), der Protokollschlüssel fehlt oder veraltet ist (E-38/E-45 – nach dem
 * Update auf 0.9.3 steht die HMAC-Kette bis zur Migration) oder der Schlüssel nur in Software liegt bzw. nicht
 * attestierbar ist (E-45, V-02 – am Emulator erwartet).
 *
 * **V-02 Attestierung:** der Zustand [Schluesselattestierung] kommt als Fakt aus der Attestierungsablage (`:daten`);
 * fehlt er, leitet der Bewerter ihn aus der Keystore-Stufe ab. `NICHT_ATTESTIERBAR` (Software, Emulator, Geräte ohne
 * TEE/StrongBox) ist derselbe Mangel wie E-45 ⇒ bestehende WARNUNG-Stufe, kein Absturz, kein Ausfall. `UNBEKANNT`
 * (V1-Schlüssel ohne Datensatz) und `ATTESTIERT` erzeugen keinen Mangel.
 */
object AuswegBewerter {
    /** Wie L2B: mindestens zwei prüfbare Ausstiege. */
    const val MINDESTENS: Int = 2

    /** Export-Frische des L1-Trios. */
    const val EXPORT_TAGE: Long = 7
    private const val TAG_MS: Long = 24L * 60 * 60 * 1000

    fun bewerten(a: Auswegfakten): Auswegbefund {
        val f = a.fakten?.let { if (a.biometrieSchluessel == false) it.copy(biometrieKlasse3 = false) else it }
        val je = if (f == null) Ausweg.entries.associateWith { Auswegzustand.UNLESBAR } else zustaende(f)
        val pruefbar = f?.let(Pruefstelle::ausstiege) ?: 0
        // V-02: gespeicherter Datensatz zuerst, sonst Ableitung aus der Keystore-Stufe.
        val attestierung = a.attestierung ?: a.schluesselstufe.attestierung()
        val maengel = listOfNotNull(
            "Fakten nicht lesbar".takeIf { f == null },
            "nur $pruefbar von mindestens $MINDESTENS Auswegen prüfbar".takeIf { f != null && pruefbar < MINDESTENS },
            "Protokoll nicht schreibbar (E-29: keine Änderung möglich)".takeIf { a.protokollSchreibbar == false },
            "Protokollschlüssel fehlt oder ist veraltet (E-38/E-45: Ausweg auf der Seite Export)"
                .takeIf { a.protokollSchluessel == false },
            "Schlüssel nicht attestierbar – ${e45Begruendung(a.schluesselstufe)}, kein Hardware-Nachweis (E-45)"
                .takeIf { attestierung == Schluesselattestierung.NICHT_ATTESTIERBAR },
        )
        // Anzeige-Gründe, wo „fehlt“ allein täuscht (Core-M6, 10.10.2026): Biometrie ohne Klasse 3 ist eine
        // Geräte-Eigenschaft, der Displaysperre-Notweg zählt erst bei beschädigtem PIN-Speicher.
        val gruende = buildMap {
            if (f?.biometrieKlasse3 == false) put(Ausweg.BIOMETRIE, "keine Klasse-3-Biometrie auf diesem Gerät")
            if (f?.pinSpeicherLesbar == true) put(Ausweg.DISPLAYSPERRE_NOTWEG, "nur bei beschädigtem PIN-Speicher")
        }
        return Auswegbefund(je, pruefbar, maengel, attestierung, gruende)
    }

    /**
     * E-45-Begründung je Keystore-Stufe: Software-Schlüssel können nie attestieren; bei TEE/StrongBox liefert
     * das Gerät keine Attestierungskette (Messung 10.10.2026, damals HMAC-Schlüssel: `getCertificateChain` leer;
     * asymmetrische Schlüssel attestieren dagegen gegen die Google-Wurzel – seit 0.9.3 ist der
     * Protokollschlüssel ECDSA, auf dem Core-M6 attestiert).
     */
    private fun e45Begruendung(stufe: Schluesselstufe?): String = when (stufe) {
        Schluesselstufe.SOFTWARE -> "nur Software"
        Schluesselstufe.TEE -> "Stufe TEE, aber das Gerät liefert keine Attestierungskette"
        Schluesselstufe.STRONGBOX -> "Stufe StrongBox, aber das Gerät liefert keine Attestierungskette"
        Schluesselstufe.UNBEKANNT, null -> "Stufe unbekannt, keine Attestierungskette"
    }

    /** Einmal je Verschlechterung melden: ein Mangel, der im zuletzt gemeldeten Merkmal noch nicht stand. */
    fun melden(b: Auswegbefund, gemeldet: String?): Boolean {
        val alt = gemeldet?.split(" | ")?.filter { it.isNotEmpty() }?.toSet().orEmpty()
        return b.maengel.any { it !in alt }
    }

    private fun zustaende(f: Fakten): Map<Ausweg, Auswegzustand> {
        val bio = f.biometrieKlasse3 == true
        fun z(ok: Boolean?): Auswegzustand = when (ok) {
            true -> Auswegzustand.OK
            false -> Auswegzustand.FEHLT
            null -> Auswegzustand.UNLESBAR
        }
        val pin = when (f.pinSpeicherLesbar) {
            null -> null
            else -> f.pinGesetzt && f.pinSpeicherLesbar
        }
        val notweg = when {
            f.pinSpeicherLesbar != false || bio -> false
            else -> f.displaysperre
        }
        val export = f.letzterExportWandMs?.let { f.jetztWandMs - it <= EXPORT_TAGE * TAG_MS } ?: false
        return mapOf(
            Ausweg.PIN to z(pin),
            Ausweg.CODES to z(f.codesUebrig?.let { it >= 1 }),
            Ausweg.BIOMETRIE to z(f.biometrieKlasse3),
            Ausweg.DISPLAYSPERRE_NOTWEG to z(notweg),
            Ausweg.EXPORT to z(export),
        )
    }
}
