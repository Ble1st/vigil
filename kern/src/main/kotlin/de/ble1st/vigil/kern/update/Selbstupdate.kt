package de.ble1st.vigil.kern.update

import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Protokollbuch

/** Ergebnis der Übernahme der gewählten Datei in den eigenen Speicher (Hash 1 beim Kopieren gebildet). */
sealed interface Kopie {
    data class Kopiert(val groesse: Long, val sha256: String) : Kopie

    /** Mehr als die Obergrenze – die Kopie ist schon gelöscht. */
    data object ZuGross : Kopie

    data object Unlesbar : Kopie
}

/** Lesende Seite des Selbstupdates (`:geraet/Installierer` + `:daten/Updateablage`, verdrahtet in `:app`). */
interface Updateumgebung {
    val eigenesPaket: String

    /**
     * Hinterlegter Release-Fingerabdruck (E-98, `BuildConfig.RELEASE_FINGERPRINT`; nur `:app` liest ihn). Leer =
     * nicht hinterlegt (N16: Fremd-Build ohne `tools/release.sh` – `app/build.gradle.kts` setzt den Wert in
     * `defaultConfig` für **alle** Build-Typen, „leer“ ist also kein Debug-Build) ⇒ die Lineage-Prüfung (E-103)
     * entfällt, Verhalten wie bisher (so wie `Signaturstatus.KEIN_FINGERABDRUCK` der Signatur-Selbstprüfung).
     */
    val erwarteterFingerabdruck: String get() = ""

    /** Die installierte App (Manifest und Signer); `null` = nicht lesbar. */
    fun installiert(): Paketstand?

    /**
     * Manifest, Signer und Signatur-History (v3-Lineage, E-103) der **eigenen Kopie** (`getPackageArchiveInfo` +
     * `GET_SIGNING_CERTIFICATES`).
     */
    fun kandidat(): Paketstand?

    /** SHA-256 der eigenen Kopie, jetzt neu gebildet; `null` = fehlt oder unlesbar. */
    fun kopieHash(): String?

    fun deviceOwner(): Boolean?

    /** `DISALLOW_INSTALL_APPS` aktiv (sperrt auch den Device Owner)? */
    fun installSperre(): Boolean?

    /** Kopie löschen (nach Ablehnung, nach der Session). */
    fun verwerfen()
}

/**
 * Die Installations-Session (nur `:geraet/Installierer`). Die Reihenfolge erzwingt [Selbstupdate.installieren]:
 * [oeffnen] → [schreiben] (liefert Hash 2 der geschriebenen Bytes) → Hash-Vergleich → erst dann [commit].
 */
interface Installiersitzung {
    /** Session anlegen (DO, `USER_ACTION_NOT_REQUIRED`, `setAppPackageName`); liefert die Session-ID. */
    fun oeffnen(ziel: Paketstand, groesse: Long): Int

    /** Die eigene Kopie in die Session schreiben; liefert den SHA-256 der **geschriebenen** Bytes (Hash 2). */
    fun schreiben(id: Int): String

    /** Commit mit dem Ergebnis-Empfänger (nicht exportiert). Nur nach dem zweiten Hash-Vergleich. */
    fun commit(id: Int, ziel: Paketstand)

    fun verwerfen(id: Int)
}

/** Ergebnis von [Selbstupdate.installieren] (synchroner Teil; das Endergebnis kommt über den Empfänger). */
sealed interface Installstart {
    data class Gestartet(val sessionId: Int, val ziel: Paketstand) : Installstart

    /** Vor der Session verweigert (eine Regel verletzt, Kopie verändert) – [grund] im Klartext. */
    data class Verweigert(val grund: String) : Installstart

    /** Abbruch in der Session (Hash 2 ≠ Hash 1, Installer-Fehler) – Session verworfen. */
    data class Abgebrochen(val grund: String) : Installstart
}

/**
 * **Selbstupdate aus Datei** (Plan §4.8, #63; Warden `SelfUpdater`), rein – Gerät und Dateien über Ports. Ablauf:
 *
 * 1. [pruefen]: die gewählte Datei wird in den eigenen Speicher kopiert, **Hash 1** beim Kopieren; erst die Kopie wird
 *    gelesen; alle Regeln ([Updateregeln]); Ablehnung ⇒ Kopie weg, Zeile SICHERHEIT.
 * 2. [installieren] (nur mit frischer PIN, `Nachweisstelle.mitPin` in `:app`): alle Regeln **noch einmal** mit
 *    frischen Werten, die Kopie muss denselben Hash und dasselbe Manifest haben; Session öffnen, Kopie schreiben,
 *    **Hash 2** der geschriebenen Bytes gegen Hash 1 (`hashGleich`) – erst dann `commit`. Abweichung ⇒ Session
 *    verworfen, Abbruch.
 *
 * Die Regel ZERTIFIKAT akzeptiert neben dem identischen Signer eine v3-Rotation, deren History den hinterlegten
 * Release-Fingerabdruck enthält (E-103, [Updateregeln.historyPasst]).
 *
 * Nicht auf dem Hauptfaden (Datei-I/O); `:app` ruft auf dem Strang auf.
 */
