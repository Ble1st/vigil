package de.ble1st.vigil.laufzeit.boot

import android.content.Context
import de.ble1st.vigil.daten.speicher.VorNeustartProtokoll
import de.ble1st.vigil.geraet.Sicherheitsprotokolle
import de.ble1st.vigil.geraet.alsKern
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.SollSpeicher
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Sicherheitslogwaechter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Richtlinienabfluss
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.takt.Abgleichbericht
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Takte

/** Was die Boot-Schritte brauchen (Verdrahtung in `:app/Dienste`; ein Parameterobjekt, daher viele Felder). */
@Suppress("LongParameterList")
class Bootumgebung(
    val context: Context,
    /** Migration/`DatenStart.pruefen` (einmal je Prozess; der Prozessstart hat es meist schon getan). */
    val datenPruefen: () -> String,
    /** Prüfstellen-Selbsttest, falls noch nicht bestanden. */
    val selbsttest: () -> String,
    val soll: SollSpeicher,
    val aenderungen: Aenderungen,
    val fakten: FaktenQuelle,
    val abgleich: Abgleichlauf,
    /** #35–#37: Boot-Spur-Wächter (bewertet den Übergang einmal je Boot; idempotent). */
    val bootspur: () -> String,
    val boot: () -> Long,
    val sicherheitsprotokolle: Sicherheitsprotokolle,
    val vorNeustart: VorNeustartProtokoll,
    val verteiler: Verteiler,
    val uhr: Uhr,
    /** #10: wertet die Vor-Neustart-Einträge mit der Tag → Stufe-Tabelle aus (Herkunft „vor Neustart“). */
    val sicherheit: Sicherheitslogwaechter? = null,
    /** M5: Automaten nach dem Boot (Diebstahl-/USB-Sperre bei gesperrtem Gerät, Termine neu planen, #50). */
    val automatik: (() -> String)? = null,
    /** M4-Gesamttest Befund 12: `security_logging` im Soll? (`null` = nicht lesbar) – „aus“ ≠ „leer“. */
    val sicherheitsprotokollAn: () -> Boolean? = { null },
    /** #48 (M6): Kiosk laut Zustand aktiv ⇒ fortsetzen (Prüfstelle Kiosk-Boot) und den Kiosk-Bildschirm zeigen. */
    val kiosk: (() -> String)? = null,
    /** N1: Support-Meldung (kurz/lang) anbringen; scheitert nie (kein fail-closed, nur Logtext). */
    val supportmeldung: (() -> String)? = null,
)

/**
 * Die Schritte des Boot-Abgleichs in Vigil (Plan §5.4 #49; Warden 11 Schritte, hier 10 – Lockdown/Zero-Trust/Kiosk
 * sind M5/M6-Hooks): (1) Daten und Migration, (2) Selbsttest, (3) Selbstschutz nachziehen (nur wenn im Soll),
 * (4) Soll-Abgleich, (4a) Policy-Engine-Rückrufe aus dem Direktstart (N14 B-1), (5) Boot-Spur-Wächter #35–#37
 * (M5 Dl. 2), (6) Vor-Neustart-Sicherheitsprotokoll holen,
 * (7) Takte und – seit M5 –
 * Automaten-Termine neu planen (Alarme überleben keinen Neustart; gesperrt ⇒ Diebstahl-/USB-Sperre setzen),
 * (8) Kiosk fortsetzen (#48, M6: Prüfstelle Kiosk-Boot, Freigabe/Restriktionen nachziehen, Kiosk-Bildschirm),
 * (9) Support-Meldung anbringen (N1), (10) `GESTARTET` (nur nach einem Neustart, nicht nach einem App-Update).
 */
object Bootschritte {
    val SELBSTSCHUTZ: KatalogId = KatalogId("self_protection")

    fun vigil(u: Bootumgebung): List<Bootschritt> = listOf(
        Bootschritt("Daten und Migration") { u.datenPruefen() },
        Bootschritt("Selbsttest") { u.selbsttest() },
        Bootschritt("Selbstschutz") { selbstschutz(u) },
        Bootschritt("Soll-Abgleich") { sollAbgleichText(u.abgleich.laufen()) },
        // N14 B-1: Rückrufe der Policy-Engine aus dem Direktstart (vor der Entsperrung gepuffert) jetzt bewerten.
        Bootschritt("Richtlinien-Rückrufe aus dem Direktstart") {
            Richtlinienabfluss.abfliessen(Richtlinienabfluss.puffer(u.context), u.verteiler)
        },
        Bootschritt("Boot-Spur") { u.bootspur() },
        Bootschritt("Vor-Neustart-Sicherheitsprotokoll", protokollieren = true) { anlass -> vorNeustart(u, anlass) },
        Bootschritt("Takte planen") {
            val planung = Takte.planung(u.context)
            val text = listOfNotNull(planung.text, u.automatik?.invoke()).joinToString("; ")
            // Nicht eingereihte Takte sind ein gescheiterter Schritt (Gesundheit), nicht nur ein Text.
            if (planung.ok) text else throw Schrittausfall(text)
        },
        Bootschritt("Kiosk fortsetzen") { u.kiosk?.invoke() ?: "nicht verdrahtet" },
        Bootschritt("Support-Meldung") { u.supportmeldung?.invoke() ?: "nicht verdrahtet" },
        Bootschritt("Gestartet") { anlass ->
            if (anlass != BootEmpfaenger.NEUSTART) {
                "kein Neustart ($anlass)"
            } else {
                val e = Ereignis(
                    Ereignisart.GESTARTET,
                    u.uhr.wandMs(),
                    u.uhr.laufMs(),
                    Waechter.BOOT_ABGLEICH.titel,
                    mapOf(ANLASS to anlass),
                )
                u.verteiler.ereignis(e)
                "Ereignis GESTARTET"
            }
        },
    )

