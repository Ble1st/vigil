package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.RICHTUNG
import de.ble1st.vigil.kern.ereignis.SPRUNG_MS
import de.ble1st.vigil.kern.ereignis.TEXT
import kotlin.math.abs

/**
 * Kurzer Vergleichswert (16 Hex-Zeichen) – Namen stehen nie im Klartext in Dateien. B-02: HMAC-SHA256 mit
 * gerätelokalem Schlüssel ([Pruefsalz]); ohne Schlüssel das Altformat (ungesalzenes SHA-256).
 */
internal fun pruefwert(text: String): String = Pruefsalz.pruefwert(text)

// ---------------------------------------------------------------------------------------------------------------
// #16 Auto-Revoke (E-17): nur Zustand
// ---------------------------------------------------------------------------------------------------------------

/**
 * Stand der Android-Systemfunktion „Rechte ungenutzter Apps zurücknehmen“ (Auto-Revoke/Hibernation, seit Android 11).
 *
 * @property systemAktiv global an? `null` = nicht lesbar – Android bietet dafür **keinen öffentlichen Lesezugriff**
 *   (der Schalter liegt in `DeviceConfig`, Namensraum `permissions`, nur mit `READ_DEVICE_CONFIG`) [Wissen].
 * @property vigilAusgenommen Vigil selbst ist ausgenommen (`PackageManager.isAutoRevokeWhitelisted()`, nur für das
 *   eigene Paket lesbar; für fremde Pakete verlangt Android Installer-Rolle oder `WHITELIST_AUTO_REVOKE_PERMISSIONS`).
 */
data class Autorevoke(val systemAktiv: Boolean?, val vigilAusgenommen: Boolean?)

/**
 * **#16 Auto-Revoke-Zustand** (E-17: nicht selbst bauen, nur anzeigen): im 24-h-Lauf und beim Dienststart eine
 * Zustandszeile, **nur wenn sich der Text ändert**; nie ein Ereignis, nie ein Auftrag. Nicht lesbar ⇒ Zustand
 * „nicht lesbar“ (kein Ausfall – das ist die Plattform, kein Fehler von Vigil).
 */
