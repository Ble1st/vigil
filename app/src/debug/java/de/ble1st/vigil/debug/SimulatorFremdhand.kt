package de.ble1st.vigil.debug

import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.automatik.Automatikbefehl
import de.ble1st.vigil.kern.automatik.Automatiklage
import de.ble1st.vigil.kern.automatik.Eingang
import de.ble1st.vigil.kern.automatik.Forensikstand
import de.ble1st.vigil.kern.automatik.Netzstand
import de.ble1st.vigil.kern.automatik.Offline
import de.ble1st.vigil.kern.automatik.SimNotschalter
import de.ble1st.vigil.kern.automatik.Simzustand
import de.ble1st.vigil.kern.automatik.UsbForensik
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.waechter.BiometrieWaechter
import de.ble1st.vigil.kern.waechter.Bootlage
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.BootspurWaechter
import de.ble1st.vigil.kern.waechter.Bootspurstand
import de.ble1st.vigil.kern.waechter.DisplaysperreBewerter
import de.ble1st.vigil.kern.waechter.DisplaysperreWaechter
import de.ble1st.vigil.kern.waechter.FehlversuchsWaechter
import de.ble1st.vigil.kern.waechter.Fehlversuchsablage
import de.ble1st.vigil.kern.waechter.Fehlversuchsstand
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Kanarienvogel
import de.ble1st.vigil.kern.waechter.Kanarienzustand
import de.ble1st.vigil.kern.waechter.Sperrlage
import de.ble1st.vigil.kern.waechter.Sperrstufe
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterumgebung

/**
 * **Nur Debug-Build – Simulator-Fälle „Gerät in fremder Hand“ (K-C, M5 Dl. 4)** und die nur gezählten
 * Zustandswechsel: je Art ein synthetischer Eingang durch den **echten** Automaten bzw. Bewerter (rein, gegen eine
 * Kopie von Zähler, Grundlinie, Netzstand – die echten Stände bleiben), das Ereignis durch die echte Pipeline
 * (Entprellung, Flutschutz, Protokoll, **Reaktionstabelle**, Melder). Steht in der Tabelle ein Neustart, startet das
 * Gerät neu (1×/10 min, nie bei Anruf) – vorher `reaktion_setzen … MELDEN`, wenn das nicht gewollt ist.
 *
 * @param gesperrt Debug-Fakt „gesperrt“ (Schalter auf der Simulator-Seite; der Emulator hat keinen Sperrbildschirm).
 * @param umgebung Umgebung mit Grundlinien-Kopie und echter Pipeline (aus dem [Simulator]).
 * @param verarbeiten ein Ereignis durch die echte Pipeline.
 */
