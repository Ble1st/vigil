package de.ble1st.vigil.laufzeit.melder

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetext
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.reaktion.Meldeausgang
import de.ble1st.vigil.kern.reaktion.Meldungsport
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * **J-1 (Feature-Test 2, 1.1.2): Android hinter dem Melder** – posten, entfernen, die eigenen aktiven lesen. Im Betrieb
 * `NotificationManager`; `MelderTest` setzt eine träge Nachbildung ein (verzögerte Zustellung, verworfene schnelle
 * Aktualisierungen, zurückgestellte „Geister“).
 */
internal interface Mitteilungsablage {
    /** Die eigenen aktiven Mitteilungen (Android: samt eingereihter und zurückgestellter); `null` = nicht lesbar. */
    fun aktive(): List<Systemmitteilung>?

    fun zeigen(nummer: Int, n: Notification)

    fun entfernen(tag: String?, nummer: Int)
}

/**
 * **Der Melder** (Plan §2.5, §4.6; E-59; Warden `data/PrivateBenachrichtigung.kt`): Port [Meldungsport] aus `:kern`.
 * Titel, Text, „Was tun“ und Detail kommen aus `kern/ereignis/Meldetexte` (Paketnamen nur im Detail).
 * Die Stufe wählt den Kanal ([Meldekanal.fuer]); **HINWEIS postet nie**. Jede Meldung ist `VISIBILITY_PRIVATE` mit
 * einer öffentlichen Fassung ohne Paketnamen und Details; gruppiert je Kanal; Antippen öffnet `Meldungen` bzw. bei
 * einem Ausfall `Waechter/{id}` ([Meldeziel]). Entprellt ist vorher (Pipeline, Wächter-Gesundheit).
 *
 * D-1 (Nachtest 2, 24.10.2026): Titel, Texte und Knöpfe gehen durch [sprache] – in der App-Sprache
 * ([Sprachkontext]), wie das Meldungsdetail der Oberfläche; „Was tun“/„Detail“ des Langtexts aus den Ressourcen.
 * Die Nummer je Sache bleibt am deutschen Kern-Text (stabil über einen Sprachwechsel).
 *
 * **I-3 (Feature-Test 1, 1.1.1): Grenze der aktiven Mitteilungen.** Vor jedem neuen Posten hält der Melder die Zahl
 * der eigenen aktiven Mitteilungen nach [Mitteilungsgrenze] unter der Grenze von Android (50 je App, darüber verwirft
 * Android still): ältere Berichte und Warnungen weichen in eine Sammelmitteilung je Kanal, Gefahr nie für die weiche
 * Grenze. [melden] liefert den ehrlichen [Meldeausgang] – „nicht angezeigt“ statt „ausgeführt“, wenn Android sie nicht
 * zeigen kann (Recht, Kanal stumm, Grenze, Posten gescheitert). Jede Mitteilung trägt in den Extras ihre Art, ihren
 * Platz und bei einer Meldung die Sache ([entfernen]: „Gelesen“ auf der Seite „Meldungen“ räumt die zugehörigen
 * Mitteilungen weg, B-6).
 *
 * **J-1/U-2 (Feature-Test 2, 1.1.2):** die gezeigten Nummern und die Zahl jeder Sammelmitteilung hält das
 * [Mitteilungsbuch] selbst, unter **einer** Sperre für alle Fäden ([posten], [entfernen], Nachzug) – Android stellt
 * `notify()` verzögert zu und verwirft schnelle Aktualisierungen derselben Mitteilung, das Zurücklesen ergab bei Stößen
 * eine viel zu kleine Zahl. Nach jeder Änderung einer Sammelmitteilung postet der Melder sie [NACHZUG_MS] später noch
 * einmal mit der Zahl des Buchs (leise), damit auch der letzte Stand eines Stoßes ankommt. **Gefahr-Mitteilungen
 * haben eine Nummer je Vorfall:** die neue ersetzt die ältere derselben Sache (entfernen, dann neu posten) – eine vom
 * Nutzer zurückgestellte Gefahr-Mitteilung verschluckt so keine neue Gefahr derselben Sache (Android verwirft jeden
 * Posten einer zurückgestellten Nummer bis zum Ablauf). Warnungen, Ausfälle, Berichte und Reaktions-Mitteilungen
 * behalten die Nummer je Platz (die Zurückstellung des Nutzers gilt für dieselbe Sache weiter); eine Nummer, die
 * Android nach dem Entfernen weiter als zurückgestellt führt, meidet der Melder ([Mitteilungsbuch.frei]).
 *
 * **K-2 (Feature-Test 3, 1.1.3): Ausfall und Erfolg je Hindernis** ([Hindernisstand]). Bis 1.1.2 hob jedes
 * erfolgreiche Posten den Ausfall „Benachrichtigungen“ auf – auch die Ausfall-Mitteilung selbst (Kanal „Warnungen“),
 * während der Kanal „Gefahr“ stumm blieb. Jetzt endet ein Hindernis nur durch eine gezeigte Meldung desselben Kanals
 * (bzw. jede gezeigte Meldung bei „App aus“ und „Grenze“) oder durch eine Probe, die bestätigt, dass es weg ist
 * ([probe]); die eigenen Ausfall- und Sammelmitteilungen heben nie einen Ausfall auf. [erfolg] kommt erst, wenn kein
 * Hindernis mehr offen ist; [fehler] nennt alle offenen (mit „; “). Ein stummer Kanal „Bericht“ ist – wie im
 * 6-h-Lauf (W-05) – kein Ausfall (Entscheidung des Nutzers über Wochenbericht und Export-Erinnerung), der Ausgang
 * bleibt ehrlich.
 * Kern-Texte nennen den Kanal mit seinem Anzeigenamen (K-3, [Meldekanal.inText]).
 *
 * @param sprache übersetzt die deutschen Kern-Texte (`:app`: die Anzeige-Übersetzung von `:ui`); Standard unverändert.
 * @param fehler meldet ein gescheitertes Posten (keine Berechtigung, Kanal aus) an die Wächter-Gesundheit;
 *   [erfolg] hebt einen solchen Ausfall wieder auf.
 * @param zwang I-3c (1.1.2): ein vorgetäuschtes Hindernis ([Meldezwang]) – nur der Debug-Bau liefert je eines.
 */