class AutoRevokeWaechter(private val leser: WaechterLeser<Autorevoke>, private val u: Waechterumgebung) :
    Waechterlauf {
    override val waechter: Waechter = Waechter.AUTO_REVOKE

    override fun laufen(): Laufbericht {
        val s = runCatching { leser.lesen() }.getOrNull() ?: Autorevoke(null, null)
        val text = text(s)
        if (runCatching { u.gesundheit.gemeldet(waechter) }.getOrNull() != text) {
            // Bugfind N14: Schreibfehler nicht in den Wächterlauf werfen (sonst crash statt Befund).
            runCatching { u.gesundheit.gemeldetSetzen(waechter, text) }
            u.zustand(waechter, text)
        }
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, text)
    }

    companion object {
        fun text(s: Autorevoke): String {
            val system = when (s.systemAktiv) {
                true -> "an"
                false -> "aus"
                null -> "nicht lesbar (Android bietet keinen öffentlichen Lesezugriff)"
            }
            val vigil = when (s.vigilAusgenommen) {
                true -> "ausgenommen"
                false -> "nicht ausgenommen"
                null -> "unbekannt"
            }
            return "Rechte ungenutzter Apps zurücknehmen: $system; Vigil selbst: $vigil"
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// #17 Kennungen
// ---------------------------------------------------------------------------------------------------------------

/** Wie ein Kennungswert angezeigt und verglichen wird. */
enum class Kennungsart { NAME, SCHALTER, DNS, TEXT, CAPTIVE }

/** Die beobachteten Kennungen (Warden `IdentWatch.Kennung`); [schluessel] ist gespeichert – nie umbenennen. */
enum class Kennung(val schluessel: String, val anzeige: String, val art: Kennungsart) {
    GERAETENAME("device_name", "Gerätename", Kennungsart.NAME),
    BT_NAME("bluetooth_name", "Bluetooth-Name", Kennungsart.NAME),
    BT_SICHTBAR("bluetooth_discoverable", "Bluetooth sichtbar", Kennungsart.SCHALTER),
    DNS_MODUS("private_dns_mode", "Privates DNS", Kennungsart.DNS),
    DNS_ANBIETER("private_dns_specifier", "Privates-DNS-Anbieter", Kennungsart.TEXT),
    CAPTIVE_PORTAL("captive_portal_mode", "Captive-Portal-Prüfung", Kennungsart.CAPTIVE),
}

/** Reine Regeln des Kennungs-Wächters (Warden `IdentWatch`). */
object Kennungen {
    /** Gespeichertes Merkmal: Namen nur als Prüfwert (nie im Klartext, auch nicht gekürzt, E-106); sonst roh. */
    fun merkmal(k: Kennung, roh: String): String =
        if (k.art == Kennungsart.NAME) pruefwertOderLeer(roh) else roh

    private fun pruefwertOderLeer(roh: String): String = if (roh.isEmpty()) "" else pruefwert(roh)

    /** Anzeige eines Merkmals; E-74: ein nicht gesetzter Wert (leer) heißt „nicht gesetzt“. */
    fun anzeige(k: Kennung, merkmal: String): String = when {
        k.art != Kennungsart.TEXT && merkmal.substringBeforeLast('#').isEmpty() -> NICHT_GESETZT
        else -> anzeigeGesetzt(k, merkmal)
    }

    private const val NICHT_GESETZT = "nicht gesetzt"

    private fun anzeigeGesetzt(k: Kennung, merkmal: String): String = when (k.art) {
        Kennungsart.NAME -> "„${merkmal.substringAfterLast('#')}“"
        Kennungsart.TEXT -> merkmal.ifEmpty { "keiner" }
        Kennungsart.SCHALTER, Kennungsart.CAPTIVE -> when (merkmal) {
            "0" -> "aus"
            "1" -> "an"
            "2" -> if (k.art == Kennungsart.CAPTIVE) "meidet Portale" else merkmal
            else -> merkmal
        }
        Kennungsart.DNS -> when (merkmal) {
            "off" -> "aus"
            "opportunistic" -> "automatisch"
            "hostname" -> "fester Anbieter"
            else -> merkmal
        }
    }

    /** Geänderte Kennungen: beide Stände lesbar und verschieden (unlesbar meldet nie, Warden). */
    fun geaendert(vorher: Map<String, String>, jetzt: Map<String, String>): List<Kennung> =
        Kennung.entries.filter { k ->
            val a = vorher[k.schluessel]?.let { vergleichswert(k, it) }
            val b = jetzt[k.schluessel]?.let { vergleichswert(k, it) }
            a != null && b != null && a != b
        }

    /**
     * Vergleichswert eines Merkmals: bei Namen nur der Prüfwert – Grundlinien im Altformat („kurz#prüfwert“,
     * vor E-106) werden angeglichen, damit der Umstieg kein Fehl-Ereignis erzeugt; „#prüfwert-leer“ gilt als leer.
     */
    private fun vergleichswert(k: Kennung, merkmal: String): String {
        if (k.art != Kennungsart.NAME) return merkmal
        val teil = merkmal.substringAfterLast('#')
        return if (teil == pruefwert("") || teil == Pruefsalz.ungesalzen("")) "" else teil
    }

    /**
     * B-02-Migration: Ein Namens-Merkmal der Grundlinie im Altformat (ungesalzener Prüfwert) wird, wenn der aktuelle
     * Klartext dazu passt, durch das Merkmal im aktuellen Format ersetzt – sonst meldete der Umstieg jeden Namen als
     * geändert. Nur die Namens-Kennungen; ohne aktiven Schlüssel ändert sich nichts.
     */
    fun migriert(vorher: Map<String, String>, ist: Map<Kennung, String?>): Map<String, String> {
        if (!Pruefsalz.aktiv()) return vorher
        val neu = vorher.toMutableMap()
        for ((k, roh) in ist) {
            if (k.art != Kennungsart.NAME || roh.isNullOrEmpty()) continue
            val alt = vorher[k.schluessel]
            if (alt != null && alt.substringAfterLast('#') == Pruefsalz.ungesalzen(roh)) {
                neu[k.schluessel] = merkmal(k, roh)
            }
        }
        return neu
    }
}

/**
 * **#17 Kennungen** (`KENNUNG_GEAENDERT`, HINWEIS – nach E-63 protokolliert, nie gemeldet; Warden `IdentWatch`):
 * Gerätename, Bluetooth-Name und -Sichtbarkeit, Privates DNS (Modus, Anbieter), Captive-Portal-Prüfung. Grundlinie =
 * Merkmale je Kennung (Namen nur als Prüfwert, E-106); erster Lauf ohne Ereignis; ein unlesbarer Wert behält den
 * letzten Stand. Je geänderter Kennung ein Ereignis mit Alt → Neu (Namen als Prüfwert).
 */
class KennungenWaechter(private val leser: WaechterLeser<Map<Kennung, String?>>, private val u: Waechterumgebung) :
    Waechterlauf {
    override val waechter: Waechter = Waechter.KENNUNGEN

    override fun laufen(): Laufbericht {
        val ist = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            ist == null -> u.ausfall(waechter, "Kennungen nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(ist, alle)
        }
    }

    private fun bewerten(ist: Map<Kennung, String?>, alle: Grundlinien): Laufbericht {
        val alt = alle.von(waechter)
        val vorher = Kennungen.migriert(alt?.namen.orEmpty(), ist)
        val jetzt = ist.mapNotNull { (k, v) -> v?.let { k.schluessel to Kennungen.merkmal(k, it) } }.toMap()
        val zusammen = vorher + jetzt
        val neu = Grundlinie(zusammen.keys, namen = zusammen, gesetztWandMs = alt?.gesetztWandMs ?: u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        val geaendert = if (alt == null) emptyList() else Kennungen.geaendert(vorher, jetzt)
        if (alt == null) u.zustand(waechter, "Grundlinie gesetzt: ${jetzt.size} von ${Kennung.entries.size} lesbar")
        geaendert.forEach { k ->
            val text = "${k.anzeige}: ${Kennungen.anzeige(k, vorher.getValue(k.schluessel))} → " +
                Kennungen.anzeige(k, jetzt.getValue(k.schluessel))
            val nutzlast = mapOf(KENNUNG to k.schluessel, NAME to k.anzeige, TEXT to text)
            val art = Ereignisart.KENNUNG_GEAENDERT
            u.ereignis(Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast))
        }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${jetzt.size} lesbar, geändert ${geaendert.size}", geaendert.size)
    }
}

// ---------------------------------------------------------------------------------------------------------------
// #18 Konten
// ---------------------------------------------------------------------------------------------------------------

/** Ein Konto des Geräts (`AccountManager`, als Device Owner ohne `GET_ACCOUNTS` sichtbar). */
data class Konto(val typ: String, val name: String)

/** Ergebnis eines Konten-Vergleichs: neue Grundlinie und Anzeigen der hinzugekommenen bzw. entfernten Konten. */
data class Kontobefund(
    val grundlinie: Grundlinie,
    val hinzu: List<String>,
    val weg: List<String>,
    val googleWeg: Boolean,
    val ersterLauf: Boolean,
    /** W-04: Schlüssel der hinzugekommenen Konten. */
    val hinzuSchluessel: Set<String> = emptySet(),
    /** W-04: Schlüssel und Merkmal der entfernten Konten (aus der – migrierten – alten Grundlinie). */
    val wegMerkmale: Map<String, String> = emptyMap(),
)

/** Reine Regeln des Konten-Wächters (Warden `AccountWatch`). */
object Konten {
    const val GOOGLE: String = "com.google"

    fun schluessel(k: Konto): String = pruefwert("${k.typ}|${k.name}")

    /** Gespeicherter Anzeigewert „typ|prüfwert“ – der Kontoname steht nie im Klartext (E-105). */
    fun merkmal(k: Konto): String = "${k.typ}|${pruefwert(k.name)}"

    fun anzeige(merkmal: String): String = "${merkmal.substringBefore('|')} (${merkmal.substringAfter('|')})"

    /**
     * B-02-Migration: Konten einer Grundlinie im Altformat (Schlüssel und Merkmal mit ungesalzenem Prüfwert) werden
     * für die noch vorhandenen Konten auf das aktuelle Format umgeschrieben; entfernte Konten bleiben im Altformat
     * (ihre Anzeige „weg“ ist davon unberührt).
     */
    private fun migriert(alt: Grundlinie, ist: List<Konto>): Grundlinie {
        if (!Pruefsalz.aktiv()) return alt
        var bekannt = alt.bekannt
        var gemeldet = alt.gemeldet
        var namen = alt.namen
        for (k in ist) {
            val altSchluessel = Pruefsalz.ungesalzen("${k.typ}|${k.name}")
            val neu = schluessel(k)
            if (altSchluessel !in bekannt || neu == altSchluessel) continue
            bekannt = bekannt - altSchluessel + neu
            if (altSchluessel in gemeldet) gemeldet = gemeldet - altSchluessel + neu
            namen = namen - altSchluessel + (neu to merkmal(k))
        }
        return alt.copy(bekannt = bekannt, gemeldet = gemeldet, namen = namen)
    }

    fun vergleichen(alt0: Grundlinie?, ist: List<Konto>, wandMs: Long): Kontobefund {
        val alt = alt0?.let { migriert(it, ist) }
        val jetzt = ist.associate { schluessel(it) to merkmal(it) }
        val linie = Grundlinie(jetzt.keys, namen = jetzt, gesetztWandMs = alt?.gesetztWandMs ?: wandMs)
        if (alt == null) return Kontobefund(linie, emptyList(), emptyList(), googleWeg = false, ersterLauf = true)
        val hinzuSchluessel = jetzt.keys - alt.bekannt
        val hinzu = hinzuSchluessel.map { anzeige(jetzt.getValue(it)) }.sorted()
        val wegSchluessel = alt.bekannt - jetzt.keys
        val wegMerkmale = wegSchluessel.associateWith { alt.namen[it] ?: "?|?" }
        val google = wegMerkmale.values.any { it.substringBefore('|') == GOOGLE }
        val weg = wegMerkmale.values.map(::anzeige).sorted()
        return Kontobefund(linie, hinzu, weg, google, false, hinzuSchluessel, wegMerkmale)
    }

    /**
     * W-04: Die Grundlinie, die **nicht** verbraucht, was die Pipeline entprellt hat – ein verschluckter Zugang bleibt
     * unbekannt, ein verschluckter Abgang bleibt bekannt, damit der nächste Lauf ihn erneut meldet.
     */
    fun ohneVerschluckte(b: Kontobefund, hinzuVerschluckt: Boolean, wegVerschluckt: Boolean): Grundlinie {
        var linie = b.grundlinie
        if (hinzuVerschluckt) {
            linie = linie.copy(bekannt = linie.bekannt - b.hinzuSchluessel, namen = linie.namen - b.hinzuSchluessel)
        }
        if (wegVerschluckt) {
            linie = linie.copy(bekannt = linie.bekannt + b.wegMerkmale.keys, namen = linie.namen + b.wegMerkmale)
        }
        return linie
    }
}

/**
 * **#18 Konten** (`KONTO_GEAENDERT`; Warden `AccountWatch`): `addOnAccountsUpdatedListener` im Anker, Dienststart,
 * 6 h. Hinzugekommen ⇒ WARNUNG; Google-Konto weg ⇒ **GEFAHR nur mit `frp_policy` im Soll** (der Werksreset-Schutz
 * hängt daran), sonst WARNUNG; anderes Konto weg ⇒ HINWEIS. Ein Ereignis je Richtung; im Detail nur Typ und
 * Prüfwert (E-105). Erster Lauf = Grundlinie ohne Ereignis.
 */
class KontenWaechter(
    private val leser: WaechterLeser<List<Konto>>,
    private val u: Waechterumgebung,
    private val frpImSoll: () -> Boolean,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.KONTEN

    override fun laufen(): Laufbericht {
        val ist = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            ist == null -> u.ausfall(waechter, "Konten nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(ist, alle)
        }
    }

    private fun bewerten(ist: List<Konto>, alle: Grundlinien): Laufbericht {
        val b = Konten.vergleichen(alle.von(waechter), ist, u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, "Grundlinie gesetzt: ${ist.size} Konten")
        val e = ereignisse(b, runCatching(frpImSoll).getOrDefault(true), u.uhr.wandMs(), u.uhr.laufMs())
        // W-04: Was die Pipeline entprellt hat, wird nicht verbraucht – die Grundlinie bleibt dort beim alten Stand.
        val verschluckt = e.filterNot { u.durch(it) }.mapNotNull { it.nutzlast[RICHTUNG] }.toSet()
        if (verschluckt.isNotEmpty()) {
            val korrigiert = Konten.ohneVerschluckte(b, HINZU in verschluckt, WEG in verschluckt)
            u.ablage.schreiben(alle.mit(waechter, korrigiert))
        }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${ist.size} Konten, hinzu ${b.hinzu.size}, weg ${b.weg.size}", e.size)
    }

    companion object {
        const val HINZU: String = "hinzu"
        const val WEG: String = "weg"

        /** Ereignisse eines Befunds (öffentlich für den Debug-Befehl `konto_test`). */
        fun ereignisse(b: Kontobefund, frp: Boolean, wandMs: Long, laufMs: Long): List<Ereignis> = buildList {
            val quelle = Waechter.KONTEN.titel
            if (b.hinzu.isNotEmpty()) {
                val liste = b.hinzu.joinToString()
                val nutzlast = mapOf(RICHTUNG to HINZU, NAME to liste, DETAIL to liste)
                add(Ereignis(Ereignisart.KONTO_GEAENDERT, wandMs, laufMs, quelle, nutzlast, Meldestufe.WARNUNG))
            }
            if (b.weg.isNotEmpty()) {
                val stufe = when {
                    b.googleWeg && frp -> Meldestufe.GEFAHR
                    b.googleWeg -> Meldestufe.WARNUNG
                    else -> Meldestufe.HINWEIS
                }
                val nutzlast = mapOf(RICHTUNG to WEG, NAME to b.weg.joinToString(), DETAIL to b.weg.joinToString())
                add(Ereignis(Ereignisart.KONTO_GEAENDERT, wandMs, laufMs, quelle, nutzlast, stufe))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// #19 Datenträger
// ---------------------------------------------------------------------------------------------------------------

/** Ein eingehängter Wechseldatenträger; [id] = UUID (sonst die Beschreibung). */
data class Datentraeger(val id: String, val beschreibung: String)

/** Eingehängte Wechseldatenträger und ob das Gerät gerade gesperrt ist (`null` = nicht lesbar). */
data class Datentraegerlage(val eingehaengt: List<Datentraeger>, val gesperrt: Boolean?)

/**
 * **#19 Datenträger** (`DATENTRAEGER_EIN`/`DATENTRAEGER_AUS`; Warden `MediaWatch`): `StorageVolumeCallback` und
 * `MEDIA_MOUNTED/EJECT` im Anker, Dienststart, 6 h. Eingehängt ⇒ HINWEIS, bei **gesperrtem** Gerät WARNUNG;
 * entfernt ⇒ HINWEIS (Hinweise nach E-63 protokolliert, nie gemeldet). Steht `usb_otg` (physische Datenträger
 * sperren) im Soll, ist jedes Einhängen zusätzlich eine **Soll-Abweichung** (`SOLL_ABWEICHUNG`) und stößt den
 * Soll-Abgleich an. Gespeichert wird die Menge der eingehängten Datenträger (eine steckende Karte meldet nach dem
 * Neustart nichts Neues); erster Lauf = Grundlinie ohne Ereignis.
 */
class DatentraegerWaechter(
    private val leser: WaechterLeser<Datentraegerlage>,
    private val u: Waechterumgebung,
    private val otgImSoll: () -> Boolean,
    private val abgleich: () -> Unit,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.DATENTRAEGER

    override fun laufen(): Laufbericht {
        val lage = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            lage == null -> u.ausfall(waechter, "Datenträger nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(lage, alle)
        }
    }

    private fun bewerten(lage: Datentraegerlage, alle: Grundlinien): Laufbericht {
        val alt = alle.von(waechter)
        val otg = runCatching(otgImSoll).getOrDefault(false)
        val e = ereignisse(alt, lage, otg, u.uhr.wandMs(), u.uhr.laufMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, grundlinie(alt, lage, u.uhr.wandMs()))).isSuccess
        if (alt == null) u.zustand(waechter, "Grundlinie gesetzt: ${lage.eingehaengt.size} eingehängt")
        e.forEach(u.ereignis)
        if (e.any { it.art == Ereignisart.SOLL_ABWEICHUNG }) runCatching(abgleich)
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${lage.eingehaengt.size} eingehängt, gesperrt=${lage.gesperrt}", e.size)
    }

    companion object {
        /** Die Grundlinie zur Lage (Schlüssel = id, Name = Beschreibung). */
        fun grundlinie(alt: Grundlinie?, lage: Datentraegerlage, wandMs: Long): Grundlinie {
            val namen = lage.eingehaengt.associate { it.id to it.beschreibung }
            return Grundlinie(namen.keys, namen = namen, gesetztWandMs = alt?.gesetztWandMs ?: wandMs)
        }

        /** Ereignisse eines Vergleichs (rein; öffentlich für den Debug-Befehl `datentraeger_test`). */
        fun ereignisse(alt: Grundlinie?, lage: Datentraegerlage, otg: Boolean, wandMs: Long, laufMs: Long) =
            buildList {
                if (alt == null) return@buildList
                val quelle = Waechter.DATENTRAEGER.titel
                val neu = lage.eingehaengt.filter { it.id !in alt.bekannt }.sortedBy { it.id }
                neu.forEach { d ->
                    val stufe = if (lage.gesperrt == true) Meldestufe.WARNUNG else Meldestufe.HINWEIS
                    val nutzlast = mapOf(NAME to d.beschreibung, DETAIL to "UUID ${d.id}", TEXT to text(d, lage))
                    add(Ereignis(Ereignisart.DATENTRAEGER_EIN, wandMs, laufMs, quelle, nutzlast, stufe))
                }
                (alt.bekannt - lage.eingehaengt.map { it.id }.toSet()).sorted().forEach { id ->
                    val name = alt.namen[id] ?: id
                    val text = "Wechseldatenträger entfernt: $name"
                    val nutzlast = mapOf(NAME to name, DETAIL to "UUID $id", TEXT to text)
                    add(Ereignis(Ereignisart.DATENTRAEGER_AUS, wandMs, laufMs, quelle, nutzlast))
                }
                if (otg && neu.isNotEmpty()) {
                    val nutzlast = mapOf(IDS to USB_OTG, REPARATUR to "Datenträger trotz Sperre eingehängt – Abgleich")
                    add(Ereignis(Ereignisart.SOLL_ABWEICHUNG, wandMs, laufMs, quelle, nutzlast))
                }
            }

        private fun text(d: Datentraeger, lage: Datentraegerlage): String =
            "Wechseldatenträger eingehängt" + (if (lage.gesperrt == true) " bei gesperrtem Gerät" else "") +
                ": ${d.beschreibung} – tragbar, unverschlüsselt"

        const val USB_OTG: String = "usb_otg"
        private const val REPARATUR = "reparatur"
    }
}

// ---------------------------------------------------------------------------------------------------------------
// #20 Uhr
// ---------------------------------------------------------------------------------------------------------------

/** Eine Messung: Wanduhr, `elapsedRealtime`, `BOOT_COUNT` (`null` = unbekannt), Netzzeit (`null` = keine). */
data class Uhrprobe(val wandMs: Long, val laufMs: Long, val boot: Long?, val netzMs: Long?)

/**
 * Gespeicherter Bezug und **Hochwassermarke** (`:daten/Hochwassermarke`, `waechter/uhr.json`).
 *
 * @property markeMs höchste je gesehene Wanduhr – `Fakten.jetztWandMs` = max(Wanduhr, Marke) (Export-Frische).
 * @property netzAbwMs Netzzeit − Wanduhr beim Bezug (`null` = keine Netzzeit) – daran misst sich ihre Gültigkeit.
 */
data class Uhrstand(
    val bezugWandMs: Long,
    val bezugLaufMs: Long,
    val bezugBoot: Long?,
    val markeMs: Long,
    val netzAbwMs: Long? = null,
)

/** Port: [Uhrstand] lesen (`null` = noch keiner; wirft bei unlesbarer Datei) und schreiben. */
interface Uhrablage {
    fun stand(): Uhrstand?

    fun schreiben(stand: Uhrstand): Result<Unit>
}

/** Ergebnis von [UhrBewerter.bewerten]: neuer Stand und – nur bei [stufe] ≠ `null` – ein Ereignis. */
data class Uhrbefund(val stand: Uhrstand, val sprungMs: Long?, val stufe: Meldestufe?, val text: String?)

/**
 * **Uhr-Bewerter** (rein; Warden `ClockWatch.Pruefung` 1:1): Sprung = ΔWand − ΔLauf seit dem Bezug **im selben Boot**
 * (`BOOT_COUNT`); nach einem Neustart nur der Vergleich mit der Marke.
 * * |Sprung| ≥ [SCHWELLE_MS] (2 min) ⇒ Ereignis: Rückstellung > [WARN_MS] (5 min) ohne Netzzeit-Bestätigung ⇒
 *   WARNUNG; kleine Rückstellung gegen eine **gültige** Netzzeit ⇒ WARNUNG; sonst HINWEIS (Vorstellen macht Exporte
 *   nur älter).
 * * Nach einem Neustart: Uhr > 5 min vor der Marke ⇒ WARNUNG.
 * * **Marke monoton**: nie kleiner; ein Vorstellen ohne Netzzeit-Bestätigung hebt sie nur um die verstrichene Zeit,
 *   nach einem Neustart um höchstens die Laufzeit plus [NEUSTART_SPIELRAUM_MS] (P-01).
 * Eigenschaft PU1 (`UhrBewerterTest`).
 */
object UhrBewerter {
    const val SCHWELLE_MS: Long = 2 * 60_000L
    const val WARN_MS: Long = 5 * 60_000L

    @Suppress("CyclomaticComplexMethod") // die Warden-Tabelle der Stufen, Zeile für Zeile
    fun bewerten(s: Uhrstand?, p: Uhrprobe): Uhrbefund {
        val netzAbw = p.netzMs?.let { it - p.wandMs }
        if (s == null) return Uhrbefund(Uhrstand(p.wandMs, p.laufMs, p.boot, p.wandMs, netzAbw), null, null, null)
        val gleicherBoot = p.boot != null && p.boot == s.bezugBoot && p.laufMs >= s.bezugLaufMs
        val verstrichen = p.laufMs - s.bezugLaufMs
        val sprung = if (gleicherBoot) (p.wandMs - s.bezugWandMs) - verstrichen else null
        val netzOk = netzAbw != null && abs(netzAbw) <= WARN_MS
        val gueltig = p.netzMs != null && (s.netzAbwMs == null || abs(s.netzAbwMs) <= WARN_MS)
        val vorMarke = s.markeMs - p.wandMs
        val (stufe, text) = when {
            sprung != null && abs(sprung) >= SCHWELLE_MS -> {
                val st = when {
                    sprung < -WARN_MS && !netzOk -> Meldestufe.WARNUNG
                    sprung < 0 && gueltig && !netzOk -> Meldestufe.WARNUNG
                    else -> Meldestufe.HINWEIS
                }
                val netz = if (gueltig || netzOk) netzText(p.wandMs, p.netzMs) else null
                val t = listOfNotNull("Uhr um ${mitVorzeichen(sprung)} verstellt", netz).joinToString(" ")
                st to if (vorMarke > SCHWELLE_MS) "$t – $TEXT_MARKE" else t
            }
            sprung == null && vorMarke > WARN_MS -> Meldestufe.WARNUNG to "$TEXT_MARKE (${dauer(vorMarke)} zurück)"
            else -> null to null
        }
        val marke = when {
            sprung != null && sprung >= SCHWELLE_MS && !netzOk -> maxOf(s.markeMs, s.bezugWandMs + verstrichen)
            netzOk -> maxOf(s.markeMs, p.wandMs)
            // P-01: Ohne Netzzeit-Bestätigung steigt die Marke nie schneller als die Laufuhr (plus Spielraum) –
            // auch nicht nach einem Neustart, sonst vergiftet „Datum vor, Neustart, zurück“ sie dauerhaft.
            else -> maxOf(s.markeMs, minOf(p.wandMs, s.markeMs + spielraum(gleicherBoot, s, p)))
        }
        val neu = Uhrstand(p.wandMs, p.laufMs, p.boot, marke, netzAbw)
        val sprungMs = sprung ?: if (stufe != null) -vorMarke else null
        return Uhrbefund(neu, sprungMs, stufe, text)
    }

    /**
     * Wie weit die Marke ohne Netzzeit-Bestätigung seit dem letzten Bezug steigen darf: im selben Boot um die
     * verstrichene Laufzeit (plus Schwelle), nach einem Neustart um die Laufzeit seit dem Boot und
     * [NEUSTART_SPIELRAUM_MS] (ein Gerät kann legitim lange aus gewesen sein; die Wanduhr gilt dann ohnehin).
     */
    private fun spielraum(gleicherBoot: Boolean, s: Uhrstand, p: Uhrprobe): Long =
        if (gleicherBoot) (p.laufMs - s.bezugLaufMs) + SCHWELLE_MS else p.laufMs + NEUSTART_SPIELRAUM_MS

    /** Höchster Marken-Anstieg je Neustart ohne Netzzeit (P-01). */
    const val NEUSTART_SPIELRAUM_MS: Long = 24 * 60 * 60_000L

    const val TEXT_MARKE: String =
        "Uhr liegt vor dem zuletzt gesehenen Zeitpunkt – Export-Frische nach Hochwassermarke gerechnet"

    /** „2 Tage 4 h“, „10 min“, „< 1 min“ (Betrag, auf volle Minuten gerundet – M4-Gesamttest Befund 6). */
    fun dauer(ms: Long): String {
        val a = (abs(ms) + MINUTE_MS / 2) / MINUTE_MS * MINUTE_MS
        val tage = a / TAG_MS
        val stunden = (a % TAG_MS) / STUNDE_MS
        val minuten = (a % STUNDE_MS) / MINUTE_MS
        return buildList {
            if (tage > 0) add(if (tage == 1L) "1 Tag" else "$tage Tage")
            if (stunden > 0) add("$stunden h")
            if (tage == 0L && minuten > 0) add("$minuten min")
        }.joinToString(" ").ifEmpty { "< 1 min" }
    }

    fun mitVorzeichen(ms: Long): String = (if (ms < 0) "−" else "+") + dauer(ms)

    private fun netzText(wandMs: Long, netzMs: Long?): String? {
        netzMs ?: return null
        val abw = netzMs - wandMs
        return when {
            abs(abw) <= WARN_MS -> "(Netzzeit-Abgleich: stimmt)"
            abw > 0 -> "(Netzzeit-Abgleich: ${dauer(abw)} voraus)"
            else -> "(Netzzeit-Abgleich: ${dauer(abw)} zurück)"
        }
    }

    private const val MINUTE_MS: Long = 60_000L
    private const val STUNDE_MS: Long = 60 * MINUTE_MS
    private const val TAG_MS: Long = 24 * STUNDE_MS
}

/**
 * **#20 Uhr** (`UHR_VERSTELLT`; Warden `ClockWatch`): `TIME_CHANGED`/`TIMEZONE_CHANGED` im Anker, Dienststart, 6 h.
 * Pflegt die **Hochwassermarke** (Fakt `jetztWandMs` = max(Wanduhr, Marke) für die Export-Frische, L1). Gegenprobe
 * `SystemClock.currentNetworkTimeClock()` (API 33), wenn verfügbar. Stand vor dem Ereignis gespeichert.
 */
class UhrWaechter(
    private val leser: WaechterLeser<Uhrprobe>,
    private val ablage: Uhrablage,
    private val u: Waechterumgebung,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.UHR

    override fun laufen(): Laufbericht {
        val p = runCatching { leser.lesen() }.getOrNull()
        val s = runCatching { ablage.stand() }
        return when {
            p == null -> u.ausfall(waechter, "Uhr nicht lesbar")
            s.isFailure -> u.ausfall(waechter, "Uhr-Marke nicht lesbar")
            else -> bewerten(s.getOrNull(), p)
        }
    }

    private fun bewerten(s: Uhrstand?, p: Uhrprobe): Laufbericht {
        val b = UhrBewerter.bewerten(s, p)
        val gespeichert = ablage.schreiben(b.stand).isSuccess
        if (s == null) u.zustand(waechter, "Uhr-Marke gesetzt")
        ereignis(b, p)?.let(u.ereignis)
        if (!gespeichert) return u.ausfall(waechter, "Uhr-Marke nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val text = "Sprung ${b.sprungMs ?: "-"} ms, Marke ${b.stand.markeMs}, Netzzeit ${p.netzMs != null}"
        return Laufbericht(waechter, text, if (b.stufe != null) 1 else 0)
    }

    companion object {
        /** Das Ereignis eines Befunds (öffentlich für den Debug-Befehl `uhr_test`). */
        fun ereignis(b: Uhrbefund, p: Uhrprobe): Ereignis? {
            val stufe = b.stufe ?: return null
            val nutzlast = mapOf(
                SPRUNG_MS to (b.sprungMs ?: 0L).toString(),
                TEXT to b.text.orEmpty(),
            )
            return Ereignis(Ereignisart.UHR_VERSTELLT, p.wandMs, p.laufMs, Waechter.UHR.titel, nutzlast, stufe)
        }
    }
}
