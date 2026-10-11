package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.ports.FaktenQuelle

/**
 * Vigils eigener Stand, den die Prüfstelle braucht (PIN, Codes, Export, Uhr-Marke, Kiosk) – gespeichert in
 * `:daten`, hereingereicht über [Eigenquelle], damit `:geraet` `:daten` nicht kennt (Plan §2.1). `null` je Feld =
 * nicht lesbar.
 *
 * @property letzterExportWandMs Wanduhr des letzten Exports; `null` = nie exportiert (Export kommt in M6).
 * @property uhrmarkeWandMs Uhr-Hochwassermarke (`sentinel/ClockWatch.kt`); `null` = keine.
 * @property biometrieSchluessel **E-96:** Vigils Biometrie-Nachweis-Schlüssel vorhanden und gültig; `null` = unlesbar.
 * @property selbstupdateOffen offene eigene Installations-Sessions > 0 (L7, M7); `null` = nicht lesbar.
 */
data class Eigenstand(
    val pinGesetzt: Boolean,
    val pinSpeicherLesbar: Boolean?,
    val codesUebrig: Int?,
    val letzterExportWandMs: Long?,
    val uhrmarkeWandMs: Long?,
    val kioskEigene: Set<KatalogId>,
    val notrufBestaetigt: Boolean,
    val biometrieSchluessel: Boolean? = null,
    // Bugfind N1: Default null (fail-closed) – „nicht gesetzt“ zählt wie „nicht lesbar“.
    val selbstupdateOffen: Boolean? = null,
) {
    companion object {
        /** Gar nichts lesbar: keine PIN, Speicher und Codes unlesbar ⇒ L1 fail-closed. */
        val UNLESBAR: Eigenstand = Eigenstand(false, null, null, null, null, emptySet(), false)
    }
}

/** Port: liefert den [Eigenstand] (Implementierung in `:app` aus `:daten`). Darf werfen (⇒ [Eigenstand.UNLESBAR]). */
fun interface Eigenquelle {
    fun lesen(): Eigenstand
}

/**
 * Sammelt alle [Fakten] der Prüfstelle zum Ausführungszeitpunkt (Plan §4.2, Warden
 * `policy/android/GateFaktenSammler.kt`). Blockiert (Rücklesen aller Maßnahmen, DHCP bis 2 s) – nie auf dem
 * Hauptfaden. **Wirft nie:** Was sich nicht lesen lässt, wird `null` (der Kern verweigert dann jede Verschärfung,
 * die den Fakt braucht, mit `FAKTEN_UNLESBAR`).
 *
 * Abweichungen von Warden: `apm` bleibt `null` (AdvancedProtectionManager erst API 36; die einzige SDK-Weiche
 * ist die automatische Zeit, Plan §6.4 Regel 7); ohne Telefonie sind die drei Netzweg-Fakten `null` (wie Warden:
 * L5 verweigert dann die WLAN-Schalter-Sperre); `imeAllowlist` = Eingabe-Freigabe ∪ System-Tastaturen.
 */
class FaktenSammler(
    private val system: Systemlage,
    private val massnahmen: Massnahmentabelle,
    private val eigen: Eigenquelle,
    private val werte: () -> Massnahmenwerte,
    private val eigenesPaket: String,
) : FaktenQuelle {
    override fun fakten(): Fakten {
        val e = versuche { eigen.lesen() } ?: Eigenstand.UNLESBAR
        val w = versuche { werte() } ?: Massnahmenwerte()
        val systemImes = versuche { system.systemImes() }
        val telefonie = versuche { system.telefonie() } == true
        val notfall = versuche { Notfallpakete.LISTE.filterTo(sortedSetOf()) { system.installiert(it) } }
        val wand = versuche { system.wandMs() } ?: System.currentTimeMillis()
        return Fakten(
            katalogAktiv = massnahmen.alle().filter { versuche { it.unterstuetzt() && it.ist() == true } == true }
                .mapTo(sortedSetOf()) { it.id },
            kioskEigene = e.kioskEigene,
            codesUebrig = e.codesUebrig,
            letzterExportWandMs = e.letzterExportWandMs,
            jetztWandMs = maxOf(wand, e.uhrmarkeWandMs ?: Long.MIN_VALUE),
            pinGesetzt = e.pinGesetzt,
            pinSpeicherLesbar = e.pinSpeicherLesbar,
            // E-96: System-Biometrie allein zählt nicht – nur mit Vigils gültigem Biometrie-Schlüssel.
            biometrieKlasse3 = Fakten.biometrieAusstieg(versuche { system.biometrieKlasse3() }, e.biometrieSchluessel),
            displaysperre = versuche { system.displaysperre() },
            aktiveIme = versuche { system.aktiveIme() },
            imeAllowlist = systemImes?.let { w.eingabeFreigabe + it },
            launcher = versuche { system.launcher() },
            dialer = versuche { system.dialer() },
            eigenesPaket = eigenesPaket,
            installer = versuche { system.installer() },
            notrufBestaetigt = e.notrufBestaetigt,
            apm = null,
            komplexitaetNeueSperre = versuche { system.erreichteKomplexitaet() < w.komplexitaet },
            notfallPakete = notfall,
            systemImes = systemImes,
            mobileDatenAn = if (telefonie) versuche { system.mobileDatenAn() } else null,
            flugmodusAn = if (telefonie) versuche { system.flugmodusAn() } else null,
            simBereit = if (telefonie) versuche { system.simBereit() } else null,
            notfallRechteFehlen = notfall?.let { n ->
                versuche { n.filterTo(sortedSetOf()) { system.fehlendeNotfallRechte(it).isNotEmpty() } }
            },
            frpKonten = w.frpKonten.size,
            selbstupdateOffen = e.selbstupdateOffen,
        )
    }

    /** Jeder Lesefehler heißt „Fakt unlesbar“. */
    private fun <T> versuche(block: () -> T): T? = runCatching(block).getOrNull()
}
