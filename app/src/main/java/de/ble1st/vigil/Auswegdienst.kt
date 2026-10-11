package de.ble1st.vigil

import android.content.Context
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.AuswegBewerter
import de.ble1st.vigil.kern.waechter.Auswegbefund
import de.ble1st.vigil.kern.waechter.Auswegfakten
import de.ble1st.vigil.kern.waechter.Schluesselstufe
import de.ble1st.vigil.kern.waechter.Waechter

/**
 * **Ausweg-Bewerter #67** in der Laufzeit (M6 Dl. 3): sammelt die Auswegfakten (Fakten der Prüfstelle, Vigils
 * Biometrie-Schlüssel, Protokoll schreibbar, Protokollschlüssel, Keystore-Stufe), bewertet rein in `:kern` und meldet
 * **einmal je Verschlechterung** eine Mitteilung WARNUNG (Kanal `warnungen`, Antippen ⇒ Wächter „Auswege“). Der
 * Befund ist ein **Zustand** (Protokollzeile ZUSTAND bei jeder Änderung), nie ein Ausfall; keine Ereignisart. Läuft im
 * 6-h-Takt, beim Dienststart und auf „Jetzt prüfen“. Auf dem Strang aufrufen.
 *
 * **E-45:** Stufe und Attestierung werden am Signaturschlüssel (`vigil_protokoll_sig`) gelesen – nach dem Update
 * auf 0.9.3 vor der Migration fehlt der, dann meldet der Bewerter „Protokollschlüssel fehlt oder ist veraltet“.
 */
class Auswegdienst(private val d: Dienste, app: Context) {
    private val quelle = AndroidSchluesselquelle(app)

    /** Letzter Befund dieses Prozesses (Seiten, Debug). */
    @Volatile
    var letzter: Auswegbefund? = null
        private set

    fun fakten(): Auswegfakten = Auswegfakten(
        fakten = runCatching { d.fakten.fakten() }.getOrNull(),
        biometrieSchluessel = runCatching { d.daten.biometrie.vorhanden() }.getOrNull(),
        protokollSchreibbar = runCatching { dateiSchreibbar() && schluesselRechnet() }.getOrNull(),
        protokollSchluessel = runCatching { schluesselRechnet() }.getOrNull(),
        schluesselstufe = stufe(),
        // V-02: gespeicherter Attestierungszustand (Attestierungsablage) statt nur Ableitung aus der Stufe.
        attestierung = runCatching { quelle.attestierungszustand(KeystoreProtokollSchluessel.ALIAS) }.getOrNull(),
    )

    /** Bewerten ohne Seiteneffekte (Seite, wenn noch kein Lauf war). */
    fun ansehen(): Auswegbefund = letzter ?: AuswegBewerter.bewerten(fakten())

    /** Lauf: bewerten, Zustandszeile bei Änderung, Mitteilung einmal je Verschlechterung. [anpassen] nur Debug. */
    fun pruefen(anpassen: (Auswegfakten) -> Auswegfakten = { it }): Auswegbefund {
        val b = AuswegBewerter.bewerten(anpassen(fakten()))
        letzter = b
        val w = Waechter.AUSWEGE
        val gemeldet = runCatching { d.gesundheit.gemeldet(w) }.getOrNull()
        // Vor dem Abschluss der Einführung (noch keine PIN, keine Codes) keine Meldung – wie die Erinnerung (D2-3).
        val eingefuehrt = runCatching { d.daten.einfuehrung.lesen().abgeschlossen }.getOrDefault(false)
        if (eingefuehrt && AuswegBewerter.melden(b, gemeldet)) {
            d.melder.mitteilen(
                Mitteilung(Meldestufe.WARNUNG, "auswege", TITEL, b.text, ziel = Meldeziel.waechter(w.name)),
            )
        }
        if (eingefuehrt && gemeldet.orEmpty() != b.merkmal) {
            runCatching { d.gesundheit.gemeldetSetzen(w, b.merkmal.ifEmpty { null }) }
            val jetzt = d.uhr.wandMs()
            d.ereignisse.befund(Waechterbefund(w.titel, Befundart.ZUSTAND, b.text, jetzt, d.uhr.laufMs()))
        }
        d.gesundheit.erfolg(w)
        return b
    }

    /** Wochenbericht: der Ausweg-Zustand als Befund, wenn er rot ist. */
    fun zustandsbefund(jetzt: Long): Waechterbefund? = letzter?.takeIf { it.stufe != null }?.let {
        Waechterbefund(Waechter.AUSWEGE.titel, Befundart.ZUSTAND, it.text, jetzt, 0)
    }

    private fun dateiSchreibbar(): Boolean {
        val f = d.daten.protokollDatei.datei
        return if (f.exists()) f.canWrite() else f.parentFile?.canWrite() != false
    }

    private fun schluesselRechnet(): Boolean = d.daten.protokoll.schluessel.signieren(PROBE) != null

    private fun stufe(): Schluesselstufe? = when (quelle.stufe(KeystoreProtokollSchluessel.ALIAS)) {
        null -> null
        "TEE" -> Schluesselstufe.TEE
        "STRONGBOX" -> Schluesselstufe.STRONGBOX
        "SOFTWARE" -> Schluesselstufe.SOFTWARE
        else -> Schluesselstufe.UNBEKANNT
    }

    companion object {
        const val TITEL: String = "Auswege prüfen"
        private val PROBE = "vigil-ausweg-probe".toByteArray()
    }
}
