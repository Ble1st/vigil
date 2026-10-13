package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.modell.KatalogId

// ---------------------------------------------------------------------------------------------------------------------
// #32 Fehlversuchs-Schutz (Warden `data/LoginWatchdog.kt`)
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Stand des Fehlversuchs-Schutzes #32 (persistent, `waechter/fehlversuche.json`; ein Neustart setzt ihn **nicht**
 * zurück – nur eine erfolgreiche Entsperrung).
 *
 * @property anzahl Fehlversuche in Folge an der Displaysperre.
 * @property schwelleGemeldet `FEHLVERSUCHE_SCHWELLE` ist für diese Folge schon mindestens einmal gemeldet (nur
 *   Anzeige; seit E-82 löst jeder weitere Fehlversuch über der Schwelle erneut aus).
 */
data class Fehlversuchsstand(
    val anzahl: Int = 0,
    val ersterWandMs: Long? = null,
    val schwelleGemeldet: Boolean = false,
)

/** Port: der gespeicherte [Fehlversuchsstand] (`:daten`). [lesen] wirft bei unlesbarer Datei. */
interface Fehlversuchsablage {
    fun lesen(): Fehlversuchsstand

    fun schreiben(s: Fehlversuchsstand): Result<Unit>
}

/** Ergebnis eines Fehlversuchs: neuer Stand und die Arten, die jetzt zu melden sind (in dieser Reihenfolge). */
data class Fehlversuchsbefund(val stand: Fehlversuchsstand, val arten: List<Ereignisart>)

/**
 * **Fehlversuchs-Regel** (rein, Warden `LoginWatchdog`): jeder Fehlversuch ⇒ `FEHLVERSUCH` (HINWEIS, E-63
 * protokolliert, nie gemeldet); **jeder** Fehlversuch mit Folge ≥ Schwelle ⇒ `FEHLVERSUCHE_SCHWELLE` (WARNUNG,
 * Reaktionstabelle Standard `NEUSTART_BFU`) – **E-82**: scheiterte der Neustart (Anruf, 10-min-Schutz), löst der
 * nächste Fehlversuch erneut aus, bis eine Entsperrung gelingt; den Schleifenschutz hält `Neustartregel`. Eine
 * erfolgreiche Entsperrung setzt die Folge zurück (Eigenschaft **PF-S1**). **Nie Löschen** (E-8).
 */
object Fehlversuchsregel {
    /** Warden `WardenSettings.LOCKSCREEN_FAILED_THRESHOLD`: 3/4/5/7/10, Standard 5. */
    const val STANDARD: Int = 5

    fun falsch(s: Fehlversuchsstand, schwelle: Int, wandMs: Long): Fehlversuchsbefund {
        val n = s.anzahl + 1
        val erreicht = n >= schwelle
        val neu = Fehlversuchsstand(n, s.ersterWandMs ?: wandMs, s.schwelleGemeldet || erreicht)
        val arten = listOf(Ereignisart.FEHLVERSUCH) +
            if (erreicht) listOf(Ereignisart.FEHLVERSUCHE_SCHWELLE) else emptyList()
        return Fehlversuchsbefund(neu, arten)
    }

    fun richtig(): Fehlversuchsstand = Fehlversuchsstand()
}

/**
 * **#32 Fehlversuchs-Schutz** (Signal `onPasswordFailed`/`onPasswordSucceeded`, Device-Admin-Rückrufe; immer aktiv,
 * die Wirkung steht in der Reaktionstabelle). Der Stand wird **vor** den Ereignissen gespeichert (die Schwelle
 * startet neu – danach läuft hier nichts mehr). [laufen] meldet nur den Stand (Dienststart, 6 h).
 */
