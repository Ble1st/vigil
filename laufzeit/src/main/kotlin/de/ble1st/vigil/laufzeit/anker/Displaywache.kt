package de.ble1st.vigil.laufzeit.anker

import android.app.KeyguardManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaRouter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.WindowManager
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.kern.waechter.Displayeinordnung
import de.ble1st.vigil.kern.waechter.Displayroh
import de.ble1st.vigil.kern.waechter.Displaysicht
import de.ble1st.vigil.kern.waechter.Uebertragungslage
import java.util.concurrent.atomic.AtomicLong
import java.util.function.Consumer

/**
 * **F-Bildschirmübertragung (1.1.0): die Ziele des Bildschirminhalts.** Nur Rückrufe, kein Abfragen, kein Takt:
 * * **Displays:** `DisplayManager.registerDisplayListener` – `onDisplayAdded`/`onDisplayRemoved`/`onDisplayChanged`;
 *   der Ist bei der Anmeldung (`getDisplays()`) ist **Grundlinie** (Beginn = Anmeldung, `bekannt = false`). Gelesen
 *   werden nur öffentliche Merkmale: Name, Flags (`FLAG_PRESENTATION`, `FLAG_SECURE`, `FLAG_PRIVATE`), Zustand, Größe
 *   des aktuellen und des größten Modus, `DeviceProductInfo` (EDID: PnP-Kennung, Produkt, Jahr). `Display.getType()`
 *   ist versteckt – keine Reflection. Eingebaute Displays ([Displayeinordnung.eingebaut]) zählen nie; ihre
 *   Änderungen (Helligkeit, Bildschirm an/aus, Bildwiederholrate) lösen nichts aus. Private Displays anderer Apps gibt
 *   Android nicht heraus (`getDisplay` = `null`, nur ins Log) – darunter die meisten Bildschirmaufnahmen.
 * * **Einordnung:** `MediaRouter.getSelectedRoute(ROUTE_TYPE_LIVE_VIDEO)` (ohne Recht, ohne Suche) nennt bei Miracast
 *   das Display der Übertragung; `Settings.Global` `overlay_display_devices` (falls lesbar) die simulierten Displays.
 *   Beides nur zur Einordnung beim Lesen – als eigenes Signal taugt der MediaRouter nicht (Apps sehen nur die aktive
 *   Wi-Fi-Display-Route, deren Display ohnehin erscheint; Google-Cast-Routen und fremde MediaRouter2-Sitzungen
 *   verlangt Android nur Systemrechte).
 * * **Bildschirmaufnahme:** `WindowManager.addScreenRecordingCallback` (API 35, Recht `DETECT_SCREEN_RECORDING`,
 *   normal): sichtbar = ein Fenster von Vigil ist in einer laufenden Aufnahme (MediaProjection) zu sehen.
 * * **Sperre:** als [Signalleser] am Verteiler (vor den Wächtern angemeldet): Bildschirm aus beginnt die Sperrphase,
 *   Entsperren beendet sie; im Rückruf liest die Wache `isDeviceLocked`/`isInteractive` (Lage beim Erscheinen).
 *
 * Jede wesentliche Änderung reiht – **2 s entprellt** ([ENTPRELLUNG_MS]) – das Signal [Signal.UEBERTRAGUNG] ein;
 * entfernte Ziele merkt die Wache mit Dauer ([HOECHSTENS_ENTFERNT]), damit ein Ziel unter 2 s eine Zeile ergibt und
 * die Dauer genau ist. Gespeichert wird hier nur im Speicher, nie ein Bildinhalt.
 *
 * **Lebensdauer:** Teil der Dienste des Prozesses; angemeldet beim ersten Wächterlauf ([stand] → [sicherstellen]).
 * [abmelden] meldet beide Rückrufe ab und vergisst den Stand (je Art höchstens ein Rückruf, kein Leck).
 */
