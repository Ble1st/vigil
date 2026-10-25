package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.waechter.EingriffWaechter
import de.ble1st.vigil.kern.waechter.Eingriffsbefund
import de.ble1st.vigil.kern.waechter.Eingriffsbilanz
import de.ble1st.vigil.kern.waechter.Systembau
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.waechter.ApkEingriffspruefer
import de.ble1st.vigil.waechter.AppLeser
import de.ble1st.vigil.waechter.SystembauLeser

/**
 * **Nur Debug-Build – F-Eingriffswerkzeuge (1.1.0)**: Magisk, LSPosed oder ein anderer Systembau lassen sich am
 * Emulator nicht echt herstellen (der **echte** Auslöser für Xposed-Modul und Frida-Gadget ist die Test-APK
 * `testapk-eingriff.apk`). Über den [WaechterDebugReceiver], auf dem Strang:
 *
 * * `eingriff_test [--es befund <BEFUND>] [--es paket <pkg>] [--es tags <ro.build.tags>] [--es typ
 *   <ro.build.type>]` – der **echte** Wächter für **diesen** Lauf mit einem zusätzlichen, erfundenen Befund (mit
 *   `paket` an einer installierten App: `ROOT_VERWALTUNG`, `HOOK_VERWALTUNG`, `XPOSED_MODUL`, `FRIDA_GADGET`,
 *   `LSPATCH`; ohne `paket` am Systembau: `TEST_KEYS`, `ENTWICKLERBAU`) und/oder einem erfundenen Systembau
 *   (`tags`/`typ`, sonst der echte). Ereignis, Benachrichtigung, Protokoll und Grundlinie sind echt; der nächste
 *   normale Lauf liest wieder den echten Stand (ein erfundener Befund verschwindet still, die App wird neu geprüft; ein
 *   echter Befund, den der erfundene Systembau verdeckt hatte, meldet dann – so lässt sich `EINGRIFF_INDIZ` auch an
 *   einem `userdebug`-Emulator echt auslösen);
 * * `eingriff_pruefen --es paket <pkg>` – Manifest und APK einer App direkt prüfen (ohne Merkmal, ohne Ereignis);
 * * `eingriff_lesen` – Systembau, Bilanz und offene/vertraute Befunde der Grundlinie;
 * * `eingriff_vertrauen --es paket <pkg|@system>` – vertrauen (**hier ohne PIN**; in `src/main` nur
 *   `Dienste.eintragBestaetigen` mit frischer PIN).
 */
internal class EingriffDebugBefehle(private val context: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "eingriff_test" -> test(i)
            "eingriff_pruefen" -> pruefen(requireNotNull(i.getStringExtra("paket")) { "--es paket fehlt" })
            "eingriff_lesen" -> lesen()
            "eingriff_vertrauen" -> vertrauen(requireNotNull(i.getStringExtra("paket")) { "--es paket fehlt" })
        }
    }

    private fun waechter(): EingriffWaechter =
        checkNotNull(d.waechter.lauf(Waechter.EINGRIFFSWERKZEUGE) as? EingriffWaechter) { "nicht verdrahtet" }

    private fun test(i: Intent) {
        val befund = i.getStringExtra("befund")?.let { Eingriffsbefund.valueOf(it.uppercase()) }
        val ziel = when {
            befund == null -> null
            befund.app -> requireNotNull(i.getStringExtra("paket")) { "--es paket fehlt (App-Befund)" }
            else -> EingriffWaechter.SYSTEM
        }
        val zusatz = if (befund == null || ziel == null) emptyMap() else mapOf(ziel to mapOf(befund to BELEG))
        val echt = SystembauLeser().lesen()
        val bau = Systembau(i.getStringExtra("tags") ?: echt.tags, i.getStringExtra("typ") ?: echt.typ)
        val b = waechter().pruefen(bau, zusatz)
        Log.i(TAG, "eingriff_test ${ziel ?: "-"} ${befund?.name ?: "-"} systembau=$bau: ${b.text} " +
            "ereignisse=${b.ereignisse} ausfall=${b.ausfall ?: "-"}")
    }

    private fun pruefen(paket: String) {
        val app = AppLeser(context).lesen().firstOrNull { it.paket == paket }
        if (app == null) {
            Log.w(TAG, "eingriff_pruefen $paket: App nicht gefunden")
            return
        }
        val start = d.uhr.laufMs()
        val r = ApkEingriffspruefer(context).pruefen(app)
        Log.i(TAG, "eingriff_pruefen $paket: $r in ${d.uhr.laufMs() - start} ms, APKs ${app.apks.size}")
    }

    private fun lesen() {
        val g = d.daten.grundlinien.lesen().von(Waechter.EINGRIFFSWERKZEUGE)
        val b = g?.let(Eingriffsbilanz::aus)
        Log.i(
            TAG,
            "eingriff_lesen: systembau=${SystembauLeser().lesen()}; " +
                (b?.let {
                    "${EingriffWaechter.zusammenfassung(it)}; offen=${it.offen}; vertraut=${it.vertraut}; " +
                        "ausstehend=${it.ausstehend}; nicht prüfbar=${it.unlesbar}"
                } ?: "keine Grundlinie"),
        )
    }

    private fun vertrauen(paket: String) {
        val ok = d.waechter.bestaetigen(Waechter.EINGRIFFSWERKZEUGE, paket, OHNE_PIN)
        Log.i(TAG, "eingriff_vertrauen $paket ($OHNE_PIN): $ok")
    }

    companion object {
        private const val TAG = "VigilDebug"
        private const val OHNE_PIN = "Debug, ohne PIN"
        private const val BELEG = "Debug-Befehl eingriff_test"

        val BEFEHLE: Set<String> = setOf("eingriff_test", "eingriff_pruefen", "eingriff_lesen", "eingriff_vertrauen")
    }
}
