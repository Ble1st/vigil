package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.modell.Auftrag

/**
 * **N18 Mikrofon bei Sperre** (Zugabe zur Diebstahl-Sperre #29, Automatik-Wert
 * [de.ble1st.vigil.kern.modell.Einstellwerte.mikrofonBeiSperre], Standard aus): solange die Diebstahl-Sperre steht,
 * setzt Vigil `no_unmute_microphone` (`UserManager.DISALLOW_UNMUTE_MICROPHONE`, Javadoc: „the microphone will be
 * muted“) – Besitzer ist die Diebstahl-Sperre, das Entsperren nimmt es also mit ihrer Besitzliste zurück
 * ([Sperrautomat], `ENTSPERRT`). Keine Katalog-ID (wie `no_config_tethering`): ein Fremd-Entfernen meldet der
 * Sicherheitsprotokoll-Wächter wie bei jeder Restriktion ohne ID als „nicht im Soll“.
 *
 * Zustände (je Eingang aus der frischen Lage):
 * * **Setzen** – Diebstahl-Sperre im Soll, Wert an, **kein Anruf** (`anruf == false`; unlesbar zählt wie ein Anruf),
 *   noch nicht eigen und gesperrt: bei `BILDSCHIRM_AUS`/Boot wie die Sperre selbst auch bei unlesbarem Sperrzustand
 *   (fail-closed, V-6/F-06; „sicher entsperrt“ wartet auf die 10-s-Nachprüfung), sonst nur bei `gesperrt == true` –
 *   so wird ein beim Sperren übergangenes Stummschalten nach dem **Anrufende** ([Eingang.AnrufWechsel]), bei
 *   Display an und im 6-h-Takt nachgeholt.
 * * **Freigeben** (nur das Eigene) – ein Anruf beginnt oder läuft (auch Klingeln: Annehmen am Sperrbildschirm), der
 *   Wert ist aus, oder das Gerät ist entsperrt, aber die Restriktion steht noch (ein gescheitertes Zurücknehmen beim
 *   Entsperren wird so beim nächsten Lauf wiederholt – sonst bliebe der Nutzer stumm). `ENTSPERRT` sowie Display an
 *   und Boot bei entsperrtem Gerät nimmt schon der [Sperrautomat] mit der ganzen Besitzliste zurück.
 *
 * Ein eigener Auftrag statt eines Ziels in der Sperrliste: fehlt die Restriktion nach dem Setzen, steht das nur als
 * Abweichung im Protokoll ([Automatikbefehl.Laufzeit.ausfallBeiFehler] = `false`) – kein Ausfall der Sperre. Ein
 * gescheitertes Freigeben ist dagegen ein Ausfall (Warnung), weil der Nutzer sonst stumm bliebe.
 */
object Mikrofonsperre {
    const val RESTRIKTION: String = "no_unmute_microphone"

    private val ANLAESSE: Set<Eingang> = setOf(
        Eingang.BildschirmAus,
        Eingang.SperrePruefen,
        Eingang.BildschirmAn,
        Eingang.Boot,
        Eingang.AnrufWechsel,
        Eingang.Takt,
    )

    fun auf(e: Eingang, l: Automatiklage): List<Automatikbefehl> {
        if (e !in ANLAESSE || schonZurueck(e, l)) return emptyList()
        val eigen = RESTRIKTION in l.eigene(Besitzer.DIEBSTAHL_SPERRE)
        return when {
            eigen && freigeben(l) -> listOf(befehl(an = false))
            !eigen && setzen(e, l) -> listOf(befehl(an = true))
            else -> emptyList()
        }
    }

    /** Display an bzw. Boot bei entsperrtem Gerät: der [Sperrautomat] nimmt die ganze Besitzliste zurück. */
    private fun schonZurueck(e: Eingang, l: Automatiklage): Boolean =
        (e == Eingang.BildschirmAn || e == Eingang.Boot) && l.gesperrt == false

    private fun freigeben(l: Automatiklage): Boolean =
        l.anruf != false || !l.werte.mikrofonBeiSperre || l.gesperrt == false

    private fun setzen(e: Eingang, l: Automatiklage): Boolean {
        val gesperrt = when (e) {
            Eingang.BildschirmAus -> l.gesperrt != false
            // N-2: beim Boot nur fail-closed (unlesbar); ein lesbares „gesperrt“ prüft der Sperr-Automat erst nach.
            Eingang.Boot -> l.gesperrt == null
            else -> l.gesperrt == true
        }
        return gesperrt && l.anruf == false && l.werte.mikrofonBeiSperre && Sperrautomaten.DIEBSTAHL_ID in l.soll
    }

    private fun befehl(an: Boolean): Automatikbefehl = Automatikbefehl.Laufzeit(
        Automat.DIEBSTAHL_SPERRE,
        Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf(RESTRIKTION), an = an),
        ausfallBeiFehler = !an,
    )
}