internal class SimulatorFremdhand(
    private val d: Dienste,
    private val gesperrt: () -> Boolean,
    private val umgebung: (Grundlinien) -> Waechterumgebung,
    private val verarbeiten: (Ereignis) -> Unit,
) {
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Art
    fun fall(art: Ereignisart): String? = when (art) {
        Ereignisart.USB_BEI_SPERRE -> usb()
        Ereignisart.FEHLVERSUCH -> fehlversuch(schonVorher = 0)
        Ereignisart.FEHLVERSUCHE_SCHWELLE -> fehlversuch(schonVorher = schwelle() - 1)
        Ereignisart.DISPLAYSPERRE_SCHWAECHER -> displaysperre()
        Ereignisart.BIOMETRIE_NEU -> biometrie()
        Ereignisart.ABGESICHERTER_START -> bootspur(safe = true)
        Ereignisart.UNERWARTETER_NEUSTART -> bootspur(safe = false)
        Ereignisart.SIM_ENTNOMMEN_GESPERRT -> sim()
        Ereignisart.OFFLINE_SEIT -> offline()
        Ereignisart.NOTFALL_PIN -> notfall()
        Ereignisart.BILDSCHIRM_AUS, Ereignisart.ENTSPERRT, Ereignisart.GESTARTET -> gezaehlt(art)
        Ereignisart.LEIHNUTZER -> leihnutzer()
        else -> null
    }

    /** #27: der echte `UsbForensik`-Automat – Flanke aus → an bei Sperre, nach der Wartezeit die Prüfung. */
    private fun usb(): String {
        val l = lage()
        val aus = Eingang.UsbZustand(daten = false, zubehoerModus = false, anfang = false)
        val (f1, _) = UsbForensik.auf(aus, l, Forensikstand())
        val (f2, b2) = UsbForensik.auf(aus.copy(daten = true), l, f1)
        val warten = b2.any { it is Automatikbefehl.Warten }
        val befehle = if (warten) UsbForensik.auf(Eingang.UsbPruefen, l, f2).second else b2
        return ausfuehren("USB-Datenverbindung (gesperrt=${l.gesperrt})", befehle)
    }

    /** #32: der echte Fehlversuchs-Wächter gegen einen Kopie-Zähler (der echte Zähler bleibt). */
    private fun fehlversuch(schonVorher: Int): String {
        val kopie = object : Fehlversuchsablage {
            var s = Fehlversuchsstand(anzahl = schonVorher.coerceAtLeast(0))

            override fun lesen(): Fehlversuchsstand = s

            override fun schreiben(s: Fehlversuchsstand): Result<Unit> = Result.success(Unit).also { this.s = s }
        }
        val b = FehlversuchsWaechter(kopie, ::schwelle, umgebung(Grundlinien())).falsch()
        return "${b.text} (Kopie-Zähler, Schwelle ${schwelle()}); Ereignisse ${b.ereignisse}"
    }

    /** #33: echter Bewerter, synthetische Grundlinie „sicher, hoch“ → „keine Sperre“ (GEFAHR). */
    private fun displaysperre(): String {
        val alt = Sperrlage(true, Sperrstufe.HOCH)
        val neu = Sperrlage(false, Sperrstufe.KEINE)
        val b = DisplaysperreBewerter.bewerten(alt, neu)
        val e = DisplaysperreWaechter.ereignisse(b, neu, null, d.uhr.wandMs(), d.uhr.laufMs())
        e.forEach(verarbeiten)
        return "${b.text}; Ereignisse ${e.size}"
    }

    /** #34: der echte Biometrie-Wächter mit einem Kanarienschlüssel, der „ungültig“ meldet (Keystore unberührt). */
    private fun biometrie(): String {
        val u = umgebung(Grundlinien().mit(Waechter.BIOMETRIE, Grundlinie(setOf(BiometrieWaechter.AKTIV))))
        val kanarie = object : Kanarienvogel {
            override fun zustand(): Kanarienzustand = Kanarienzustand.UNGUELTIG

            override fun anlegen(): Boolean = true

            override fun verwerfen() = Unit
        }
        val b = BiometrieWaechter(kanarie, { true }, u).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /** #35–#37: echter Boot-Spur-Bewerter, synthetischer Übergang (die echte Spur bleibt). */
    private fun bootspur(safe: Boolean): String {
        val boot = d.zustand.boot()
        val gesehen = boot - 1
        val lage = Bootlage(
            boot = boot,
            sicherJetzt = safe,
            sicherGesperrt = false,
            vigilNeustart = null,
            gegenprobe = null,
            wandMs = d.uhr.wandMs(),
            safeBootImSoll = false,
        )
        val b = BootspurBewerter.bewerten(Bootspurstand(gesehen = gesehen, sauber = if (safe) gesehen else null), lage)
        b.meldungen.forEach { verarbeiten(BootspurWaechter.ereignis(it, lage.wandMs, d.uhr.laufMs())) }
        return "${b.zeile}; Meldungen ${b.meldungen.map { it.art }}"
    }

    /** #38: der echte SIM-Notschalter (rein) gegen einen Kopie-Netzstand „Slot 1 bereit“ → „fehlt“. */
    private fun sim(): String {
        val l0 = lage()
        val l = l0.copy(sim = mapOf(0 to Simzustand.FEHLT), werte = l0.werte.copy(simNotschalter = true))
        val stand = Netzstand(boot = l.boot, sim = mapOf(0 to Simzustand.BEREIT))
        val (_, befehle) = SimNotschalter.auf(Eingang.SimWechsel, l, stand, neuerBoot = false)
        return ausfuehren("SIM entnommen (gesperrt=${l.gesperrt}, Frist nicht geplant)", befehle)
    }

    /** #39: der echte Offline-Automat (rein) mit Kopie-Marke „seit 16 min offline“ und Schwelle 15. */
    private fun offline(): String {
        val l0 = lage()
        val l = l0.copy(online = false, werte = l0.werte.copy(offlineSchwellen = setOf(OFFLINE_SCHWELLE)))
        val stand = Netzstand(boot = l.boot, offlineSeitLaufMs = l.laufMs - (OFFLINE_SCHWELLE + 1) * Offline.MINUTE_MS)
        val (_, befehle) = Offline.auf(l, stand)
        return ausfuehren("offline seit 16 min (Kopie-Marke)", befehle.filterIsInstance<Automatikbefehl.Ereignis>())
    }

    /** #43: das Ereignis der Notfall-PIN (die Sperre „jede Eingabe falsch“ setzt nur die echte Eingabe). */
    private fun notfall(): String {
        verarbeiten(Ereignis(Ereignisart.NOTFALL_PIN, d.uhr.wandMs(), d.uhr.laufMs(), "Nachweis (Simulator)"))
        return "stumm – keine Benachrichtigung erwartet (E-81), nur Protokoll und Reaktion"
    }

    /** Leihnutzer: nur das Ereignis „gestartet“ (Hinweis, Protokoll) – kein Nutzer wird angelegt, kein Wechsel. */
    private fun leihnutzer(): String {
        val e = Ereignis(
            Ereignisart.LEIHNUTZER,
            d.uhr.wandMs(),
            d.uhr.laufMs(),
            "Leihnutzer (Simulator)",
            mapOf(SCHRITT to "gestartet"),
        )
        verarbeiten(e)
        return "Hinweis – nur Protokoll, keine Meldung, Reaktion nur Melden"
    }

    /** E-63: Zustandswechsel werden nur gezählt (keine Protokollzeile, keine Meldung). */
    private fun gezaehlt(art: Ereignisart): String {
        verarbeiten(Ereignis(art, d.uhr.wandMs(), d.uhr.laufMs(), "Simulator"))
        return "nur gezählt (E-63) – kein Protokoll, keine Meldung"
    }

    /** Nur die Ereignisse (und Zeilen) der Automaten-Befehle – keine Termine, keine Laufzeitwirkung. */
    private fun ausfuehren(kopf: String, befehle: List<Automatikbefehl>): String {
        val texte = befehle.mapNotNull { b ->
            when (b) {
                is Automatikbefehl.Ereignis -> {
                    val w = Waechter.valueOf(b.automat.name)
                    verarbeiten(Ereignis(b.art, d.uhr.wandMs(), d.uhr.laufMs(), w.titel, b.nutzlast, b.stufe))
                    "Ereignis ${b.art}/${b.stufe}"
                }
                is Automatikbefehl.Zeile -> b.text
                else -> null
            }
        }
        return "$kopf: ${texte.ifEmpty { listOf("kein Ereignis") }.joinToString("; ")}"
    }

    private fun lage(): Automatiklage = d.automatik.lage().copy(gesperrt = gesperrt())

    private fun schwelle(): Int =
        runCatching { d.daten.werte.lesen().fehlversuchSchwelle }.getOrDefault(STANDARD_SCHWELLE)

    private companion object {
        const val OFFLINE_SCHWELLE = 15
        const val STANDARD_SCHWELLE = 5
    }
}
