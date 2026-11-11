package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Bundle
import android.os.UserManager
import de.ble1st.vigil.kern.update.Installiersitzung
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Sitzungsergebnis
import de.ble1st.vigil.kern.update.Sitzungsstatus
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * **Die einzige `PackageInstaller`-Stelle von Vigil** (#63, Konsist): liest die installierte App und die APK-Kopie
 * (`getPackageArchiveInfo` mit `GET_SIGNING_CERTIFICATES` – eine ungültige Signatur macht die Datei unlesbar),
 * legt die Session an (`MODE_FULL_INSTALL`, `setAppPackageName` als zweite Schicht, `INSTALL_REASON_POLICY`,
 * **`setRequireUserAction(USER_ACTION_NOT_REQUIRED)`** – als Device Owner ohne Dialog), schreibt die Kopie und liefert
 * den SHA-256 der **geschriebenen** Bytes (Hash 2). `commit` ruft nur `kern/update/Selbstupdate` – nach dem
 * Hash-Vergleich. Das Ergebnis kommt über [ruecksender] beim nicht exportierten Empfänger in `:laufzeit` an.
 *
 * Keine `REQUEST_INSTALL_PACKAGES`: als Device Owner verlangt die Session keine Nutzeraktion (Warden K-11).
 */
class Installierer(context: Context, private val ruecksender: (Int, Paketstand) -> IntentSender) {
    private val app: Context = context.applicationContext
    private val pm: PackageManager get() = app.packageManager
    private val installer: PackageInstaller
        get() {
            Hauptfadenpruefung.pruefen("PackageInstaller")
            return pm.packageInstaller
        }

    val eigenesPaket: String = app.packageName

    fun installiert(): Paketstand? = stand(pm.getPackageInfo(eigenesPaket, FLAGS))

    /** Manifest und Signer einer APK-Datei; `null` = keine lesbare APK (oder Signatur ungültig). */
    fun archiv(datei: File): Paketstand? =
        if (datei.isFile) pm.getPackageArchiveInfo(datei.absolutePath, FLAGS)?.let(::stand) else null

    fun deviceOwner(): Boolean =
        app.getSystemService(DevicePolicyManager::class.java)?.isDeviceOwnerApp(eigenesPaket) == true

    /** `DISALLOW_INSTALL_APPS` (aus jeder Quelle) – sperrt auch den Device Owner. */
    fun installSperre(): Boolean =
        app.getSystemService(UserManager::class.java).hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS)

    /** Offene eigene Installations-Sessions (L7-Fakt `selbstupdateOffen`); `null` = nicht lesbar. */
    fun offeneSitzungen(): Int? = runCatching { installer.mySessions.size }.getOrNull()

    /**
     * **SA-11 (Sicherheitsaudit 11.11.2026, 1.1.16):** eigene Sessions, die nie übergeben wurden (`!isCommitted`),
     * beim Prozessstart verwerfen. Endet der Prozess zwischen `createSession` und `commit` (getötet beim Schreiben
     * von bis zu 100 MiB, Neustart), bleibt die Session sonst tagelang bei Android liegen – bis 1.1.15 hielt sie
     * `selbstupdateOffen` wahr, und L7 verweigerte so lange jede neue Installations-Sperre, auch einzeln. Nur beim
     * Start auf dem Strang aufrufen: dort läuft keine eigene Installation (sie läuft ganz in einer Strang-Aufgabe).
     * Übergebene Sessions (Android installiert gerade) bleiben. Liefert die Zahl der verworfenen; `null` = nicht
     * lesbar.
     */
    fun verwaisteVerwerfen(): Int? = runCatching {
        installer.mySessions.filter { !it.isCommitted }.count { s ->
            runCatching { installer.abandonSession(s.sessionId) }.isSuccess
        }
    }.getOrNull()

    /** SA-11: [verwaisteVerwerfen] als Teiltext des Betriebsstart-Schritts „Betrieb“. */
    fun resteVerwerfen(): String = "Selbstupdate-Reste: " + when (val n = verwaisteVerwerfen()) {
        null -> "Sessions nicht lesbar"
        0 -> "keine"
        else -> "$n verwaiste Session(s) verworfen"
    }

    /** Die Session-Seite für `kern/update/Selbstupdate`; [kopie] ist die eigene Kopie aus `:daten/Updateablage`. */
    fun sitzung(kopie: () -> File): Installiersitzung = object : Installiersitzung {
        override fun oeffnen(ziel: Paketstand, groesse: Long): Int {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(eigenesPaket)
                setInstallReason(PackageManager.INSTALL_REASON_POLICY)
                setSize(groesse)
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            return installer.createSession(params)
        }

        override fun schreiben(id: Int): String {
            val datei = kopie()
            val digest = MessageDigest.getInstance(SHA256)
            installer.openSession(id).use { s ->
                DigestInputStream(datei.inputStream(), digest).use { ein ->
                    s.openWrite(SCHREIBNAME, 0, datei.length()).use { aus ->
                        ein.copyTo(aus)
                        s.fsync(aus)
                    }
                }
            }
            return digest.digest().joinToString("") { "%02X".format(it) }
        }

        override fun commit(id: Int, ziel: Paketstand) {
            installer.openSession(id).use { s -> s.commit(ruecksender(id, ziel)) }
        }

        override fun verwerfen(id: Int) {
            runCatching { installer.abandonSession(id) }
        }
    }

    private fun stand(info: PackageInfo): Paketstand? {
        val paket = info.packageName
        val signing = info.signingInfo
        val signer = signing?.apkContentsSigners?.toList().orEmpty()
        // E-103: v3-Lineage (ältestes Zertifikat zuerst, das letzte ist der aktuelle Signer). SA-10: ohne Rotation
        // liefert Android hier den aktuellen Signer (nicht leer); mehrere Signer ⇒ null ⇒ leer.
        val history = signing?.signingCertificateHistory?.toList().orEmpty()
        val flags = info.applicationInfo?.flags ?: 0
        return Paketstand(
            paket = paket,
            versionCode = info.longVersionCode,
            versionName = info.versionName,
            zertifikate = signer.mapTo(sortedSetOf(), ::sha256),
            zertifikatshistorie = history.mapTo(sortedSetOf(), ::sha256),
            testOnly = flags and ApplicationInfo.FLAG_TEST_ONLY != 0,
            debuggable = flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
        )
    }

    /** SHA-256 (Hex, groß) einer Signatur – gleiches Fingerabdruck-Format wie in `kern/update`. */
    private fun sha256(s: Signature): String =
        MessageDigest.getInstance(SHA256).digest(s.toByteArray()).joinToString("") { "%02X".format(it) }

    companion object {
        private val FLAGS = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        private const val SHA256 = "SHA-256"
        private const val SCHREIBNAME = "vigil.apk"

        /** Extras des Rücksenders (gesetzt in `:laufzeit`, gelesen in [ergebnis]). */
        const val EXTRA_ZIEL_VC: String = "de.ble1st.vigil.extra.UPDATE_ZIEL_VC"
        const val EXTRA_ZIEL_NAME: String = "de.ble1st.vigil.extra.UPDATE_ZIEL_NAME"

        /** Kein `EXTRA_STATUS` im Intent – gilt als Fehlschlag. */
        private const val STATUS_FEHLT = Int.MIN_VALUE

        /** Ergebnis aus den Extras des Installer-Broadcasts (jeder unbekannte Status ist ein Fehlschlag). */
        fun ergebnis(extras: Bundle?): Sitzungsergebnis {
            val roh = extras?.getInt(PackageInstaller.EXTRA_STATUS, STATUS_FEHLT) ?: STATUS_FEHLT
            return Sitzungsergebnis(
                sessionId = extras?.getInt(PackageInstaller.EXTRA_SESSION_ID, -1) ?: -1,
                status = status(roh),
                roh = roh,
                zielVersionCode = extras?.getLong(EXTRA_ZIEL_VC, -1L) ?: -1L,
                zielVersionName = extras?.getString(EXTRA_ZIEL_NAME),
                meldung = extras?.getString(PackageInstaller.EXTRA_STATUS_MESSAGE),
            )
        }

        fun status(roh: Int): Sitzungsstatus = when (roh) {
            PackageInstaller.STATUS_SUCCESS -> Sitzungsstatus.ERFOLG
            PackageInstaller.STATUS_PENDING_USER_ACTION -> Sitzungsstatus.NUTZERAKTION_VERLANGT
            PackageInstaller.STATUS_FAILURE_BLOCKED -> Sitzungsstatus.BLOCKIERT
            PackageInstaller.STATUS_FAILURE_ABORTED -> Sitzungsstatus.ABGEBROCHEN
            PackageInstaller.STATUS_FAILURE_INVALID -> Sitzungsstatus.UNGUELTIG
            PackageInstaller.STATUS_FAILURE_CONFLICT -> Sitzungsstatus.KONFLIKT
            PackageInstaller.STATUS_FAILURE_STORAGE -> Sitzungsstatus.SPEICHER
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> Sitzungsstatus.INKOMPATIBEL
            else -> Sitzungsstatus.FEHLGESCHLAGEN
        }

        /** `STATUS_PENDING_USER_ACTION`: nie den Bestätigungs-Intent starten – Session verwerfen. */
        fun verwerfen(context: Context, sessionId: Int) {
            if (sessionId < 0) return
            runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
        }
    }
}
