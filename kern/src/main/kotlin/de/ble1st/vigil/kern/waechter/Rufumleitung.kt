package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.SLOT
import de.ble1st.vigil.kern.ereignis.TEXT

// ---------------------------------------------------------------------------------------------------------------
// F-Rufumleitung (1.1.0, Nutzerauftrag 25.10.2026, Vorschlag Nr. 3)
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-Rufumleitung (1.1.0): ein aktives SIM-Abo** (Subscription) mit dem zuletzt gemeldeten Rufumleitungs-Indikator
 * (`TelephonyCallback.CallForwardingIndicatorListener`, `:laufzeit/Rufumleitungswache`).
 *
 * @property schluessel Kennung des Abos – die Subscription-ID als Text (eine lokale Laufnummer des Geräts, keine
 *   Rufnummer, keine ICCID, kein Umleitungsziel).
 * @property slot SIM-Slot, 0-basiert (`SubscriptionInfo.simSlotIndex`); angezeigt wird `slot + 1`.
 * @property umleitung `true` = unbedingte Rufumleitung an; `null` = noch kein Rückruf (unbekannt).
 * @property seitLaufMs Laufzeit (`elapsedRealtime`), seit der Indikator diesen Wert meldet (Entwarnung,
 *   [RufumleitungBewerter.ENTWARNUNG_MS]).
 * @property bereit die SIM des Slots ist bereit (`SIM_STATE_READY`). Nur dann zählt der Wert: vor dem Laden der SIM
 *   (Start, PIN-Abfrage) meldet Android „aus“ – sonst gäbe es nach jedem Neustart mit Umleitung „aus“ und „an“.
 */
data class Rufabo(
    val schluessel: String,
    val slot: Int,
    val umleitung: Boolean?,
    val seitLaufMs: Long,
    val bereit: Boolean? = null,
)

/** F-Rufumleitung: was der Leser sieht – die aktiven Abos und ob das Gerät gesperrt ist (`null` = nicht lesbar). */
data class Rufumleitungslage(val abos: List<Rufabo>, val gesperrt: Boolean?)

/**
 * **F-Rufumleitung: Merkmal eines Abos in der Grundlinie** (`Grundlinie.namen`, Schlüssel = [Rufabo.schluessel]):
 * Slot, angenommener Zustand ([umleitung], `null` = noch unbekannt) und für ein **nach** der ersten Grundlinie
 * gesehenes Abo (neue SIM, neue eSIM) die Wandzeit des ersten Sehens ([neuSeitWandMs]). Text `s=0|u=1|n=176…`.
 *
 * **B-3 (Feature-Test 1, 1.1.1):** [aktiv] = das Abo war im letzten Lauf aktiv. Ein abgemeldetes oder ersetztes Abo
 * bleibt mit seinem Zustand in der Grundlinie (kommt es wieder, gilt der gemerkte Zustand – kein Fehlalarm „neue SIM“
 * und kein „an“ ohne Übergang, auch wenn die Abo-Liste beim Start kurz leer ist), zählt aber nicht mehr zum Zustand
 * („Rufumleitung an (n SIM)“). Nur ein inaktives Abo trägt den Zusatz `|a=0` (aktive bleiben im bisherigen Text).
 */
data class Rufmerkmal(
    val slot: Int,
    val umleitung: Boolean?,
    val neuSeitWandMs: Long? = null,
    val aktiv: Boolean = true,
) {
    val text: String get() = "s=$slot|u=${zeichen(umleitung)}|n=${neuSeitWandMs ?: ""}" + if (aktiv) "" else INAKTIV

    /** Zählt zum Zustand „Rufumleitung an“: aktiv und an. */
    val an: Boolean get() = aktiv && umleitung == true

    /** Ist das Abo „neu“ (erst seit weniger als [RufumleitungBewerter.NEU_MS] bekannt)? */
    fun neu(wandMs: Long): Boolean =
        neuSeitWandMs?.let { wandMs - it in 0 until RufumleitungBewerter.NEU_MS } == true

    companion object {
        private const val INAKTIV = "|a=0"
        private val FORM = Regex("""s=(-?\d+)\|u=([01?])\|n=(\d*)(\|a=0)?""")

        private fun zeichen(u: Boolean?): String = when (u) {
            true -> "1"
            false -> "0"
            null -> "?"
        }

        /** Liest ein Merkmal; `null` = kein gültiges (dann zählt das Abo wie neu gesehen). */
        fun lesen(t: String): Rufmerkmal? = FORM.matchEntire(t)?.destructured?.let { (slot, u, neu) ->
            val umleitung = when (u) {
                "1" -> true
                "0" -> false
                else -> null
            }
            Rufmerkmal(slot.toInt(), umleitung, neu.toLongOrNull(), aktiv = !t.endsWith(INAKTIV))
        }
    }
}

