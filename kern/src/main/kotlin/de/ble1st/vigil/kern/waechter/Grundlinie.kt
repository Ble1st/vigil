package de.ble1st.vigil.kern.waechter

/**
 * Port: ein **Leser** in `:waechter` (Plan §2.4 Schablone 1): liest nur (Settings, PackageManager, AppOps, DPM-Lesen)
 * und liefert einen Schnappschuss [B]. `null` = nicht lesbar ⇒ Ausfall des Wächters, nie ein Befund.
 */
fun interface WaechterLeser<B> {
    fun lesen(): B?
}

/**
 * Ein beobachtetes Element eines Mengen-Wächters (Dienst, Paket, Zertifikat, Rolleninhaber).
 *
 * @property schluessel Vergleichsschlüssel in der Grundlinie (Komponente, Paket, Fingerabdruck, „Rolle=Paket“).
 * @property name Anzeigename (App-Label, Zertifikat-Kurzform) – Texte nennen ihn, die Rohkennung steht nur im Detail.
 * @property paket zugehöriges Paket (nur Detail); `null` bei Zertifikaten.
 * @property fremd Dritt-App (nicht System, nicht Vigil, nicht freigegeben): nur fremde Neuzugänge lösen ein Ereignis
 *   aus, nicht-fremde werden still in die Grundlinie aufgenommen.
 */
data class Element(val schluessel: String, val name: String, val paket: String? = null, val fremd: Boolean = true)

/**
 * Gespeicherte Grundlinie eines Wächters (`:daten`, `waechter/grundlinien.json`).
 *
 * @property bekannt Schlüssel, die als „in Ordnung“ gelten: beim ersten Lauf der Ist, danach nur durch
 *   „übernehmen“ (frische PIN) erweitert; was wegfällt, fällt auch hier heraus (ein erneutes Auftauchen meldet wieder).
 * @property gemeldet fremde Neuzugänge, die schon gemeldet sind (kein zweiter Alarm in jedem Takt).
 * @property namen Anzeigenamen zu den Schlüsseln (für Texte über weggefallene Elemente).
 * @property fremdAktiv beim letzten Lauf war mindestens ein **fremdes** Element da (bekannt oder neu) – liest
 *   `FrischePin` für das Einmal-Token (E-31, Inventur #24).
 */
data class Grundlinie(
    val bekannt: Set<String>,
    val gemeldet: Set<String> = emptySet(),
    val namen: Map<String, String> = emptyMap(),
    val fremdAktiv: Boolean = false,
    val gesetztWandMs: Long = 0L,
)

/** Alle Grundlinien nach Wächtername ([Waechter.name]; unbekannte Namen späterer Versionen bleiben stehen). */
data class Grundlinien(val je: Map<String, Grundlinie> = emptyMap()) {
    fun von(w: Waechter): Grundlinie? = je[w.name]

    fun mit(w: Waechter, g: Grundlinie): Grundlinien = Grundlinien(je + (w.name to g))

    fun ohne(w: Waechter): Grundlinien = Grundlinien(je - w.name)
}

/** Port: gespeicherte Grundlinien (`:daten`). [lesen] wirft bei unlesbarer Datei (⇒ Ausfall, nie still leer). */
interface Grundlinienablage {
    fun lesen(): Grundlinien

    fun schreiben(g: Grundlinien): Result<Unit>
}

/**
 * Ergebnis eines Mengen-Vergleichs.
 *
 * @property neu fremde Neuzugänge, die jetzt **zu melden** sind (je eines ⇒ genau ein Ereignis, PW2).
 * @property weg Schlüssel der Grundlinie, die nicht mehr da sind: nur Zustand, nie Gefahr (PW3).
 * @property ersterLauf es gab noch keine Grundlinie: sie ist jetzt der Ist, ohne Ereignis.
 */
data class Mengenbefund(
    val neu: List<Element>,
    val weg: Set<String>,
    val grundlinie: Grundlinie,
    val ersterLauf: Boolean,
)

