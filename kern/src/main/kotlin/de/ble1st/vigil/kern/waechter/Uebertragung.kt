package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import java.security.MessageDigest

// ---------------------------------------------------------------------------------------------------------------
// F-Bildschirmübertragung (1.1.0, Nutzerauftrag 25.10.2026, Vorschlag Nr. 5)
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-Bildschirmübertragung (1.1.0): Art eines Ziels** – lesbares Etikett statt eines Plattform-Typs (`Display.getType`
 * ist versteckt). [text] ist der Kern-Wert der Nutzlast `displayart` (die Oberfläche übersetzt ihn), [kuerzel] steht in
 * der Grundlinie (nie ändern).
 */
enum class Displayart(val text: String, val kuerzel: String) {
    /** Kabel (HDMI, USB-C/DisplayPort): öffentliches Präsentations-Display mit Hersteller-Kennung (EDID). */
    EXTERN("externer Bildschirm", "e"),

    /** Drahtlos (Miracast/Wi-Fi Display): die gewählte Live-Video-Route zeigt auf dieses Display. */
    UEBERTRAGUNG("Übertragung", "u"),

    /** Öffentliches virtuelles Display einer App (oder ein Drahtlos-Display, das keine Route nennt). */
    VIRTUELL("virtuelles Display", "v"),

    /** Entwickleroption „Sekundäre Displays simulieren“ (`overlay_display_devices`). */
    SIMULIERT("simuliertes Display (Entwickleroption)", "s"),

    /** Eine Bildschirmaufnahme (MediaProjection), in der Vigils eigenes Fenster zu sehen war. */
    AUFNAHME("Bildschirmaufnahme mit Vigil im Bild", "a"),
    ;

    companion object {
        fun zu(kuerzel: String?): Displayart? = entries.firstOrNull { it.kuerzel == kuerzel }

        /** Die Art zum Kern-Wert der Nutzlast; `null` = unbekannt. */
        fun ausText(t: String?): Displayart? = entries.firstOrNull { it.text == t }
    }
}

/**
 * **F-Bildschirmübertragung: Merkmale eines Displays** aus öffentlicher API, von der Wache (`:laufzeit/Displaywache`)
 * übersetzt – keine Android-Typen im Kern.
 *
 * @property id `Display.getDisplayId` (wechselt bei jedem Anstecken – nur Log und Debug, nie Schlüssel).
 * @property breite physische Breite des aktuellen Modus (`Display.Mode.getPhysicalWidth`).
 * @property groessteBreite Breite des größten unterstützten Modus (Schlüssel: bleibt bei Moduswechseln gleich).
 * @property praesentation `FLAG_PRESENTATION` (externe, drahtlose, simulierte und Präsentations-Displays).
 * @property sicher `FLAG_SECURE`: sichere Ausgabe (HDCP); ohne sie bleiben nur Fenster mit `FLAG_SECURE` schwarz.
 * @property privat `FLAG_PRIVATE` (nur eigene private Displays wären sichtbar – Vigil legt keine an).
 * @property an `Display.getState` an (ON, ON_SUSPEND, VR); `null` = unbekannt.
 * @property hersteller `DeviceProductInfo` (EDID): PnP-Kennung, Produkt, Modelljahr – nur physische Displays.
 * @property standard `Display.DEFAULT_DISPLAY` (der eingebaute Bildschirm).
 */
data class Displayroh(
    val id: Int,
    val name: String,
    val breite: Int,
    val hoehe: Int,
    val groessteBreite: Int = breite,
    val groessteHoehe: Int = hoehe,
    val praesentation: Boolean,
    val sicher: Boolean,
    val privat: Boolean = false,
    val an: Boolean? = null,
    val hersteller: String? = null,
    val standard: Boolean = false,
)

/**
 * **F-Bildschirmübertragung: Einordnung** (rein, getestet in `UebertragungWaechterTest`) – nur aus öffentlicher API:
 *
 * * **eingebaut** (zählt nie): `DEFAULT_DISPLAY`, sonst ein Display **ohne** `FLAG_PRESENTATION` mit sicherer Ausgabe
 *   oder Hersteller-Kennung – so legt `LocalDisplayAdapter` eingebaute Zweitdisplays an (Faltgeräte, Rückdisplay);
 *   externe Displays tragen dort immer `FLAG_PRESENTATION`, und ein sicheres virtuelles Display ohne
 *   Präsentations-Flag darf nur das System anlegen (`CAPTURE_SECURE_VIDEO_OUTPUT`). `Display.isInternal()` ist erst
 *   ab Android 16 QPR (36.1) öffentlich – Regel 7 erlaubt keine zweite SDK-Weiche;
 * * **Übertragung**: die gewählte Live-Video-Route (`MediaRouter`, ohne Recht) zeigt auf dieses Display (Miracast);
 * * **extern**: mit Hersteller-Kennung (EDID – HDMI, USB-C/DisplayPort);
 * * **simuliert**: Größe passt zu einem Modus in `overlay_display_devices` (Entwickleroption);
 * * sonst **virtuell** (öffentliches virtuelles Display einer App).
 */