class Selbstupdate(
    private val u: Updateumgebung,
    private val sitzung: Installiersitzung,
    private val buch: Protokollbuch,
    private val uhr: Uhr,
    private val maxGroesse: Long = Updateregeln.MAX_GROESSE,
) {
    /** Letzte Prüfung dieses Prozesses (Seite; Installieren nur mit ihr). */
    @Volatile
    var letzte: Updatepruefung? = null
        private set

    /** Datei übernehmen ([kopieren] bekommt die Obergrenze) und prüfen. */
    fun pruefen(kopieren: (Long) -> Kopie): Updatepruefung {
        u.verwerfen()
        val kopie = runCatching { kopieren(maxGroesse) }.getOrDefault(Kopie.Unlesbar)
        val (groesse, hash) = when (kopie) {
            is Kopie.Kopiert -> kopie.groesse to kopie.sha256
            Kopie.ZuGross -> maxGroesse + 1 to ""
            Kopie.Unlesbar -> 0L to null
        }
        val kandidat = if (kopie is Kopie.Kopiert && groesse > 0) lies { u.kandidat() } else null
        val p = Updateregeln.pruefen(lage(kandidat, groesse, hash))
        letzte = p
        if (!p.erlaubt) {
            u.verwerfen()
            zeile("Selbstupdate geprüft: verweigert – ${p.verletzt?.regel?.titel}: ${p.verletzt?.text}")
        } else {
            zeile("Selbstupdate geprüft: erlaubt – ${versionen(p)}, ${p.groesse} Byte, SHA-256 ${p.sha256}")
        }
        return p
    }

    /** Installieren der zuletzt geprüften Datei (nach frischer PIN). */
    @Suppress("ReturnCount") // jede Stufe bricht mit eigenem Klartext ab – lesbarer als eine Verschachtelung
    fun installieren(): Installstart {
        val p = letzte ?: return verweigert("keine geprüfte Datei – bitte zuerst eine APK wählen")
        if (!p.erlaubt) return verweigert("die Prüfung hat die Datei verweigert")
        // Alle Regeln ein zweites Mal mit frischen Werten; die Kopie muss dieselbe sein (Hash und Manifest).
        val kandidat = lies { u.kandidat() }
        val jetzt = Updateregeln.pruefen(lage(kandidat, p.groesse, p.sha256))
        jetzt.verletzt?.let { return verweigert("${it.regel.titel}: ${it.text}") }
        if (!Updateregeln.hashGleich(p.sha256, lies { u.kopieHash() }) || kandidat != p.kandidat) {
            return verweigert("${Updateregel.HASH.titel}: die Kopie wurde seit der Prüfung verändert")
        }
        val ziel = checkNotNull(kandidat)
        val id = runCatching { sitzung.oeffnen(ziel, p.groesse) }.getOrElse { e ->
            return abgebrochen("Session nicht anlegbar: ${meldung(e)}")
        }
        val zweit = runCatching { sitzung.schreiben(id) }.getOrNull()
        // Hash 2 (geschriebene Bytes) gegen Hash 1 (Kopie bei der Prüfung) – erst danach commit.
        if (!Updateregeln.hashGleich(p.sha256, zweit)) {
            runCatching { sitzung.verwerfen(id) }
            return abgebrochen("SHA-256 vor dem Commit weicht ab – Datei zwischen Prüfung und Installation verändert")
        }
        runCatching { sitzung.commit(id, ziel) }.onFailure { e ->
            runCatching { sitzung.verwerfen(id) }
            return abgebrochen("Commit gescheitert: ${meldung(e)}")
        }
        u.verwerfen()
        letzte = null
        zeile("Selbstupdate gestartet: Session $id, ${versionen(p)}, SHA-256 ${p.sha256} (zweimal geprüft)")
        return Installstart.Gestartet(id, ziel)
    }

    /** Kopie und letzte Prüfung verwerfen (Seite verlassen, „Andere Datei“). */
    fun verwerfen() {
        u.verwerfen()
        letzte = null
    }

    private fun lage(kandidat: Paketstand?, groesse: Long, hash: String?) = Updatelage(
        eigenesPaket = u.eigenesPaket,
        installiert = lies { u.installiert() },
        kandidat = kandidat,
        groesse = groesse,
        sha256 = hash,
        deviceOwner = lies { u.deviceOwner() },
        installSperre = lies { u.installSperre() },
        maxGroesse = maxGroesse,
        erwarteterFingerabdruck = u.erwarteterFingerabdruck,
    )

    private fun verweigert(grund: String): Installstart {
        u.verwerfen()
        letzte = null
        zeile("Selbstupdate verweigert: $grund")
        return Installstart.Verweigert(grund)
    }

    private fun abgebrochen(grund: String): Installstart {
        u.verwerfen()
        letzte = null
        zeile("Selbstupdate abgebrochen: $grund")
        return Installstart.Abgebrochen(grund)
    }

    private fun versionen(p: Updatepruefung): String {
        val i = p.installiert?.let(Updateregeln::version) ?: "?"
        val k = p.kandidat?.let(Updateregeln::version) ?: "?"
        return "$i → $k"
    }

    private fun meldung(e: Throwable): String = Updateregeln.bereinigen(e.message ?: e.javaClass.simpleName)

    private fun zeile(text: String) {
        buch.eintragen(Eintraege.text(Eintragstyp.SICHERHEIT, uhr.wandMs(), uhr.laufMs(), text))
    }

    private fun <T> lies(block: () -> T): T? = runCatching(block).getOrNull()
}
