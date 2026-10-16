package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * **Kamera bei Sperre** (Zugabe zur Diebstahl-Sperre #29, Automatik-Wert
 * [de.ble1st.vigil.kern.modell.Einstellwerte.kameraBeiSperre], Standard aus): solange die Diebstahl-Sperre steht,
 * schaltet Vigil die Kamera global ab (`DevicePolicyManager.setCameraDisabled`) – als **Laufzeitwirkung der
 * Katalog-ID [ID]** (`camera_dpm`, Maßnahme in `:geraet`), Besitzer ist die Diebstahl-Sperre. Das Entsperren nimmt
 * sie mit deren Besitzliste zurück ([Sperrautomat], `ENTSPERRT`). Vorbild ist die [Mikrofonsperre] (N18).
 *
 * **Warum die Katalog-ID als Ziel** (statt einer eigenen Restriktion wie beim Mikrofon): `camera_dpm` gibt es als
 * Richtlinie „Kamera dauerhaft aus“. Der Laufzeitpfad kennt Katalog-IDs als Ziele schon (`usb_file_transfer` der
 * USB-Auto-Sperre) und wendet darauf die beiden Regeln an, die hier gebraucht werden:
 * 1. **Soll gewinnt** – Steht `camera_dpm` im Soll, setzt der Pfad nichts und trägt nichts in die Besitzliste ein;
 *    ein eigenes Ziel, das inzwischen im Soll steht, gibt er beim Zurücknehmen nur als Besitz ab, die Kamera bleibt
 *    aus. Zusätzlich erzeugt dieser Automat dann gar keinen Befehl (die Kamera ist ohnehin aus). Ein Zurücknehmen
 *    der Soll-Kamera ist damit auf zwei Ebenen ausgeschlossen.
 * 2. **Besitz-bewusster Soll-Abgleich** – der Abgleich (`kern/waechter/SollAbgleich`, 6-h-Lauf und Boot-Abgleich)
 *    zählt Katalog-IDs aus einer Besitzliste nie als „zuviel“ (wie `usb_file_transfer` der USB-Auto-Sperre) und
 *    repariert ohnehin nur durch **Einschalten** von Soll-IDs: die temporär abgeschaltete Kamera ist weder
 *    Abweichung noch wird sie wieder eingeschaltet.
 *
 * Zustände (je Eingang aus der frischen Lage; `camera_dpm` im Soll ⇒ nie ein Befehl):
 * * **Setzen** – Diebstahl-Sperre im Soll, Wert an, noch nicht eigen und gesperrt: bei `BILDSCHIRM_AUS` wie die
 *   Sperre selbst auch bei unlesbarem Sperrzustand (fail-closed, V-6/F-06), beim Boot **nur** bei unlesbarem
 *   (N-2: lesbar „gesperrt“ prüft der Sperr-Automat erst nach), sonst nur bei `gesperrt == true` – so
 *   wird ein gescheitertes Abschalten bei Display an, nach der Keyguard-Nachprüfung und im 6-h-Takt nachgeholt.
 * * **Freigeben** (nur das Eigene) – der Wert ist aus, oder das Gerät ist entsperrt, aber die Kamera steht noch aus
 *   (ein gescheitertes Wiedereinschalten beim Entsperren wird so beim nächsten Lauf wiederholt – sonst hätte der
 *   Nutzer keine Kamera). `ENTSPERRT` sowie Display an und Boot bei entsperrtem Gerät nimmt schon der
 *   [Sperrautomat] mit der ganzen Besitzliste zurück.
 *
 * Fehlerbild wie beim Mikrofon: ein nicht wirksames **Abschalten** steht nur als Abweichung im Protokoll
 * ([Automatikbefehl.Laufzeit.ausfallBeiFehler] = `false`) – die übrige Sperre wirkt. Ein gescheitertes
 * **Wiedereinschalten** ist ein Ausfall (Warnung).
 *
 * **Kein Anruf-Bezug** (anders als das Mikrofon): die Kamera wird auch während eines Anrufs abgeschaltet.
 * Videotelefonie am Sperrbildschirm ist kein Ziel – wer ein Videogespräch führen will, entsperrt. Ebenso entfällt
 * die Kamera-Schnelltaste des Sperrbildschirms (gewollt: kein Foto vom gesperrten Gerät).
 */
object Kamerasperre {
    /** Die Katalog-ID der Kamera („Kamera dauerhaft aus“) – hier als Laufzeitziel. */
    val ID: KatalogId = KatalogId("camera_dpm")

    private val ANLAESSE: Set<Eingang> = setOf(
        Eingang.BildschirmAus,
        Eingang.SperrePruefen,
        Eingang.BildschirmAn,
        Eingang.Boot,
        Eingang.Takt,
    )

    fun auf(e: Eingang, l: Automatiklage): List<Automatikbefehl> {
        // Regel 1: die Soll-Kamera ist ohnehin aus – nie setzen, nie zurücknehmen (den Besitz gibt das Entsperren ab).
        if (e !in ANLAESSE || ID in l.soll || schonZurueck(e, l)) return emptyList()
        val eigen = ID.wert in l.eigene(Besitzer.DIEBSTAHL_SPERRE)
        return when {
            eigen && freigeben(l) -> listOf(befehl(an = false))
            !eigen && setzen(e, l) -> listOf(befehl(an = true))
            else -> emptyList()
        }
    }

    /** Display an bzw. Boot bei entsperrtem Gerät: der [Sperrautomat] nimmt die ganze Besitzliste zurück. */
    private fun schonZurueck(e: Eingang, l: Automatiklage): Boolean =
        (e == Eingang.BildschirmAn || e == Eingang.Boot) && l.gesperrt == false

    private fun freigeben(l: Automatiklage): Boolean = !l.werte.kameraBeiSperre || l.gesperrt == false

    private fun setzen(e: Eingang, l: Automatiklage): Boolean {
        val gesperrt = when (e) {
            Eingang.BildschirmAus -> l.gesperrt != false
            // N-2: beim Boot nur fail-closed (unlesbar); ein lesbares „gesperrt“ prüft der Sperr-Automat erst nach.
            Eingang.Boot -> l.gesperrt == null
            else -> l.gesperrt == true
        }
        return gesperrt && l.werte.kameraBeiSperre && Sperrautomaten.DIEBSTAHL_ID in l.soll
    }

    private fun befehl(an: Boolean): Automatikbefehl = Automatikbefehl.Laufzeit(
        Automat.DIEBSTAHL_SPERRE,
        Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf(ID.wert), an = an),
        ausfallBeiFehler = !an,
    )
}
