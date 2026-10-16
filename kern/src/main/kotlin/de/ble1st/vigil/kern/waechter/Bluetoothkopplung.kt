package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.TEXT

// ---------------------------------------------------------------------------------------------------------------
// Bluetooth-Kopplung (16.10.2026)
// ---------------------------------------------------------------------------------------------------------------

/**
 * Was der Bluetooth-Leser sieht: ist der Adapter an, und die Adressen der gekoppelten Geräte
 * (`BluetoothAdapter.getBondedDevices`). Die Adressen verlassen nie den Speicher: der Wächter rechnet sie sofort in
 * Prüfwerte um. [toString] nennt deshalb nur die Zahl.
 *
 * @property an `false` = Bluetooth aus – Android liefert dann **immer** eine leere Menge; das ist kein „alle
 *   entkoppelt“, die Grundlinie bleibt unverändert.
 */
data class Bluetoothlage(val an: Boolean, val adressen: List<String>) {
    override fun toString(): String = "Bluetoothlage(an=$an, geraete=${adressen.size})"
}

/** Kennungen der gekoppelten Geräte (Kennungen-Regel wie #17/#18: nie Klartext). */
object Bluetoothkennung {
    /** Länge der angezeigten Kurzkennung (Detail, Meldung). */
    const val KURZ: Int = 8

    /** Vergleichsschlüssel: [Pruefsalz]-Prüfwert der normierten Adresse (16 Hex-Zeichen). */
    fun schluessel(adresse: String): String = pruefwert(normiert(adresse))

    /** Kurzkennung zur Anzeige (die ersten [KURZ] Zeichen des Prüfwerts). */
    fun kurz(schluessel: String): String = schluessel.take(KURZ)

    private fun normiert(adresse: String): String = adresse.trim().uppercase()

    /**
     * B-02-Migration wie bei den Konten: eine Grundlinie im Altformat (ungesalzener Prüfwert) wird für die noch
     * gekoppelten Geräte auf das aktuelle Format umgeschrieben – sonst meldete der Umstieg jedes Gerät als neu.
     */
    fun migriert(alt: Grundlinie, adressen: List<String>): Grundlinie {
        if (!Pruefsalz.aktiv()) return alt
        var g = alt
        adressen.forEach { a ->
            val altSchluessel = Pruefsalz.ungesalzen(normiert(a))
            val neu = schluessel(a)
            if (altSchluessel in g.bekannt && altSchluessel != neu) {
                g = g.copy(
                    bekannt = g.bekannt - altSchluessel + neu,
                    gemeldet = if (altSchluessel in g.gemeldet) g.gemeldet - altSchluessel + neu else g.gemeldet,
                    namen = g.namen - altSchluessel + (neu to anzeige(neu)),
                )
            }
        }
        return g
    }

    fun anzeige(schluessel: String): String = "Gerät ‹${kurz(schluessel)}›"
}

/**
 * **Bluetooth-Kopplung** (16.10.2026, `BLUETOOTH_KOPPLUNG`): Mengen-Wächter über die gekoppelten Geräte – der
 * generische [MengenBewerter] mit Prüfwerten als Schlüssel:
 *
 * * erster Lauf ⇒ Grundlinie ohne Ereignis;
 * * neu gekoppeltes Gerät ⇒ Ereignis **WARNUNG** (Meldung), bleibt „gemeldet“, bis der Nutzer die Grundlinie mit PIN
 *   übernimmt (Knopf im Detail) – ein fremdes Gerät, das sich koppeln konnte, ist ein Einstieg (Tastatur, Headset mit
 *   Mikrofon, Dateiübertragung);
 * * entkoppelt ⇒ Ereignis **HINWEIS** (nur Protokoll);
 * * Bluetooth aus ⇒ nichts vergleichen (Android liefert dann nichts), Grundlinie bleibt;
 * * nicht lesbar (kein `BLUETOOTH_CONNECT`) ⇒ Ausfall, nie „keine Geräte“.
 *
 * Auslöser: `ACTION_BOND_STATE_CHANGED` im Anker (sofort), Dienststart und 6 h. Im Protokoll steht nur die
 * Kurzkennung – keine MAC, kein Gerätename.
 */
class BluetoothWaechter(private val leser: WaechterLeser<Bluetoothlage>, private val u: Waechterumgebung) :
    Waechterlauf {
    override val waechter: Waechter = Waechter.BLUETOOTH_KOPPLUNG

    override fun laufen(): Laufbericht {
        val lage = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            lage == null -> u.ausfall(waechter, "Gekoppelte Geräte nicht lesbar (Bluetooth-Recht?)")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            !lage.an -> aus(alle)
            else -> bewerten(lage, alle)
        }
    }

    private fun aus(alle: Grundlinien): Laufbericht {
        if (alle.von(waechter) == null) u.zustand(waechter, "Bluetooth aus – Grundlinie folgt beim Einschalten")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "Bluetooth aus – Grundlinie unverändert")
    }

    private fun elemente(lage: Bluetoothlage): List<Element> = lage.adressen.map { a ->
        val s = Bluetoothkennung.schluessel(a)
        Element(s, Bluetoothkennung.anzeige(s), fremd = true)
    }.distinctBy { it.schluessel }

    private fun bewerten(lage: Bluetoothlage, alle: Grundlinien): Laufbericht {
        val alt = alle.von(waechter)?.let { Bluetoothkennung.migriert(it, lage.adressen) }
        val ist = elemente(lage)
        val b = MengenBewerter.bewerten(alt, ist, u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, "Grundlinie gesetzt: ${ist.size} gekoppelte Geräte")
        b.neu.forEach { e -> u.ereignis(ereignis(HINZU, e.schluessel, Meldestufe.WARNUNG)) }
        b.weg.forEach { s -> u.ereignis(ereignis(WEG, s, Meldestufe.HINWEIS)) }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val text = "${ist.size} gekoppelt, neu ${b.neu.size}, entkoppelt ${b.weg.size}"
        return Laufbericht(waechter, text, b.neu.size + b.weg.size)
    }

    private fun ereignis(richtung: String, schluessel: String, stufe: Meldestufe): Ereignis {
        val kurz = Bluetoothkennung.kurz(schluessel)
        val text = if (richtung == HINZU) {
            "Neues Bluetooth-Gerät gekoppelt (Kennung ‹$kurz›)"
        } else {
            "Bluetooth-Gerät entkoppelt (Kennung ‹$kurz›)"
        }
        val nutzlast = mapOf(RICHTUNG to richtung, KENNUNG to kurz, TEXT to text)
        return Ereignis(Ereignisart.BLUETOOTH_KOPPLUNG, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, stufe)
    }

    override val uebernehmbar: Boolean get() = true

    /** Grundlinie = die jetzt gekoppelten Geräte (nur nach geprüfter PIN; Bluetooth aus ⇒ nicht möglich). */
    override fun uebernehmen(nachweis: String): Boolean {
        val lage = runCatching { leser.lesen() }.getOrNull()?.takeIf { it.an }
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        if (lage == null || alle == null) return false
        val ist = elemente(lage)
        val ok = u.ablage.schreiben(alle.mit(waechter, MengenBewerter.uebernehmen(ist, u.uhr.wandMs()))).isSuccess
        if (ok) u.zustand(waechter, "Grundlinie übernommen ($nachweis): ${ist.size} gekoppelte Geräte")
        return ok
    }

    companion object {
        const val HINZU: String = "hinzu"
        const val WEG: String = "weg"
    }
}
