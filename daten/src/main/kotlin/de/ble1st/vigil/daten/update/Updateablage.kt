package de.ble1st.vigil.daten.update

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.daten.speicher.JsonSpeicher
import de.ble1st.vigil.kern.update.Kopie
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * **Ablage des Selbstupdates** (#63, M7): die gewählte APK als **eigene Kopie** in [ordner] (`noBackupFilesDir/
 * selbstupdate`, nur Vigil schreibt dort). Beim Kopieren entsteht **Hash 1** (SHA-256), die Obergrenze gilt schon
 * beim Lesen (eine zu große Quelle wird nie ganz gelesen). Die Kopie lebt nur zwischen Prüfung und Session.
 */
class Updateablage(private val ordner: File) {
    /** Die Kopie (`kandidat.apk`); `:geraet/Installierer` liest Manifest und Signer daraus. */
    val datei: File get() = File(ordner, KOPIE)

    /** [quelle] (SAF-Strom, `null` = nicht lesbar) kopieren, höchstens [max] Byte, SHA-256 nebenbei. */
    @Synchronized
    fun kopieren(quelle: InputStream?, max: Long): Kopie {
        verwerfen()
        val ein = quelle ?: return Kopie.Unlesbar
        return runCatching {
            Dauerhaft.anlegen(ordner)
            val digest = MessageDigest.getInstance(SHA256)
            var gesamt = 0L
            var zuGross = false
            ein.use { strom ->
                datei.outputStream().use { aus ->
                    val puffer = ByteArray(PUFFER)
                    var n = strom.read(puffer)
                    // Die Obergrenze gilt schon beim Lesen: eine zu große Quelle wird nie ganz gelesen.
                    while (n >= 0 && !zuGross) {
                        gesamt += n
                        zuGross = gesamt > max
                        if (!zuGross) {
                            digest.update(puffer, 0, n)
                            aus.write(puffer, 0, n)
                            n = strom.read(puffer)
                        }
                    }
                    aus.flush()
                    aus.fd.sync()
                }
            }
            if (zuGross) {
                verwerfen()
                Kopie.ZuGross
            } else {
                Kopie.Kopiert(gesamt, hex(digest.digest()))
            }
        }.getOrElse {
            verwerfen()
            Kopie.Unlesbar
        }
    }

    /**
     * **Fehlertestläufe 12.11.2026:** eine schon lokal kopierte Datei ([eingang], `:app/Dateieingang`, in
     * `noBackupFilesDir` – dasselbe Dateisystem) **übernehmen** statt ein zweites Mal kopieren: zu groß ⇒ verworfen,
     * sonst fsync und atomar umbenennen. Hash 1 ist [sha256], beim Kopieren außerhalb des Strangs mitgerechnet (wie bis
     * 1.1.15 beim Kopieren nebenher) – der Strang liest die bis zu 100 MiB nicht noch einmal. Fehlt die Datei, passt
     * die Größe nicht zu [groesse] oder scheitert ein Schritt ⇒ [Kopie.Unlesbar]. Die Eingangsdatei ist danach weg.
     */
    @Synchronized
    fun uebernehmen(eingang: File?, groesse: Long, sha256: String?, max: Long): Kopie {
        verwerfen()
        if (eingang == null || !eingang.isFile || sha256.isNullOrEmpty()) {
            runCatching { eingang?.delete() }
            return Kopie.Unlesbar
        }
        return runCatching {
            val laenge = eingang.length()
            if (laenge > max) {
                eingang.delete()
                return@runCatching Kopie.ZuGross
            }
            check(laenge == groesse) { "Eingang verändert" }
            Dauerhaft.anlegen(ordner)
            FileOutputStream(eingang, true).use { it.fd.sync() }
            check(eingang.renameTo(datei)) { "Eingang nicht übernehmbar" }
            Dauerhaft.verzeichnis(ordner)
            Kopie.Kopiert(laenge, sha256)
        }.getOrElse {
            runCatching { eingang.delete() }
            verwerfen()
            Kopie.Unlesbar
        }
    }

    /** SHA-256 der Kopie jetzt neu; `null` = fehlt oder unlesbar. */
    fun hash(): String? = runCatching { if (datei.isFile) sha256(datei) else null }.getOrNull()

    fun verwerfen() {
        runCatching { datei.delete() }
    }

    companion object {
        private const val KOPIE = "kandidat.apk"
        private const val PUFFER = 64 * 1024
        const val SHA256: String = "SHA-256"

        fun sha256(datei: File): String = datei.inputStream().use { ein ->
            val digest = MessageDigest.getInstance(SHA256)
            val puffer = ByteArray(PUFFER)
            while (true) {
                val n = ein.read(puffer)
                if (n < 0) break
                digest.update(puffer, 0, n)
            }
            hex(digest.digest())
        }

        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }
    }
}

/**
 * Marken des Selbstupdates (`zustand/update.json`): die zuletzt gestartete Session (Ziel-Version, Zeit) und das
 * letzte Ergebnis (für die Seite `Update` und „einmal je Ergebnis protokollieren“ – der Empfänger kann nach dem
 * Update im neuen Prozess laufen).
 */
class Updatemarken(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), UpdateForm.serializer())

    fun lesen(): Result<UpdateForm> = runCatching { speicher.lesen() ?: UpdateForm() }

    @Synchronized
    fun gestartet(sessionId: Int, zielVersionCode: Long, wandMs: Long): Result<Unit> = runCatching {
        val alt = lesen().getOrDefault(UpdateForm())
        speicher.schreiben(alt.copy(offen = sessionId, zielVersionCode = zielVersionCode, startWandMs = wandMs))
            .getOrThrow()
    }

    /**
     * Ergebnis ablegen; `false`, wenn genau dieses Ergebnis schon abgelegt war. N2: die Kennung ist
     * Session-ID + Status + **Start der Session** – Session-IDs beginnen nach einem Neustart wieder niedrig,
     * eine reine (Session-ID, Status)-Kennung würde ein neues Ergebnis mit recycelter ID unterschlagen.
     */
    @Synchronized
    fun ergebnis(e: Ergebnisform): Result<Boolean> = runCatching {
        val alt = lesen().getOrThrow()
        val start = alt.startWandMs
        val schon = alt.letztes?.let {
            it.sessionId == e.sessionId && it.status == e.status && it.startWandMs == start
        } == true
        if (schon) return@runCatching false
        speicher.schreiben(alt.copy(offen = null, letztes = e.copy(startWandMs = start))).getOrThrow()
        true
    }

    @Serializable
    data class UpdateForm(
        val offen: Int? = null,
        val zielVersionCode: Long? = null,
        val startWandMs: Long? = null,
        val letztes: Ergebnisform? = null,
    )

    @Serializable
    data class Ergebnisform(
        val sessionId: Int,
        val status: String,
        val zielVersionCode: Long,
        val text: String,
        val wandMs: Long,
        /** Start der Session (`gestartet`), zur Dedup-Kennung (N2); `null` = ältere Datei. */
        val startWandMs: Long? = null,
    )
}
