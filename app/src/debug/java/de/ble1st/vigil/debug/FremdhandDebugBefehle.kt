package de.ble1st.vigil.debug

import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Verarbeitung
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.kern.waechter.BiometrieWaechter
import de.ble1st.vigil.kern.waechter.Bootlage
import de.ble1st.vigil.kern.waechter.BootspurBewerter
import de.ble1st.vigil.kern.waechter.BootspurWaechter
import de.ble1st.vigil.kern.waechter.Bootspurstand
import de.ble1st.vigil.kern.waechter.DisplaysperreBewerter
import de.ble1st.vigil.kern.waechter.DisplaysperreWaechter
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Grundlinienablage
import de.ble1st.vigil.kern.waechter.Kanarienvogel
import de.ble1st.vigil.kern.waechter.Kanarienzustand
import de.ble1st.vigil.kern.waechter.Sperrlage
import de.ble1st.vigil.kern.waechter.Sperrstufe
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterumgebung
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis

/**
 * **Nur Debug-Build** – Befehle für „Gerät in fremder Hand“ (M5 Dl. 2, #32–#37, #43) über den
 * [WaechterDebugReceiver], auf dem Strang. Synthetisch ist nur der **Eingang**; Bewerter, Pipeline (Entprellung,
 * Flutschutz, Protokoll), Reaktionstabelle und Melder sind echt. `displaysperre_test`, `biometrie_test` und
 * `boot_spur` ändern **keine** echte Grundlinie bzw. Boot-Spur; `fehlversuch` geht über das echte Signal (Zähler echt,
 * ab der Schwelle startet das Gerät neu).
 */