/**
 * **Der generische Mengen-Bewerter** (Plan §2.4 Schablone 1; Warden `AccessibilityWatch.newlyEnabled`,
 * `AccessWatch.newlyAdded`, `UserCaWatch.vergleichen`) – rein:
 *
 * * erster Lauf (keine Grundlinie): Grundlinie = Ist, **kein** Ereignis;
 * * danach: fremde Elemente außerhalb von `bekannt` und noch nicht gemeldet ⇒ je eines zu melden; nicht-fremde
 *   Neuzugänge (System, Vigil, freigegeben) still in `bekannt`;
 * * weggefallene Elemente verlassen `bekannt` und `gemeldet` (Zustand, kein Alarm).
 *
 * Eigenschaften PW1 „Grundlinie = Ist ⇒ kein Ereignis“, PW2 „ein neues fremdes Element ⇒ genau ein Ereignis,
 * im nächsten Lauf keins mehr“, PW3 „Wegfall ⇒ Zustand, nie ein Ereignis“ (`MengenBewerterTest`).
 */
object MengenBewerter {
    fun bewerten(alt: Grundlinie?, ist: Collection<Element>, wandMs: Long): Mengenbefund {
        val jetzt = ist.associateBy { it.schluessel }
        val fremdAktiv = ist.any { it.fremd }
        if (alt == null) return Mengenbefund(emptyList(), emptySet(), uebernehmen(ist, wandMs), ersterLauf = true)
        val weg = (alt.bekannt - jetzt.keys).toSortedSet()
        val ausserhalb = jetzt.values.filter { it.schluessel !in alt.bekannt }
        val fremdNeu = ausserhalb.filter { it.fremd }
        val stillNeu = ausserhalb.filterNot { it.fremd }.map { it.schluessel }
        val zuMelden = fremdNeu.filter { it.schluessel !in alt.gemeldet }.sortedBy { it.schluessel }
        val bekannt = alt.bekannt - weg + stillNeu
        val gemeldet = fremdNeu.mapTo(sortedSetOf()) { it.schluessel }
        val namen = (alt.namen + jetzt.mapValues { it.value.name }).filterKeys { it in bekannt || it in gemeldet }
        val neu = alt.copy(bekannt = bekannt, gemeldet = gemeldet, namen = namen, fremdAktiv = fremdAktiv)
        return Mengenbefund(zuMelden, weg, neu, ersterLauf = false)
    }

    /** Ist als neue Grundlinie (erster Lauf, „übernehmen“ mit frischer PIN): nichts gemeldet, alles bekannt. */
    fun uebernehmen(ist: Collection<Element>, wandMs: Long): Grundlinie = Grundlinie(
        bekannt = ist.mapTo(sortedSetOf()) { it.schluessel },
        namen = ist.associate { it.schluessel to it.name },
        fremdAktiv = ist.any { it.fremd },
        gesetztWandMs = wandMs,
    )
}

/**
 * **Inventur #24 (E-31):** Ist ein fremder Dienst aktiv – Bedienungshilfe, Benachrichtigungszugriff oder Autofill
 * einer Dritt-App –, gibt `FrischePin` nur ein Einmal-Token aus. Gelesen wird der **Wächterzustand** (letzter Lauf
 * der drei Wächter, ohne Binder); hat noch keiner der drei eine Grundlinie, entscheidet [rueckfall] (Live-Abfrage).
 * Unlesbare Grundlinien zählen als „aktiv“ (fail-closed).
 */
class Fremddienststand(private val ablage: Grundlinienablage, private val rueckfall: () -> Boolean) : () -> Boolean {
    override fun invoke(): Boolean {
        val g = runCatching { ablage.lesen() }.getOrElse { return true }
        val staende = WAECHTER.mapNotNull { g.von(it) }
        return if (staende.isEmpty()) rueckfall() else staende.any { it.fremdAktiv }
    }

    companion object {
        val WAECHTER: List<Waechter> =
            listOf(Waechter.BEDIENUNGSHILFEN, Waechter.BENACHRICHTIGUNGSZUGRIFF, Waechter.AUTOFILL)
    }
}