/** F-Rufumleitung: ein gemeldeter Übergang (an mit Stufe nach Lage, aus als Hinweis). */
data class Rufmeldung(val slot: Int, val an: Boolean, val stufe: Meldestufe, val text: String)

/**
 * F-Rufumleitung: Ergebnis einer Bewertung.
 *
 * @property neueSlots Slots, in denen seit der Grundlinie ein neues Abo (neue SIM/eSIM) auftauchte (Zustandszeile).
 * @property pruefenInMs eine Entwarnung („aus“) ist noch nicht ruhig genug – in so vielen ms erneut prüfen.
 */
data class Rufbefund(
    val grundlinie: Grundlinie,
    val ersterLauf: Boolean,
    val meldungen: List<Rufmeldung>,
    val neueSlots: List<Int>,
    val pruefenInMs: Long?,
)

/**
 * **F-Rufumleitung (1.1.0): Bewerter des Rufumleitungs-Wächters** (rein). Eine heimlich eingerichtete
 * **unbedingte** Rufumleitung ist ein klassischer Weg, Anmelde-Codes per Sprachanruf (Zwei-Faktor) und den
 * Mailbox-Zugang abzufangen – Android meldet sie als Indikator je SIM-Abo.
 *
 * * **Grundlinie (TOFU):** der erste Lauf übernimmt den Ist ohne Meldung – auch eine schon bestehende Umleitung
 *   (sie steht als Zustand im Detail und in der Zustandszeile, nicht als Alarm).
 * * **aus → an** ⇒ `RUFUMLEITUNG_AN`, **WARNUNG**; **GEFAHR**, wenn das Gerät dabei gesperrt ist (am gesperrten
 *   Gerät richtet niemand eine Umleitung von Hand ein – sie kam aus dem Netz, vom Anbieter-Konto oder von einer App)
 *   oder das Abo neu ist ([NEU_MS] nach dem ersten Sehen einer neuen SIM/eSIM: Muster eines SIM-Tauschs).
 * * Ein **neues Abo** (nach der ersten Grundlinie) mit Umleitung an ⇒ wie oben, GEFAHR; ohne Umleitung ⇒ still
 *   aufgenommen (Zustandszeile „Neue SIM …“).
 * * **an → aus** ⇒ `RUFUMLEITUNG_AUS`, **HINWEIS** – erst, wenn der Indikator [ENTWARNUNG_MS] lang „aus“ meldet
 *   (sonst [Rufbefund.pruefenInMs]): Netze melden den Indikator beim Neuanmelden kurz „aus“, und ein Flattern soll
 *   weder die Grundlinie verlieren noch beim nächsten „an“ erneut warnen.
 * * Ein Wert zählt nur bei **bereiter SIM** ([Rufabo.bereit]); unbekannt (`null`) ändert nichts.
 *
 * Gespeichert wird je Abo nur Slot, Zustand und ggf. der Zeitpunkt des ersten Sehens ([Rufmerkmal]) – keine Rufnummer,
 * kein Ziel. Höchstens [HOECHSTENS] Abos (ältere, nicht mehr aktive fallen zuerst heraus).
 *
 * **B-3 (1.1.1):** ein Abo, das nicht mehr aktiv ist, bleibt gemerkt, aber inaktiv ([Rufmerkmal.aktiv]): es fällt
 * aus [Grundlinie.gemeldet] und damit aus dem Zustand; kommt es wieder, wird es wieder aktiv und behält seinen Zustand.
 */
