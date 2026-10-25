package de.ble1st.vigil.kern.auswertung

// ---------------------------------------------------------------------------------------------------------------
// F-Netzprotokoll-Auswertung (1.1.0): Ziele einordnen – registrierbare Domain, Adressen, bekannte DNS-Dienste
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): die registrierbare Domain** („eTLD+1“) eines Hostnamens – `cdn3.example.co.uk`
 * ⇒ `example.co.uk`, `img.a.example.com` ⇒ `example.com`. Die Erkennung „neue Ziele“ zählt diese Domains, nicht jeden
 * Hostnamen: sonst wäre jede neue CDN- oder Lastverteiler-Unterdomäne einer bekannten Domain „neu“ (Rauschen).
 *
 * **Bewusst ohne die Public Suffix List** (~9 000 Regeln, laufend gepflegt): sie müsste mit jeder Version mitkommen und
 * aktuell sein (E-7: kein Import zur Laufzeit), und ihr privater Teil (`cloudfront.net`, `appspot.com`, `github.io`
 * …) machte jede CDN-Verteilung zu einer eigenen Domain – genau das Rauschen, das die Regel vermeiden soll. Stattdessen
 * eine kleine **feste Liste mehrteiliger Länder-Suffixe** ([MEHRTEILIG], die gebräuchlichen zweiten Ebenen) und sonst
 * die letzten zwei Labels. Fehlt ein seltenes Suffix, fallen zwei Domains darunter zu einer zusammen – das macht die
 * Erkennung **ruhiger, nie lauter**. Hosting- und CDN-Domänen (`cloudfront.net`, `amazonaws.com`) zählen gewollt als
 * eine Domain (Grenze: ein Angreifer auf derselben CDN fällt nicht als „neu“ auf).
 */
object Registrierbar {
    /** Zweite Ebenen unter Länderkennungen, die selbst wie eine Endung wirken (Auswahl, fest im Code). */
    val MEHRTEILIG: Set<String> = setOf(
        "co.uk", "org.uk", "me.uk", "ltd.uk", "plc.uk", "net.uk", "ac.uk", "gov.uk", "nhs.uk", "sch.uk",
        "com.au", "net.au", "org.au", "edu.au", "gov.au", "asn.au", "id.au",
        "co.nz", "net.nz", "org.nz", "govt.nz", "ac.nz",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp", "gr.jp", "ed.jp", "ad.jp", "lg.jp",
        "co.kr", "or.kr", "ne.kr", "go.kr", "ac.kr", "re.kr",
        "com.br", "net.br", "org.br", "gov.br", "edu.br",
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn", "ac.cn",
        "com.hk", "net.hk", "org.hk", "edu.hk", "gov.hk",
        "com.tw", "net.tw", "org.tw", "edu.tw", "gov.tw",
        "co.in", "net.in", "org.in", "firm.in", "gen.in", "ind.in", "ac.in", "edu.in", "gov.in",
        "co.za", "org.za", "net.za", "gov.za", "ac.za",
        "com.mx", "org.mx", "gob.mx", "edu.mx",
        "com.ar", "org.ar", "gob.ar",
        "com.tr", "net.tr", "org.tr", "gov.tr", "edu.tr",
        "co.il", "org.il", "net.il", "ac.il", "gov.il",
        "com.sg", "net.sg", "org.sg", "edu.sg", "gov.sg",
        "com.my", "net.my", "org.my", "edu.my", "gov.my",
        "co.id", "or.id", "ac.id", "go.id", "web.id",
        "co.th", "in.th", "or.th", "ac.th", "go.th",
        "com.vn", "net.vn", "org.vn", "edu.vn", "gov.vn",
        "com.ph", "net.ph", "org.ph",
        "com.pk", "net.pk", "org.pk",
        "com.eg", "com.sa", "com.ua", "net.ua", "org.ua",
        "com.pl", "net.pl", "org.pl",
        "com.es", "org.es", "gob.es",
        "co.at", "or.at", "gv.at", "ac.at",
        "com.gr", "com.pt", "com.co", "com.pe", "com.ve", "com.uy", "com.ec", "com.ng", "com.gh", "co.ke",
    )

    /** Endungen ohne Ziel im Netz (Rückwärtsauflösung, lokale Namen): nie eine „neue Domain“. */
    val OHNE_ZIEL: Set<String> = setOf("arpa", "local", "localhost", "localdomain", "internal", "lan", "home")

    private const val ZWEI = 2
    private const val DREI = 3

