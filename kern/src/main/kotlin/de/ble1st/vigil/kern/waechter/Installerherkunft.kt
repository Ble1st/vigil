package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET

// ---------------------------------------------------------------------------------------------------------------
// Installer-Herkunft je Nutzer-App (16.10.2026)
// ---------------------------------------------------------------------------------------------------------------

/**
 * Woher eine App laut Android kam (`InstallSourceInfo`), wie der App-Leser sie in **demselben** Aufruf wie die
 * Appquelle der App-Prüfung liest.
 *
 * @property installiert `installingPackageName` – wer die Installation ausgeführt hat; `null` = keiner (adb, Datei).
 * @property angestossen `initiatingPackageName` – wer sie angestoßen hat (nur Anzeige).
 * @property ursprung `originatingPackageName` – woher die Datei kam; ohne `INSTALL_PACKAGES` meist `null` (Anzeige).
 */
data class Installerherkunft(
    val installiert: String? = null,
    val angestossen: String? = null,
    val ursprung: String? = null,
)

/**
 * Die **feste Positivliste** der Installer. Warum fest und klein: Ein Lieferketten-Signal ist nur so gut wie seine
 * Liste – jede Erweiterung zur Laufzeit (Import, Einstellung) wäre ein Hebel für genau den Angreifer, den der Wächter
 * finden soll (E-7: kein Import). Andere Stores (Samsung, Huawei, Amazon, Accrescent) sind bewusst nicht dabei: die
 * App-Prüfung kennt sie als Store, hier zählen sie als fremde Herkunft (nur HINWEIS) und lassen sich je App als bekannt
 * bestätigen.
 */
object Herkunftsliste {
    val POSITIV: Set<String> = setOf(
        "org.fdroid.fdroid", "org.fdroid.basic", // F-Droid
        "com.looker.droidify", // Droid-ify
        "com.machiav3lli.fdroid", // Neo Store
        "dev.imranr.obtainium", // Obtainium
        "com.aurora.store", // Aurora Store
        "com.android.vending", // Google Play
        "de.ble1st.vigil", // Vigil selbst (Selbstupdate)
    )

    /** Kommt [h] von der Positivliste ([eigen] = Paket dieses Builds, Selbstupdate)? `null` = adb/Datei = fremd. */
    fun vertraut(h: Installerherkunft, eigen: String): Boolean =
        h.installiert != null && (h.installiert in POSITIV || h.installiert == eigen)
}

/** Befunde der Installer-Herkunft; [text] steht in der Meldung („„App“ <text>.“) und im Entprell-Schlüssel. */
enum class Herkunftsbefund(val kurz: String, val stufe: Meldestufe, val text: String) {
    FREMD("F", Meldestufe.HINWEIS, "stammt nicht von einem bekannten Installer"),
    GEWECHSELT("W", Meldestufe.WARNUNG, "wurde von einem anderen Installer als bisher installiert"),
}

/**
 * Gespeichertes Merkmal je Paket (in `Grundlinie.namen`, `:daten/waechter/grundlinien.json`):
 * `g=<Grundlinien-Installer>|a=<anstoßend>|u=<Ursprung>|j=<jetziger Installer, nur bei Wechsel>|b=<0/1>|m=<F,W>`.
 * Leerer Wert = `null`. Paketnamen enthalten weder `|` noch `=`.
 *
 * @property grundlinie Installer beim ersten Sehen bzw. beim letzten „als bekannt bestätigen“.
 * @property jetzt abweichender aktueller Installer (offener Wechsel); `null` = kein Wechsel.
 * @property bestaetigt der Nutzer hat diese Herkunft mit PIN als bekannt bestätigt.
 * @property gemeldet die offenen Befunde, die schon gemeldet sind (kein zweites Ereignis je Takt).
 */
data class Herkunftsmerkmal(
    val grundlinie: String?,
    val angestossen: String? = null,
    val ursprung: String? = null,
    val jetzt: String? = null,
    val bestaetigt: Boolean = false,
    val gemeldet: Set<Herkunftsbefund> = emptySet(),
) {
    val text: String
        get() = listOf(
            "g=" + grundlinie.orEmpty(),
            "a=" + angestossen.orEmpty(),
            "u=" + ursprung.orEmpty(),
            "j=" + jetzt.orEmpty(),
            "b=" + if (bestaetigt) "1" else "0",
            "m=" + gemeldet.sorted().joinToString(",") { it.kurz },
        ).joinToString("|")

    /** Offene Befunde laut Merkmal (Anzeige im Detail). */
    val offen: Set<Herkunftsbefund> get() = gemeldet

    companion object {
        /** `null` = kein gültiges Merkmal (der Wächter behandelt das Paket dann wie beim ersten Sehen). */
        fun lesen(text: String): Herkunftsmerkmal? = runCatching {
            val t = text.split('|').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            require("g" in t && "b" in t) { "kein Herkunftsmerkmal" }
            Herkunftsmerkmal(
                grundlinie = t["g"]?.ifEmpty { null },
                angestossen = t["a"]?.ifEmpty { null },
                ursprung = t["u"]?.ifEmpty { null },
                jetzt = t["j"]?.ifEmpty { null },
                bestaetigt = t["b"] == "1",
                gemeldet = t["m"].orEmpty().split(',').filter { it.isNotEmpty() }
                    .mapTo(sortedSetOf()) { k -> Herkunftsbefund.entries.single { it.kurz == k } },
            )
        }.getOrNull()
    }
}

