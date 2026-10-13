package de.ble1st.vigil.laufzeit.takt

import android.app.admin.DevicePolicyManager
import de.ble1st.vigil.geraet.DnsBeobachtung
import de.ble1st.vigil.geraet.DnsRollbackMerker
import de.ble1st.vigil.geraet.Geraetemerker
import de.ble1st.vigil.geraet.Massnahmentabelle
import de.ble1st.vigil.geraet.NetzZustand
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Waechter

/**
 * **DNS-Wächter #68** – der Prüfmechanismus für strenges Private DNS (E-43 `private_dns_enforced`): Ein Anbieter,
 * den die DPM-API zwar annimmt (`setGlobalPrivateDnsModeSpecifiedHost` prüft den Resolver selbst, blockierend), der
 * das Netz aber nicht validieren lässt, sperrt sonst das Gerät aus dem Netz (captive Portal hin oder her). Der
 * Wächter beobachtet das Netz nach dem Setzen ([beobachten], Gnadenfrist [GRACE_MS]) und im 6-h-Takt ([pruefen]):
 *
 * * **validiert** (`NET_CAPABILITY_VALIDATED`) ⇒ gesund; ein Rollback-Merker des Anbieters wird entfernt;
 * * **Captive Portal** ⇒ gesund, einmalig je Anbieter gemeldet (die Anmeldung steht aus, das DNS ist in Ordnung);
 * * **kein Internet / nicht lesbar** ⇒ gesund, nicht beurteilbar – nie zurücksetzen;
 * * **DNS kaputt** (Internet da, aber weder validiert noch Portal) ⇒ eine Nachmessung ([NACHMESSUNG_MS]), dann
 *   automatisches **Zurücksetzen** auf den Zustand vor dem Setzen (bei der Maßnahme gemerkt, [DnsBeobachtung];
 *   M3: die Armung ist persistiert (`dns_arm:…`, [Massnahmentabelle.DNS_ARM_PREFIX]) und überdauert den Prozess –
 *   sonst fiele ein Rollback nach einem Prozesstod auf „opportunistisch“, auch wenn der Nutzer zuvor einen anderen
 *   strengen Anbieter eingestellt hatte; ohne Armung „opportunistisch“ – die DPM-API kennt kein „aus“) mit
 *   Protokollzeile und WARNUNG. Der Rollback-Merker (`dns_rollback:<host>:<laufMs>:<wandMs>:<boot>` auf der
 *   **Laufuhr**, N3 – die Wanduhr ist verstellbar; Wanduhr und Boot-Zähler für die Bewertung über einen
 *   Neustart hinweg, [DnsRollbackMerker]; [Massnahmentabelle.DNS_ROLLBACK_PREFIX]) sperrt ein erneutes Setzen
 *   für 24 h – sonst kämpften Soll-Abgleich und Wächter gegeneinander.
 *
 * **Netzspezifisch (P-06/W-06):** Ein Fremdnetz, das Port 853 sperrt, ist genau der Auslöser – es darf das Gerät
 * nicht für 24 h überall auf Klartext-DNS halten. Deshalb (a) trägt der Rollback-Merker die Kennung des Netzes
 * ([netzKennung]); in einem **anderen** Netz greift die Sperre nicht, der Abgleich setzt das strenge DNS wieder;
 * (b) die zweite Messung gilt nur im selben Netz wie die erste – ein Netzwechsel dazwischen verwirft sie;
 * (c) beim Zurücksetzen fällt auch `DISALLOW_CONFIG_PRIVATE_DNS` ([sperreLoesen]), damit der Nutzer im blockierenden
 * Netz selbst eingreifen kann. Ein Klartext-Fallback **nur auf Nutzerwahl** bräuchte eine Einstellung samt Oberfläche
 * und ist hier nicht gebaut; der Fallback bleibt automatisch, aber auf das Netz begrenzt.
 *
 * Nur der **eigene** Anbieter wird beobachtet ([verantwortlich]): ein anderer strenger Anbieter (von Hand gesetzt)
 * bleibt unangetastet. Wirft nie: Lesefehler ⇒ Ausfall bzw. „nicht beurteilbar“.
 */