object Displayeinordnung {
    /** Schlüssel der Bildschirmaufnahme mit Vigil im Bild (es gibt höchstens eine). */
    const val AUFNAHME_SCHLUESSEL: String = "aufnahme"

    /** Name der Aufnahme (Vigils eigenes Fenster war zu sehen). */
    const val AUFNAHME_NAME: String = "Vigil"

    private const val NAME_HOECHSTENS = 60
    private const val SCHLUESSEL_LAENGE = 12
    private val MODUS = Regex("""(\d+)x(\d+)/\d+""")
    private val LEER = Regex("\\s+")

    fun eingebaut(r: Displayroh): Boolean = r.standard || (!r.praesentation && (r.sicher || r.hersteller != null))

    /**
     * Die Modi aus `overlay_display_devices` (Format `1280x720/320;1920x1080/320,secure`, mehrere Modi je Display mit
     * `|`) als Breite × Höhe; leer = nicht gesetzt oder nicht lesbar.
     */
    fun simulationen(einstellung: String?): Set<Pair<Int, Int>> = einstellung.orEmpty().split(';')
        .flatMap { d -> d.substringBefore(',').split('|') }
        .mapNotNull { m -> MODUS.matchEntire(m.trim())?.destructured?.let { (b, h) -> b.toInt() to h.toInt() } }
        .toSet()

    fun art(r: Displayroh, simulationen: Set<Pair<Int, Int>>, routeDisplay: Int?): Displayart = when {
        routeDisplay == r.id -> Displayart.UEBERTRAGUNG
        r.hersteller != null -> Displayart.EXTERN
        (r.breite to r.hoehe) in simulationen || (r.groessteBreite to r.groessteHoehe) in simulationen ->
            Displayart.SIMULIERT
        else -> Displayart.VIRTUELL
    }

    /**
     * Stabiler Schlüssel (12 Hex, SHA-256) aus Name, größtem Modus, Hersteller-Kennung und Präsentations-Flag – gleich
     * bei jedem Anstecken desselben Displays (die Display-ID wechselt), verschieden für ein virtuelles Display mit dem
     * Namen eines echten Monitors (keine Hersteller-Kennung).
     */
    fun schluessel(r: Displayroh): String {
        val roh = "${name(r.name)}|${r.groessteBreite}x${r.groessteHoehe}|${r.hersteller.orEmpty()}|" +
            if (r.praesentation) "p" else "-"
        val d = MessageDigest.getInstance("SHA-256").digest(roh.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }.take(SCHLUESSEL_LAENGE)
    }

    /** Name zum Anzeigen und Speichern: ohne Steuerzeichen, Leerraum gefaltet, höchstens 60 Zeichen, leer „–“. */
    fun name(roh: String): String =
        roh.map { if (it.isISOControl()) ' ' else it }.joinToString("").replace(LEER, " ").trim()
            .take(NAME_HOECHSTENS).ifEmpty { "–" }
}

/**
 * **F-Bildschirmübertragung: ein Ziel, wie die Wache es sieht** – ein Display ([roh]) oder die Bildschirmaufnahme mit
 * Vigil im Bild (`roh = null`, `WindowManager.addScreenRecordingCallback`).
 *
 * @property art von der Wache eingeordnet ([Displayeinordnung.art]; bei Entfernten die zuletzt bekannte).
 * @property seitLaufMs seit wann vorhanden (`elapsedRealtime`).
 * @property bekannt das Erscheinen kam als Rückruf; `false` = schon bei der Anmeldung vorhanden (Beginn unbekannt).
 * @property gesperrt Gerät beim Erscheinen gesperrt (`isDeviceLocked`, von der Wache im Rückruf gelesen).
 * @property aus Bildschirm des Geräts beim Erscheinen aus.
 * @property endeLaufMs nur bei Entfernten: wann entfernt.
 */
