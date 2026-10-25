package de.ble1st.vigil.ui.gemeinsam

import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.Rechtenamen

/**
 * **K-1/K-3 (Feature-Test 3, 1.1.3): ältere Kern-Texte in die heutige Form** – vor jeder Anzeige, in **beiden**
 * Sprachen (die deutsche Oberfläche zeigt Kern-Texte sonst wörtlich). Das Protokoll und gespeicherte Berichte bleiben
 * unverändert (Beleg, Hash-Kette); nur die Anzeige schreibt um:
 * * „Kanal warnungen stummgeschaltet“ (Kanal-ID, bis 1.1.2) → „Kanal „Warnungen“ stummgeschaltet“ (Anzeigename wie in
 *   den App-Einstellungen, [Meldekanal.inText]); ebenso „fehlt“ und „herabgestuft“;
 * * „Neustart BOOT_COUNT 26 → 27: …“ → „Neustart (Startzähler 26 → 27): …“, „Grundlinie gesetzt: BOOT_COUNT 7“ →
 *   „… Startzähler 7“, „BOOT_COUNT nicht lesbar“ → „Startzähler nicht lesbar“ ([BootspurBewerter.STARTZAEHLER]);
 * * „Rechte entzogen: p (CAMERA, RECORD_AUDIO)“ → „Rechte entzogen: p (Kamera, Mikrofon)“ ([Rechtenamen]),
 *   „Rufumleitung nicht lesbar (Recht READ_PHONE_STATE?)“ → mit dem Namen des Rechts;
 * * „Wachhund: 3 Prozessstarts in 60 s“ (Zustandszeile bei ausgeschaltetem Kiosk) → mit „nur zur Information, nichts
 *   ausgelöst“ (Beobachtung Feature-Test 3).
 *
 * Unbekanntes bleibt wörtlich (nie ein falscher Text). Getestet in `FeatureTestDreiTest`.
 */
object Kernaltform {
    private val KANAL = Regex("""\bKanal (gefahr|warnungen|bericht) (stummgeschaltet|fehlt|herabgestuft)\b""")
    private val BOOT_NEUSTART = Regex("""Neustart BOOT_COUNT (-?\d+) → (-?\d+): """)
    private val BOOT_GRUNDLINIE = Regex("""Grundlinie gesetzt: BOOT_COUNT (-?\d+)""")
    private val BOOT_ROH = Regex("""\bBOOT_COUNT( nicht lesbar| -?\d+ schon bewertet|(?= -?\d+$))""")
    private val RECHTE = Regex("""(Rechte entzogen: \S+ \()([A-Z][A-Z0-9_]*(?:, [A-Z][A-Z0-9_]*)*)\)""")
    private const val RUF_ALT = "Rufumleitung nicht lesbar (Recht READ_PHONE_STATE?)"
    private const val RUF_NEU = "Rufumleitung nicht lesbar (Recht „Telefonstatus lesen“ fehlt?)"
    private val WACHHUND = Regex("""Wachhund: (\d+) Prozessstarts in 60 s""")
    private const val WACHHUND_INFO = " bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst"
    private val MARKEN = listOf("Kanal ", "BOOT_COUNT", "Rechte entzogen", "READ_PHONE_STATE", "Wachhund")

    /** [text] in der heutigen Form (unverändert, wenn keine Altform darin steht). */
    fun umschreiben(text: String): String {
        if (MARKEN.none { it in text }) return text
        var t = KANAL.replace(text) { m ->
            val k = Meldekanal.entries.first { it.id == m.groupValues[1] }
            "${k.inText} ${m.groupValues[2]}"
        }
        t = BOOT_NEUSTART.replace(t) { m ->
            "Neustart (${BootspurBewerter.STARTZAEHLER} ${m.groupValues[1]} → ${m.groupValues[2]}): "
        }
        t = BOOT_GRUNDLINIE.replace(t) { m ->
            "Grundlinie gesetzt: ${BootspurBewerter.STARTZAEHLER} ${m.groupValues[1]}"
        }
        t = BOOT_ROH.replace(t) { m -> BootspurBewerter.STARTZAEHLER + m.groupValues[1] }
        t = RECHTE.replace(t) { m ->
            m.groupValues[1] + m.groupValues[2].split(", ").joinToString { Rechtenamen.von(it) } + ")"
        }
        t = t.replace(RUF_ALT, RUF_NEU)
        // Nur die ganze Zustandszeile: „… bei aktivem Kiosk“ und die Absturzschleife sind echte Ausfälle.
        if (WACHHUND.matches(t)) t += WACHHUND_INFO
        return t
    }
}