/** Ergebnis der Bewertung einer App: neues Merkmal, offene Befunde und davon die jetzt zu meldenden. */
data class Herkunftslage(
    val merkmal: Herkunftsmerkmal,
    val offen: Set<Herkunftsbefund>,
    val zuMelden: Set<Herkunftsbefund>,
)

/**
 * Bewertung rein (Eigenschaften in `InstallerHerkunftTest`):
 *
 * * **erstes Sehen** eines Pakets: Grundlinie = aktueller Installer; nicht auf der Positivliste ⇒ FREMD;
 * * danach: anderer Installer als die Grundlinie ⇒ GEWECHSELT (die Grundlinie bleibt, bis der Nutzer bestätigt –
 *   ein Angreifer kann den Befund nicht durch bloßes Abwarten loswerden); ein **weiterer** Wechsel meldet erneut;
 * * fremde Herkunft bleibt offen, bis der Nutzer sie bestätigt; nach einem Wechsel gilt eine alte Bestätigung nicht;
 * * gemeldet wird nur, was neu offen ist.
 */
object HerkunftBewerter {
    fun bewerten(alt: Herkunftsmerkmal?, ist: Installerherkunft, eigen: String): Herkunftslage {
        val vertraut = Herkunftsliste.vertraut(ist, eigen)
        if (alt == null) {
            val offen = if (vertraut) emptySet() else setOf(Herkunftsbefund.FREMD)
            val m = Herkunftsmerkmal(ist.installiert, ist.angestossen, ist.ursprung, gemeldet = offen)
            return Herkunftslage(m, offen, offen)
        }
        val gewechselt = ist.installiert != alt.grundlinie
        val offen = buildSet {
            if (gewechselt) add(Herkunftsbefund.GEWECHSELT)
            if (!vertraut && (gewechselt || !alt.bestaetigt)) add(Herkunftsbefund.FREMD)
        }
        val weitererWechsel = gewechselt && Herkunftsbefund.GEWECHSELT in alt.gemeldet && alt.jetzt != ist.installiert
        val zuMelden = offen - alt.gemeldet + listOfNotNull(Herkunftsbefund.GEWECHSELT.takeIf { weitererWechsel })
        val m = alt.copy(
            angestossen = ist.angestossen,
            ursprung = ist.ursprung,
            jetzt = ist.installiert.takeIf { gewechselt },
            gemeldet = offen,
        )
        return Herkunftslage(m, offen, zuMelden)
    }

    /**
     * „Als bekannt bestätigen“: der aktuelle Installer wird Grundlinie, nichts mehr offen – bis zum nächsten Wechsel.
     */
    fun bestaetigt(ist: Installerherkunft): Herkunftsmerkmal =
        Herkunftsmerkmal(ist.installiert, ist.angestossen, ist.ursprung, jetzt = null, bestaetigt = true)

    /** Anzeige eines Installers (`null` = keiner: adb oder Datei). */
    fun anzeige(installer: String?): String = installer ?: "keiner (adb/Datei)"
}

/**
 * **Installer-Herkunft** (16.10.2026, `INSTALLER_AUFFAELLIG`): baut auf der App-Prüfung #13/#14 auf – derselbe
 * App-Leser (ein `getInstallSourceInfo` je Paket), aber eine eigene, strengere Frage. Die App-Prüfung warnt bei
 * „Sideload“ (kein Store); dieser Wächter prüft **jede** Nutzer-App gegen die feste [Herkunftsliste] und merkt sich je
 * Paket den Installer beim ersten Sehen:
 *
 * * fremde Herkunft (auch adb/Datei/Paketinstaller) ⇒ Ereignis **HINWEIS** (nur Protokoll und Wochenbericht, E-68 –
 *   bei Sideload warnt schon die App-Prüfung, eine zweite Benachrichtigung wäre doppelt);
 * * gewechselter Installer ⇒ Ereignis **WARNUNG** (Lieferketten-Signal: eine App wird plötzlich aus anderer Quelle
 *   aktualisiert);
 * * „als bekannt bestätigen“ ([bestaetigen], nur mit frischer PIN) macht den aktuellen Installer zur Grundlinie.
 *
 * System-Apps und Vigil selbst sind ausgenommen (Vigils eigener Installer wechselt beim ersten Selbstupdate von adb zu
 * Vigil – das ist der bekannte Weg, den das Selbstupdate #63 selbst prüft). Erster Lauf = Grundlinie ohne Ereignis;
 * die offenen Befunde stehen trotzdem im Detail. Deinstallierte Pakete verlassen die Grundlinie (Zustand).
 */