object RufumleitungBewerter {
    /** „aus“ zählt erst nach so langer Ruhe (5 min). */
    const val ENTWARNUNG_MS: Long = 5 * 60_000L

    /** So lange gilt ein nach der ersten Grundlinie gesehenes Abo als neu (24 h). */
    const val NEU_MS: Long = 24 * 60 * 60_000L

    /** Höchstens so viele Abos in der Grundlinie (nicht mehr aktive fallen zuerst heraus). */
    const val HOECHSTENS: Int = 16

    fun bewerten(alt: Grundlinie?, lage: Rufumleitungslage, wandMs: Long, laufMs: Long): Rufbefund {
        val k = Kontext(alt == null, lage.gesperrt, wandMs, laufMs)
        val vorher = alt?.namen.orEmpty().mapNotNull { (s, t) -> Rufmerkmal.lesen(t)?.let { s to it } }.toMap()
        val neu = vorher.toMutableMap()
        val aktiv = lage.abos.map { it.schluessel }.toSet()
        // B-3: nicht mehr aktive Abos bleiben gemerkt, zählen aber nicht mehr zum Zustand.
        (neu.keys - aktiv).forEach { k -> neu[k] = neu.getValue(k).copy(aktiv = false) }
        val schritte = lage.abos.sortedBy { it.slot }.map { abo ->
            schritt(vorher[abo.schluessel]?.copy(aktiv = true), abo, k).also { neu[abo.schluessel] = it.merkmal }
        }
        val behalten = begrenzen(neu, aktiv)
        val grundlinie = Grundlinie(
            bekannt = behalten.keys,
            gemeldet = behalten.filterValues { it.an }.keys,
            namen = behalten.mapValues { it.value.text },
            gesetztWandMs = alt?.gesetztWandMs ?: wandMs,
        )
        return Rufbefund(
            grundlinie,
            k.erster,
            schritte.mapNotNull { it.meldung },
            schritte.filter { it.neuesAbo }.map { it.merkmal.slot },
            schritte.mapNotNull { it.pruefenInMs }.minOrNull(),
        )
    }

    /** Lage eines Laufs (für jedes Abo gleich). */
    private class Kontext(val erster: Boolean, val gesperrt: Boolean?, val wandMs: Long, val laufMs: Long)

    /** Ergebnis je Abo: neues Merkmal, ggf. Meldung, „neues Abo“, offene Entwarnung. */
    private class Schritt(
        val merkmal: Rufmerkmal,
        val meldung: Rufmeldung? = null,
        val neuesAbo: Boolean = false,
        val pruefenInMs: Long? = null,
    )

    /** Ein Abo gegen sein Merkmal [m]; ein Wert zählt nur bei bereiter SIM, unbekannt ändert nichts. */
    private fun schritt(m: Rufmerkmal?, abo: Rufabo, k: Kontext): Schritt {
        val wert = abo.umleitung.takeIf { abo.bereit == true }
        val basis = m?.copy(slot = abo.slot)
        return when {
            m == null || basis == null -> erstesSehen(abo, wert, k)
            wert == null -> Schritt(basis)
            // Erster bekannter Wert: Teil der Grundlinie – außer „an“ bei einem neuen Abo.
            m.umleitung == null -> Schritt(
                basis.copy(umleitung = wert),
                an(abo.slot, k.gesperrt, m.neu(k.wandMs)).takeIf { wert && m.neuSeitWandMs != null },
            )
            wert && m.umleitung == false ->
                Schritt(basis.copy(umleitung = true), an(abo.slot, k.gesperrt, m.neu(k.wandMs)))
            !wert && m.umleitung == true -> entwarnung(basis, abo, k.laufMs)
            else -> Schritt(basis)
        }
    }

    /** Erstes Sehen eines Abos: bei der ersten Grundlinie still (TOFU), danach eine neue SIM/eSIM. */
    private fun erstesSehen(abo: Rufabo, wert: Boolean?, k: Kontext): Schritt = if (k.erster) {
        Schritt(Rufmerkmal(abo.slot, wert))
    } else {
        val meldung = an(abo.slot, k.gesperrt, neu = true).takeIf { wert == true }
        Schritt(Rufmerkmal(abo.slot, wert, k.wandMs), meldung, neuesAbo = true)
    }

