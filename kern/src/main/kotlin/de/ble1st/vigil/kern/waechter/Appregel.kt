package de.ble1st.vigil.kern.waechter

/**
 * Zustand einer App-Regel (Pro-App-Menü, Paket 1) – einheitlich für alle Regeln:
 *
 * * [VERBOTEN] – Vigil schränkt aktiv ein (pausiert, Recht verweigert);
 * * [ERLAUBT] – ausdrückliche **Nutzerentscheidung** (freigegeben, vertraut);
 * * [STANDARD] – kein Eintrag, es gilt das Android-Verhalten bzw. die globale Regel.
 */
enum class Appzustand { ERLAUBT, VERBOTEN, STANDARD }

/** Woher der wirksame Zustand kommt: aus einer **globalen** Regel (kein App-Eintrag, „geerbt“) oder aus der **App**. */
enum class Regelquelle { GLOBAL, APP }

/**
 * Die Regeln des Pro-App-Menüs – geschlossen, damit Protokoll und Tests Namen statt Texte tragen. Bewusst **nicht**
 * dabei (Entscheidung Pro-App-Menü): Verbergen (`VERSTECKT`) und Nicht-stoppbar (`NICHT_STOPPBAR`); die
 * Deinstallationssperre für Fremd-Apps gibt es ebenfalls nicht.
 *
 * @property waehlbar Zustände, die der Nutzer **setzen** kann (die übrigen sind nur Anzeige). `RECHT` kennt nie
 *   `ERLAUBT`: Vigil erteilt nie ein Recht (kein `GRANTED`, Sensorrechte schon gar nicht).
 * @property l3 die Prüfstelle (L3, kritische Pakete) gilt für die **Verschärfung** dieser Regel.
 */
enum class Appregel(val waehlbar: Set<Appzustand>, val l3: Boolean) {
    /** Ausführen: `VERBOTEN` = pausiert (Verschärfung, ohne PIN), `ERLAUBT` = freigegeben (Lockerung, mit PIN). */
    AUSFUEHREN(setOf(Appzustand.ERLAUBT, Appzustand.VERBOTEN), l3 = true),

    /** Je Recht (Parameter = Rechtename): `VERBOTEN` = verweigert, `STANDARD` = zurückgegeben (PIN). */
    RECHT(setOf(Appzustand.VERBOTEN, Appzustand.STANDARD), l3 = true),

    /** Vertrauen: `ERLAUBT` = vertraut (Lockerung, mit PIN), `STANDARD` = Vertrauen entzogen (Verschärfung). */
    VERTRAUEN(setOf(Appzustand.ERLAUBT, Appzustand.STANDARD), l3 = false),

    /** Mobilfunkdaten: `VERBOTEN` = gemessene Netze gesperrt (Verschärfung), `STANDARD` = aufgehoben (PIN). */
    MOBILDATEN(setOf(Appzustand.VERBOTEN, Appzustand.STANDARD), l3 = true),

    /**
     * Browser härten (nur `Browserhaertung.PAKETE`): `VERBOTEN` = Profil gesetzt, `STANDARD` = zurückgenommen
     * (PIN).
     */
    BROWSER(setOf(Appzustand.VERBOTEN, Appzustand.STANDARD), l3 = true),
    ;

    /** Lockert der Wechsel nach [ziel] (frischer Nachweis, nur Oberfläche), statt zu verschärfen? */
    fun lockert(ziel: Appzustand): Boolean = when (this) {
        AUSFUEHREN -> ziel == Appzustand.ERLAUBT
        RECHT -> ziel == Appzustand.STANDARD
        VERTRAUEN -> ziel == Appzustand.ERLAUBT
        MOBILDATEN, BROWSER -> ziel == Appzustand.STANDARD
    }
}

/**
 * Ein wirksamer Eintrag des Registers: Zustand einer [regel] (bei `RECHT` mit [parameter] = Rechtename) für ein
 * [paket]. Keine Freitexte, keine Anzeigenamen.
 */
data class Appeintrag(
    val paket: String,
    val regel: Appregel,
    val parameter: String?,
    val zustand: Appzustand,
    val quelle: Regelquelle,
) {
    /** Schlüssel für den Merker `Appstand.offen`. */
    val schluessel: String get() = Appmerker.schluessel(paket, regel, parameter)
}

/** Schlüssel des Merkers `Appstand.offen`: `paket#REGEL[#parameter]` (Paketnamen enthalten nie `#`). */
object Appmerker {
    private const val TRENNER = "#"
    private const val TEILE = 3

    /** Die Teile eines Schlüssels. */
    data class Teile(val paket: String, val regel: Appregel, val parameter: String?)

    fun schluessel(paket: String, regel: Appregel, parameter: String? = null): String =
        listOfNotNull(paket, regel.name, parameter).joinToString(TRENNER)

    /** `null` = kein gültiger Schlüssel (unbekannte Regel einer späteren Version, leeres Paket). */
    fun lesen(schluessel: String): Teile? {
        val teile = schluessel.split(TRENNER, limit = TEILE)
        val regel = teile.getOrNull(1)?.let { n -> Appregel.entries.firstOrNull { it.name == n } }
        val paket = teile[0]
        return if (regel == null || paket.isEmpty()) null else Teile(paket, regel, teile.getOrNull(2))
    }
}