    /** Registrierbare Domain von [name]; `null` = kein Hostname (leer, Adresse, ein Label, lokal). */
    fun domain(name: String): String? {
        val labels = Netzverkehr.name(name)?.takeIf { Adressen.normal(it) == null }?.split('.')
            ?.takeIf { l -> l.size >= ZWEI && l.none { it.isEmpty() } && l.last() !in OHNE_ZIEL }
            ?: return null
        val zwei = labels.takeLast(ZWEI).joinToString(".")
        return if (labels.size >= DREI && zwei in MEHRTEILIG) labels.takeLast(DREI).joinToString(".") else zwei
    }
}

/** Ein Netz `a.b.c.d/n` bzw. `x:y::/n` als Bitfolge der Basis und Präfixlänge ([Adressen.netz]). */
class Adressnetz(internal val bits: BooleanArray, internal val laenge: Int)

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Adressen ohne `java.net`** (`:kern` kennt nur die Stdlib). `:geraet` liefert
 * `InetAddress.getHostAddress()` – IPv4 als `1.2.3.4` (auch für Ziele eines IPv6-Sockets: libcore wandelt
 * `::ffff:1.2.3.4` in eine `Inet4Address` zurück), IPv6 als volle Form `2606:4700:4700:0:0:0:0:1111`, ggf. mit
 * `%scope`. [normal] bringt alle Schreibweisen (auch `::` und eingebettetes IPv4) in **eine** Form: IPv4 ohne führende
 * Nullen, IPv6 mit acht Gruppen, klein, ohne führende Nullen; IPv4-gemappte IPv6-Adressen werden IPv4. Verglichen wird
 * nur im Speicher beim Stapel – gespeichert wird keine Adresse (E-14a).
 */
object Adressen {
    private const val GRUPPEN = 8
    private const val OKTETTE = 4
    private const val OKTETT_MAX = 255
    private const val GRUPPE_MAX = 0xFFFF
    private const val HEX = 16
    private const val GRUPPE_BITS = 16
    private const val OKTETT_BITS = 8
    private const val OKTETT_ZIFFERN = 3
    private const val GRUPPE_ZIFFERN = 4
    private const val GEMAPPT = "0:0:0:0:0:ffff:"

    /** Einheitliche Form einer Adresse; `null` = keine IPv4-/IPv6-Adresse. */
    fun normal(roh: String): String? {
        val a = roh.trim().removePrefix("/").substringBefore('%').lowercase()
        if (a.isEmpty()) return null
        return if (':' in a) ipv6(a) else ipv4(a)
    }

    /** Ein Netz `a.b.c.d/n` bzw. `x:y::/n` (ohne Länge: genau die Adresse); `null` = kein Netz. */
    @Suppress("ReturnCount") // keine Adresse, keine Länge – je ein früher Ausstieg
    fun netz(text: String): Adressnetz? {
        val bits = normal(text.substringBefore('/'))?.let(::bits) ?: return null
        val laenge = if ('/' in text) text.substringAfter('/').toIntOrNull() ?: return null else bits.size
        return Adressnetz(bits, laenge).takeIf { laenge in 0..bits.size }
    }

    /** Liegt die Adresse [roh] im Netz [netz]? Verschiedene Familien liegen nie ineinander. */
    fun imNetz(roh: String, netz: Adressnetz): Boolean {
        val a = normal(roh)?.let(::bits) ?: return false
        return a.size == netz.bits.size && (0 until netz.laenge).all { a[it] == netz.bits[it] }
    }

    /** Bitfolge einer Adresse in der Form von [normal] (IPv4 32, IPv6 128 Bit). */
    private fun bits(normal: String): BooleanArray {
        val werte = if (':' in normal) {
            normal.split(':').map { it.toInt(HEX) to GRUPPE_BITS }
        } else {
            normal.split('.').map { it.toInt() to OKTETT_BITS }
        }
        return werte.flatMap { (w, n) -> (n - 1 downTo 0).map { (w shr it) and 1 == 1 } }.toBooleanArray()
    }

    private fun ipv4(a: String): String? {
        val teile = a.split('.')
        if (teile.size != OKTETTE || teile.any { !oktettform(it) }) return null
        val zahlen = teile.map { it.toInt() }
        return zahlen.takeIf { z -> z.all { it in 0..OKTETT_MAX } }?.joinToString(".")
    }

    /** Ein bis drei Ziffern. */
    private fun oktettform(t: String): Boolean = t.length in 1..OKTETT_ZIFFERN && t.all(Char::isDigit)

