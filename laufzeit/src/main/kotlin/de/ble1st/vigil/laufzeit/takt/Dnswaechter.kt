package de.ble1st.vigil.laufzeit.takt

import android.app.admin.DevicePolicyManager
import de.ble1st.vigil.geraet.DnsBeobachtung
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
 *   Protokollzeile und WARNUNG. Der Rollback-Merker (`dns_rollback:<host>:<laufMs>` auf der **Laufuhr**, N3 –
 *   die Wanduhr ist verstellbar; [Massnahmentabelle.DNS_ROLLBACK_PREFIX]) sperrt ein erneutes Setzen für 24 h –
 *   sonst kämpften Soll-Abgleich und Wächter gegeneinander.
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
) {
    /** Arm der Maßnahme nach erfolgreichem Setzen mit dem Zustand davor; `null` = keine Beobachtung offen. */
    @Volatile
    private var arm: DnsBeobachtung? = null

    /**
     * #68: nach erfolgreichem Setzen die Beobachtung armen – die erste Prüfung läuft nach [GRACE_MS].
     * M3: persistiert.
     */
    fun beobachten(a: DnsBeobachtung) {
        arm = a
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
                armWeg()
                gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
                "kein strenger Anbieter gesetzt"
            }
            !runCatching { verantwortlich(host) }.getOrDefault(false) -> {
                armWeg(host)
                gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
                "Anbieter $host nicht von Vigil gesetzt – nicht beobachtet"
            }
            else -> when (runCatching(netz).getOrDefault(NetzZustand.UNLESBAR)) {
                NetzZustand.VALIDIERT -> validiert(host)
                NetzZustand.CAPTIVE_PORTAL -> captivePortal(host)
                NetzZustand.KEIN_INTERNET, NetzZustand.UNLESBAR -> {
                    gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
                    "Netz nicht beurteilbar – nicht zurückgesetzt"
                }
                NetzZustand.DNS_KAPUTT -> if (wiederholt) {
                    zuruecksetzen(host)
                } else {
                    warten(NACHMESSUNG_MS) { pruefen(true) }
                    "Netz nicht validiert – Nachmessung läuft"
                }
            }
        }
    }

    /** Netz validiert: gesund; ein Rollback-Merker des Anbieters (Netz wieder da) wird entfernt. */
    private fun validiert(host: String): String {
        rollbackMerkerWeg(host)
        armWeg(host)
        gesundheit.gemeldetSetzen(Waechter.DNS_GESUNDHEIT, null)
        gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
        return "Netz validiert (Privates DNS $host)"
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
        armWeg(host)
        rollbackMerkerSetzen(host)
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
                    "wiederhergestellt; ein erneutes Setzen ist " +
                    "${Massnahmentabelle.DNS_ROLLBACK_FRIST_MS / STUNDE_MS} h gesperrt.",
                ziel = Meldeziel.waechter(Waechter.DNS_GESUNDHEIT.name),
                aktion = "Ansehen",
            ),
        )
        gesundheit.erfolg(Waechter.DNS_GESUNDHEIT)
        return "zurückgesetzt (früherer Zustand)"
    }

    /**
     * Rollback-Merker für [host] schreiben (Einträge anderer Anbieter bleiben; Format siehe [Massnahmentabelle]).
     * N3: Zeitstempel auf der **Laufuhr** – die Wanduhr ist verstellbar (der Guard würde sonst umgehbar).
     */
    private fun rollbackMerkerSetzen(host: String) {
        val alt = runCatching { merker.lesen() }.getOrDefault(emptySet())
        val neu = alt.filterNot { istRollbackVon(it, host) } +
            "${Massnahmentabelle.DNS_ROLLBACK_PREFIX}$host:${uhr.laufMs()}"
        merker.schreiben(neu.toSortedSet())
    }

    /** M3: die Armung persistieren (`dns_arm:<host>:<vorherModus>:<vorherHost>`); andere Einträge bleiben. */
    private fun armMerken(a: DnsBeobachtung) {
        val alt = runCatching { merker.lesen() }.getOrDefault(emptySet())
        val eintrag = "${Massnahmentabelle.DNS_ARM_PREFIX}${a.host}:${a.vorherModus}:${a.vorherHost.orEmpty()}"
        merker.schreiben((alt.filterNot { istArmVon(it, a.host) } + eintrag).toSortedSet())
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

    /** Die Armung für [host] (ohne [host]: alle Armungen) aus dem Merker entfernen. */
    private fun armWeg(host: String? = null) {
        val alt = runCatching { merker.lesen() }.getOrDefault(emptySet())
        val neu = if (host == null) {
            alt.filterNot { it.startsWith(Massnahmentabelle.DNS_ARM_PREFIX) }
        } else {
            alt.filterNot { istArmVon(it, host) }
        }
        if (neu.size != alt.size) merker.schreiben(neu.toSortedSet())
    }

    private fun istArmVon(eintrag: String, host: String): Boolean {
        val rest = eintrag.removePrefix(Massnahmentabelle.DNS_ARM_PREFIX)
        return eintrag.startsWith(Massnahmentabelle.DNS_ARM_PREFIX) && rest.substringBefore(':') == host
    }

    /** Rollback-Merker für [host] entfernen (Netz wieder validiert); Einträge anderer Anbieter bleiben. */
    private fun rollbackMerkerWeg(host: String) {
        val alt = runCatching { merker.lesen() }.getOrDefault(emptySet())
        val neu = alt.filterNot { istRollbackVon(it, host) }
        if (neu.size != alt.size) merker.schreiben(neu.toSortedSet())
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