    /** an → aus: erst nach [ENTWARNUNG_MS] Ruhe ein Hinweis, vorher bleibt die Grundlinie „an“ (Nachprüfung). */
    private fun entwarnung(basis: Rufmerkmal, abo: Rufabo, laufMs: Long): Schritt {
        val ruhig = (laufMs - abo.seitLaufMs).coerceAtLeast(0L)
        return if (ruhig >= ENTWARNUNG_MS) {
            Schritt(basis.copy(umleitung = false), Rufmeldung(abo.slot, false, Meldestufe.HINWEIS, aus(abo.slot)))
        } else {
            Schritt(basis, pruefenInMs = ENTWARNUNG_MS - ruhig)
        }
    }

    /** Höchstens [HOECHSTENS] Abos: nicht mehr aktive zuerst heraus (in Schlüsselfolge). */
    private fun begrenzen(alle: Map<String, Rufmerkmal>, aktiv: Set<String>): Map<String, Rufmerkmal> {
        if (alle.size <= HOECHSTENS) return alle.toSortedMap()
        val weg = alle.keys.filter { it !in aktiv }.sorted().take(alle.size - HOECHSTENS).toSet()
        return alle.filterKeys { it !in weg }.toSortedMap()
    }

    private fun an(slot: Int, gesperrt: Boolean?, neu: Boolean): Rufmeldung {
        val stufe = if (gesperrt == true || neu) Meldestufe.GEFAHR else Meldestufe.WARNUNG
        return Rufmeldung(slot, true, stufe, antext(slot, gesperrt == true, neu))
    }

    /** Text der Meldung „an“ (Nutzlast `text`); öffentlich für die Erzeuger-Proben der Oberfläche. */
    fun antext(slot: Int, gesperrt: Boolean, neu: Boolean): String =
        "Rufumleitung in SIM-Slot ${slot + 1} eingeschaltet" +
            (if (gesperrt) ", während das Gerät gesperrt war" else "") +
            (if (neu) " – $NEUE_SIM" else "")

    /** Text der Meldung „aus“ (Nutzlast `text`). */
    fun aus(slot: Int): String = "Rufumleitung in SIM-Slot ${slot + 1} ausgeschaltet"

    const val NEUE_SIM: String = "neue SIM (seit weniger als 24 h)"
}

/**
 * **F-Rufumleitung (1.1.0): Rufumleitungs-Wächter** (`Waechter.RUFUMLEITUNG`, Ereignisarten `RUFUMLEITUNG_AN`/
 * `RUFUMLEITUNG_AUS`). Leser `:waechter/RufumleitungLeser` (Indikator je Abo aus `:laufzeit/Rufumleitungswache`,
 * SIM-Zustand, Keyguard), Bewerter [RufumleitungBewerter], Grundlinie in `waechter/grundlinien.json`.
 *
 * Auslöser: der Indikator selbst (Signal `RUFUMLEITUNG`, 5 s entprellt), Dienststart und der 6-h-Lauf; eine noch
 * offene Entwarnung lässt sich über [nachpruefen] nach Ablauf der Ruhezeit erneut prüfen. Nicht lesbar (Recht
 * `READ_PHONE_STATE` fehlt) ⇒ **Ausfall**, nie „keine Umleitung“. Keine aktive SIM ⇒ Zustand „ruht“ (einmal).
 *
 * Grundlinie **vor** den Ereignissen gespeichert: nach Neustart oder Update meldet derselbe Zustand nicht erneut.
 */