class Displaywache(
    context: Context,
    private val signal: (Systemereignis) -> Unit,
    private val planen: (ms: Long, aufgabe: () -> Unit) -> Unit = { ms, a ->
        Handler(Looper.getMainLooper()).postDelayed(a, ms)
    },
) : Signalleser {
    private val app: Context = context.applicationContext
    private var displayRueckruf: DisplayManager.DisplayListener? = null
    private var aufnahmeRueckruf: Consumer<Int>? = null
    private var router: MediaRouter? = null
    private val generation = AtomicLong()
    private val vorgemerkt = AtomicLong(Long.MAX_VALUE)

    /** Sichtbare, nicht eingebaute Displays (ID → Ziel) und die eingebauten (nur gezählt). */
    private val ziele = LinkedHashMap<Int, Displaysicht>()
    private val eingebaut = HashSet<Int>()
    private val entfernt = ArrayDeque<Displaysicht>()
    private var aufnahme: Displaysicht? = null

    /** Display-IDs ohne Zugriff (privat, anderer Besitzer) seit der Anmeldung – nur Debug und Log. */
    private var verborgen = 0
    private var aufnahmeAngemeldet = false

    private var phaseSeit: Long? = null
    private var phaseBekannt = true

    /** Display-Rückruf angemeldet? (Die Aufnahme ist ein Zusatz – ohne sie fällt der Wächter nicht aus.) */
    val angemeldet: Boolean @Synchronized get() = displayRueckruf != null

    /**
     * Anmelden, was noch nicht angemeldet ist (idempotent); auf dem Strang. `false` = Display-Rückruf nicht angemeldet
     * (der Wächter meldet dann einen Ausfall). Wirft nicht.
     */
    @Synchronized
    fun sicherstellen(): Boolean {
        val jetzt = SystemClock.elapsedRealtime()
        if (displayRueckruf == null) {
            sperreLesen(jetzt)
            displaysAnmelden(jetzt)
        }
        if (aufnahmeRueckruf == null) aufnahmeAnmelden(jetzt)
        return angemeldet
    }

    /** Beide Rückrufe abmelden und den Stand vergessen (Debug, Tests); ein neues [sicherstellen] beginnt neu. */
    @Synchronized
    fun abmelden() {
        displayRueckruf?.let { cb -> runCatching { dm()?.unregisterDisplayListener(cb) } }
        aufnahmeRueckruf?.let { cb -> runCatching { wm()?.removeScreenRecordingCallback(cb) } }
        displayRueckruf = null
        aufnahmeRueckruf = null
        aufnahmeAngemeldet = false
        ziele.clear()
        eingebaut.clear()
        entfernt.clear()
        aufnahme = null
        verborgen = 0
        generation.incrementAndGet()
    }

    /**
     * Der Stand für den Leser (auf dem Strang; meldet bei Bedarf erst an). [gesperrt] und [bildschirmAus] sind die
     * frisch gelesenen Werte (Sperrphase wie in der Sensorwache). `ziele = null` = nicht angemeldet (nicht lesbar).
     */
    @Synchronized
    fun stand(gesperrt: Boolean?, bildschirmAus: Boolean?): Uebertragungslage {
        sicherstellen()
        val jetzt = SystemClock.elapsedRealtime()
        if (bildschirmAus == false && gesperrt == false) phaseSeit = null
        if (gesperrt == true && phaseSeit == null) {
            phaseSeit = jetzt
            phaseBekannt = false
        }
        // Einordnung erst hier (Strang): die Route und die Entwickleroption können dem Display-Rückruf nachlaufen.
        val sim = simulation()
        val route = routeDisplay()
        ziele.replaceAll { _, z -> z.roh?.let { z.copy(art = Displayeinordnung.art(it, sim.orEmpty(), route)) } ?: z }
        return Uebertragungslage(
            ziele = if (angemeldet) ziele.values.toList() + listOfNotNull(aufnahme) else null,
            entfernt = entfernt.toList(),
            eingebaut = eingebaut.size,
            simulation = sim?.isNotEmpty(),
            gesperrt = gesperrt,
            bildschirmAus = bildschirmAus,
            phaseSeitLaufMs = phaseSeit,
            phaseBekannt = phaseBekannt,
        )
    }

    /**
     * Ein noch junges Ziel erneut bewerten: nach [ms] das Signal [Signal.UEBERTRAGUNG] (einmaliger Zeitgeber, kein
     * Takt; der früheste Termin gewinnt). Von jedem Faden.
     */
    fun vormerken(ms: Long) {
        val jetzt = SystemClock.elapsedRealtime()
        val ziel = jetzt + ms
        if (vorgemerkt.get() in jetzt..ziel) return
        vorgemerkt.set(ziel)
        runCatching {
            planen(ms) {
                vorgemerkt.compareAndSet(ziel, Long.MAX_VALUE)
                signal(Systemereignis(Signal.UEBERTRAGUNG, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
            }
        }
    }

    /** Bildschirm aus/an und Entsperren (der Verteiler ruft auf dem Strang, vor dem Wächterbereich). */
    @Synchronized
    override fun empfangen(e: Systemereignis) {
        when (e.signal) {
            Signal.BILDSCHIRM_AUS -> if (phaseSeit == null) {
                phaseSeit = e.laufMs
                phaseBekannt = true
            }
            // Kurz aus und wieder an, ohne dass gesperrt wurde (Sperrverzögerung): keine Sperrphase.
            Signal.BILDSCHIRM_AN -> if (geraetGesperrt() == false) phaseSeit = null
            Signal.ENTSPERRT -> phaseSeit = null
            else -> Unit
        }
    }

    /** Debug/Log: angemeldet, Ziele, eingebaute, entfernte, verborgene IDs, Aufnahme, Sperrphase. */
    @Synchronized
    override fun toString(): String = "Displaywache(angemeldet=$angemeldet, aufnahmeAngemeldet=$aufnahmeAngemeldet, " +
        "ziele=${ziele.values.map { "${it.roh?.id}:${it.name}:${it.art}:${it.schluessel}" }}, " +
        "eingebaut=${eingebaut.sorted()}, entfernt=${entfernt.size}, verborgen=$verborgen, " +
        "aufnahme=${aufnahme?.seitLaufMs}, phaseSeit=$phaseSeit/$phaseBekannt, simulation=${simulation()}, " +
        "route=${routeDisplay()})"

    private fun dm(): DisplayManager? = app.getSystemService(DisplayManager::class.java)

    private fun wm(): WindowManager? = app.getSystemService(WindowManager::class.java)

    private fun sperreLesen(jetzt: Long) {
        if (geraetGesperrt() == true && phaseSeit == null) {
            phaseSeit = jetzt
            phaseBekannt = false
        }
    }

    private fun geraetGesperrt(): Boolean? =
        runCatching { app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked }.getOrNull()

    private fun bildschirmAus(): Boolean? =
        runCatching { app.getSystemService(PowerManager::class.java)?.isInteractive }.getOrNull()?.not()

    private fun displaysAnmelden(jetzt: Long) {
        val dm = dm() ?: return
        val cb = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = hinzu(displayId)

            override fun onDisplayRemoved(displayId: Int) = weg(displayId)

            override fun onDisplayChanged(displayId: Int) = geaendert(displayId)
        }
        runCatching {
            // Rückrufe über den Hauptfaden-Handler: Android stellt sie dann außerhalb seiner eigenen Sperre zu (wie in
            // der Sensorwache – der Strang hält diese Wache, während er `getDisplays` liest).
            dm.registerDisplayListener(cb, Handler(Looper.getMainLooper()))
            displayRueckruf = cb
            // Der Ist bei der Anmeldung ist Grundlinie: Beginn unbekannt (ab jetzt), kein Übergang.
            val g = geraetGesperrt()
            val aus = bildschirmAus()
            dm.displays.forEach { d -> aufnehmen(d, Displaysicht(null, Displayart.VIRTUELL, jetzt, false, g, aus)) }
        }.onFailure {
            displayRueckruf = null
            Log.w(TAG, "Displays anmelden: ${it.javaClass.simpleName}")
        }
    }

    private fun aufnahmeAnmelden(jetzt: Long) {
        val wm = wm() ?: return
        val cb = Consumer<Int> { zustand -> aufnahmeWechsel(zustand) }
        runCatching {
            val ist = wm.addScreenRecordingCallback(app.mainExecutor, cb)
            aufnahmeRueckruf = cb
            aufnahmeAngemeldet = true
            if (ist == WindowManager.SCREEN_RECORDING_STATE_VISIBLE) {
                aufnahme = Displaysicht(null, Displayart.AUFNAHME, jetzt, false, geraetGesperrt(), bildschirmAus())
            }
        }.onFailure {
            // Ohne das Recht (`DETECT_SCREEN_RECORDING`) oder ohne die API: nur die Aufnahme fehlt, kein Ausfall.
            aufnahmeRueckruf = null
            Log.w(TAG, "Aufnahme-Rückruf anmelden: ${it.javaClass.simpleName}")
        }
    }

    /** Ein Display aufnehmen (Anmeldung oder Rückruf): eingebaut ⇒ nur zählen, sonst Ziel mit Lage. */
    private fun aufnehmen(d: Display, vorlage: Displaysicht) {
        val roh = roh(d) ?: return
        if (Displayeinordnung.eingebaut(roh)) {
            eingebaut += roh.id
            return
        }
        val art = Displayeinordnung.art(roh, simulation().orEmpty(), routeDisplay())
        ziele[roh.id] = vorlage.copy(roh = roh, art = art)
    }

    /** Rückruf (Hauptfaden): neues Display – sichtbar ⇒ Ziel mit Lage beim Erscheinen; privat ⇒ nur Log. */
    @Synchronized
    private fun hinzu(id: Int) {
        val d = runCatching { dm()?.getDisplay(id) }.getOrNull()
        if (d == null) {
            verborgen++
            Log.i(TAG, "Display $id hinzugefügt, nicht einsehbar (privates Display einer anderen App)")
            return
        }
        val jetzt = SystemClock.elapsedRealtime()
        aufnehmen(d, Displaysicht(null, Displayart.VIRTUELL, jetzt, true, geraetGesperrt(), bildschirmAus()))
        val z = ziele[id]
        Log.i(TAG, "Display $id hinzugefügt: ${z?.let(::beschreibung) ?: "eingebaut oder privat (zählt nie)"}")
        if (z != null) melden()
    }

    /** Rückruf (Hauptfaden): Display weg – als Entfernt mit Dauer merken (höchstens [HOECHSTENS_ENTFERNT]). */
    @Synchronized
    private fun weg(id: Int) {
        eingebaut -= id
        val z = ziele.remove(id) ?: return
        Log.i(TAG, "Display $id entfernt: ${beschreibung(z)}")
        entfernen(z.copy(endeLaufMs = SystemClock.elapsedRealtime()))
    }

    /** Rückruf (Hauptfaden): nur **wesentliche** Änderungen zählen – Name, Größe, Flags, Zustand (kein Flattern). */
    @Synchronized
    private fun geaendert(id: Int) {
        val alt = ziele[id]
        val neu = alt?.let { runCatching { dm()?.getDisplay(id) }.getOrNull()?.let(::roh) }
        if (alt == null || neu == null || neu == alt.roh) return
        ziele[id] = alt.copy(roh = neu, art = Displayeinordnung.art(neu, simulation().orEmpty(), routeDisplay()))
        Log.i(TAG, "Display $id geändert: ${ziele[id]?.let(::beschreibung)}")
        melden()
    }

    /** Rückruf (Hauptfaden): Vigils Fenster in einer Bildschirmaufnahme sichtbar bzw. nicht mehr. */
    @Synchronized
    private fun aufnahmeWechsel(zustand: Int) {
        val jetzt = SystemClock.elapsedRealtime()
        val sichtbar = zustand == WindowManager.SCREEN_RECORDING_STATE_VISIBLE
        val alt = aufnahme
        Log.i(TAG, "Bildschirmaufnahme: Vigil ${if (sichtbar) "sichtbar" else "nicht mehr sichtbar"}")
        when {
            sichtbar && alt == null -> {
                aufnahme = Displaysicht(null, Displayart.AUFNAHME, jetzt, true, geraetGesperrt(), bildschirmAus())
                melden()
            }
            !sichtbar && alt != null -> {
                aufnahme = null
                entfernen(alt.copy(endeLaufMs = jetzt))
            }
            else -> Unit
        }
    }

    private fun entfernen(z: Displaysicht) {
        entfernt.addLast(z)
        while (entfernt.size > HOECHSTENS_ENTFERNT) entfernt.removeFirst()
        melden()
    }

    /** Kurzbeschreibung fürs Log: Name, Größe, Flags, Art, Schlüssel, Lage beim Erscheinen – nie ein Inhalt. */
    private fun beschreibung(z: Displaysicht): String = z.roh?.let { r ->
        "„${z.name}“ ${r.breite}x${r.hoehe} praesentation=${r.praesentation} sicher=${r.sicher} " +
            "hersteller=${r.hersteller != null} an=${r.an} art=${z.art} schluessel=${z.schluessel} " +
            "gesperrt=${z.gesperrt} aus=${z.aus}"
    } ?: "Aufnahme"

    /** Öffentliche Merkmale eines Displays; `null` = privat (nie ein Ziel) oder nicht lesbar. */
    private fun roh(d: Display): Displayroh? = runCatching {
        val flags = d.flags
        val modus = d.mode
        val groesster = d.supportedModes.maxByOrNull { it.physicalWidth.toLong() * it.physicalHeight } ?: modus
        val info = d.deviceProductInfo
        val zustand = d.state
        Displayroh(
            id = d.displayId,
            name = d.name.orEmpty(),
            breite = modus.physicalWidth,
            hoehe = modus.physicalHeight,
            groessteBreite = groesster.physicalWidth,
            groessteHoehe = groesster.physicalHeight,
            praesentation = flags and Display.FLAG_PRESENTATION != 0,
            sicher = flags and Display.FLAG_SECURE != 0,
            privat = flags and Display.FLAG_PRIVATE != 0,
            an = when (zustand) {
                Display.STATE_ON, Display.STATE_ON_SUSPEND, Display.STATE_VR -> true
                Display.STATE_UNKNOWN -> null
                else -> false
            },
            hersteller = info?.let { "${it.manufacturerPnpId}:${it.productId}:${it.modelYear}" },
            standard = d.displayId == Display.DEFAULT_DISPLAY,
        )
    }.getOrNull()?.takeUnless { it.privat }

    /** `overlay_display_devices` als Modi; `null` = nicht lesbar (ab Android 12 nur, wenn als lesbar markiert). */
    private fun simulation(): Set<Pair<Int, Int>>? = runCatching {
        Displayeinordnung.simulationen(Settings.Global.getString(app.contentResolver, OVERLAY_DISPLAYS))
    }.getOrNull()

    /** Display der gewählten Live-Video-Route, sofern es nicht die Standardroute ist (Miracast); sonst `null`. */
    private fun routeDisplay(): Int? = runCatching {
        val r = router ?: app.getSystemService(MediaRouter::class.java).also { router = it }
        val gewaehlt = r?.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_VIDEO)
        gewaehlt?.takeIf { it != r.defaultRoute }?.presentationDisplay?.displayId
    }.getOrNull()

    /** Entprellt: das Signal nach 2 s Ruhe – mehrere Rückrufe (Anstecken, Moduswechsel) ergeben einen Lauf. */
    private fun melden() {
        val g = generation.incrementAndGet()
        runCatching {
            planen(ENTPRELLUNG_MS) {
                val e = Systemereignis(Signal.UEBERTRAGUNG, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                if (generation.get() == g) signal(e)
            }
        }
    }

    companion object {
        /** Ruhezeit vor dem Signal – zugleich die Grenze „kurz“ des Bewerters (`UebertragungBewerter.KURZ_MS`). */
        const val ENTPRELLUNG_MS: Long = 2_000L

        /** So viele entfernte Ziele merkt die Wache (für Dauer und Verbindungen unter 2 s). */
        const val HOECHSTENS_ENTFERNT: Int = 16

        /** `Settings.Global.OVERLAY_DISPLAY_DEVICES` (versteckte Konstante, öffentlich lesbar nur mit `@Readable`). */
        const val OVERLAY_DISPLAYS: String = "overlay_display_devices"
        private const val TAG = "VigilAnzeige"
    }
}
