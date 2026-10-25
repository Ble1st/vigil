package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Dohdienst
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.auswertung.Netzerkennung
import de.ble1st.vigil.kern.auswertung.Netzmeldemarke
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.auswertung.Sperrspur
import de.ble1st.vigil.kern.auswertung.Stapelmarke
import de.ble1st.vigil.kern.auswertung.Umgehung
import de.ble1st.vigil.kern.auswertung.Umgehungsspur
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Netzverkehrablage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

/**
 * **Auswerter „Netzverkehr“** in `waechter/netzverkehr.json`: je App die Domains (Hostname, erstmals, zuletzt,
 * Anzahl, Grundlinie ja/nein) und je Tag die **Zahl** der Verbindungen ohne DNS-Namen – keine Adressen, keine Ports,
 * keine Inhalte. **Verlässt das Gerät nie:** nicht im Export (`Exporteur` kennt nur die Protokollkette), nicht im
 * Backup (alle Domänen ausgeschlossen), nicht im Protokoll; „Protokoll löschen“ (E-108) entfernt die Datei mit dem
 * Netzprotokoll.
 *
 * **F-Netzprotokoll-Auswertung (1.1.0):** dieselbe Datei trägt die Zähler und Etiketten des Wächters
 * (`kern/waechter/NetzauswertungWaechter`, Port [Netzverkehrablage]): Ereignisse je Tag, erstes Ereignis, Etiketten der
 * DNS-Umgehung (Art und Dienst aus fester Liste), Sperrphasen-Zähler, letzte Meldung je Erkennung, Vertrauen
 * (Erkennungen und Signaturdigest), die Fingerabdrücke der letzten Stapel (Zahl, erste und letzte Zeit). Auch das
 * geht durch das Fenster und verlässt das Gerät nie (E-14a).
 *
 * Jedes Schreiben geht durch das Fenster von [Netzverkehr] (30 Tage, 300 Domains je App, 150 Apps). Fehlt die
 * Datei ⇒ leerer Stand. Unlesbar ⇒ [lesen] scheitert (die Seite zeigt „nicht lesbar“); [aendern] beginnt dann neu
 * (die Lernphase startet wieder) – eine kaputte Auswertung soll sich mit dem nächsten Stapel heilen, verloren gehen
 * dabei nur abgeleitete Zähler, keine Protokolldaten.
 */