data class Displaysicht(
    val roh: Displayroh?,
    val art: Displayart,
    val seitLaufMs: Long,
    val bekannt: Boolean = true,
    val gesperrt: Boolean? = null,
    val aus: Boolean? = null,
    val endeLaufMs: Long? = null,
) {
    val schluessel: String get() = roh?.let(Displayeinordnung::schluessel) ?: Displayeinordnung.AUFNAHME_SCHLUESSEL
    val name: String get() = roh?.name?.let(Displayeinordnung::name) ?: Displayeinordnung.AUFNAHME_NAME
}

/**
 * **F-Bildschirmübertragung: was der Leser sieht.** `null` = nicht lesbar.
 *
 * @property ziele die Ziele jetzt (ohne eingebaute); `null` = Wache nicht angemeldet ⇒ Ausfall.
 * @property entfernt die zuletzt entfernten Ziele (Wache, höchstens 16, älteste zuerst) – genaue Dauer und die
 *   Verbindungen unter 2 s, die kein Lauf gesehen hat.
 * @property eingebaut Zahl der eingebauten Displays (nur Anzeige).
 * @property simulation `overlay_display_devices` gesetzt; `null` = nicht lesbar.
 * @property gesperrt `KeyguardManager.isDeviceLocked` jetzt.
 * @property bildschirmAus `!PowerManager.isInteractive` jetzt.
 * @property phaseSeitLaufMs Beginn der Sperrphase laut Wache (Bildschirm aus bis Entsperren).
 * @property phaseBekannt die Wache hat das Ausschalten gesehen; `false` = bei der Anmeldung schon gesperrt.
 * @property n5Wirksam `DevicePolicyManager.getScreenCaptureDisabled(null)`.
 * @property boot `BOOT_COUNT` (−1 = unbekannt).
 */
data class Uebertragungslage(
    val ziele: List<Displaysicht>?,
    val entfernt: List<Displaysicht> = emptyList(),
    val eingebaut: Int = 0,
    val simulation: Boolean? = null,
    val gesperrt: Boolean? = null,
    val bildschirmAus: Boolean? = null,
    val phaseSeitLaufMs: Long? = null,
    val phaseBekannt: Boolean = true,
    val n5Wirksam: Boolean? = null,
    val boot: Long = -1L,
)

/** F-Bildschirmübertragung: eine fällige Meldung ([steigerung] = höhere Stufe derselben Sitzung). */
data class Uebertragungsmeldung(val sitzung: Zielsitzung, val stufe: Meldestufe, val steigerung: Boolean = false)

/**
 * F-Bildschirmübertragung: Ergebnis einer Bewertung. [zeilen] sind die Zustandszeilen (Ende, kurze Verbindung,
 * Sammelzeile der Drossel); [pruefenInMs] = ein noch junges Ziel (unter 2 s) in so vielen ms erneut bewerten.
 */
data class Uebertragungsbefund(
    val grundlinie: Grundlinie,
    val ersterLauf: Boolean,
    val meldungen: List<Uebertragungsmeldung>,
    val zeilen: List<String>,
    val pruefenInMs: Long?,
    val geaendert: Boolean,
)

/**
 * **F-Bildschirmübertragung (1.1.0): Bewerter** (rein). Bewertet wird jedes Ziel beim Erscheinen (Lage beim
 * Erscheinen, von der Wache im Rückruf gelesen):
 *
 * * **entsperrt** ⇒ HINWEIS (der Nutzer überträgt meist selbst; nur Protokoll, keine Mitteilung);
 * * **gesperrt** ⇒ WARNUNG; gesperrt **und** Bildschirm aus oder ein Display **ohne sichere Ausgabe** (kein HDCP,
 *   dort lässt sich mitschneiden) ⇒ **GEFAHR**;
 * * „Bildschirmaufnahme sperren“ (N5) im Soll **und** wirksam und das Display ohne sichere Ausgabe ⇒ **eine Stufe
 *   milder** – die Richtlinie hält dort jeden Inhalt schwarz (`setScreenCaptureDisabled`, Javadoc), auf sicheren
 *   Displays wirkt sie nicht;
 * * **Entprellung:** ein Ziel zählt erst ab [KURZ_MS] (2 s); hinzugefügt und binnen 2 s wieder entfernt ⇒ eine
 *   Protokollzeile, keine Meldung;
 * * **keine Doppelmeldung:** je Ziel (stabiler Schlüssel) höchstens eine Meldung je Sperrphase bzw. Verbindung; eine
 *   höhere Stufe derselben Sitzung (Display verliert die sichere Ausgabe, N5 entfällt) darf einmal nachmelden.
 *   Sitzungen und Phase stehen in der Grundlinie – nach einem Prozess-Neustart setzt der Lauf sie fort, nach einem
 *   Geräteneustart setzt ein noch verbundenes Display seine Sitzung fort (kein erneutes Melden);
 * * **Grundlinie (TOFU):** der erste Lauf meldet nichts; vertraute Displays (PIN) melden nie;
 * * **Ende** ⇒ nur eine Zustandszeile mit Dauer (gedrosselt: höchstens [ZEILEN_JE_STUNDE] je Ziel und Stunde).
 */