// Konstruktor: für Tests auch Ablage, Nachzug und Uhr; Funktionen: Port, Proben (K-2: `probe`), „Gelesen“, Debug-Stand.
@Suppress("LongParameterList", "TooManyFunctions")
class Melder internal constructor(
    context: Context,
    private val sprache: Benachrichtigungssprache,
    private val fehler: (String) -> Unit,
    private val erfolg: () -> Unit,
    private val zwang: () -> Meldezwang?,
    ablage: Mitteilungsablage?,
    private val nachziehen: (Long, () -> Unit) -> Unit,
    private val uhrMs: () -> Long,
) : Meldungsport {
    constructor(
        context: Context,
        sprache: Benachrichtigungssprache = Benachrichtigungssprache.KERN,
        fehler: (String) -> Unit = {},
        erfolg: () -> Unit = {},
        zwang: () -> Meldezwang? = { null },
    ) : this(
        context, sprache, fehler, erfolg, zwang, null,
        { ms, a -> Handler(Looper.getMainLooper()).postDelayed(a, ms) }, SystemClock::elapsedRealtime,
    )

    private val app: Context = context.applicationContext
    private val ablage: Mitteilungsablage = ablage ?: Androidablage(app)
    private val gepostet = ConcurrentHashMap<Meldekanal, AtomicInteger>()

    /** I-3: Reihenfolge des Postens (monoton, über Prozesse grob nach der Wanduhr) – die älteste weicht zuerst. */
    private val folge = AtomicLong()

    /** J-1: das Buch der gezeigten Mitteilungen; nur unter `synchronized(this)`. */
    private val buch = Mitteilungsbuch()

    /** J-1: nur der zuletzt geplante Nachzug postet (Stand je Planung). */
    private var nachzugStand = 0L

    /** K-2: die offenen Hindernisse des Ausfalls „Benachrichtigungen“; nur unter `synchronized(this)`. */
    private val hindernisse = Hindernisstand()

    /**
     * N7: Nummer je Sache (gleiche Sache ⇒ gleiche Nummer ⇒ ersetzt die ältere). Befund 8: die Nummer ist aus
     * dem Schlüssel **abgeleitet** (stabil über Prozessneustarts – sonst erschiene dieselbe Sache nach einem
     * Neustart doppelt, und ein Zähler ab 1 träfe fremde Meldungen) und die Tabelle der in diesem Prozess
     * vergebenen Nummern ist **begrenzt** (LRU, [MAX_NUMMERN]); Kollisionen zweier Sachen im Prozess löst lineares
     * Weiterzählen auf. J-1 (1.1.2): vor dem Posten prüft der Melder die Nummer zusätzlich am [Mitteilungsbuch]
     * (belegt von einem anderen Platz, Geist ⇒ weiterzählen).
     */
    private val nummern = object : LinkedHashMap<String, Int>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>): Boolean =
            size > MAX_NUMMERN
    }

    @Synchronized
    internal fun nummerFuer(sache: String): Int {
        nummern[sache]?.let { return it }
        val belegt = nummern.values.toHashSet()
        var n = ID_MIN + Math.floorMod(sache.hashCode(), ID_RAUM)
        while (n in belegt) n = naechste(n)
        nummern[sache] = n
        return n
    }

    override fun melden(ereignis: Ereignis, stufe: Meldestufe): Meldeausgang {
        // #43: stumme Arten (Notfall-PIN) posten nie – auch wenn die Reaktionstabelle sie meldet.
        val kanal = Meldekanal.fuerEreignis(ereignis.art, stufe) ?: return Meldeausgang.OhneMitteilung
        val k = Sprachkontext.fuer(app)
        val t = runCatching { sprache.meldung(k, ereignis) }.getOrElse { Meldetexte.fuer(ereignis) }
        // Platz je Sache und Stufe: eine Warnung ersetzt keine Gefahr-Meldung derselben Sache (M4-Dl.-1-Befund 1);
        // J-1/U-2 (1.1.2): eine Gefahr bekommt je Vorfall eine neue Nummer und ersetzt die ältere derselben Sache.
        val platz = Platz(
            ereignis.schluessel + "|" + stufe, ART_MELDUNG, ereignis.schluessel,
            vorfall = kanal == Meldekanal.GEFAHR,
        )
        return posten(k, kanal, platz, t.titel, lang(k, t), Meldeziel.MELDUNGEN, t.text)
    }

    /**
     * Die Ausfall-Mitteilung eines Wächters (Kanal „Warnungen“). K-2 (1.1.3): ihr Posten hebt nie einen Ausfall auf;
     * der Ausgang sagt ehrlich, ob sie gezeigt wurde (`Ereignisse.befund` vermerkt es in der Zeile).
     */
    override fun ausfall(befund: Waechterbefund): Meldeausgang {
        val ziel = Waechter.entries.firstOrNull { it.titel == befund.quelle }?.let { Meldeziel.waechter(it.name) }
            ?: Meldeziel.MELDUNGEN
        val k = Sprachkontext.fuer(app)
        val titel = k.getString(R.string.melder_ausfall, text(k, befund.quelle))
        val platz = Platz("ausfall:" + befund.quelle, ART_AUSFALL)
        return posten(k, Meldekanal.AUSFALL, platz, titel, text(k, befund.text), ziel)
    }

    /**
     * Mitteilung über eine Wächter-Reaktion („Neue App pausiert“): Kanal nach Stufe (HINWEIS nie), privat wie jede
     * Meldung, mit Knopf [Mitteilung.aktion], der wie das Antippen das Ziel öffnet (Seite Apps, Freigabe mit PIN).
     */
    override fun mitteilen(m: Mitteilung) {
        val kanal = Meldekanal.fuer(m.stufe) ?: return
        val k = Sprachkontext.fuer(app)
        val kurz = text(k, m.text)
        // Langtext wie `Mitteilung.lang` (deutsch wörtlich), das Detail (Rohkennungen) nur beschriftet und übersetzt.
        val lang = listOfNotNull(kurz, m.detail?.let { k.getString(R.string.melder_detail, text(k, it)) })
            .joinToString("\n")
        val aktion = m.aktion?.let { text(k, it) }
        val platz = Platz("mitteilung:" + m.schluessel, ART_MITTEILUNG)
        posten(k, kanal, platz, text(k, m.titel), lang, m.ziel, kurz, aktion)
    }

    /**
     * Bericht im Kanal `bericht` (niedrige Wichtigkeit, M6: Export-Erinnerung #55, später Wochenbericht) – privat wie
     * jede Meldung; Antippen öffnet [ziel]. Entprellt ist vorher (`Exporterinnerung`).
     */
    fun berichten(titel: String, text: String, ziel: String) {
        val k = Sprachkontext.fuer(app)
        posten(k, Meldekanal.BERICHT, Platz("bericht:" + titel, ART_BERICHT), text(k, titel), text(k, text), ziel)
    }

    /**
     * **B-6/I-3 (Feature-Test 1, 1.1.1): Mitteilungen gelesener Meldungen entfernen** (Seite „Meldungen“: Detail
     * geöffnet bzw. „Alle gelesen“). [sachen] = die Sachen (`Ereignis.schluessel`) der gelesenen Meldungen; `null` =
     * alle Meldungs-Mitteilungen samt Sammelmitteilungen (ihre Zähler beginnen von vorn, J-1). Ausfälle,
     * Reaktions-Mitteilungen und Berichte bleiben (sie stehen nicht auf der Seite). Von jedem Faden; Ergebnis = Zahl
     * der entfernten.
     */
    fun entfernen(sachen: Set<String>?): Int = synchronized(this) {
        buch.abgleichen(ablage.aktive(), uhrMs())
        val weg = buch.aktiv.filter { e ->
            when {
                sachen == null -> e.art == ART_MELDUNG || e.sammel
                else -> e.art == ART_MELDUNG && e.sache in sachen
            }
        }
        weg.forEach { e ->
            runCatching { ablage.entfernen(null, e.nummer) }
            buch.entfernen(e.nummer)
        }
        if (sachen == null) buch.alleGelesen()
        if (weg.isNotEmpty()) Log.i(TAG, "Mitteilungen entfernt (gelesen): ${weg.size}")
        weg.size
    }

    /** Ein Kern-Text in der Sprache von [k]; scheitert die Übersetzung, bleibt der Kern-Text (nie keine Meldung). */
    private fun text(k: Context, kern: String): String = runCatching { sprache.text(k, kern) }.getOrDefault(kern)

    /** Langtext (BigText) wie `Meldetext.lang`: Text, „Was tun“, Detail – die Beschriftungen in der Sprache von [k]. */
    private fun lang(k: Context, t: Meldetext): String = listOfNotNull(
        t.text,
        k.getString(R.string.melder_was_tun, t.wasTun),
        t.detail?.let { k.getString(R.string.melder_detail, it) },
    ).joinToString("\n")

    /**
     * Darf Vigil jetzt posten (Recht `POST_NOTIFICATIONS` und Benachrichtigungen an)? Probe ohne Posten – damit
     * hebt die Ausfall-Nachprüfung einen Ausfall „Benachrichtigungen“ auf, sobald das Recht da ist (M7-Gesamttest
     * Befund 1), statt bis zur nächsten echten Meldung zu warten. I-3c (1.1.2): ein vorgetäuschtes „App aus“ zählt.
     */
    fun bereit(): Boolean {
        if (zwang()?.hat(Meldehindernis.APP_AUS) == true) return false
        val recht = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS)
        val an = NotificationManagerCompat.from(app).areNotificationsEnabled()
        return recht == PackageManager.PERMISSION_GRANTED && an
    }

    /**
     * W-05: Zustand der Kanäle `gefahr` und `warnungen`: `null` = in Ordnung, sonst ein kurzer Grund (Kanal fehlt,
     * stummgeschaltet oder unter der von Vigil gesetzten Wichtigkeit herabgestuft). Wird im 6-h-Lauf geprüft und
     * als Ausfall des Melders wiederholt gemeldet, nicht erst beim nächsten Posten. I-3c (1.1.2): ein vorgetäuscht
     * stummer Kanal zählt. K-3 (1.1.3): der Kanal mit Anzeigenamen („Kanal „Gefahr“ stummgeschaltet“).
     */
    fun kanalproblem(): String? = kanalzustand().values.joinToString().ifEmpty { null }

    /** W-05/K-2: Zustand je Kanal `gefahr`/`warnungen` (nur die mit Problem); `bericht` zählt nicht. */
    private fun kanalzustand(): Map<Meldekanal, String> {
        val nm = NotificationManagerCompat.from(app)
        return listOf(Meldekanal.GEFAHR, Meldekanal.WARNUNGEN).mapNotNull { k ->
            val ist = runCatching { nm.getNotificationChannel(k.id)?.importance }.getOrNull()
            when {
                ist == null -> k to "${k.inText} fehlt"
                ist == NotificationManager.IMPORTANCE_NONE || stummGezwungen(k) -> k to "${k.inText} stummgeschaltet"
                ist < Kanaele.wichtigkeit(k) -> k to "${k.inText} herabgestuft"
                else -> null
            }
        }.toMap()
    }

    private fun stummGezwungen(k: Meldekanal): Boolean = zwang()?.stumm(k) == true

    /**
     * **K-2 (Feature-Test 3, 1.1.3): Probe der Benachrichtigungen ohne Posten** (`lauf --es id MELDER`,
     * Ausfall-Nachprüfung, 6-h-Lauf): Recht und App, Kanäle „Gefahr“/„Warnungen“, Grenze der Mitteilungen (echt oder
     * vorgetäuscht). Aktualisiert die offenen Hindernisse und liefert ihren Grund; `null` = keines mehr offen – erst
     * dann darf der Ausfall „Benachrichtigungen“ enden. Ein „Posten gescheitert“ bleibt offen (keine Probe kann es
     * widerlegen).
     */
    fun probe(): String? = synchronized(this) {
        buch.abgleichen(ablage.aktive(), uhrMs())
        hindernisse.probe(probeJetzt())
        hindernisse.grund()
    }

    /** K-2: was eine Probe jetzt sieht – unter der Sperre (das Buch ist abgeglichen). */
    private fun probeJetzt(): Map<Hindernis, String> = buildMap {
        if (!bereit()) put(Hindernis(Hindernisart.APP_AUS), NICHT_ERLAUBT)
        kanalzustand().forEach { (k, grund) -> put(Hindernis(Hindernisart.KANAL, k), grund) }
        if (zwang()?.hat(Meldehindernis.GRENZE) == true || !grenzeFrei()) put(Hindernis(Hindernisart.GRENZE), GRENZE)
    }

    /** K-2: passte eine neue Gefahr-Mitteilung jetzt unter die Grenze von Android (nach dem Falten)? */
    private fun grenzeFrei(): Boolean =
        Mitteilungsgrenze.planen(buch.fuerGrenze(), PROBE_NUMMER, Meldekanal.GEFAHR.id).zeigen

    /**
     * K-2: ein Posten traf [h]. Erst die Probe (was sie prüfen kann, steht wie gesehen da – ein inzwischen behobenes
     * Hindernis fällt weg), dann [h]; an die Gesundheit geht der Grund aller offenen Hindernisse.
     */
    private fun scheitern(h: Hindernis, grund: String, r: Rueckmeldung) {
        hindernisse.probe(probeJetzt())
        hindernisse.gescheitert(h, grund)
        r.fehler += hindernisse.grund() ?: grund
    }

    /** Gepostete Meldungen je Kanal seit Prozessstart (Debug). */
    fun zaehler(): Map<Meldekanal, Int> = gepostet.mapValues { it.value.get() }

    /**
     * Debug (`mitteilungen_lesen`): aktive eigene Mitteilungen laut Buch je Art bzw. Kanal, die Zahl in den
     * Sammelmitteilungen, dazu Androids Liste (samt der zurückgestellten „Geister“, U-2) und ein vorgetäuschtes
     * Hindernis.
     */
    fun aktivStand(): String = synchronized(this) {
        val system = ablage.aktive()
        buch.abgleichen(system, uhrMs())
        val a = buch.aktiv
        val jeArt = a.groupingBy { it.art ?: "?" }.eachCount().toSortedMap()
        val jeKanal = a.groupingBy { it.kanal ?: "?" }.eachCount().toSortedMap()
        "aktiv=${a.size} (Grenze ${Mitteilungsgrenze.HOECHSTENS}/${Mitteilungsgrenze.ANDROID}), " +
            "je Art=$jeArt, je Kanal=$jeKanal, zusammengefasst=${buch.zusammengefasst}, " +
            "Android listet=${system?.size ?: "nicht lesbar"} (davon zurückgestellt/entfernt=${buch.ausgeblendet}, " +
            "fremd=${buch.fremde}), Zwang=${zwang()?.kurz ?: "-"}, offen=${hindernisse.grund() ?: "-"}"
    }

    /**
     * Ein Platz: [schluessel] bestimmt die Nummer (gleicher Platz ersetzt), [vorfall] = neue Nummer je Posten, die die
     * älteren desselben Platzes ersetzt (Gefahr, J-1/U-2).
     */
    private data class Platz(
        val schluessel: String,
        val art: String,
        val sache: String? = null,
        val vorfall: Boolean = false,
    )

    /** Inhalt einer Mitteilung (Titel, Langtext, Kurztext, Knopf, Ziel beim Antippen). */
    private data class Inhalt(
        val titel: String,
        val text: String,
        val ziel: String,
        val kurz: String = text,
        val aktion: String? = null,
    )

    /** Was der Gesundheit nach dem Posten zu sagen ist (erst nach der Sperre, [posten]); K-2: Gründe samt offener. */
    private class Rueckmeldung {
        val fehler = mutableListOf<String>()
        var erfolg = false
    }

    /**
     * Posten unter der Sperre des Melders (J-1: ein Faden zur Zeit – Buch, Grenze, Sammelmitteilung und `notify()`
     * bleiben beieinander). Ausfall und Erfolg gehen erst **nach** der Sperre an die Gesundheit: sie meldet selbst
     * über den Melder (Ausfall-Mitteilung, Rollenverlust) und hält dabei ihre eigene Sperre – so verschränken sich die
     * beiden Sperren nie.
     */
    @Suppress("LongParameterList") // Kurztext, Knopf
    private fun posten(
        k: Context,
        kanal: Meldekanal,
        platz: Platz,
        titel: String,
        text: String,
        ziel: String,
        kurz: String = text,
        aktion: String? = null,
    ): Meldeausgang {
        val r = Rueckmeldung()
        val inhalt = Inhalt(titel, text, ziel, kurz, aktion)
        val ausgang = synchronized(this) { gesperrtPosten(k, kanal, platz, inhalt, r) }
        r.fehler.forEach(fehler)
        if (r.erfolg) erfolg()
        return ausgang
    }

    /** [posten] unter der Sperre; Recht in [bereit] geprüft, eine SecurityException fängt runCatching. */
    @Suppress("ReturnCount") // je Hindernis (Recht/Kanal, Grenze) ein ehrlicher Ausgang
    private fun gesperrtPosten(k: Context, kanal: Meldekanal, platz: Platz, i: Inhalt, r: Rueckmeldung): Meldeausgang {
        val wichtigkeit = runCatching {
            NotificationManagerCompat.from(app).getNotificationChannel(kanal.id)?.importance
        }.getOrNull()
        hindernis(kanal, wichtigkeit, r)?.let { return it }
        buch.abgleichen(ablage.aktive(), uhrMs())
        val f = naechsteFolge()
        val gewaehlt = waehlen(platz, f)
        // I-3: unter der Grenze von Android bleiben (ältere weichen in die Sammelmitteilung ihres Kanals).
        grenze(k, kanal, gewaehlt, r)?.let { return it }
        val nummer = gewaehlt.first
        // W-05: auch eine Herabstufung (Kanal auf LOW/MIN: kein Ton, kein Aufpoppen) ist ein Ausfall – gepostet
        // wird trotzdem, die Gesundheit sagt es (und der 6-h-Lauf wiederholt es, [kanalproblem]).
        val herabgestuft = wichtigkeit != null && wichtigkeit < Kanaele.wichtigkeit(kanal) &&
            kanal != Meldekanal.BERICHT
        if (herabgestuft) scheitern(Hindernis(Hindernisart.KANAL, kanal), "${kanal.inText} herabgestuft", r)
        val n = NotificationCompat.Builder(app, kanal.id)
            .setSmallIcon(R.drawable.vigil_meldung)
            .setContentTitle(i.titel)
            .setContentText(i.kurz)
            .setStyle(NotificationCompat.BigTextStyle().bigText(i.text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(oeffentlich(k, kanal))
            .setGroup(GRUPPE + kanal.id)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(prioritaet(kanal))
            .setContentIntent(oeffnen(i.ziel, nummer))
            .setAutoCancel(true)
            .addExtras(extras(platz, f))
            .apply { i.aktion?.let { addAction(0, it, oeffnen(i.ziel, nummer)) } }
            .build()
        return runCatching { ablage.zeigen(nummer, n) }
            .map {
                buch.gepostet(eintrag(nummer, kanal, platz, f))
                gepostet.getOrPut(kanal) { AtomicInteger() }.incrementAndGet()
                // K-2: die eigene Ausfall-Mitteilung hebt nie einen Ausfall auf; eine Meldung widerlegt die
                // Hindernisse ihres Kanals (W-05: ein herabgestufter bleibt eines), Erfolg erst ohne offenes Hindernis.
                if (platz.art != ART_AUSFALL) {
                    hindernisse.gezeigt(kanal, herabgestuft)
                    hindernisse.probe(probeJetzt())
                    r.erfolg = hindernisse.leer
                }
                Meldeausgang.Gezeigt
            }
            .getOrElse {
                val grund = "Posten gescheitert: ${it.javaClass.simpleName}"
                Log.w(TAG, grund)
                scheitern(Hindernis(Hindernisart.POSTEN, kanal), grund, r)
                Meldeausgang.NichtGezeigt(grund)
            }
    }

    /**
     * Ein Hindernis vor dem Posten – Recht bzw. Benachrichtigungen aus, Kanal stumm (echt oder vorgetäuscht, I-3c) –
     * als ehrlicher Ausgang samt Ausfall; `null` = keines. M2: ein stummgeschalteter Kanal (IMPORTANCE_NONE) verwirft
     * notify() lautlos – das zählt als Ausfall, sonst schweigt ein blockierter „gefahr“-Kanal sämtliche Alarme, ohne
     * den Melder zu melden.
     */
    private fun hindernis(kanal: Meldekanal, wichtigkeit: Int?, r: Rueckmeldung): Meldeausgang? {
        val (h, grund) = when {
            !bereit() -> Hindernis(Hindernisart.APP_AUS) to NICHT_ERLAUBT
            wichtigkeit == NotificationManager.IMPORTANCE_NONE || stummGezwungen(kanal) ->
                Hindernis(Hindernisart.KANAL, kanal) to "${kanal.inText} stummgeschaltet"
            else -> return null
        }
        Log.w(TAG, "$grund – $kanal nicht gepostet")
        // K-2: ein stummer Kanal „Bericht“ ist eine Entscheidung des Nutzers, kein Ausfall (wie W-05 im 6-h-Lauf).
        if (h.kanal != Meldekanal.BERICHT) scheitern(h, grund, r)
        return Meldeausgang.NichtGezeigt(grund)
    }

    /** I-3: Platz schaffen; `null` = gelungen, sonst der ehrliche Ausgang „Grenze“ (echt oder vorgetäuscht, I-3c). */
    private fun grenze(k: Context, kanal: Meldekanal, gewaehlt: Pair<Int, List<Int>>, r: Rueckmeldung): Meldeausgang? {
        val (nummer, ersetzt) = gewaehlt
        if (zwang()?.hat(Meldehindernis.GRENZE) != true && platzSchaffen(k, kanal, nummer, ersetzt)) return null
        Log.w(TAG, "Grenze der Mitteilungen erreicht – $kanal nicht gepostet")
        scheitern(Hindernis(Hindernisart.GRENZE), GRENZE, r)
        return Meldeausgang.NichtGezeigt(GRENZE)
    }

    private fun eintrag(nummer: Int, kanal: Meldekanal, p: Platz, f: Long) =
        Mitteilungsbuch.Eintrag(nummer, kanal.id, f, p.art, p.schluessel, p.sache, uhrMs())

    /**
     * J-1/U-2: die Nummer eines Postens und die Nummern, die er ersetzt. Gleicher Platz ⇒ dieselbe Nummer (ersetzt),
     * sonst die abgeleitete; ein Vorfall (Gefahr) nimmt eine neue und ersetzt die älteren seines Platzes. Belegt von
     * einem anderen Platz oder ein Geist (zurückgestellt, Android verschluckte den Posten) ⇒ weiterzählen.
     */
    private fun waehlen(p: Platz, f: Long): Pair<Int, List<Int>> {
        val alt = buch.mitSchluessel(p.schluessel).map { it.nummer }
        if (!p.vorfall && alt.isNotEmpty()) return alt.first() to alt.drop(1)
        var n = nummerFuer(if (p.vorfall) "${p.schluessel}|$f" else p.schluessel)
        var proben = 0
        while (!buch.frei(n, p.schluessel) && proben++ < ID_RAUM) n = naechste(n)
        return n to alt.filter { it != n }
    }

    /** I-3: Extras jeder Mitteilung – Art, Platz, ggf. Sache, Folge (älteste zuerst). */
    private fun extras(p: Platz, f: Long): Bundle = Bundle().apply {
        putString(EXTRA_ART, p.art)
        putString(EXTRA_PLATZ, p.schluessel)
        p.sache?.let { putString(EXTRA_SACHE, it) }
        putLong(EXTRA_FOLGE, f)
    }

    private fun naechsteFolge(): Long =
        folge.updateAndGet { maxOf(it + 1, System.currentTimeMillis() * FOLGE_JE_MS) }

    /**
     * I-3: vor dem Posten der Nummer [nummer] Platz schaffen ([Mitteilungsgrenze]); die weichenden zählen in die
     * Sammelmitteilung ihres Kanals, die [ersetzt]en (ältere Gefahr derselben Sache) fallen weg. `false` = es bliebe
     * über der Grenze von Android (nicht posten, nichts entfernt). J-1 (1.1.2): Stand und Zahlen aus dem Buch.
     */
    private fun platzSchaffen(k: Context, kanal: Meldekanal, nummer: Int, ersetzt: List<Int>): Boolean {
        val aktiv = buch.fuerGrenze(ohne = ersetzt.toSet())
        val plan = Mitteilungsgrenze.planen(aktiv, nummer, kanal.id)
        if (!plan.zeigen) return false
        ersetzt.forEach { n ->
            runCatching { ablage.entfernen(null, n) }
            buch.entfernen(n)
        }
        if (plan.weichen.isNotEmpty()) {
            plan.weichen.forEach { m -> runCatching { ablage.entfernen(m.tag, m.nummer) } }
            buch.falten(plan.weichen.map { it.nummer }).forEach { (id, n) ->
                Meldekanal.entries.firstOrNull { it.id == id }?.let { k2 -> sammeln(k, k2, n) }
            }
            Log.i(TAG, "Grenze der Mitteilungen: ${plan.weichen.size} ältere zusammengefasst (aktiv ${aktiv.size})")
        }
        return true
    }

    /**
     * I-3: die Sammelmitteilung eines Kanals setzen bzw. ersetzen – leise (der neue Post meldet sich selbst). J-1: die
     * Zahl kommt aus dem Buch; ohne [nachzug] plant der Melder den Nachzug ([NACHZUG_MS]).
     */
    private fun sammeln(k: Context, kanal: Meldekanal, anzahl: Int, nachzug: Boolean = false) {
        val platz = Platz(SAMMEL + kanal.id, ART_SAMMEL)
        val f = naechsteFolge()
        val (nummer, _) = waehlen(platz, f)
        val text = k.getString(R.string.melder_sammel_text, anzahl)
        val n = NotificationCompat.Builder(app, kanal.id)
            .setSmallIcon(R.drawable.vigil_meldung)
            .setContentTitle(k.getString(R.string.melder_sammel_titel))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(oeffentlich(k, kanal))
            .setGroup(GRUPPE + kanal.id)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(prioritaet(kanal))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(oeffnen(Meldeziel.MELDUNGEN, nummer))
            .setAutoCancel(true)
            .addExtras(extras(platz, f).apply { putInt(EXTRA_ANZAHL, anzahl) })
            .build()
        runCatching { ablage.zeigen(nummer, n) }
            .onSuccess { buch.gepostet(eintrag(nummer, kanal, platz, f)) }
            .onFailure { Log.w(TAG, "Sammelmitteilung: ${it.javaClass.simpleName}") }
        if (!nachzug) nachzugPlanen()
    }

    /**
     * J-1: Android verwirft Aktualisierungen einer gezeigten Mitteilung, solange die App mehr als 5 je Sekunde postet
     * – bei einem Stoß bliebe die Sammelmitteilung auf einem frühen Stand. Der Nachzug postet sie nach der Ruhe von
     * [NACHZUG_MS] noch einmal mit der Zahl des Buchs (nur der zuletzt geplante; weggewischte nicht).
     */
    private fun nachzugPlanen() {
        val stand = ++nachzugStand
        runCatching { nachziehen(NACHZUG_MS) { nachzug(stand) } }
            .onFailure { Log.w(TAG, "Nachzug nicht geplant: ${it.javaClass.simpleName}") }
    }

    private fun nachzug(stand: Long) = synchronized(this) {
        if (stand != nachzugStand || !bereit()) return@synchronized
        buch.abgleichen(ablage.aktive(), uhrMs())
        val k = Sprachkontext.fuer(app)
        buch.zusammengefasst.forEach { (id, n) ->
            val kanal = Meldekanal.entries.firstOrNull { it.id == id } ?: return@forEach
            if (buch.mitSchluessel(SAMMEL + id).isNotEmpty()) {
                sammeln(k, kanal, n, nachzug = true)
                Log.i(TAG, "Sammelmitteilung nachgezogen: $id=$n")
            }
        }
    }

    private fun oeffentlich(k: Context, kanal: Meldekanal): Notification = NotificationCompat.Builder(app, kanal.id)
        .setSmallIcon(R.drawable.vigil_meldung)
        .setContentTitle(k.getString(oeffentlichTitel(kanal)))
        .setContentText(k.getString(R.string.melder_oeffentlich_text))
        .build()

    /** Startet die App (Haupt-Activity) mit dem Ziel als Extra. */
    private fun oeffnen(ziel: String, nummer: Int): PendingIntent {
        val intent = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: Intent(Intent.ACTION_MAIN).setPackage(app.packageName)
        intent.putExtra(Meldeziel.EXTRA, ziel).addFlags(OEFFNEN)
        return PendingIntent.getActivity(app, nummer, intent, PENDING)
    }

    private fun prioritaet(k: Meldekanal): Int =
        if (k == Meldekanal.GEFAHR) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT

    /** Titel der öffentlichen Fassung; Beobachtung (2) Nachtest 3: Berichte nicht mehr als „Warnung“. */
    private fun oeffentlichTitel(k: Meldekanal): Int = when (k) {
        Meldekanal.GEFAHR -> R.string.melder_oeffentlich_gefahr
        Meldekanal.WARNUNGEN -> R.string.melder_oeffentlich_warnung
        Meldekanal.BERICHT -> R.string.melder_oeffentlich_bericht
    }

    internal companion object {
        const val TAG = "VigilMelder"

        /** Wie viele Sachen der Prozess gleichzeitig merkt (Android zeigt ohnehin höchstens 50 je App). */
        const val MAX_NUMMERN = 512

        /** Nummernraum [ID_MIN, ID_MIN + ID_RAUM): deutlich größer als [MAX_NUMMERN], damit Kollisionen selten sind. */
        const val ID_MIN = 1_000
        const val ID_RAUM = 1 shl 16
        const val GRUPPE = "vigil_"

        /** I-3: Extras jeder Mitteilung (Art, Platz, Sache, Folge; Sammelmitteilung: Anzahl). */
        const val EXTRA_ART = "de.ble1st.vigil.extra.MITTEILUNG_ART"
        const val EXTRA_PLATZ = "de.ble1st.vigil.extra.MITTEILUNG_PLATZ"
        const val EXTRA_SACHE = "de.ble1st.vigil.extra.MITTEILUNG_SACHE"
        const val EXTRA_FOLGE = "de.ble1st.vigil.extra.MITTEILUNG_FOLGE"
        const val EXTRA_ANZAHL = "de.ble1st.vigil.extra.MITTEILUNG_ANZAHL"
        const val ART_MELDUNG = "meldung"
        const val ART_AUSFALL = "ausfall"
        const val ART_MITTEILUNG = "mitteilung"
        const val ART_BERICHT = "bericht"
        const val ART_SAMMEL = "sammel"
        const val SAMMEL = "sammel:"
        const val FOLGE_JE_MS = 1_000L

        /** J-1: so lange nach der letzten Änderung einer Sammelmitteilung postet der Melder sie noch einmal. */
        const val NACHZUG_MS = 2_000L

        /** I-3: Grund, wenn Android die Mitteilung nicht zeigen könnte (Protokoll der Reaktion, Melder-Ausfall). */
        const val GRENZE = "Grenze der Mitteilungen erreicht"

        /** Grund, wenn Vigil nicht posten darf (Recht fehlt oder Benachrichtigungen der App aus). */
        const val NICHT_ERLAUBT = "Benachrichtigungen nicht erlaubt"

        /** K-2: Nummer der Grenz-Probe – außerhalb des Nummernraums, nie gepostet. */
        const val PROBE_NUMMER = ID_MIN - 1
        const val OEFFNEN =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        const val PENDING = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        fun naechste(n: Int): Int = if (n + 1 >= ID_MIN + ID_RAUM) ID_MIN else n + 1

        /** Eine eigene Mitteilung (Nummer, Tag, Inhalt, Postzeit) so, wie das [Mitteilungsbuch] sie braucht. */
        fun systemmitteilung(nummer: Int, tag: String?, n: Notification?, postZeitMs: Long): Systemmitteilung {
            val x = n?.extras
            return Systemmitteilung(
                nummer = nummer,
                tag = tag,
                kanal = n?.channelId,
                folge = x?.getLong(EXTRA_FOLGE, 0L)?.takeIf { it > 0L } ?: (postZeitMs * FOLGE_JE_MS),
                art = x?.getString(EXTRA_ART),
                schluessel = x?.getString(EXTRA_PLATZ),
                sache = x?.getString(EXTRA_SACHE),
                anzahl = x?.getInt(EXTRA_ANZAHL, 0) ?: 0,
            )
        }
    }
}

/** J-1: Android – `NotificationManager` der App. */
private class Androidablage(private val app: Context) : Mitteilungsablage {
    override fun aktive(): List<Systemmitteilung>? = runCatching {
        app.getSystemService(NotificationManager::class.java)?.activeNotifications?.map { sbn ->
            Melder.systemmitteilung(sbn.id, sbn.tag, sbn.notification, sbn.postTime)
        }
    }.getOrNull()

    @SuppressLint("MissingPermission") // nur nach Melder.bereit()
    override fun zeigen(nummer: Int, n: Notification) = NotificationManagerCompat.from(app).notify(nummer, n)

    override fun entfernen(tag: String?, nummer: Int) = NotificationManagerCompat.from(app).cancel(tag, nummer)
}
