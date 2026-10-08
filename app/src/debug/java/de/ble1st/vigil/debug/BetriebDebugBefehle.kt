package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.betrieb.Prozessenden
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.update.Updatepruefung
import java.io.File

/**
 * **Nur Debug** (M7 Dl. 1) über den `ExportDebugReceiver` (`X`): Selbstupdate, Selbstprüfung, Prozessenden, Backup,
 * Selbstschutz. Dateien: absoluter Pfad oder relativ zu `files/` der App. Eine APK aus `/data/local/tmp` legt man so in
 * `files/` (die App selbst darf `/data/local/tmp` nicht lesen):
 * `adb shell "cat /data/local/tmp/probe.apk | run-as de.ble1st.vigil sh -c 'cat > files/probe.apk'"`.
 *
 * * `update_pruefen --es datei probe.apk` – wie „APK wählen“ ohne SAF: Kopie, Hash 1, jede Regel im Klartext.
 * * `update_installieren --es datei probe.apk --ez freigabe true` – prüfen und installieren **ohne PIN** (die
 *   Debug-Freigabe ersetzt den Nachweis; ohne `freigabe true` nur Prüfung). Ergebnis kommt über den Empfänger.
 * * `update_stand` – was die Seite `Update` zeigt.
 * * `integritaet_jetzt` – Selbstprüfung #59 jetzt (Fakten, Signaturstatus, Befunde).
 * * `exit_gruende` – rohe Prozessenden (Grund, Status, Zeit, versionCode, Beschreibung) und die Erfassung #60 jetzt.
 * * `backup_status` – `isBackupServiceEnabled`.
 * * `selbstschutz_stand` – beide Teile von `self_protection` zurückgelesen, im Soll?
 */
class BetriebDebugBefehle(private val app: Context, private val d: Dienste) {
    val befehle: Set<String> = setOf(
        "update_pruefen", "update_installieren", "update_stand", "integritaet_jetzt", "exit_gruende",
        "backup_status", "selbstschutz_stand",
    )

    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "update_pruefen" -> pruefen(i, "update_pruefen")
            "update_installieren" -> {
                val p = pruefen(i, "update_installieren")
                if (!i.getBooleanExtra("freigabe", false)) {
                    Log.i(TAG, "update_installieren: ohne --ez freigabe true nur geprüft")
                } else if (p.erlaubt) {
                    Log.i(TAG, "update_installieren (Debug-Freigabe statt PIN): ${d.update.installieren()}")
                }
            }
            "update_stand" -> d.update.bild().let { b ->
                Log.i(TAG, "update_stand: ${b.versionName} (${b.versionCode}) do=${b.deviceOwner} " +
                    "offen=${b.sitzungOffen} letztes=${b.letztes} start=${b.start} pruefung=${b.pruefung?.erlaubt}")
            }
            "integritaet_jetzt" -> {
                val f = d.betrieb.fakten()
                val e = d.betrieb.integritaetPruefen()
                Log.i(TAG, "integritaet_jetzt: release=${f.releaseBuild} debuggable=${f.debuggable} " +
                    "debugger=${f.debugger} signer=${f.eigeneSigner?.size} erwartet=${f.erwartet.ifEmpty { "leer" }} " +
                    "⇒ ${e.signatur} stufe=${e.stufe} eigener=${e.eigenerKurz} befunde=${e.befunde.map { it.text }}")
            }
            "exit_gruende" -> {
                val roh = d.betrieb.enden()
                Log.i(TAG, "exit_gruende: ${roh?.size ?: "nicht lesbar"} Einträge")
                roh?.forEach { e ->
                    Log.i(TAG, "exit grund=${e.grund} art=${Prozessenden.art(e)} status=${e.status} zeit=${e.zeitMs} " +
                        "vc=${e.versionCode} beschreibung=${e.beschreibung}")
                }
                Log.i(TAG, "exit_gruende Erfassung: ${d.betrieb.prozessendenErfassen()}")
            }
            "backup_status" -> Log.i(TAG, "backup_status: isBackupServiceEnabled=${d.zugriff.backupDienst()}")
            "selbstschutz_stand" -> {
                val t = runCatching { d.zugriff.selbstschutzTeile() }.getOrNull()
                val soll = KatalogId("self_protection") in d.daten.soll.lesen().ids
                Log.i(TAG, "selbstschutz_stand: stoppGesperrt=${t?.first} deinstallierenGesperrt=${t?.second} " +
                    "imSoll=$soll")
            }
        }
    }

    private fun pruefen(i: Intent, befehl: String): Updatepruefung {
        val pfad = i.getStringExtra("datei").orEmpty()
        val datei = if (pfad.startsWith("/")) File(pfad) else File(app.filesDir, pfad)
        val p = d.update.pruefen { datei.inputStream() }
        Log.i(TAG, "$befehl ${datei.name}: ${if (p.erlaubt) "ERLAUBT" else "VERWEIGERT"} groesse=${p.groesse} " +
            "sha256=${p.sha256}")
        p.regeln.forEach { r -> Log.i(TAG, "$befehl regel ${r.regel} ${r.stand}: ${r.text}") }
        return p
    }

    private companion object {
        const val TAG = "VigilDebug"
    }
}