class RufumleitungWaechter(
    private val leser: WaechterLeser<Rufumleitungslage>,
    private val u: Waechterumgebung,
    private val nachpruefen: (Long) -> Unit = {},
) : Waechterlauf {
    override val waechter: Waechter = Waechter.RUFUMLEITUNG

    override fun laufen(): Laufbericht = pruefen(runCatching { leser.lesen() }.getOrNull())

    /** Bewertet [lage] (öffentlich für den Debug-Befehl `rufumleitung_test`: synthetische Lage, echte Pipeline). */
    fun pruefen(lage: Rufumleitungslage?): Laufbericht {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            // K-1 (Feature-Test 3, 1.1.3): das Recht mit Namen (bis 1.1.2 „(Recht READ_PHONE_STATE?)“).
            lage == null -> u.ausfall(waechter, "Rufumleitung nicht lesbar (Recht „Telefonstatus lesen“ fehlt?)")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(lage, alle)
        }
    }

    private fun bewerten(lage: Rufumleitungslage, alle: Grundlinien): Laufbericht {
        val b = RufumleitungBewerter.bewerten(alle.von(waechter), lage, u.uhr.wandMs(), u.uhr.laufMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, grundlinientext(b.grundlinie))
        b.neueSlots.forEach { s -> u.zustand(waechter, "Neue SIM in Slot ${s + 1} – Grundlinie ergänzt") }
        ruhe(lage.abos.isEmpty())
        b.meldungen.forEach { u.ereignis(ereignis(it)) }
        b.pruefenInMs?.let { ms -> runCatching { nachpruefen(ms) } }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val an = b.grundlinie.gemeldet.size
        val text = "${lage.abos.size} SIM, Umleitung an $an, gemeldet ${b.meldungen.size}" +
            (b.pruefenInMs?.let { ", Entwarnung in $it ms" } ?: "")
        return Laufbericht(waechter, text, b.meldungen.size)
    }

    /** Keine aktive SIM: eine Zustandszeile, bis wieder eine SIM da ist (Merkmal der Gesundheit). */
    private fun ruhe(keine: Boolean) {
        val merkmal = if (keine) RUHT else null
        if (runCatching { u.gesundheit.gemeldet(waechter) }.getOrNull() == merkmal) return
        runCatching { u.gesundheit.gemeldetSetzen(waechter, merkmal) }
        if (keine) u.zustand(waechter, "Keine aktive SIM – Wächter ruht")
    }

    private fun ereignis(m: Rufmeldung): Ereignis {
        val art = if (m.an) Ereignisart.RUFUMLEITUNG_AN else Ereignisart.RUFUMLEITUNG_AUS
        val nutzlast = mapOf(SLOT to (m.slot + 1).toString(), TEXT to m.text)
        return Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, m.stufe)
    }

    companion object {
        /** Merkmal der Gesundheit „keine aktive SIM“ (die Oberfläche zeigt dann „ruht“). */
        const val RUHT: String = "ruht"

        /** Zustandszeile der ersten Grundlinie: Zahl der SIM und Slots mit Umleitung (nur aktive Abos). */
        fun grundlinientext(g: Grundlinie): String {
            val merkmale = g.namen.values.mapNotNull(Rufmerkmal::lesen).filter { it.aktiv }
            val an = merkmale.filter { it.an }.map { it.slot + 1 }.sorted()
            return if (an.isEmpty()) {
                "Grundlinie gesetzt: ${merkmale.size} SIM, keine Rufumleitung"
            } else {
                "Grundlinie gesetzt: ${merkmale.size} SIM, Rufumleitung an in Slot ${an.joinToString()}"
            }
        }

        /**
         * **B-2 (Feature-Test 1, 1.1.1): Wochenbericht-Zeile** (`Berichtdienst`, Abschnitt „Wächter“): eine
         * eingeschaltete Umleitung in einer aktiven SIM ist ein Zustand des Geräts (wie ein offener Befund der
         * Eingriffswerkzeuge) und steht in **jedem** Bericht, solange sie an ist; ohne Umleitung `null` – wie bei den
         * übrigen Wächtern nur, wenn es etwas gibt. Die Übergänge zählt der Bericht über die Meldungstitel.
         */
        fun wochenzeile(g: Grundlinie?): String? {
            val an = g?.namen?.values.orEmpty().mapNotNull(Rufmerkmal::lesen).filter { it.an }
                .map { it.slot + 1 }.distinct().sorted()
            return if (an.isEmpty()) null else "Rufumleitung an: SIM-Slot ${an.joinToString()}"
        }
    }
}