    @Suppress("ReturnCount", "CyclomaticComplexMethod") // jede Formverletzung endet sofort mit „keine Adresse“
    private fun ipv6(a: String): String? {
        var text = a
        var eingebettet: List<String> = emptyList()
        // Eingebettetes IPv4 am Ende („::ffff:1.2.3.4“) ⇒ zwei Gruppen.
        val letzte = text.substringAfterLast(':')
        if ('.' in letzte) {
            val v4 = ipv4(letzte) ?: return null
            val o = v4.split('.').map { it.toInt() }
            eingebettet = o.chunked(2) { (h, l) -> (h shl OKTETT_BITS or l).toString(HEX) }
            text = text.substringBeforeLast(':') + ":"
            if (!text.endsWith("::")) text = text.dropLast(1)
        }
        val doppelt = text.split("::")
        if (doppelt.size > 2) return null
        fun gruppen(t: String): List<String>? =
            if (t.isEmpty()) {
                emptyList()
            } else {
                t.split(':').takeIf { g -> g.all { it.length in 1..GRUPPE_ZIFFERN } }
            }
        val vorn = gruppen(doppelt[0]) ?: return null
        val hinten = (if (doppelt.size == 2) gruppen(doppelt[1]) else emptyList()) ?: return null
        val belegt = vorn.size + hinten.size + eingebettet.size
        val alle = if (doppelt.size == 2) {
            if (belegt >= GRUPPEN) return null
            vorn + List(GRUPPEN - belegt) { "0" } + hinten + eingebettet
        } else {
            vorn + eingebettet
        }
        if (alle.size != GRUPPEN) return null
        val werte = alle.map { g -> g.toIntOrNull(HEX)?.takeIf { it in 0..GRUPPE_MAX } ?: return null }
        val form = werte.joinToString(":") { it.toString(HEX) }
        // IPv4-gemappt (::ffff:a.b.c.d) ist eine IPv4-Adresse.
        if (form.startsWith(GEMAPPT)) {
            return werte.takeLast(2).flatMap { listOf(it shr OKTETT_BITS, it and OKTETT_MAX) }.joinToString(".")
        }
        return form
    }
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): bekannte öffentliche DNS-Dienste** – feste Liste im Code (E-7: kein Import,
 * keine Cloud, keine Bewertung von Domains). [text] ist das Etikett in Meldung und Nutzlast (`dienst`); Eigennamen
 * lauten in beiden Sprachen gleich, [UNBEKANNT] wird übersetzt. [netze] sind Adressen bzw. Netze, die **nur** DNS
 * dienen (Anycast der Resolver und die eigenen DoH-Endpunkte); [namen] DoH-/DoT-Hostnamen (genau oder Unterdomäne).
 *
 * Quellen (abgerufen und mit `dig`/`curl` geprüft 25.10.2026; Teilbericht §2.4):
 * * Google Public DNS – developers.google.com/speed/public-dns/docs/using, …/docs/doh, …/docs/dns-over-tls,
 *   …/docs/dns64 (8.8.8.8, 8.8.4.4, 2001:4860:4860::8888/::8844, DNS64 ::6464/::64; `dns.google`,
 *   `dns64.dns.google`). Nur genaue Adressen – 2001:4860::/32 ist Googles ganzes Netz.
 * * Cloudflare – developers.cloudflare.com/1.1.1.1/ip-addresses/, …/encryption/dns-over-https/make-api-requests/,
 *   …/encryption/dns-over-tls/ (1.1.1.1/1.0.0.1, Malware 1.1.1.2/1.0.0.2, Familie 1.1.1.3/1.0.0.3,
 *   2606:4700:4700::1111/1001/1112/1002/1113/1003, DNS64 ::64/::6400; `cloudflare-dns.com` samt `security.`/`family.`,
 *   `mozilla.`/`chrome.` (Browser), `one.one.one.one`). Die Adressen von `cloudflare-dns.com` (104.16.248.249 …) und
 *   der Browser-Namen (162.159.61.x, 172.64.41.x) sind allgemeines Cloudflare-CDN – **nur über den Namen** erkannt.
 * * Quad9 – quad9.net/service/service-addresses-and-features, docs.quad9.net/services/ (9.9.9.0/24,
 *   149.112.112.0/24, 2620:fe::/48 dienen nur DNS; `dns.quad9.net`, `dns9`–`dns12.quad9.net`).
 * * OpenDNS/Cisco Umbrella – opendns.com/setupguide, docs.umbrella.com „Point your DNS to Cisco“, cisco.com „Configure
 *   DoH“ (208.67.222.222/208.67.220.220, FamilyShield .123, 2620:119:35::35/::123, 2620:119:53::53/::123; DoH-Endpunkte
 *   146.112.41.0/24 und 2620:119:fc::/48; `doh.opendns.com`, `doh.familyshield.opendns.com`, `doh.umbrella.com`).
 * * AdGuard DNS – adguard-dns.io/kb/general/dns-providers/ (94.140.14.0/24, 94.140.15.0/24, 2a10:50c0::ad1:ff/ad2:ff/
 *   bad1:ff/bad2:ff/1:ff/2:ff/ded:ff; `adguard-dns.com` mit `dns.`/`family.`/`unfiltered.`/`d.`, alt
 *   `dns.adguard.com`).
 * * NextDNS – help.nextdns.io „What is anycast and ultralow“ (Anycast 45.90.28.0/22,
 *   2a07:a8c0::/33, 2a07:a8c1::/33; `dns.nextdns.io` samt `<id>.`/`chromium.`/`firefox.`, `dns1`/`dns2.nextdns.io`).
 *   „Ultralow“ wechselt auf Unicast-Server – nur über den Namen erkennbar.
 * * CleanBrowsing – cleanbrowsing.org/filters/ (Security 185.228.168.9/185.228.169.9, 2a0d:2a00:1::2/2::2; Adult
 *   185.228.168.10/185.228.169.11, ::1; Family 185.228.168.168/185.228.169.168, 2a0d:2a00:1::/2::;
 *   `doh.cleanbrowsing.org`, `security-`/`adult-`/`family-filter-dns.cleanbrowsing.org`).
 * * DNS.SB – dns.sb, dns.sb/doh/, dns.sb/dot/ (185.222.222.222, 45.11.45.11, 2a09::, 2a11::; `doh.dns.sb`, `doh.sb`,
 *   `dot.sb`, `dns.sb`). Die Webseite liegt auf denselben Adressen.
 * * Mullvad DNS – mullvad.net/help/dns-over-https-and-dns-over-tls (194.242.2.0/24, 2a07:e340::2–::6/::9;
 *   `dns.mullvad.net` mit `adblock.`/`base.`/`extended.`/`family.`/`all.`). Laut Mullvad am 2.11.2026 abgeschaltet.
 * * Control D – docs.controld.com/docs/free-dns (76.76.2.0/24, 76.76.10.0/24, 2606:1a40::/48, 2606:1a40:1::/48;
 *   `controld.com` mit `freedns.`/`dns.`).
 * * DNS4EU – joindns4.eu/for-public (86.54.11.0/24, 2a13:1001::86:54:11:0/112; `joindns4.eu`).
 *
 * Unvollständig mit Absicht (Grenze, auch in der Oberfläche): kleinere Dienste, eigene Resolver und DoH über fremde
 * Adressen fehlen. Auf 8.8.8.8, 1.1.1.1 und den DNS.SB-Adressen liegt auf 443 auch die Webseite des Dienstes – deshalb
 * ist eine Verbindung dorthin **mit** vorheriger DNS-Anfrage nur ein Hinweis.
 */