object UebertragungBewerter {
    const val KURZ_MS: Long = 2_000L
    const val ZUGABE_MS: Long = 500L

    /** Höchstens so viele beendete Sitzungen in der Liste (älteste zuerst heraus). */
    const val HOECHSTENS: Int = 20

    /** Beendete Sitzungen fallen nach 30 Tagen aus der Liste. */
    const val AUFBEWAHREN_MS: Long = 30L * 24 * 60 * 60_000L

    /** Höchstens so viele Protokollzeilen (Ende, kurze Verbindung) je Ziel und Stunde. */
    const val ZEILEN_JE_STUNDE: Int = 6
    const val STUNDE_MS: Long = 60L * 60_000L

    /**
     * Die Stufe eines Ziels beim Erscheinen und ob N5 sie gemildert hat. Gesperrt nicht lesbar ⇒ wie Bildschirm aus.
     */
    fun stufe(gesperrt: Boolean?, aus: Boolean?, sicher: Boolean?, n5: Boolean?): Pair<Meldestufe, Boolean> {
        val g = gesperrt ?: (aus == true)
        if (!g) return Meldestufe.HINWEIS to false
        val roh = if (aus == true || sicher != true) Meldestufe.GEFAHR else Meldestufe.WARNUNG
        val mild = n5 == true && sicher != true
        return (if (mild) SensorBewerter.milder(roh) else roh) to mild
    }

    @Suppress("LongParameterList") // ein Lauf: alles Werte, keine Ports
    fun bewerten(
        alt: Grundlinie?,
        l: Uebertragungslage,
        n5ImSoll: Boolean?,
        wandMs: Long,
        laufMs: Long,
    ): Uebertragungsbefund = UebertragungsBewertung(alt, l, n5ImSoll, wandMs, laufMs).ergebnis()
}

