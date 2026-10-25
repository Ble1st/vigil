package de.ble1st.vigil.debug

import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.auswertung.Netzapp
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.auswertung.Sperrabschnitt
import de.ble1st.vigil.kern.auswertung.Sperrlage
import de.ble1st.vigil.kern.auswertung.Sperrverlauf
import de.ble1st.vigil.kern.auswertung.Sperrzuordnung
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.NetzauswertungWaechter
import de.ble1st.vigil.kern.waechter.Netzbereitschaft
import de.ble1st.vigil.kern.waechter.Netzverkehrablage
import de.ble1st.vigil.kern.waechter.Waechterumgebung

/**
 * **Nur Debug-Build – F-Netzprotokoll-Auswertung (1.1.0): Simulator-Fälle** `NETZ_NEUE_ZIELE`, `NETZ_BEI_SPERRE`,
 * `NETZ_DNS_UMGEHUNG`: der **echte** Wächter gegen eine **Kopie** des Stands im Speicher (eine erfundene App mit
 * Grundlinie seit 8 Tagen, Lernzeit vorbei) und einen erfundenen Stapel – die echte `netzverkehr.json` bleibt
 * unberührt, das Ereignis läuft durch die echte Pipeline ([umgebung] aus dem [Simulator]). Die Adressen und Namen des
 * Stapels sind Dokumentationsbeispiele (`example`, RFC 5737/9637) bzw. die öffentliche Adresse 1.1.1.1 für DoT.
 */
internal class SimulatorNetz(
    private val eigenesPaket: String,
    private val umgebung: (Grundlinien) -> Waechterumgebung,
) {
    /** Einen Fall auslösen; `null` = keine Art dieses Wächters. */
    fun fall(art: Ereignisart): String? {
        val u = umgebung(Grundlinien())
        val jetzt = u.uhr.wandMs()
        val ablage = Kopie(grundlinie(jetzt))
        val sperre = if (art == Ereignisart.NETZ_BEI_SPERRE) {
            Sperrzuordnung(Sperrverlauf(listOf(Sperrabschnitt(jetzt - STUNDE, jetzt, Sperrlage.GESPERRT))))
        } else {
            Sperrzuordnung.UNKLAR
        }
        val stapel = when (art) {
            // 6 neue registrierbare Domains in 24 h (Schwelle 5) ⇒ Hinweis.
            Ereignisart.NETZ_NEUE_ZIELE -> (1..NEUE).map { dns("ziel$it.example", jetzt - MINUTE + it) }
            // 25 Anfragen in einer Sperrphase (Schwelle 20, in der Lernzeit nichts) ⇒ Warnung.
            Ereignisart.NETZ_BEI_SPERRE -> (1..BEI_SPERRE).map { dns("alt.example", jetzt - MINUTE + it * SEKUNDE) }
            // DNS-over-TLS zu 1.1.1.1 ⇒ Warnung.
            Ereignisart.NETZ_DNS_UMGEHUNG -> listOf(
                Netzeintrag(jetzt - MINUTE, PAKET, Netzeintrag.VERBINDUNG, DOT_ZIEL, port = DOT, ohneName = true),
            )
            else -> return null
        }
        val app = Netzapp(NAME, jetzt - INSTALLIERT, SIGNATUR)
        val w = NetzauswertungWaechter(ablage, { Netzbereitschaft(true, true) }, { app }, { sperre }, eigenesPaket, u)
        val b = w.stapel(stapel)
        return "${b?.text}; Ereignisse ${b?.ereignisse}"
    }

    private fun dns(name: String, t: Long) = Netzeintrag(t, PAKET, Netzeintrag.DNS, name, antworten = 1)

    /** Eine App mit Grundlinie (eine Domain), Grundlinie vor 8 Tagen, Auswertung seit 9 Tagen. */
    private fun grundlinie(jetzt: Long): Netzverkehrstand {
        val seit = jetzt - ZEHN_TAGE
        val spur = Domainspur(seit, jetzt - STUNDE, ANZAHL, grundlinie = true)
        return Netzverkehrstand(
            apps = mapOf(PAKET to Appverkehr(domains = mapOf("alt.example" to spur), erstmalsMs = seit)),
            beginnMs = seit,
            grundlinieMs = jetzt - ACHT_TAGE,
            auswertungBeginnMs = jetzt - NEUN_TAGE,
        )
    }

    /** Stand im Speicher (die echte Datei bleibt). */
    private class Kopie(private var s: Netzverkehrstand) : Netzverkehrablage {
        override fun lesen(): Result<Netzverkehrstand> = Result.success(s)

        override fun aendern(jetztMs: Long, aenderung: (Netzverkehrstand) -> Netzverkehrstand) = runCatching {
            Netzverkehr.beschneiden(aenderung(s), jetztMs).also { s = it }
        }
    }

    private companion object {
        const val PAKET = "com.example.vigilsimulator"
        const val NAME = "Vigil-Simulator"
        const val SIGNATUR = "00112233445566778899aabbccddeeff"
        const val DOT_ZIEL = "1.1.1.1"
        const val DOT = 853
        const val NEUE = 6
        const val BEI_SPERRE = 25
        const val ANZAHL = 5L
        const val SEKUNDE = 1_000L
        const val MINUTE = 60_000L
        const val STUNDE = 60 * MINUTE
        const val TAG = 24 * STUNDE
        const val ACHT_TAGE = 8 * TAG
        const val NEUN_TAGE = 9 * TAG
        const val ZEHN_TAGE = 10 * TAG
        const val INSTALLIERT = 20 * TAG
    }
}