@Suppress("LongParameterList") // Ports und Senken von Hand verdrahtet (Dienste); ein Sammelobjekt verschleierte sie
class Dnswaechter(
    /** Aktueller DNS-Stand des Geräts: Modus (`PRIVATE_DNS_MODE_*`) und gesetzter Anbieter (`null` = keiner). */
    private val dnsStand: () -> Pair<Int, String?>,
    /** Gesundheit des aktiven Netzes ([NetzZustand]; entscheidend `NET_CAPABILITY_VALIDATED`). */
    private val netz: () -> NetzZustand,
    /** Strengen Anbieter setzen; liefert den DPM-Code (`PRIVATE_DNS_SET_*`). */
    private val hostSetzen: (String) -> Int,
    /** Auf „opportunistisch“ setzen (die DPM-API kennt kein „aus“); liefert den DPM-Code. */
    private val opportunistischSetzen: () -> Int,
    private val merker: Geraetemerker,
    private val gesundheit: Gesundheit,
    private val befund: (Waechterbefund) -> Unit,
    private val mitteilen: (Mitteilung) -> Unit,
    private val uhr: Uhr,
    /** Verzögertes Ausführen ([GRACE_MS], [NACHMESSUNG_MS]) – auf dem Strang (Dienste). */
    private val warten: (Long, () -> Unit) -> Unit,
    /** Ist [host] der von Vigil gesetzte Anbieter (Wert eingestellt und die ID im Soll)? */
    private val verantwortlich: (String) -> Boolean,
    /**
     * Boot-Zähler (`Settings.Global.BOOT_COUNT`, −1 = unbekannt) für den Rollback-Merker: der Guard der Maßnahme
     * ([DnsRollbackMerker]) erkennt damit sicher „derselbe Boot“. Verdrahtung in `:app/Dienste` (`zustand::boot`).
     */
    private val bootZaehler: () -> Long = { -1L },
    /** Kennung des aktiven Netzes (P-06); `null` = unbekannt ⇒ Verhalten wie zuvor (Sperre gilt überall). */
    private val netzKennung: () -> String? = { null },
    /** `DISALLOW_CONFIG_PRIVATE_DNS` lösen (P-05): nach dem Zurücksetzen darf der Nutzer das DNS selbst ändern. */
    private val sperreLoesen: () -> Unit = {},
) {
    /** Netz der ersten „DNS kaputt“-Messung (P-06): die Nachmessung zählt nur im selben Netz. */
    @Volatile
    private var kaputtNetz: String? = null

    /** Arm der Maßnahme nach erfolgreichem Setzen mit dem Zustand davor; `null` = keine Beobachtung offen. */
    @Volatile
    private var arm: DnsBeobachtung? = null

    /**
     * #68: nach erfolgreichem Setzen die Beobachtung armen – die erste Prüfung läuft nach [GRACE_MS].
     * M3: persistiert.
     */
    fun beobachten(a: DnsBeobachtung) {
        arm = a
        // Fehlschlag meldet armMerken selbst (Ausfall); die Beobachtung läuft trotzdem (Armung im Speicher).
        armMerken(a)
        warten(GRACE_MS) { pruefen() }
    }

    /** Netz-Gesundheit unter dem gesetzten strengen DNS prüfen; liefert die Logzeile (6-h-Takt, Debug-Befehl). */
    fun pruefen(): String = pruefen(false)

    private fun pruefen(wiederholt: Boolean): String {
        val stand = runCatching(dnsStand).getOrNull()
        return when {
            stand == null -> {
                gesundheit.ausfall(Waechter.DNS_GESUNDHEIT, "DNS-Zustand nicht lesbar")
                "DNS-Zustand nicht lesbar"
            }
            else -> pruefenStand(stand, wiederholt)
        }
    }

    private fun pruefenStand(stand: Pair<Int, String?>, wiederholt: Boolean): String {
        val (modus, host) = stand
        return when {
            modus != STRENG || host == null -> {
                if (armWeg()) gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
                "kein strenger Anbieter gesetzt"
            }
            !runCatching { verantwortlich(host) }.getOrDefault(false) -> {
                if (armWeg(host)) gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
                "Anbieter $host nicht von Vigil gesetzt – nicht beobachtet"
            }
            else -> when (runCatching(netz).getOrDefault(NetzZustand.UNLESBAR)) {
                NetzZustand.VALIDIERT -> validiert(host)
                NetzZustand.CAPTIVE_PORTAL -> captivePortal(host)
                NetzZustand.KEIN_INTERNET, NetzZustand.UNLESBAR -> {
                    gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
                    "Netz nicht beurteilbar – nicht zurückgesetzt"
                }
                NetzZustand.DNS_KAPUTT -> dnsKaputt(host, wiederholt)
            }
        }
    }

    /**
     * „DNS kaputt“: erste Messung merkt das Netz und stellt die Nachmessung ein; die Nachmessung setzt nur im
     * **selben** Netz zurück (P-06) – sonst wäre das Fremdnetz der Grund, nicht der Anbieter.
     */
    private fun dnsKaputt(host: String, wiederholt: Boolean): String {
        val aktuell = runCatching(netzKennung).getOrNull()
        val erstes = kaputtNetz
        return when {
            !wiederholt -> {
                kaputtNetz = aktuell
                warten(NACHMESSUNG_MS) { pruefen(true) }
                "Netz nicht validiert – Nachmessung läuft"
            }
            erstes != null && aktuell != null && erstes != aktuell -> {
                kaputtNetz = null
                "Netz gewechselt – Messung verworfen, nicht zurückgesetzt"
            }
            else -> zuruecksetzen(host)
        }
    }

    /** Netz validiert: gesund; ein Rollback-Merker des Anbieters (Netz wieder da) wird entfernt. */
    private fun validiert(host: String): String {
        // Beide Aufräumschritte versuchen (kein Kurzschluss); ein Fehlschlag bleibt als Ausfall stehen (Befund 3).
        val sauber = rollbackMerkerWeg(host) and armWeg(host)
        gesundheit.gemeldetSetzen(Waechter.DNS_GESUNDHEIT, null)
        if (sauber) gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
        return "Netz validiert (Privates DNS $host)" + if (sauber) "" else " – Merker nicht bereinigt"
    }

    /** Captive Portal: das DNS ist in Ordnung, das Netz braucht eine Anmeldung – gesund, einmalig gemeldet. */
    private fun captivePortal(host: String): String {
        gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
        val merkmal = "$PORTAL_MERKMAL$host"
        if (gesundheit.gemeldet(Waechter.DNS_GESUNDHEIT) != merkmal) {
            gesundheit.gemeldetSetzen(Waechter.DNS_GESUNDHEIT, merkmal)
            mitteilen(
                Mitteilung(
                    Meldestufe.WARNUNG,
                    "dns_portal:$host",
                    "Captive Portal erkannt",
                    "Das aktive Netz verlangt eine Anmeldung im Browser. Privates DNS ($host) bleibt aktiv – " +
                        "nach der Anmeldung ist das Netz wieder validiert.",
                    ziel = Meldeziel.waechter(Waechter.DNS_GESUNDHEIT.name),
                    aktion = "Ansehen",
                ),
            )
        }
        return "Captive Portal – Anmeldung nötig (Privates DNS $host)"
    }

    /**
     * Automatisches Zurücksetzen: auf den Zustand vor dem Setzen ([arm]; M3: nach einem Prozesstod aus dem
     * Merker geladen; ohne Armung „opportunistisch“ – die DPM-API kennt kein `setGlobalPrivateDnsModeOff`).
     * Mit Protokollzeile (ZUSTAND), WARNUNG und Rollback-Merker.
     */
    private fun zuruecksetzen(host: String): String {
        val vorher = (arm ?: armLaden(host))?.takeIf { it.host == host }
        val code = when (vorher?.vorherModus) {
            STRENG -> vorher.vorherHost?.let(hostSetzen) ?: opportunistischSetzen()
            else -> opportunistischSetzen()
        }
        if (code != DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) {
            gesundheit.ausfall(
                Waechter.DNS_GESUNDHEIT,
                "Zurücksetzen nach DNS-Ausfall fehlgeschlagen (Code $code)",
            )
            return "Zurücksetzen fehlgeschlagen (Code $code)"
        }
        arm = null
        // P-05: die Sperre der Einstellung mit lösen (best effort – der Modus ist bereits zurückgesetzt).
        runCatching(sperreLoesen)
        // Befund 3: ein nicht geschriebener Rollback-Merker heißt „kein 24-h-Guard“ – Soll-Abgleich und Wächter
        // könnten gegeneinander kämpfen. Beide Schritte laufen; das Ergebnis geht in Meldung und Gesundheit ein.
        val merkerOk = armWeg(host)
        val guardOk = rollbackMerkerSetzen(host)
        val sperrtext = if (guardOk) {
            "ein erneutes Setzen ist ${Massnahmentabelle.DNS_ROLLBACK_FRIST_MS / STUNDE_MS} h gesperrt."
        } else {
            "die Sperre gegen ein erneutes Setzen konnte nicht gespeichert werden."
        }
        befund(
            Waechterbefund(
                Waechter.DNS_GESUNDHEIT.titel,
                Befundart.ZUSTAND,
                "Privates DNS „$host“ zurückgesetzt – das Netz validierte nicht " +
                    "(früherer Zustand wiederhergestellt)",
                uhr.wandMs(),
                uhr.laufMs(),
            ),
        )
        mitteilen(
            Mitteilung(
                Meldestufe.WARNUNG,
                "dns_rollback:$host",
                "Privates DNS zurückgesetzt",
                "Der Anbieter „$host“ ließ das Netz nicht validieren. Vigil hat den früheren Zustand " +
                    "wiederhergestellt; $sperrtext",
                ziel = Meldeziel.waechter(Waechter.DNS_GESUNDHEIT.name),
                aktion = "Ansehen",
            ),
        )
        if (merkerOk && guardOk) gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
        return "zurückgesetzt (früherer Zustand)" + if (guardOk) "" else " – Rollback-Sperre nicht gespeichert"
    }

    /**
     * Liest den Merker; unlesbar ⇒ `null` und Ausfall der DNS-Gesundheit. Es wird dann **nicht** geschrieben – ein
     * Schreiben auf Basis einer leeren Menge löschte fremde Einträge (App-Logik-Merker).
     */
    private fun merkerLesen(was: String): Set<String>? =
        runCatching { merker.lesen() }.getOrElse {
            ausfallMerker(was, "nicht lesbar", it)
            null
        }

    /** Schreibt [neu]; ein Fehlschlag wird als Ausfall gemeldet (kein stilles Scheitern, Befund 3). */
    private fun merkerSchreiben(neu: Set<String>, was: String): Boolean {
        val r = runCatching { merker.schreiben(neu.toSortedSet()).getOrThrow() }
        r.exceptionOrNull()?.let { ausfallMerker(was, "nicht geschrieben", it) }
        return r.isSuccess
    }

    private fun ausfallMerker(was: String, was2: String, e: Throwable) {
        val grund = e.message?.let { ": $it" }.orEmpty()
        gesundheit.ausfall(Waechter.DNS_GESUNDHEIT, "$was – Merker $was2 (${e.javaClass.simpleName}$grund)")
    }

    /**
     * Rollback-Merker für [host] schreiben (Einträge anderer Anbieter bleiben; Format [DnsRollbackMerker]).
     * N3: Zeitstempel auf der **Laufuhr** – die Wanduhr ist verstellbar (der Guard würde sonst umgehbar); dazu
     * Wanduhr und Boot-Zähler, damit der Guard den Merker auch über einen Neustart hinweg bewerten kann.
     * `false` = nicht gespeichert (Ausfall gemeldet).
     */
    private fun rollbackMerkerSetzen(host: String): Boolean {
        val alt = merkerLesen("Rollback-Sperre für $host") ?: return false
        val boot = runCatching(bootZaehler).getOrDefault(-1L)
        val neu = alt.filterNot { istRollbackVon(it, host) } +
            DnsRollbackMerker.eintrag(host, uhr.laufMs(), uhr.wandMs(), boot, runCatching(netzKennung).getOrNull())
        return merkerSchreiben(neu.toSet(), "Rollback-Sperre für $host")
    }

    /** M3: die Armung persistieren (`dns_arm:<host>:<vorherModus>:<vorherHost>`); andere Einträge bleiben. */
    private fun armMerken(a: DnsBeobachtung): Boolean {
        val alt = merkerLesen("Armung für ${a.host}") ?: return false
        val eintrag = "${Massnahmentabelle.DNS_ARM_PREFIX}${a.host}:${a.vorherModus}:${a.vorherHost.orEmpty()}"
        return merkerSchreiben((alt.filterNot { istArmVon(it, a.host) } + eintrag).toSet(), "Armung für ${a.host}")
    }

    /** M3: die persistierte Armung für [host] lesen; fehlt oder unlesbar ⇒ `null`. */
    private fun armLaden(host: String): DnsBeobachtung? {
        val rest = runCatching { merker.lesen() }.getOrDefault(emptySet())
            .firstOrNull { istArmVon(it, host) }
            ?.removePrefix(Massnahmentabelle.DNS_ARM_PREFIX)
            ?: return null
        val modus = rest.substringAfter(':').substringBefore(':').toIntOrNull()
        return modus?.let { m ->
            DnsBeobachtung(rest.substringBefore(':'), m, rest.substringAfterLast(':').takeIf { it.isNotEmpty() })
        }
    }

    /**
     * Die Armung für [host] (ohne [host]: alle Armungen) aus dem Merker entfernen. `false` = Merker nicht
     * les-/schreibbar (Ausfall gemeldet); „nichts zu entfernen“ ist `true`.
     */
    private fun armWeg(host: String? = null): Boolean {
        val alt = merkerLesen("Armung entfernen") ?: return false
        val neu = if (host == null) {
            alt.filterNot { it.startsWith(Massnahmentabelle.DNS_ARM_PREFIX) }
        } else {
            alt.filterNot { istArmVon(it, host) }
        }
        return neu.size == alt.size || merkerSchreiben(neu.toSet(), "Armung entfernen")
    }

    private fun istArmVon(eintrag: String, host: String): Boolean {
        val rest = eintrag.removePrefix(Massnahmentabelle.DNS_ARM_PREFIX)
        return eintrag.startsWith(Massnahmentabelle.DNS_ARM_PREFIX) && rest.substringBefore(':') == host
    }

    /** Rollback-Merker für [host] entfernen (Netz wieder validiert); Einträge anderer Anbieter bleiben. */
    private fun rollbackMerkerWeg(host: String): Boolean {
        val alt = merkerLesen("Rollback-Sperre entfernen") ?: return false
        val neu = alt.filterNot { istRollbackVon(it, host) }
        return neu.size == alt.size || merkerSchreiben(neu.toSet(), "Rollback-Sperre entfernen")
    }

    private fun istRollbackVon(eintrag: String, host: String): Boolean {
        val rest = eintrag.removePrefix(Massnahmentabelle.DNS_ROLLBACK_PREFIX)
        return eintrag.startsWith(Massnahmentabelle.DNS_ROLLBACK_PREFIX) && rest.substringBefore(':') == host
    }

    private companion object {
        /** Gnadenfrist nach dem Setzen: VALIDATED braucht nach einem DNS-Wechsel Zeit zum Nachmessen. */
        const val GRACE_MS: Long = 60_000L

        /** Abstand der Nachmessung bei „nicht validiert“: zwei Messungen, dann Rücksetzen. */
        const val NACHMESSUNG_MS: Long = 30_000L

        /** Merkmal-Präfix des gemeldeten Captive Portals (je Anbieter einmal gemeldet). */
        const val PORTAL_MERKMAL: String = "portal:"

        /** `PRIVATE_DNS_MODE_PROVIDER_HOSTNAME` – strenger Anbieter. */
        const val STRENG: Int = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME

        const val STUNDE_MS: Long = 3_600_000L
    }
}