class InstallerHerkunftWaechter(
    private val leser: WaechterLeser<List<App>>,
    private val eigenesPaket: String,
    private val u: Waechterumgebung,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.INSTALLER_HERKUNFT

    override fun laufen(): Laufbericht {
        val apps = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            apps == null -> u.ausfall(waechter, "Apps nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(apps, alle)
        }
    }

    private fun nutzerApps(apps: List<App>): List<App> =
        apps.filter { !it.system && it.paket != eigenesPaket }.sortedBy { it.paket }

    private fun bewerten(apps: List<App>, alle: Grundlinien): Laufbericht {
        val alt = alle.von(waechter)
        val nutzer = nutzerApps(apps)
        val lagen = nutzer.associate { a ->
            val m = alt?.namen?.get(a.paket)?.let(Herkunftsmerkmal::lesen)
            a.paket to HerkunftBewerter.bewerten(m, a.herkunft, eigenesPaket)
        }
        val namen = lagen.mapValues { it.value.merkmal.text }
        val offen = lagen.filterValues { it.offen.isNotEmpty() }.keys
        val neu = Grundlinie(namen.keys, offen, namen, gesetztWandMs = alt?.gesetztWandMs ?: u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        var gemeldet = 0
        if (alt == null) {
            val fremd = lagen.count { Herkunftsbefund.FREMD in it.value.offen }
            u.zustand(waechter, "Grundlinie gesetzt: ${nutzer.size} Nutzer-Apps, davon $fremd fremder Herkunft")
        } else {
            val weg = alt.bekannt - namen.keys
            if (weg.isNotEmpty()) u.zustand(waechter, "nicht mehr installiert: ${Appnamen.liste(weg)}")
            nutzer.forEach { a ->
                val l = lagen.getValue(a.paket)
                l.zuMelden.sorted().forEach { b ->
                    u.ereignis(ereignis(a, b, l.merkmal))
                    gemeldet++
                }
            }
        }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val text = "${nutzer.size} Nutzer-Apps, offen ${offen.size}, neu gemeldet $gemeldet"
        return Laufbericht(waechter, text, gemeldet)
    }

    private fun ereignis(a: App, b: Herkunftsbefund, m: Herkunftsmerkmal): Ereignis {
        val installer = if (b == Herkunftsbefund.GEWECHSELT) {
            "Installer ${HerkunftBewerter.anzeige(m.grundlinie)} → ${HerkunftBewerter.anzeige(m.jetzt)}"
        } else {
            "Installer ${HerkunftBewerter.anzeige(a.herkunft.installiert)}"
        }
        // E-1 (Nachtest 3): ohne „Paket …“ – Meldetexte setzt das Paket aus `paket` davor (vorher doppelt).
        val detail = listOfNotNull(
            installer,
            a.herkunft.angestossen?.let { "angestoßen von $it" },
            a.herkunft.ursprung?.let { "Ursprung $it" },
        ).joinToString(" · ")
        val nutzlast = mapOf(PAKET to a.paket, NAME to a.name, BEFUND to b.text, DETAIL to detail)
        val art = Ereignisart.INSTALLER_AUFFAELLIG
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, b.stufe)
    }

    /** Eine App (Paket [schluessel]) als bekannt bestätigen – nur nach geprüfter PIN aufrufen. */
    override fun bestaetigen(schluessel: String, nachweis: String): Boolean {
        val app = runCatching { leser.lesen() }.getOrNull()?.let(::nutzerApps)?.firstOrNull { it.paket == schluessel }
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val alt = alle?.von(waechter)
        if (app == null || alle == null || alt == null) return false
        val m = HerkunftBewerter.bestaetigt(app.herkunft)
        val neu = alt.copy(
            bekannt = alt.bekannt + app.paket,
            gemeldet = alt.gemeldet - app.paket,
            namen = alt.namen + (app.paket to m.text),
        )
        val ok = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        if (ok) {
            val text = "als bekannt bestätigt ($nachweis): ${app.paket}, Installer " +
                HerkunftBewerter.anzeige(app.herkunft.installiert)
            u.zustand(waechter, text)
        }
        return ok
    }
}