class NetzverkehrSpeicher(private val datei: File) : Netzverkehrablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    override fun lesen(): Result<Netzverkehrstand> = runCatching { speicher.lesen()?.stand() ?: Netzverkehrstand() }

    /** Stand lesen, [aenderung] anwenden, beschnitten schreiben; liefert den geschriebenen Stand. */
    @Synchronized
    override fun aendern(jetztMs: Long, aenderung: (Netzverkehrstand) -> Netzverkehrstand): Result<Netzverkehrstand> =
        runCatching {
            val alt = lesen().getOrDefault(Netzverkehrstand())
            val neu = Netzverkehr.beschneiden(aenderung(alt), jetztMs)
            speicher.schreiben(Form.von(neu)).getOrThrow()
            neu
        }

    /** Dateigröße in Byte (Anzeige, Debug). */
    fun bytes(): Long = if (datei.isFile) datei.length() else 0L

    /**
     * Teil von „Protokoll löschen“ (E-108, DSGVO Art. 17): die Auswertung trägt Paketnamen und Domains und ist aus
     * dem Netzprotokoll abgeleitet – sie geht mit ihm. Fehlt die Datei, ist das ebenfalls Erfolg.
     */
    @Synchronized
    fun loeschen(): Result<Unit> = runCatching<Unit> {
        val temp = File(datei.parentFile, datei.name + ".neu")
        if (datei.isFile) check(datei.delete()) { "Netzverkehr nicht löschbar" }
        if (temp.isFile) check(temp.delete()) { "Netzverkehr-Temp nicht löschbar" }
        datei.parentFile?.takeIf { it.isDirectory }?.let { Dauerhaft.verzeichnis(it) }
    }

    @Serializable
    internal data class DomainForm(
        val d: String,
        @SerialName("erst") val erstmals: Long,
        val zuletzt: Long,
        val n: Long,
        val g: Boolean = false,
        /** F-Netzprotokoll-Auswertung (1.1.0): beim ersten Sehen gesperrt (`null` = unklar). */
        val sp: Boolean? = null,
    )

    @Serializable
    internal data class TagForm(val tag: Long, val n: Long)

    /** F-Netzprotokoll-Auswertung (1.1.0): ein Etikett der DNS-Umgehung (Kürzel von Befund und Dienst). */
    @Serializable
    internal data class UmgehungForm(
        val art: String,
        val dienst: String,
        val erst: Long,
        val zuletzt: Long,
        val n: Long,
        val gemeldet: Boolean = false,
    )

    /** F-Netzprotokoll-Auswertung (1.1.0): Sperrphasen-Zähler. */
    @Serializable
    internal data class SperreForm(val max: Long = 0L, val phase: Long? = null, val n: Long = 0L, val bis: Long? = null)

    /** F-Netzprotokoll-Auswertung (1.1.0): letzte Meldung einer Erkennung (Kürzel, Zeit, Stufe, Befund, Zahl). */
    @Serializable
    internal data class MeldungForm(val e: String, val t: Long, val s: String, val b: String, val n: Long)

    @Serializable
    internal data class StapelForm(val n: Int, val von: Long, val bis: Long)

    @Serializable
    internal data class AppForm(
        val paket: String,
        val domains: List<DomainForm> = emptyList(),
        val ohneName: List<TagForm> = emptyList(),
        val tage: List<TagForm> = emptyList(),
        val erst: Long? = null,
        val umgehung: List<UmgehungForm> = emptyList(),
        val sperre: SperreForm? = null,
        val meldungen: List<MeldungForm> = emptyList(),
        val vertraut: String = "",
        val bindung: String? = null,
    ) {
        fun verkehr(): Appverkehr = Appverkehr(
            domains = domains.associate { it.d to Domainspur(it.erstmals, it.zuletzt, it.n, it.g, it.sp) },
            ohneName = ohneName.associate { it.tag to it.n },
            tage = tage.associate { it.tag to it.n },
            erstmalsMs = erst,
            umgehung = umgehung.mapNotNull { u ->
                val art = Netzbefund.zu(u.art) ?: return@mapNotNull null
                val dienst = Dohdienst.zu(u.dienst) ?: return@mapNotNull null
                Umgehung(art, dienst) to Umgehungsspur(u.erst, u.zuletzt, u.n, u.gemeldet)
            }.toMap(),
            sperre = sperre?.let { Sperrspur(it.max, it.phase, it.n, it.bis) } ?: Sperrspur(),
            meldungen = meldungen.mapNotNull { m ->
                val e = Netzerkennung.zu(m.e) ?: return@mapNotNull null
                val b = Netzbefund.zu(m.b) ?: return@mapNotNull null
                val s = Meldestufe.entries.firstOrNull { it.name == m.s } ?: return@mapNotNull null
                e to Netzmeldemarke(m.t, s, b, m.n)
            }.toMap(),
            vertraut = vertraut.split(',').mapNotNullTo(sortedSetOf()) { Netzerkennung.zu(it) },
            bindung = bindung,
        )

        companion object {
            fun von(p: String, a: Appverkehr): AppForm = AppForm(
                paket = p,
                domains = a.domains.toSortedMap().map { (d, x) ->
                    DomainForm(d, x.erstmalsMs, x.zuletztMs, x.anzahl, x.grundlinie, x.erstmalsGesperrt)
                },
                ohneName = a.ohneName.toSortedMap().map { (t, n) -> TagForm(t, n) },
                tage = a.tage.toSortedMap().map { (t, n) -> TagForm(t, n) },
                erst = a.erstmalsMs,
                umgehung = a.umgehung.entries.sortedWith(compareBy({ it.key.art }, { it.key.dienst })).map { (u, s) ->
                    UmgehungForm(u.art.kurz, u.dienst.kurz, s.erstmalsMs, s.zuletztMs, s.anzahl, s.gemeldet)
                },
                sperre = a.sperre.takeIf { it != Sperrspur() }?.let {
                    SperreForm(it.hoechstens, it.phaseMs, it.phaseAnzahl, it.phaseBisMs)
                },
                meldungen = a.meldungen.toSortedMap().map { (e, m) ->
                    MeldungForm(e.kurz, m.wandMs, m.stufe.name, m.befund.kurz, m.anzahl)
                },
                vertraut = a.vertraut.sorted().joinToString(",") { it.kurz },
                bindung = a.bindung,
            )
        }
    }

    @Serializable
    internal data class Form(
        val apps: List<AppForm> = emptyList(),
        val beginnMs: Long? = null,
        val grundlinieMs: Long? = null,
        val grundlinieVonHand: Boolean = false,
        val aufzeichnen: Boolean? = null,
        val neuLetzterLauf: Int = 0,
        val letzterLaufMs: Long? = null,
        val auswertungBeginnMs: Long? = null,
        val stapel: List<StapelForm> = emptyList(),
    ) {
        fun stand(): Netzverkehrstand = Netzverkehrstand(
            apps = apps.associate { a -> a.paket to a.verkehr() },
            beginnMs = beginnMs,
            grundlinieMs = grundlinieMs,
            grundlinieVonHand = grundlinieVonHand,
            aufzeichnen = aufzeichnen,
            neuLetzterLauf = neuLetzterLauf,
            letzterLaufMs = letzterLaufMs,
            auswertungBeginnMs = auswertungBeginnMs,
            stapelmarken = stapel.map { Stapelmarke(it.n, it.von, it.bis) },
        )

        companion object {
            fun von(s: Netzverkehrstand): Form = Form(
                apps = s.apps.toSortedMap().map { (p, a) -> AppForm.von(p, a) },
                beginnMs = s.beginnMs,
                grundlinieMs = s.grundlinieMs,
                grundlinieVonHand = s.grundlinieVonHand,
                aufzeichnen = s.aufzeichnen,
                neuLetzterLauf = s.neuLetzterLauf,
                letzterLaufMs = s.letzterLaufMs,
                auswertungBeginnMs = s.auswertungBeginnMs,
                stapel = s.stapelmarken.map { StapelForm(it.anzahl, it.vonMs, it.bisMs) },
            )
        }
    }
}