/** Ein Bewertungslauf mit veränderlichem Zwischenstand (rein; nur [UebertragungBewerter.bewerten] baut ihn). */
@Suppress("TooManyFunctions") // je Schritt eine Funktion (Neustart, Phase, Entfernte, Ziele, Ende, Drossel)
private class UebertragungsBewertung(
    private val alt: Grundlinie?,
    private val l: Uebertragungslage,
    n5ImSoll: Boolean?,
    private val wandMs: Long,
    private val laufMs: Long,
) {
    private val namen = alt?.namen.orEmpty()

    /** „Bildschirmaufnahme sperren“ im Soll **und** wirksam; `null` = eines davon nicht lesbar. */
    private val n5: Boolean? = when {
        n5ImSoll == false || l.n5Wirksam == false -> false
        n5ImSoll == true && l.n5Wirksam == true -> true
        else -> null
    }
    private val gesperrtJetzt = l.gesperrt ?: (l.bildschirmAus == true)
    private var phase: Uebertragungsphase? = namen[UebertragungWaechter.PHASE]?.let(Uebertragungsphase::lesen)

    /**
     * Die zuletzt beendeten Phasen mit Ende (Grundlinie [UebertragungWaechter.PHASE_VORHER], höchstens
     * [FRUEHERE_PHASEN]): ein Ziel, das bei Sperre erschien und erst nach dem Entsperren bewertet wird (Entprellung,
     * Prozess-Neustart), zählt zu der Phase, die seinen Beginn enthält – und meldet dort nicht ein zweites Mal.
     */
    private val fruehere: MutableList<Uebertragungsphase> = lesen(UebertragungWaechter.PHASE_VORHER) {
        Uebertragungsphase.lesen(it)
    }.values.sortedBy { it.seitLaufMs }.toMutableList()
    private var marke: Entfernmarke? = namen[UebertragungWaechter.MARKE]?.let(Entfernmarke::lesen)
    private val offen: MutableMap<String, Zielsitzung> = lesen(UebertragungWaechter.OFFEN, Zielsitzung::lesen)
        .values.associateBy { it.schluessel }.toMutableMap()
    private val liste: MutableMap<String, Zielsitzung> =
        lesen(UebertragungWaechter.LISTE, Zielsitzung::lesen).mapKeys { UebertragungWaechter.LISTE + it.key }
            .toMutableMap()
    private val vertraut: Map<String, Vertrauensmerkmal> =
        lesen(UebertragungWaechter.VERTRAUT, Vertrauensmerkmal::lesen)
    private val drossel: MutableMap<String, Zeilendrossel> =
        lesen(UebertragungWaechter.DROSSEL, Zeilendrossel::lesen).toMutableMap()

    /** Sitzungen eines früheren Gerätestarts: noch verbundene Displays setzen sie fort, die übrigen enden. */
    private val vorNeustart = mutableMapOf<String, Zielsitzung>()
    private val meldungen = mutableListOf<Uebertragungsmeldung>()
    private val zeilen = mutableListOf<String>()
    private var pruefen: Long? = null

    /** Einträge mit Präfix [praefix], Schlüssel ohne Präfix. */
    private fun <T> lesen(praefix: String, lies: (String) -> T?): Map<String, T> =
        namen.filterKeys { it.startsWith(praefix) }
            .mapNotNull { (k, t) -> lies(t)?.let { k.removePrefix(praefix) to it } }.toMap()

    fun ergebnis(): Uebertragungsbefund {
        // Ein Schlüssel = eine Sitzung: zwei gleiche Displays (gleiches Modell am Dock) zählen als eines (das ältere).
        val ziele = l.ziele.orEmpty().groupBy { it.schluessel }.values.map { g -> g.minBy { it.seitLaufMs } }
        val da = ziele.map { it.schluessel }.toSet()
        geraetestart()
        if (gesperrtJetzt) {
            phaseOeffnen()
        } else {
            phase?.let { beenden(it, laufMs) }
            phase = null
        }
        entfernte(da)
        ziele.forEach(::ziel)
        verwaiste(da)
        drosselLeeren()
        val g = grundlinie()
        return Uebertragungsbefund(g, alt == null, meldungen, zeilen, pruefen, g != alt)
    }

    /**
     * Ein anderer `BOOT_COUNT` (oder eine Laufzeit vor dem gespeicherten Beginn – `elapsedRealtime` beginnt nach
     * einem Neustart bei 0): Phase und Marke verfallen, offene Sitzungen warten auf ihr Display ([vorNeustart]).
     */
    private fun geraetestart() {
        phase = phase?.takeIf { it.boot == l.boot && it.seitLaufMs <= laufMs }
        fruehere.removeAll { it.boot != l.boot || it.seitLaufMs > laufMs }
        marke = marke?.takeIf { it.boot == l.boot && it.endeLaufMs <= laufMs }
        offen.values.filter { it.boot != l.boot || it.seitLaufMs > laufMs }.forEach {
            offen.remove(it.schluessel)
            vorNeustart[it.schluessel] = it
        }
    }

    private fun phaseOeffnen() {
        val seit = l.phaseSeitLaufMs ?: laufMs
        val fort = phase?.takeIf { !l.phaseBekannt || it.seitLaufMs == seit }
        // Eine neue Phase (die Wache sah das Ausschalten): die alte endete mit einem nicht gesehenen Entsperren.
        if (fort == null) phase?.let { beenden(it, seit - 1) }
        phase = fort?.copy(seitLaufMs = minOf(fort.seitLaufMs, seit)) ?: Uebertragungsphase(l.boot, seit)
    }

    private fun beenden(p: Uebertragungsphase, ende: Long) {
        fruehere += p.copy(endeLaufMs = maxOf(p.seitLaufMs, ende))
        while (fruehere.size > FRUEHERE_PHASEN) fruehere.removeAt(0)
    }

    /**
     * Die Phase, in der eine bei Sperre erschienene Sitzung begann: `-1` = die laufende, sonst der Index in
     * [fruehere]; `null` = keine (nicht bei Sperre erschienen oder die Phase ist nicht bekannt).
     */
    private fun phaseVon(s: Zielsitzung): Int? {
        val t = s.seitLaufMs
        return when {
            !(s.gesperrt ?: (s.aus == true)) -> null
            phase?.let { t >= it.seitLaufMs } == true -> -1
            else -> fruehere.indexOfLast { t >= it.seitLaufMs && t <= (it.endeLaufMs ?: Long.MAX_VALUE) }
                .takeIf { it >= 0 }
        }
    }

    /**
     * Entfernte Ziele seit der [marke]: ist ein Display mit demselben Schlüssel noch (oder wieder) da ([da]), läuft
     * die Sitzung weiter (kein Flattern); sonst beendet es die offene Sitzung mit genauer Dauer; unter [KURZ] und von
     * keinem Lauf gesehen ⇒ eine Zeile; länger, aber nie bewertet (Lauf erst nach dem Entfernen) ⇒ bewerten und
     * beenden.
     */
    private fun entfernte(da: Set<String>) {
        val ab = marke?.endeLaufMs ?: Long.MIN_VALUE
        l.entfernt.filter { (it.endeLaufMs ?: Long.MIN_VALUE) > ab }.sortedBy { it.endeLaufMs }.forEach { r ->
            val ende = r.endeLaufMs ?: laufMs
            val s = offen[r.schluessel]
            when {
                r.schluessel in da -> Unit
                s != null -> schliessen(s, ende)
                !r.bekannt && r.schluessel in vorNeustart ->
                    schliessen(wiederbeleben(checkNotNull(vorNeustart.remove(r.schluessel)), r), ende)
                r.bekannt && ende - r.seitLaufMs <= KURZ -> kurz(r)
                else -> schliessen(neu(r), ende)
            }
            marke = Entfernmarke(l.boot, maxOf(ende, marke?.endeLaufMs ?: ende))
        }
    }

    /**
     * Ein Ziel jetzt: offene Sitzung desselben Schlüssels ⇒ fortsetzen (auch nach einem Prozess-Neustart; nach einem
     * Geräteneustart wiederbeleben); sonst noch jung ⇒ später; sonst neu.
     */
    private fun ziel(z: Displaysicht) {
        val k = z.schluessel
        val zuvor = vorNeustart[k]?.takeIf { !z.bekannt }
        val s = offen[k] ?: zuvor?.let {
            vorNeustart.remove(k)
            wiederbeleben(it, z)
        }
        val alter = laufMs - z.seitLaufMs
        when {
            s != null -> fortsetzen(s, z)
            z.bekannt && alter < KURZ -> vormerken(KURZ - alter + UebertragungBewerter.ZUGABE_MS)
            else -> neu(z)
        }
    }

    /** Offene Sitzungen ohne Ziel jetzt (Entfernen nicht gesehen) und nicht fortgesetzte vom Gerätestart davor. */
    private fun verwaiste(da: Set<String>) {
        offen.values.filter { it.schluessel !in da }.forEach { schliessen(it, null) }
        vorNeustart.values.toList().forEach { schliessen(it, null, neustart = true) }
        vorNeustart.clear()
    }

    /**
     * Nach einem Geräteneustart noch verbunden: dieselbe Sitzung, die Dauer läuft weiter (kein erneutes Melden).
     *
     * **I-5 (Feature-Test 1, 1.1.1):** die Dauer läuft über die Wanduhr ab dem gespeicherten Beginn weiter – bisher
     * zählte sie nur die Zeit bis zum letzten Lauf vor dem Neustart plus die seit der Anmeldung danach
     * (`elapsedRealtime` beginnt neu), die Zeit dazwischen fehlte („entfernt nach 1 min 11 s“ statt 2 min 20 s). Sicher
     * ist das nur, wenn die Wanduhr mindestens die sicher gezählte Zeit zeigt und die Lücke (Herunterfahren, Neustart,
     * Anmeldung) nicht länger als [NEUSTART_LUECKE_MS] ist; sonst bleibt die sicher gezählte Zeit, gekennzeichnet als
     * „mindestens“.
     */
    private fun wiederbeleben(s: Zielsitzung, z: Displaysicht): Zielsitzung {
        val gezaehlt = s.sekunden * MS + (laufMs - z.seitLaufMs).coerceAtLeast(0L)
        val spanne = wandMs - s.beginnWandMs
        val sicher = spanne >= gezaehlt && spanne - gezaehlt <= NEUSTART_LUECKE_MS
        val seit = if (sicher) laufMs - spanne else z.seitLaufMs - s.sekunden * MS
        return s.copy(boot = l.boot, seitLaufMs = seit, mindestens = s.mindestens || !sicher)
            .also { offen[it.schluessel] = it }
    }

    private fun fortsetzen(s: Zielsitzung, z: Displaysicht) {
        val seit = minOf(s.seitLaufMs, z.seitLaufMs)
        val jetzt = s.copy(
            seitLaufMs = seit,
            sekunden = maxOf(s.sekunden, (laufMs - seit) / MS),
            sicher = z.roh?.sicher ?: s.sicher,
            n5 = n5 ?: s.n5,
        )
        offen[s.schluessel] = steigern(jetzt)
    }

    /**
     * Steigerung derselben Sitzung (verliert die sichere Ausgabe, N5 entfällt): nur bei einer Sitzung, die in
     * **dieser** Sperrphase bei gesperrtem Gerät begann, und nur über die in der Phase schon gemeldete Stufe hinaus.
     */
    private fun steigern(s: Zielsitzung): Zielsitzung {
        val kandidat = s.grund == null || s.grund == Ohnemeldung.SCHON_GEMELDET
        val p = phase?.takeIf { kandidat && s.seitLaufMs >= it.seitLaufMs && (s.gesperrt ?: (s.aus == true)) }
        val stufe = UebertragungBewerter.stufe(s.gesperrt, s.aus, s.sicher, s.n5).first
        val bisher = listOfNotNull(s.stufe, p?.gemeldet?.get(s.schluessel)).maxOrNull()
        if (p == null || (bisher != null && stufe <= bisher)) return s
        phase = p.copy(gemeldet = p.gemeldet + (s.schluessel to stufe))
        val neu = s.copy(stufe = stufe, grund = null)
        meldungen += Uebertragungsmeldung(neu, stufe, steigerung = true)
        return neu
    }

    /** Eine neue Sitzung: Grundlinie (erster Lauf), vertraut, in dieser Phase schon gemeldet – oder melden. */
    private fun neu(z: Displaysicht): Zielsitzung {
        val basis = sitzung(z)
        val s = when {
            alt == null -> basis.copy(grund = Ohnemeldung.GRUNDLINIE)
            istVertraut(basis) -> basis.copy(grund = Ohnemeldung.VERTRAUT)
            else -> melden(basis)
        }
        offen[s.schluessel] = s
        return s
    }

    /** Die Sitzung zu einem Ziel (noch unbewertet); bei einem Entfernten mit der Dauer bis zum Entfernen. */
    private fun sitzung(z: Displaysicht): Zielsitzung = Zielsitzung(
        schluessel = z.schluessel,
        art = z.art,
        name = z.name,
        breite = z.roh?.breite,
        hoehe = z.roh?.hoehe,
        sicher = z.roh?.sicher,
        beginnWandMs = wandMs - (laufMs - z.seitLaufMs),
        sekunden = ((z.endeLaufMs ?: laufMs) - z.seitLaufMs).coerceAtLeast(0L) / MS,
        gesperrt = z.gesperrt ?: l.gesperrt.takeIf { !z.bekannt },
        aus = z.aus ?: l.bildschirmAus.takeIf { !z.bekannt },
        n5 = n5,
        boot = l.boot,
        seitLaufMs = z.seitLaufMs,
    )

    private fun istVertraut(s: Zielsitzung): Boolean = vertraut[s.schluessel]?.art == s.art

    private fun melden(s: Zielsitzung): Zielsitzung {
        val stufe = UebertragungBewerter.stufe(s.gesperrt, s.aus, s.sicher, s.n5).first
        // Die Phase, in der die Sitzung begann: die laufende oder eine eben beendete.
        val i = phaseVon(s)
        val p = when (i) {
            null -> null
            -1 -> phase
            else -> fruehere[i]
        }
        val vorher = p?.gemeldet?.get(s.schluessel)
        if (vorher != null && stufe <= vorher) return s.copy(grund = Ohnemeldung.SCHON_GEMELDET)
        val neu = p?.copy(gemeldet = p.gemeldet + (s.schluessel to stufe))
        when {
            neu == null || i == null -> Unit
            i == -1 -> phase = neu
            else -> fruehere[i] = neu
        }
        meldungen += Uebertragungsmeldung(s.copy(stufe = stufe), stufe)
        return s.copy(stufe = stufe)
    }

    /** Hinzugefügt und binnen 2 s wieder entfernt: eine Zeile (gedrosselt) und ein Listeneintrag, keine Meldung. */
    private fun kurz(r: Displaysicht) {
        val s = sitzung(r)
        if (alt == null || istVertraut(s)) return
        val fertig = s.copy(grund = Ohnemeldung.KURZ, offen = false)
        liste[fertig.listenschluessel] = fertig
        zeile(fertig, UebertragungWaechter.kurzzeile(fertig))
    }

    /** Sitzung beenden: in die Liste und eine Zeile mit Dauer (nicht für Grundlinie und vertraute Displays). */
    private fun schliessen(s: Zielsitzung, ende: Long?, neustart: Boolean = false) {
        offen.remove(s.schluessel)
        val sek = ende?.let { maxOf(s.sekunden, (it - s.seitLaufMs).coerceAtLeast(0L) / MS) } ?: s.sekunden
        if (s.grund == Ohnemeldung.GRUNDLINIE || s.grund == Ohnemeldung.VERTRAUT) return
        val fertig = s.copy(sekunden = sek, offen = false)
        liste[fertig.listenschluessel] = fertig
        zeile(fertig, UebertragungWaechter.endzeile(fertig, neustart))
    }

    /** Zeile über die Drossel: höchstens [UebertragungBewerter.ZEILEN_JE_STUNDE] je Ziel und Stunde. */
    private fun zeile(s: Zielsitzung, text: String) {
        val d = drossel[s.schluessel]
        val gilt = d?.takeIf { !abgelaufen(it) }
        if (d != null && gilt == null && d.weg > 0) zeilen += UebertragungWaechter.drosselzeile(d.name, d.weg)
        val fenster = gilt ?: Zeilendrossel(wandMs, name = s.name)
        drossel[s.schluessel] = if (fenster.zeilen < UebertragungBewerter.ZEILEN_JE_STUNDE) {
            zeilen += text
            fenster.copy(zeilen = fenster.zeilen + 1)
        } else {
            fenster.copy(weg = fenster.weg + 1)
        }
    }

    /** Abgelaufene Drossel-Fenster: Sammelzeile (wenn etwas unterdrückt wurde), dann vergessen. */
    private fun drosselLeeren() {
        drossel.filterValues(::abgelaufen).forEach { (k, d) ->
            if (d.weg > 0) zeilen += UebertragungWaechter.drosselzeile(d.name, d.weg)
            drossel.remove(k)
        }
    }

    private fun abgelaufen(d: Zeilendrossel): Boolean =
        wandMs < d.fensterWandMs || wandMs - d.fensterWandMs >= UebertragungBewerter.STUNDE_MS

    private fun vormerken(ms: Long) {
        pruefen = minOf(pruefen ?: ms, ms)
    }

    private fun grundlinie(): Grundlinie {
        val grenze = wandMs - UebertragungBewerter.AUFBEWAHREN_MS
        val behalten = liste.filterValues { it.beginnWandMs >= grenze }.toSortedMap().entries.toList()
            .takeLast(UebertragungBewerter.HOECHSTENS).associate { it.key to it.value }
        val n = sortedMapOf<String, String>()
        phase?.let { n[UebertragungWaechter.PHASE] = it.text }
        fruehere.forEach { n[UebertragungWaechter.PHASE_VORHER + "${it.seitLaufMs}".padStart(BREITE, '0')] = it.text }
        marke?.let { n[UebertragungWaechter.MARKE] = it.text }
        n[UebertragungWaechter.STAND] = Uebertragungsstand(l.eingebaut, l.simulation, n5).text
        offen.values.forEach { n[UebertragungWaechter.OFFEN + it.schluessel] = it.text }
        behalten.forEach { (k, v) -> n[k] = v.text }
        vertraut.forEach { (k, v) -> n[UebertragungWaechter.VERTRAUT + k] = v.text }
        drossel.forEach { (k, v) -> n[UebertragungWaechter.DROSSEL + k] = v.text }
        val offenGemeldet = offen.values.filter { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }
            .map { UebertragungWaechter.OFFEN + it.schluessel }
        val listeGemeldet = behalten.filterValues { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }.keys
        val gesetzt = alt?.gesetztWandMs ?: wandMs
        return Grundlinie(n.keys.toSortedSet(), (offenGemeldet + listeGemeldet).toSortedSet(), n, false, gesetzt)
    }

    private companion object {
        const val MS = 1_000L
        const val KURZ = UebertragungBewerter.KURZ_MS
        const val FRUEHERE_PHASEN = 4
        const val BREITE = 13

        /** I-5: so lang darf die Lücke eines Geräteneustarts sein, damit die Dauer über die Wanduhr als sicher gilt. */
        const val NEUSTART_LUECKE_MS = 10L * 60_000L
    }
}