enum class Dohdienst(
    val kurz: String,
    val text: String,
    netze: List<String> = emptyList(),
    val namen: List<String> = emptyList(),
) {
    GOOGLE(
        "g", "Google Public DNS",
        listOf(
            "8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844", "2001:4860:4860::6464",
            "2001:4860:4860::64",
        ),
        listOf("dns.google", "dns.google.com"),
    ),
    CLOUDFLARE(
        "c", "Cloudflare",
        listOf(
            "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2", "1.1.1.3", "1.0.0.3", "2606:4700:4700::1111",
            "2606:4700:4700::1001", "2606:4700:4700::1112", "2606:4700:4700::1002", "2606:4700:4700::1113",
            "2606:4700:4700::1003", "2606:4700:4700::64", "2606:4700:4700::6400",
        ),
        listOf("cloudflare-dns.com", "one.one.one.one"),
    ),
    QUAD9(
        "q", "Quad9",
        listOf("9.9.9.0/24", "149.112.112.0/24", "2620:fe::/48"),
        listOf("dns.quad9.net", "dns9.quad9.net", "dns10.quad9.net", "dns11.quad9.net", "dns12.quad9.net"),
    ),
    OPENDNS(
        "o", "OpenDNS",
        listOf(
            "208.67.222.222", "208.67.220.220", "208.67.222.123", "208.67.220.123", "2620:119:35::35",
            "2620:119:53::53", "2620:119:35::123", "2620:119:53::123", "146.112.41.0/24", "2620:119:fc::/48",
        ),
        listOf("doh.opendns.com", "doh.familyshield.opendns.com", "doh.umbrella.com"),
    ),
    ADGUARD(
        "a", "AdGuard DNS",
        listOf(
            "94.140.14.0/24", "94.140.15.0/24", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff", "2a10:50c0::bad1:ff",
            "2a10:50c0::bad2:ff", "2a10:50c0::1:ff", "2a10:50c0::2:ff", "2a10:50c0::ded:ff",
        ),
        listOf("adguard-dns.com", "dns.adguard.com", "dns-family.adguard.com", "dns-unfiltered.adguard.com"),
    ),
    NEXTDNS(
        "n", "NextDNS",
        listOf("45.90.28.0/22", "2a07:a8c0::/33", "2a07:a8c1::/33"),
        listOf("dns.nextdns.io", "dns1.nextdns.io", "dns2.nextdns.io"),
    ),
    CLEANBROWSING(
        "b", "CleanBrowsing",
        listOf(
            "185.228.168.9", "185.228.169.9", "185.228.168.10", "185.228.169.11", "185.228.168.168", "185.228.169.168",
            "2a0d:2a00:1::", "2a0d:2a00:2::", "2a0d:2a00:1::1", "2a0d:2a00:2::1", "2a0d:2a00:1::2", "2a0d:2a00:2::2",
        ),
        listOf(
            "doh.cleanbrowsing.org", "family-filter-dns.cleanbrowsing.org", "adult-filter-dns.cleanbrowsing.org",
            "security-filter-dns.cleanbrowsing.org",
        ),
    ),
    DNS_SB(
        "s", "DNS.SB",
        listOf("185.222.222.222", "45.11.45.11", "2a09::", "2a11::"),
        listOf("doh.dns.sb", "doh.sb", "dot.sb", "dns.sb"),
    ),
    MULLVAD(
        "m", "Mullvad DNS",
        listOf(
            "194.242.2.0/24", "2a07:e340::2", "2a07:e340::3", "2a07:e340::4", "2a07:e340::5", "2a07:e340::6",
            "2a07:e340::9",
        ),
        listOf("dns.mullvad.net", "doh.mullvad.net"),
    ),
    CONTROLD(
        "d", "Control D",
        listOf("76.76.2.0/24", "76.76.10.0/24", "2606:1a40::/48", "2606:1a40:1::/48"),
        listOf("freedns.controld.com", "dns.controld.com"),
    ),
    DNS4EU(
        "e", "DNS4EU",
        listOf("86.54.11.0/24", "2a13:1001::86:54:11:0/112"),
        listOf(
            "protective.joindns4.eu", "unfiltered.joindns4.eu", "child.joindns4.eu", "noads.joindns4.eu",
            "child-noads.joindns4.eu",
        ),
    ),

    /** DNS-over-TLS zu einer Adresse außerhalb der Liste (Port 853 allein ist schon das Merkmal). */
    UNBEKANNT("u", "unbekannter Dienst"),
    ;

    /** Die Netze, vorab zerlegt. */
    private val netz: List<Adressnetz> = netze.mapNotNull(Adressen::netz)

    /** Liegt die Adresse [roh] in einem Netz dieses Dienstes? */
    fun enthaelt(roh: String): Boolean = netz.any { Adressen.imNetz(roh, it) }

    companion object {
        fun zu(kurz: String?): Dohdienst? = entries.firstOrNull { it.kurz == kurz }

        /** Etikett → Dienst (Nutzlast `dienst`). */
        fun ausText(text: String?): Dohdienst? = entries.firstOrNull { it.text == text }

        /** Der Dienst einer Adresse; `null` = nicht in der Liste. */
        fun zuAdresse(roh: String): Dohdienst? {
            if (Adressen.normal(roh) == null) return null
            return entries.firstOrNull { it.enthaelt(roh) }
        }

        /** Der Dienst eines DoH-/DoT-Hostnamens (genau oder als Unterdomäne); `null` = keiner. */
        fun zuName(roh: String): Dohdienst? {
            val n = Netzverkehr.name(roh) ?: return null
            return entries.firstOrNull { d -> d.namen.any { h -> n == h || n.endsWith(".$h") } }
        }
    }
}