    private fun selbstschutz(u: Bootumgebung): String {
        if (SELBSTSCHUTZ !in u.soll.lesen().ids) return "nicht im Soll"
        val r = u.aenderungen.ausfuehren(Auftrag.Abgleich(setOf(SELBSTSCHUTZ)), Freigabe.KEINE, u.fakten)
        return selbstschutzText(r)
    }

    /**
     * Ergebnis des Soll-Abgleichs als Schritttext; ein **Ausfall** (Gerät/Soll nicht lesbar) ist ein gescheiterter
     * Schritt ([Schrittausfall]) – sonst meldete der Boot-Abgleich „in Ordnung“ trotz Ausfall des Abgleichs.
     */
    internal fun sollAbgleichText(a: Abgleichbericht): String {
        a.ausfall?.let { throw Schrittausfall("Soll-Abgleich Ausfall: $it") }
        return "abweichend=${a.befund?.abweichend?.map { it.wert }.orEmpty()}"
    }

    /**
     * Ergebnis des Selbstschutz-Nachziehens als Schritttext. Nur ein tatsächlich bestätigtes Setzen ist Erfolg;
     * Verweigerung, Abbruch, nötige Rückfrage/PIN oder ein Rücklesen mit Abweichung sind ein gescheiterter Schritt
     * ([Schrittausfall], mit dem Grund im Text statt nur dem Klassennamen). Ein Protokollausfall (Audit-Lücke)
     * macht den Schritt nicht zum Fehlschlag, steht aber im Text.
     */
    internal fun selbstschutzText(r: Ergebnis): String {
        selbstschutzFehler(r)?.let { throw Schrittausfall(it) }
        val luecke = if (r.protokollAusfall) " (Protokollzeile fehlt)" else ""
        return "nachgezogen$luecke"
    }

    /** Der Grund, warum das Selbstschutz-Nachziehen als gescheitert gilt; `null` = bestätigt gesetzt. */
    private fun selbstschutzFehler(r: Ergebnis): String? = when (r) {
        is Ergebnis.Ausgefuehrt -> when {
            r.abbruch != null -> "Selbstschutz nicht nachgezogen: Teilabbruch (${r.abbruch})"
            r.abweichungen.isNotEmpty() -> "Selbstschutz nicht bestätigt: Rücklesen weicht ab oder fehlt"
            else -> null
        }
        is Ergebnis.Verweigert -> "Selbstschutz verweigert: ${r.grund}"
        is Ergebnis.Abgebrochen -> "Selbstschutz nicht nachgezogen: ${r.grund}"
        is Ergebnis.BrauchtBestaetigung -> "Selbstschutz braucht eine Bestätigung"
        is Ergebnis.BrauchtFrischePin -> "Selbstschutz braucht eine frische PIN"
    }

    private fun vorNeustart(u: Bootumgebung, anlass: String): String {
        val roh = if (anlass == BootEmpfaenger.NEUSTART) u.sicherheitsprotokolle.vorNeustart() else null
        return when {
            anlass != BootEmpfaenger.NEUSTART -> "kein Neustart"
            // Befund 12: „aus“ und „Android liefert nichts“ getrennt benennen.
            roh == null -> when (runCatching(u.sicherheitsprotokollAn).getOrNull()) {
                false -> "keine – Sicherheitsprotokoll aus (nicht im Soll)"
                true -> "keine – Android lieferte keine (auf diesem Gerät nicht unterstützt oder Puffer leer)"
                null -> "keine – Android lieferte keine (Sicherheitsprotokoll-Stand unbekannt)"
            }
            roh.isEmpty() -> "keine Einträge vor dem Neustart"
            else -> {
                val eintraege = roh.map { VorNeustartProtokoll.Eintrag(it.id, it.tag, it.zeitNs, it.stufe, it.daten) }
                val n = u.vorNeustart.ersetzen(eintraege, u.uhr.wandMs()).getOrThrow()
                val bewertet = u.sicherheit?.vorNeustart(roh.map { it.alsKern() })?.text ?: "nicht bewertet"
                "$n Einträge gesichert; $bewertet"
            }
        }
    }

    /** Nutzlast-Feld von `GESTARTET`. */
    const val ANLASS: String = "anlass"
}
