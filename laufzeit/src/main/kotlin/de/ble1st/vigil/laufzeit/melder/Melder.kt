package de.ble1st.vigil.laufzeit.melder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.service.notification.StatusBarNotification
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
 * zeigen kann (Recht, Kanal stumm, Grenze, Posten gescheitert). Jede Mitteilung trägt in den Extras ihre Art, bei einer
 * Meldung die Sache ([entfernen]: „Gelesen“ auf der Seite „Meldungen“ räumt die zugehörigen Mitteilungen weg, B-6).
 *
 * @param sprache übersetzt die deutschen Kern-Texte (`:app`: die Anzeige-Übersetzung von `:ui`); Standard unverändert.
 * @param fehler meldet ein gescheitertes Posten (keine Berechtigung, Kanal aus) an die Wächter-Gesundheit;
 *   [erfolg] hebt einen solchen Ausfall wieder auf.
 */
class Melder(
    context: Context,
    private val sprache: Benachrichtigungssprache = Benachrichtigungssprache.KERN,
    private val fehler: (String) -> Unit = {},
    private val erfolg: () -> Unit = {},
) : Meldungsport {
    private val app: Context = context.applicationContext
    private val gepostet = ConcurrentHashMap<Meldekanal, AtomicInteger>()

    /** I-3: Reihenfolge des Postens (monoton, über Prozesse grob nach der Wanduhr) – die älteste weicht zuerst. */
    private val folge = AtomicLong()

    /**
     * N7: Nummer je Sache (gleiche Sache ⇒ gleiche Nummer ⇒ ersetzt die ältere). Befund 8: die Nummer ist aus
     * dem Schlüssel **abgeleitet** (stabil über Prozessneustarts – sonst erschiene dieselbe Sache nach einem
     * Neustart doppelt, und ein Zähler ab 1 träfe fremde Meldungen) und die Tabelle der in diesem Prozess
     * vergebenen Nummern ist **begrenzt** (LRU, [MAX_NUMMERN]); Kollisionen zweier Sachen im Prozess löst lineares
     * Weiterzählen auf.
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
        while (n in belegt) n = if (n + 1 >= ID_MIN + ID_RAUM) ID_MIN else n + 1
        nummern[sache] = n
        return n
    }

    override fun melden(ereignis: Ereignis, stufe: Meldestufe): Meldeausgang {
        // #43: stumme Arten (Notfall-PIN) posten nie – auch wenn die Reaktionstabelle sie meldet.
        val kanal = Meldekanal.fuerEreignis(ereignis.art, stufe) ?: return Meldeausgang.OhneMitteilung
        val k = Sprachkontext.fuer(app)
        val t = runCatching { sprache.meldung(k, ereignis) }.getOrElse { Meldetexte.fuer(ereignis) }
        // Nummer je Sache und Stufe: eine Warnung ersetzt keine Gefahr-Meldung derselben Sache (M4-Dl.-1-Befund 1).
        val nummer = nummerFuer(ereignis.schluessel + "|" + stufe)
        val art = Art(ART_MELDUNG, ereignis.schluessel)
        return posten(k, kanal, nummer, t.titel, lang(k, t), Meldeziel.MELDUNGEN, t.text, art = art)
    }

    override fun ausfall(befund: Waechterbefund) {
        val ziel = Waechter.entries.firstOrNull { it.titel == befund.quelle }?.let { Meldeziel.waechter(it.name) }
            ?: Meldeziel.MELDUNGEN
        val k = Sprachkontext.fuer(app)
        val titel = k.getString(R.string.melder_ausfall, text(k, befund.quelle))
        val nummer = nummerFuer("ausfall:" + befund.quelle)
        posten(k, Meldekanal.AUSFALL, nummer, titel, text(k, befund.text), ziel, art = Art(ART_AUSFALL))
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
        val nummer = nummerFuer("mitteilung:" + m.schluessel)
        posten(k, kanal, nummer, text(k, m.titel), lang, m.ziel, kurz, aktion, Art(ART_MITTEILUNG))
    }

    /**
     * Bericht im Kanal `bericht` (niedrige Wichtigkeit, M6: Export-Erinnerung #55, später Wochenbericht) – privat wie
     * jede Meldung; Antippen öffnet [ziel]. Entprellt ist vorher (`Exporterinnerung`).
     */
    fun berichten(titel: String, text: String, ziel: String) {
        val k = Sprachkontext.fuer(app)
        val nummer = nummerFuer("bericht:" + titel)
        posten(k, Meldekanal.BERICHT, nummer, text(k, titel), text(k, text), ziel, art = Art(ART_BERICHT))
    }

    /**
     * **B-6/I-3 (Feature-Test 1, 1.1.1): Mitteilungen gelesener Meldungen entfernen** (Seite „Meldungen“: Detail
     * geöffnet bzw. „Alle gelesen“). [sachen] = die Sachen (`Ereignis.schluessel`) der gelesenen Meldungen; `null` =
     * alle Meldungs-Mitteilungen samt Sammelmitteilungen. Ausfälle, Reaktions-Mitteilungen und Berichte bleiben (sie
     * stehen nicht auf der Seite). Von jedem Faden; Ergebnis = Zahl der entfernten.
     */
    fun entfernen(sachen: Set<String>?): Int {
        val nm = NotificationManagerCompat.from(app)
        val weg = aktive().filter { sbn ->
            val x = sbn.notification?.extras ?: return@filter false
            val art = x.getString(EXTRA_ART)
            when {
                sachen == null -> art == ART_MELDUNG || art == ART_SAMMEL
                else -> art == ART_MELDUNG && x.getString(EXTRA_SACHE) in sachen
            }
        }
        weg.forEach { sbn -> runCatching { nm.cancel(sbn.tag, sbn.id) } }
        if (weg.isNotEmpty()) Log.i(TAG, "Mitteilungen entfernt (gelesen): ${weg.size}")
        return weg.size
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
     * Befund 1), statt bis zur nächsten echten Meldung zu warten.
     */
    fun bereit(): Boolean {
        val recht = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS)
        val an = NotificationManagerCompat.from(app).areNotificationsEnabled()
        return recht == PackageManager.PERMISSION_GRANTED && an
    }

    /**
     * W-05: Zustand der Kanäle `gefahr` und `warnungen`: `null` = in Ordnung, sonst ein kurzer Grund (Kanal fehlt,
     * stummgeschaltet oder unter der von Vigil gesetzten Wichtigkeit herabgestuft). Wird im 6-h-Lauf geprüft und
     * als Ausfall des Melders wiederholt gemeldet, nicht erst beim nächsten Posten.
     */
    fun kanalproblem(): String? {
        val nm = NotificationManagerCompat.from(app)
        val probleme = listOf(Meldekanal.GEFAHR, Meldekanal.WARNUNGEN).mapNotNull { k ->
            val ist = runCatching { nm.getNotificationChannel(k.id)?.importance }.getOrNull()
            when {
                ist == null -> "Kanal ${k.id} fehlt"
                ist == NotificationManager.IMPORTANCE_NONE -> "Kanal ${k.id} stummgeschaltet"
                ist < Kanaele.wichtigkeit(k) -> "Kanal ${k.id} herabgestuft"
                else -> null
            }
        }
        return probleme.joinToString().ifEmpty { null }
    }

    /** Gepostete Meldungen je Kanal seit Prozessstart (Debug). */
    fun zaehler(): Map<Meldekanal, Int> = gepostet.mapValues { it.value.get() }

    /** Debug (`melder_lesen`): aktive eigene Mitteilungen je Art bzw. Kanal und die Zahl in den Sammelmitteilungen. */
    fun aktivStand(): String {
        val a = aktive()
        val jeArt = a.groupingBy { it.notification?.extras?.getString(EXTRA_ART) ?: "?" }.eachCount().toSortedMap()
        val jeKanal = a.groupingBy { it.notification?.channelId ?: "?" }.eachCount().toSortedMap()
        val sammel = a.filter { it.notification?.extras?.getString(EXTRA_ART) == ART_SAMMEL }
            .associate { it.notification.channelId to it.notification.extras.getInt(EXTRA_ANZAHL) }
        return "aktiv=${a.size} (Grenze ${Mitteilungsgrenze.HOECHSTENS}/${Mitteilungsgrenze.ANDROID}), " +
            "je Art=$jeArt, je Kanal=$jeKanal, zusammengefasst=$sammel"
    }

    /** Die eigenen aktiven Mitteilungen; leer = nicht lesbar. */
    private fun aktive(): List<StatusBarNotification> = runCatching {
        app.getSystemService(NotificationManager::class.java)?.activeNotifications.orEmpty().toList()
    }.getOrDefault(emptyList())

    /** I-3: Art der Mitteilung (Extras) und bei einer Meldung ihre Sache (`Ereignis.schluessel`). */
    private data class Art(val art: String, val sache: String? = null)

    // Recht in [bereit] geprüft (M7-Gesamttest Befund 1: gemeinsame Probe); eine SecurityException fängt runCatching.
    @SuppressLint("MissingPermission")
    @Suppress("LongParameterList", "ReturnCount") // Kurztext, Knopf, Art; je Hindernis ein ehrlicher Ausgang
    private fun posten(
        k: Context,
        kanal: Meldekanal,
        nummer: Int,
        titel: String,
        text: String,
        ziel: String,
        kurz: String = text,
        aktion: String? = null,
        art: Art,
    ): Meldeausgang {
        val nm = NotificationManagerCompat.from(app)
        if (!bereit()) {
            Log.w(TAG, "Benachrichtigungen nicht erlaubt – $kanal nicht gepostet")
            fehler("Benachrichtigungen nicht erlaubt")
            return Meldeausgang.NichtGezeigt("Benachrichtigungen nicht erlaubt")
        }
        // M2: ein stummgeschalteter Kanal (IMPORTANCE_NONE) verwirft notify() lautlos – das zählt als Ausfall,
        // sonst schweigt ein blockierter „gefahr“-Kanal sämtliche Alarme, ohne den Melder zu melden.
        val wichtigkeit = runCatching { nm.getNotificationChannel(kanal.id)?.importance }.getOrNull()
        if (wichtigkeit == NotificationManager.IMPORTANCE_NONE) {
            Log.w(TAG, "Kanal ${kanal.id} stummgeschaltet – $kanal nicht gepostet")
            fehler("Kanal ${kanal.id} stummgeschaltet")
            return Meldeausgang.NichtGezeigt("Kanal ${kanal.id} stummgeschaltet")
        }
        // I-3: unter der Grenze von Android bleiben (ältere weichen in die Sammelmitteilung ihres Kanals).
        if (!platzSchaffen(k, nm, kanal, nummer)) {
            Log.w(TAG, "Grenze der Mitteilungen erreicht – $kanal nicht gepostet")
            // Als Literal (= [GRENZE]): so prüft `KernuebersetzungTest` den Ausfall-Text wie die übrigen Gründe.
            fehler("Grenze der Mitteilungen erreicht")
            return Meldeausgang.NichtGezeigt(GRENZE)
        }
        // W-05: auch eine Herabstufung (Kanal auf LOW/MIN: kein Ton, kein Aufpoppen) ist ein Ausfall – gepostet
        // wird trotzdem, die Gesundheit sagt es (und der 6-h-Lauf wiederholt es, [kanalproblem]).
        val herabgestuft = wichtigkeit != null && wichtigkeit < Kanaele.wichtigkeit(kanal) &&
            kanal != Meldekanal.BERICHT
        if (herabgestuft) fehler("Kanal ${kanal.id} herabgestuft")
        val oeffentlich = NotificationCompat.Builder(app, kanal.id)
            .setSmallIcon(R.drawable.vigil_meldung)
            .setContentTitle(k.getString(oeffentlichTitel(kanal)))
            .setContentText(k.getString(R.string.melder_oeffentlich_text))
            .build()
        val n = NotificationCompat.Builder(app, kanal.id)
            .setSmallIcon(R.drawable.vigil_meldung)
            .setContentTitle(titel)
            .setContentText(kurz)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(oeffentlich)
            .setGroup(GRUPPE + kanal.id)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(prioritaet(kanal))
            .setContentIntent(oeffnen(ziel, nummer))
            .setAutoCancel(true)
            .addExtras(extras(art.art, art.sache))
            .apply { aktion?.let { addAction(0, it, oeffnen(ziel, nummer)) } }
            .build()
        return runCatching { nm.notify(nummer, n) }
            .map {
                gepostet.getOrPut(kanal) { AtomicInteger() }.incrementAndGet()
                // W-05: ein Post in einen herabgestuften Kanal hebt den Ausfall nicht auf.
                if (!herabgestuft) erfolg()
                Meldeausgang.Gezeigt
            }
            .getOrElse {
                Log.w(TAG, "Posten gescheitert: ${it.javaClass.simpleName}")
                fehler("Posten gescheitert: ${it.javaClass.simpleName}")
                Meldeausgang.NichtGezeigt("Posten gescheitert: ${it.javaClass.simpleName}")
            }
    }

    /** I-3: Extras jeder Mitteilung – Art, ggf. Sache, Folge (älteste zuerst). */
    private fun extras(art: String, sache: String?): Bundle = Bundle().apply {
        putString(EXTRA_ART, art)
        sache?.let { putString(EXTRA_SACHE, it) }
        putLong(EXTRA_FOLGE, naechsteFolge())
    }

    private fun naechsteFolge(): Long =
        folge.updateAndGet { maxOf(it + 1, System.currentTimeMillis() * FOLGE_JE_MS) }

    /**
     * I-3: vor dem Posten der Nummer [nummer] Platz schaffen ([Mitteilungsgrenze]); die weichenden zählen in die
     * Sammelmitteilung ihres Kanals. `false` = es bliebe über der Grenze von Android (nicht posten). Nicht lesbar ⇒
     * wie bisher posten.
     */
    @SuppressLint("MissingPermission") // nur nach bereit() (posten)
    private fun platzSchaffen(k: Context, nm: NotificationManagerCompat, kanal: Meldekanal, nummer: Int): Boolean {
        val roh = runCatching { app.getSystemService(NotificationManager::class.java)?.activeNotifications }
            .getOrNull() ?: return true
        val aktiv = roh.map { sbn ->
            val x = sbn.notification?.extras
            Aktivmitteilung(
                nummer = sbn.id,
                tag = sbn.tag,
                kanal = sbn.notification?.channelId,
                folge = x?.getLong(EXTRA_FOLGE, 0L)?.takeIf { it > 0L } ?: (sbn.postTime * FOLGE_JE_MS),
                sammel = x?.getString(EXTRA_ART) == ART_SAMMEL,
            )
        }
        val plan = Mitteilungsgrenze.planen(aktiv, nummer, kanal.id)
        if (plan.weichen.isNotEmpty()) {
            plan.weichen.forEach { m -> runCatching { nm.cancel(m.tag, m.nummer) } }
            val schon = roh.filter { it.notification?.extras?.getString(EXTRA_ART) == ART_SAMMEL }
                .associate { it.notification.channelId to it.notification.extras.getInt(EXTRA_ANZAHL, 0) }
            plan.weichen.groupingBy { it.kanal }.eachCount().forEach { (id, n) ->
                Meldekanal.entries.firstOrNull { it.id == id }?.let { k2 -> sammeln(k, nm, k2, (schon[id] ?: 0) + n) }
            }
            Log.i(TAG, "Grenze der Mitteilungen: ${plan.weichen.size} ältere zusammengefasst (aktiv ${aktiv.size})")
        }
        return plan.zeigen
    }

    /** I-3: die Sammelmitteilung eines Kanals setzen bzw. ersetzen – leise (der neue Post meldet sich selbst). */
    @SuppressLint("MissingPermission") // nur nach bereit() (posten)
    private fun sammeln(k: Context, nm: NotificationManagerCompat, kanal: Meldekanal, anzahl: Int) {
        val nummer = nummerFuer(SAMMEL + kanal.id)
        val titel = k.getString(R.string.melder_sammel_titel)
        val text = k.getString(R.string.melder_sammel_text, anzahl)
        val oeffentlich = NotificationCompat.Builder(app, kanal.id)
            .setSmallIcon(R.drawable.vigil_meldung)
            .setContentTitle(k.getString(oeffentlichTitel(kanal)))
            .setContentText(k.getString(R.string.melder_oeffentlich_text))
            .build()
        val n = NotificationCompat.Builder(app, kanal.id)
            .setSmallIcon(R.drawable.vigil_meldung)
            .setContentTitle(titel)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(oeffentlich)
            .setGroup(GRUPPE + kanal.id)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(prioritaet(kanal))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(oeffnen(Meldeziel.MELDUNGEN, nummer))
            .setAutoCancel(true)
            .addExtras(extras(ART_SAMMEL, null).apply { putInt(EXTRA_ANZAHL, anzahl) })
            .build()
        runCatching { nm.notify(nummer, n) }.onFailure { Log.w(TAG, "Sammelmitteilung: ${it.javaClass.simpleName}") }
    }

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

        /** I-3: Extras jeder Mitteilung (Art, Sache, Folge; Sammelmitteilung: Anzahl). */
        const val EXTRA_ART = "de.ble1st.vigil.extra.MITTEILUNG_ART"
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

        /** I-3: Grund, wenn Android die Mitteilung nicht zeigen könnte (Protokoll der Reaktion, Melder-Ausfall). */
        const val GRENZE = "Grenze der Mitteilungen erreicht"
        const val OEFFNEN =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        const val PENDING = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
