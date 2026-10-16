package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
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
 * Jedes Schreiben geht durch das Fenster von [Netzverkehr] (30 Tage, 300 Domains je App, 150 Apps). Fehlt die
 * Datei ⇒ leerer Stand. Unlesbar ⇒ [lesen] scheitert (die Seite zeigt „nicht lesbar“); [aendern] beginnt dann neu
 * (die Lernphase startet wieder) – eine kaputte Auswertung soll sich mit dem nächsten Stapel heilen, verloren gehen
 * dabei nur abgeleitete Zähler, keine Protokolldaten.
 */
class NetzverkehrSpeicher(private val datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    fun lesen(): Result<Netzverkehrstand> = runCatching { speicher.lesen()?.stand() ?: Netzverkehrstand() }

    /** Stand lesen, [aenderung] anwenden, beschnitten schreiben; liefert den geschriebenen Stand. */
    @Synchronized
    fun aendern(jetztMs: Long, aenderung: (Netzverkehrstand) -> Netzverkehrstand): Result<Netzverkehrstand> =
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
    )

    @Serializable
    internal data class TagForm(val tag: Long, val n: Long)

    @Serializable
    internal data class AppForm(
        val paket: String,
        val domains: List<DomainForm> = emptyList(),
        val ohneName: List<TagForm> = emptyList(),
    )

    @Serializable
    internal data class Form(
        val apps: List<AppForm> = emptyList(),
        val beginnMs: Long? = null,
        val grundlinieMs: Long? = null,
        val grundlinieVonHand: Boolean = false,
        val aufzeichnen: Boolean? = null,
        val neuLetzterLauf: Int = 0,
        val letzterLaufMs: Long? = null,
    ) {
        fun stand(): Netzverkehrstand = Netzverkehrstand(
            apps = apps.associate { a ->
                a.paket to Appverkehr(
                    domains = a.domains.associate { it.d to Domainspur(it.erstmals, it.zuletzt, it.n, it.g) },
                    ohneName = a.ohneName.associate { it.tag to it.n },
                )
            },
            beginnMs = beginnMs,
            grundlinieMs = grundlinieMs,
            grundlinieVonHand = grundlinieVonHand,
            aufzeichnen = aufzeichnen,
            neuLetzterLauf = neuLetzterLauf,
            letzterLaufMs = letzterLaufMs,
        )

        companion object {
            fun von(s: Netzverkehrstand): Form = Form(
                apps = s.apps.toSortedMap().map { (p, a) ->
                    AppForm(
                        paket = p,
                        domains = a.domains.toSortedMap().map { (d, x) ->
                            DomainForm(d, x.erstmalsMs, x.zuletztMs, x.anzahl, x.grundlinie)
                        },
                        ohneName = a.ohneName.toSortedMap().map { (t, n) -> TagForm(t, n) },
                    )
                },
                beginnMs = s.beginnMs,
                grundlinieMs = s.grundlinieMs,
                grundlinieVonHand = s.grundlinieVonHand,
                aufzeichnen = s.aufzeichnen,
                neuLetzterLauf = s.neuLetzterLauf,
                letzterLaufMs = s.letzterLaufMs,
            )
        }
    }
}