internal class FremdhandDebugBefehle(private val d: Dienste) {
    /** `fehlversuch --ei anzahl n [--ez richtig true]`: n synthetische `onPasswordFailed` bzw. ein Erfolg. */
    fun fehlversuch(anzahl: Int, richtig: Boolean) {
        val signal = if (richtig) Signal.PASSWORT_RICHTIG else Signal.PASSWORT_FALSCH
        repeat(if (richtig) 1 else anzahl.coerceIn(1, HOECHSTENS)) { i ->
            Log.i(TAG, "fehlversuch ${i + 1}: Signal $signal (synthetisch)")
            d.verteiler.verteilen(Systemereignis(signal, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
        }
        Log.i(TAG, "fehlversuch: Zähler jetzt ${runCatching { d.daten.fehlversuche.lesen() }.getOrNull()}")
    }

    /**
     * `displaysperre_test --ez sicher false [--ei stufe <DPM>] [--ez soll true]`: synthetischer Ist gegen die
     * synthetische Grundlinie „sicher, hoch“ durch den echten Bewerter; Ereignisse in die Pipeline. Ohne Extras:
     * „Sperre entfernt“ (GEFAHR).
     */
    fun displaysperre(sicher: Boolean, stufe: Int?, soll: Boolean) {
        val alt = Sperrlage(true, Sperrstufe.HOCH)
        val neu = Sperrlage(sicher, stufe ?: if (sicher) Sperrstufe.HOCH else Sperrstufe.KEINE)
        val b = DisplaysperreBewerter.bewerten(alt, neu)
        Log.i(TAG, "displaysperre_test $alt → $neu: stufe=${b.stufe} text=${b.text} zustand=${b.zustand}")
        val verlangt = if (soll) Sperrstufe.HOCH else null
        DisplaysperreWaechter.ereignisse(b, neu, verlangt, System.currentTimeMillis(), SystemClock.elapsedRealtime())
            .forEach { einspeisen("displaysperre_test", it) }
        val echt = runCatching { d.daten.grundlinien.lesen().von(Waechter.DISPLAYSPERRE) }.getOrNull()
        Log.i(TAG, "displaysperre_test: echte Grundlinie unverändert ${echt?.bekannt}")
    }

    /**
     * `biometrie_test`: der echte Biometrie-Wächter gegen eine **Kopie** der Grundlinie („aktiv“) mit einem
     * Kanarienschlüssel, der „ungültig“ meldet (Keystore und echte Grundlinie bleiben unberührt).
     */
    fun biometrie() {
        val linien = Kopie(Grundlinien().mit(Waechter.BIOMETRIE, Grundlinie(setOf(BiometrieWaechter.AKTIV))))
        val u = Waechterumgebung(
            linien, Gesundheit(KopieGesundheit(), d.uhr) {}, { einspeisen("biometrie_test", it) },
            { b -> d.ereignisse.befund(b) }, d.uhr,
        )
        val kanarie = object : Kanarienvogel {
            override fun zustand(): Kanarienzustand = Kanarienzustand.UNGUELTIG

            override fun anlegen(): Boolean = true

            override fun verwerfen() = Unit
        }
        val bericht = BiometrieWaechter(kanarie, { true }, u).laufen()
        Log.i(TAG, "biometrie_test: ${bericht.text} ereignisse=${bericht.ereignisse}")
        Log.i(TAG, "biometrie_test: echter Kanarienschlüssel vorhanden=${d.daten.kanarie.vorhanden()}")
    }

    /**
     * `boot_spur [--ez shutdown false] [--ez safe true] [--ei luecke n] [--ez vigil true]`: synthetischer Übergang
     * vom Boot „jetzt − 1 − Lücke“ in den jetzigen Boot durch den echten Bewerter; Meldungen in die Pipeline. Die
     * echte Boot-Spur bleibt.
     */
    fun bootspur(shutdown: Boolean, safe: Boolean, luecke: Int, vigil: Boolean) {
        val boot = d.zustand.boot()
        val gesehen = boot - 1 - luecke.coerceAtLeast(0)
        val alt = Bootspurstand(gesehen = gesehen, sauber = if (shutdown) gesehen else null)
        val lage = Bootlage(
            boot = boot,
            sicherJetzt = safe,
            sicherGesperrt = false,
            vigilNeustart = if (vigil) Neustartmarke(gesehen, 1L, "Debug boot_spur") else null,
            gegenprobe = null,
            wandMs = System.currentTimeMillis(),
            safeBootImSoll = SAFE_BOOT in runCatching { d.daten.soll.lesen().ids }.getOrDefault(emptySet()),
        )
        val b = BootspurBewerter.bewerten(alt, lage)
        Log.i(TAG, "boot_spur $alt → BOOT_COUNT $boot safe=$safe: ${b.zeile} meldungen=${b.meldungen.map { it.art }}")
        b.meldungen.forEach {
            einspeisen("boot_spur", BootspurWaechter.ereignis(it, lage.wandMs, SystemClock.elapsedRealtime()))
        }
        Log.i(TAG, "boot_spur: echte Spur unverändert ${runCatching { d.daten.bootspur.lesen() }.getOrNull()}")
    }

    /** `notfall_pin_setzen --es pin <Ziffern> [--ez entfernen true]` – **Debug ohne Haupt-PIN** (Seite: Dl. 4). */
    fun notfallPin(pin: String?, entfernen: Boolean) {
        if (entfernen) {
            Log.i(TAG, "notfall_pin_setzen entfernen: ${d.nachweis.notfallEntfernen()}")
            return
        }
        val p = requireNotNull(pin) { "--es pin fehlt" }
        val r = d.nachweis.notfallSetzen(p.toCharArray(), p.toCharArray())
        Log.i(TAG, "notfall_pin_setzen: ${r.javaClass.simpleName} (Debug, ohne Haupt-PIN; Eingabe im PIN-Dialog)")
    }

    private fun einspeisen(befehl: String, e: Ereignis) {
        val v = d.ereignisse.verarbeiten(e)
        d.verteiler.zaehlen(e)
        val wie = when (v) {
            is Verarbeitung.Entprellt -> "entprellt (60 s)"
            is Verarbeitung.Gezaehlt -> "nur gezählt"
            is Verarbeitung.Weitergegeben -> if (v.gefaltet) "Flutschutz: zusammengefasst" else "protokolliert"
        }
        Log.i(TAG, "$befehl eingespeist ${e.art} stufe=${e.stufe}: $wie")
    }

    private class Kopie(var g: Grundlinien) : Grundlinienablage {
        override fun lesen(): Grundlinien = g

        override fun schreiben(g: Grundlinien): Result<Unit> = Result.success(Unit).also { this.g = g }
    }

    private class KopieGesundheit(var s: Gesundheitsstand = Gesundheitsstand()) : Gesundheitsablage {
        override fun lesen(): Gesundheitsstand = s

        override fun schreiben(stand: Gesundheitsstand): Result<Unit> = Result.success(Unit).also { s = stand }
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val HOECHSTENS = 20
        val SAFE_BOOT = KatalogId("safe_boot")
    }
}