class FehlversuchsWaechter(
    private val ablage: Fehlversuchsablage,
    private val schwelle: () -> Int,
    private val u: Waechterumgebung,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.FEHLVERSUCHE

    override fun laufen(): Laufbericht {
        val s = runCatching { ablage.lesen() }.getOrElse { return u.ausfall(waechter, "Zähler nicht lesbar") }
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${s.anzahl} Fehlversuche in Folge (Schwelle ${schwelleSicher()})")
    }

    /** `onPasswordFailed`: zählen, Ereignisse in die Pipeline. */
    fun falsch(): Laufbericht {
        val alt = runCatching { ablage.lesen() }
        // Unlesbarer Zähler: lieber ab der Schwelle weiterzählen als den Schutz still auszusetzen.
        val s = alt.getOrElse { Fehlversuchsstand(anzahl = schwelleSicher() - 1) }
        val b = Fehlversuchsregel.falsch(s, schwelleSicher(), u.uhr.wandMs())
        val gespeichert = ablage.schreiben(b.stand).isSuccess
        b.arten.forEach { art ->
            val nutzlast = mapOf(ANZAHL to b.stand.anzahl.toString(), TEXT to text(art, b.stand.anzahl))
            u.ereignis(Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, stufe(art)))
        }
        if (alt.isFailure || !gespeichert) return u.ausfall(waechter, "Zähler nicht lesbar oder nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, zaehltext(b.stand.anzahl), b.arten.size)
    }

    /** `onPasswordSucceeded`: Folge zurücksetzen (Zustandszeile nur, wenn es Fehlversuche gab). */
    fun richtig(): Laufbericht {
        val s = runCatching { ablage.lesen() }.getOrNull()
        val gespeichert = ablage.schreiben(Fehlversuchsregel.richtig()).isSuccess
        if (s == null || s.anzahl > 0) {
            u.zustand(waechter, "Erfolgreich entsperrt nach ${s?.anzahl ?: "?"} Fehlversuchen – Zähler zurückgesetzt")
        }
        if (!gespeichert) return u.ausfall(waechter, "Zähler nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "entsperrt, Zähler 0")
    }

    private fun schwelleSicher(): Int = runCatching(schwelle).getOrDefault(Fehlversuchsregel.STANDARD)

    /** M5-D2-Befund 2: über der Schwelle kein „6/5“, sondern „Fehlversuch 6 (über der Schwelle 5)“. */
    private fun zaehltext(n: Int): String {
        val s = schwelleSicher()
        return if (n <= s) "Fehlversuch $n/$s" else "Fehlversuch $n (über der Schwelle $s)"
    }

    private fun text(art: Ereignisart, n: Int): String = if (art == Ereignisart.FEHLVERSUCH) {
        "${zaehltext(n)} an der Displaysperre"
    } else {
        "$n Fehlversuche in Folge an der Displaysperre – Schwelle ${schwelleSicher()} erreicht"
    }

    companion object {
        /** Stufen laut Auftrag M5 Dl. 2: Fehlversuch HINWEIS, Schwelle WARNUNG. */
        fun stufe(art: Ereignisart): Meldestufe =
            if (art == Ereignisart.FEHLVERSUCH) Meldestufe.HINWEIS else Meldestufe.WARNUNG
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// #33 Displaysperre (Warden `sentinel/ScreenLockWatch.kt`)
// ---------------------------------------------------------------------------------------------------------------------

/**
 * Die Displaysperre jetzt: [sicher] = `KeyguardManager.isDeviceSecure`, [komplexitaet] = erreichte Stufe
 * (`DevicePolicyManager.getPasswordComplexity`, DPM-Konstanten [Sperrstufe]); `null` = nicht lesbar.
 */
data class Sperrlage(val sicher: Boolean?, val komplexitaet: Int?) {
    /** Keine Sperre (unsicher oder Komplexität NONE). */
    val keine: Boolean get() = sicher == false || komplexitaet == Sperrstufe.KEINE

    /** Es gibt eine Sperre (sicher oder Komplexität über NONE). */
    val vorhanden: Boolean get() = sicher == true || (komplexitaet ?: Sperrstufe.KEINE) > Sperrstufe.KEINE
}

/** DPM-Komplexitätsstufen (Werte der SDK-Konstanten `PASSWORD_COMPLEXITY_*`), aufsteigend. */
object Sperrstufe {
    const val KEINE: Int = 0
    const val NIEDRIG: Int = 0x10000
    const val MITTEL: Int = 0x30000
    const val HOCH: Int = 0x50000

    fun name(k: Int?): String = when {
        k == null -> "unbekannt"
        k >= HOCH -> "hoch"
        k >= MITTEL -> "mittel"
        k >= NIEDRIG -> "niedrig"
        else -> "keine"
    }
}

/**
 * Befund des Displaysperre-Bewerters: [stand] = neue Grundlinie (Unlesbares überschreibt sie nicht), [stufe]/[text] =
 * Ereignis `DISPLAYSPERRE_SCHWAECHER` (nur bei Verschlechterung), [zustand] = Zustandszeile ohne Ereignis.
 */
data class Sperrbefund(val stand: Sperrlage, val stufe: Meldestufe?, val text: String?, val zustand: String?)

/**
 * **Displaysperre-Bewerter** (rein, Warden `ScreenLockWatch.Pruefung`): erster Lauf = Grundlinie **= Ist, auch
 * „unsicher“** – ohne Ereignis, nur Zustand (am Emulator gibt es keine Sperre; ein Dauer-Alarm wäre falsch). Danach
 * nur bei **Verschlechterung**: Sperre entfernt ⇒ GEFAHR, Stufe gesunken (nicht auf NONE) ⇒ WARNUNG; eingerichtet
 * oder stärker ⇒ Zustand (Eigenschaft **PD-1**).
 */
object DisplaysperreBewerter {
    const val TEXT_ENTFERNT: String =
        "Displaysperre entfernt – Fehlversuchs-Schutz, USB-Sperre und Diebstahl-Sperre sind wirkungslos"
    const val TEXT_KEINE: String =
        "Keine Displaysperre eingerichtet – Fehlversuchs-Schutz, USB-Sperre und Diebstahl-Sperre sind wirkungslos"

    fun bewerten(alt: Sperrlage?, neu: Sperrlage): Sperrbefund {
        // Unlesbares übernimmt die Grundlinie – aber „keine Sperre“ legt beide Felder fest (sonst bliebe eine alte
        // Stufe stehen und jeder weitere Lauf meldete „entfernt“ erneut).
        val sicher = neu.sicher ?: if (neu.komplexitaet == Sperrstufe.KEINE) false else alt?.sicher
        val stufe = neu.komplexitaet ?: if (neu.sicher == false) Sperrstufe.KEINE else alt?.komplexitaet
        val gemerkt = Sperrlage(sicher, stufe)
        return when {
            alt == null -> Sperrbefund(gemerkt, null, null, "Grundlinie gesetzt: ${grundtext(neu, gemerkt)}")
            neu.keine && alt.vorhanden -> Sperrbefund(gemerkt, Meldestufe.GEFAHR, TEXT_ENTFERNT, null)
            else -> vergleichen(alt, neu, gemerkt)
        }
    }

    private fun grundtext(neu: Sperrlage, gemerkt: Sperrlage): String =
        if (neu.keine) TEXT_KEINE else beschreiben(gemerkt)

    /** Stufe gesunken ⇒ WARNUNG; gestiegen oder eingerichtet ⇒ Zustand; sonst nichts. */
    private fun vergleichen(alt: Sperrlage, neu: Sperrlage, gemerkt: Sperrlage): Sperrbefund {
        val a = alt.komplexitaet
        val n = neu.komplexitaet
        val pfeil = "${Sperrstufe.name(a)} → ${Sperrstufe.name(n)}"
        return when {
            a != null && n != null && n > Sperrstufe.KEINE && n < a ->
                Sperrbefund(gemerkt, Meldestufe.WARNUNG, "Displaysperre geschwächt: $pfeil", null)
            a != null && n != null && n > a -> {
                val wie = if (a == Sperrstufe.KEINE) "eingerichtet" else "verstärkt"
                Sperrbefund(gemerkt, null, null, "Displaysperre $wie: $pfeil")
            }
            neu.sicher == true && alt.sicher == false -> Sperrbefund(gemerkt, null, null, "Displaysperre eingerichtet")
            else -> Sperrbefund(gemerkt, null, null, null)
        }
    }

    fun beschreiben(l: Sperrlage): String = when (l.sicher) {
        false -> "keine Displaysperre"
        true -> "Displaysperre vorhanden, Stufe ${Sperrstufe.name(l.komplexitaet)}"
        null -> "Displaysperre unbekannt, Stufe ${Sperrstufe.name(l.komplexitaet)}"
    }

    /** Grundlinie ⇄ Wächter-Grundlinie (`waechter/grundlinien.json`, Schlüssel `sicher=…`, `stufe=…`). */
    fun alsGrundlinie(l: Sperrlage, wandMs: Long): Grundlinie = Grundlinie(
        bekannt = setOfNotNull(l.sicher?.let { "$SICHER$it" }, l.komplexitaet?.let { "$STUFE$it" }),
        namen = mapOf(ANZEIGE to beschreiben(l)),
        fremdAktiv = l.keine,
        gesetztWandMs = wandMs,
    )

    fun ausGrundlinie(g: Grundlinie?): Sperrlage? = g?.let {
        Sperrlage(
            it.bekannt.firstOrNull { b -> b.startsWith(SICHER) }?.removePrefix(SICHER)?.toBooleanStrictOrNull(),
            it.bekannt.firstOrNull { b -> b.startsWith(STUFE) }?.removePrefix(STUFE)?.toIntOrNull(),
        )
    }

    private const val SICHER = "sicher="
    private const val STUFE = "stufe="
    const val ANZEIGE: String = "anzeige"
}

/**
 * **#33 Displaysperre** (`onPasswordChanged`, Entsperren, Dienststart, 6 h). Steht
 * `required_password_complexity` im Soll und liegt die neue Stufe darunter, kommt zur Verschlechterung zusätzlich
 * eine `SOLL_ABWEICHUNG` (die Prüfstelle L6 bleibt davon unberührt).
 *
 * @param verlangt verlangte DPM-Stufe, wenn `required_password_complexity` im Soll steht, sonst `null`.
 */
class DisplaysperreWaechter(
    private val leser: WaechterLeser<Sperrlage>,
    private val u: Waechterumgebung,
    private val verlangt: () -> Int?,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.DISPLAYSPERRE

    override fun laufen(): Laufbericht {
        val neu = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            neu == null || (neu.sicher == null && neu.komplexitaet == null) ->
                u.ausfall(waechter, "Displaysperre nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(neu, alle)
        }
    }

    private fun bewerten(neu: Sperrlage, alle: Grundlinien): Laufbericht {
        val b = DisplaysperreBewerter.bewerten(DisplaysperreBewerter.ausGrundlinie(alle.von(waechter)), neu)
        val linie = DisplaysperreBewerter.alsGrundlinie(b.stand, u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, linie)).isSuccess
        b.zustand?.let { u.zustand(waechter, it) }
        val ereignisse = ereignisse(b, neu, runCatching(verlangt).getOrNull(), u.uhr.wandMs(), u.uhr.laufMs())
        ereignisse.forEach(u.ereignis)
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, DisplaysperreBewerter.beschreiben(b.stand), ereignisse.size)
    }

    companion object {
        val KOMPLEXITAET_ID: KatalogId = KatalogId("required_password_complexity")

        /** Die Ereignisse eines Befunds (öffentlich für den Debug-Befehl `displaysperre_test`). */
        fun ereignisse(b: Sperrbefund, neu: Sperrlage, verlangt: Int?, wandMs: Long, laufMs: Long): List<Ereignis> {
            val stufe = b.stufe ?: return emptyList()
            val quelle = Waechter.DISPLAYSPERRE.titel
            val e = Ereignis(
                Ereignisart.DISPLAYSPERRE_SCHWAECHER, wandMs, laufMs, quelle,
                mapOf(TEXT to b.text.orEmpty(), DETAIL to DisplaysperreBewerter.beschreiben(b.stand)), stufe,
            )
            val unter = verlangt != null && (neu.keine || (neu.komplexitaet ?: Int.MAX_VALUE) < verlangt)
            val soll = if (unter) {
                val text = "Displaysperre unter der verlangten Stufe ${Sperrstufe.name(verlangt)}"
                listOf(
                    Ereignis(
                        Ereignisart.SOLL_ABWEICHUNG, wandMs, laufMs, quelle,
                        mapOf(IDS to KOMPLEXITAET_ID.wert, TEXT to text), Meldestufe.WARNUNG,
                    ),
                )
            } else {
                emptyList()
            }
            return listOf(e) + soll
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// #34 Biometrie-Kanarienvogel (Warden `sentinel/BiometricWatch.kt`)
// ---------------------------------------------------------------------------------------------------------------------

/** Zustand des Kanarienschlüssels laut `Cipher.init`. */
enum class Kanarienzustand { GUELTIG, UNGUELTIG, FEHLT, NICHT_PRUEFBAR }

/**
 * Port: der **Kanarienschlüssel** `vigil_kanarie` (`:daten/schluessel`, AES im Keystore,
 * `setUserAuthenticationRequired(true)` + `setInvalidatedByBiometricEnrollment(true)`, getrennt vom
 * Nachweis-Schlüssel `vigil_biometrie`). Er verschlüsselt nie etwas; geprüft wird nur `Cipher.init`.
 */
interface Kanarienvogel {
    fun zustand(): Kanarienzustand

    /** Neu anlegen (vorher verworfen); `false` = ohne eingerichtete Biometrie nicht möglich. */
    fun anlegen(): Boolean

    fun verwerfen()
}

/**
 * **#34 Biometrie-Kanarienvogel** (Bildschirm an, Dienststart, 6 h): Ist der Kanarienschlüssel ungültig
 * (`KeyPermanentlyInvalidatedException` – neue Biometrie eingerichtet oder alle entfernt) oder fehlt er, bzw. kommt
 * zu einem ruhenden Wächter eine Biometrie hinzu ⇒ `BIOMETRIE_NEU` (GEFAHR), danach neuer Schlüssel (Zustandszeile).
 * Ohne eingerichtete Class-3-Biometrie **ruht** der Wächter (Zustand, kein Ereignis – am Emulator der Normalfall).
 * Stand in der Wächter-Grundlinie (`aktiv`/`ruht`).
 */
class BiometrieWaechter(
    private val kanarie: Kanarienvogel,
    private val eingerichtet: () -> Boolean?,
    private val u: Waechterumgebung,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.BIOMETRIE

    override fun laufen(): Laufbericht {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val bio = runCatching(eingerichtet).getOrNull()
        return when {
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            // W-07: „nichts geprüft“ ist kein Erfolg – der Lauf zählt als Ausfall, die Grundlinie bleibt.
            bio == null -> u.ausfall(waechter, "Biometrie-Status nicht lesbar – nichts geprüft")
            else -> pruefen(alle, bio)
        }
    }

    private fun pruefen(alle: Grundlinien, bio: Boolean): Laufbericht {
        val stand = alle.von(waechter)?.bekannt?.firstOrNull()
        val ergebnis = when (stand) {
            null -> null.also { grundlinie(alle, bio, erst = true) }
            RUHT -> if (bio) aenderung(alle, TEXT_NEU, bio) else null
            else -> when (runCatching { kanarie.zustand() }.getOrDefault(Kanarienzustand.NICHT_PRUEFBAR)) {
                Kanarienzustand.GUELTIG, Kanarienzustand.NICHT_PRUEFBAR -> null
                Kanarienzustand.UNGUELTIG, Kanarienzustand.FEHLT -> aenderung(alle, TEXT_GEAENDERT, bio)
            }
        }
        u.gesundheit.erfolg(waechter)
        val jetzt = runCatching { u.ablage.lesen().von(waechter)?.bekannt?.firstOrNull() }.getOrNull()
        val text = "Biometrie ${if (bio) "eingerichtet" else "keine"}, Wächter ${jetzt ?: "?"}"
        return Laufbericht(waechter, text, if (ergebnis != null) 1 else 0)
    }

    private fun aenderung(alle: Grundlinien, text: String, bio: Boolean): Ereignis {
        runCatching { kanarie.verwerfen() }
        grundlinie(alle, bio, erst = false)
        val e = Ereignis(
            Ereignisart.BIOMETRIE_NEU, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, mapOf(TEXT to text),
            Meldestufe.GEFAHR,
        )
        u.ereignis(e)
        return e
    }

    private fun grundlinie(alle: Grundlinien, bio: Boolean, erst: Boolean) {
        val aktiv = bio && runCatching { kanarie.anlegen() }.getOrDefault(false)
        val stand = if (aktiv) AKTIV else RUHT
        u.ablage.schreiben(alle.mit(waechter, Grundlinie(setOf(stand), gesetztWandMs = u.uhr.wandMs())))
        val text = when {
            aktiv && erst -> "Grundlinie gesetzt: Kanarienschlüssel angelegt"
            aktiv -> "Kanarienschlüssel neu angelegt (neue Grundlinie)"
            else -> TEXT_RUHT
        }
        u.zustand(waechter, text)
    }

    companion object {
        const val AKTIV: String = "aktiv"
        const val RUHT: String = "ruht"
        const val TEXT_GEAENDERT: String = "Neue Biometrie eingerichtet oder entfernt"
        const val TEXT_NEU: String = "Neue Biometrie eingerichtet (vorher keine)"
        const val TEXT_RUHT: String = "Wächter ruht: keine Biometrie (Klasse 3) eingerichtet"
    }
}
