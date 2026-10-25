package de.ble1st.vigil.kern.auswertung

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** F-Netzprotokoll-Auswertung (1.1.0): registrierbare Domain, Adressen ohne `java.net`, feste Liste der DNS-Dienste. */
class NetzzieleTest {
    @Test
    fun `registrierbare Domain - letzte zwei Labels, mehrteilige Laender-Suffixe, keine Adressen und lokalen Namen`() {
        assertEquals("example.com", Registrierbar.domain("img.cdn.Example.COM."))
        assertEquals("example.com", Registrierbar.domain("example.com"))
        assertEquals("bbc.co.uk", Registrierbar.domain("news.bbc.co.uk"))
        assertEquals("abc.net.au", Registrierbar.domain("www.abc.net.au"))
        assertEquals("co.uk", Registrierbar.domain("co.uk"))
        // CDN- und Hosting-Unterdomänen zählen bewusst als eine Domain (kein Rauschen).
        assertEquals("cloudfront.net", Registrierbar.domain("d1234abcd.cloudfront.net"))
        assertEquals("amazonaws.com", Registrierbar.domain("s3.eu-central-1.amazonaws.com"))
        listOf("localhost", "drucker.local", "4.3.2.1.in-addr.arpa", "1.1.1.1", "2606:4700::1111", "", "einwort")
            .forEach { assertNull(Registrierbar.domain(it), it) }
    }

    @Test
    fun `Adressen - IPv4 und IPv6 in einer Form, gemappt wird IPv4, Muell ist keine Adresse`() {
        assertEquals("1.1.1.1", Adressen.normal("1.1.1.1"))
        assertEquals("1.1.1.1", Adressen.normal("/1.1.1.1"))
        assertEquals("2606:4700:4700:0:0:0:0:1111", Adressen.normal("2606:4700:4700::1111"))
        assertEquals("2606:4700:4700:0:0:0:0:1111", Adressen.normal("2606:4700:4700:0:0:0:0:1111"))
        assertEquals("2606:4700:4700:0:0:0:0:1111", Adressen.normal("2606:4700:4700:0000:0000:0000:0000:1111%wlan0"))
        assertEquals("8.8.8.8", Adressen.normal("::ffff:8.8.8.8"))
        assertEquals("8.8.8.8", Adressen.normal("0:0:0:0:0:ffff:808:808"))
        assertEquals("0:0:0:0:0:0:0:1", Adressen.normal("::1"))
        assertEquals("64:ff9b:0:0:0:0:101:101", Adressen.normal("64:ff9b::1.1.1.1"))
        listOf("1.1.1", "256.1.1.1", "1.1.1.1.1", "dns.google", ":::", "1::2::3", "12345::1", "", "1:2:3:4:5:6:7:8:9")
            .forEach { assertNull(Adressen.normal(it), it) }
    }

    @Test
    fun `Netze - Praefixlaenge, Familien getrennt`() {
        val quad9 = checkNotNull(Adressen.netz("9.9.9.0/24"))
        assertTrue(Adressen.imNetz("9.9.9.12", quad9))
        assertFalse(Adressen.imNetz("9.9.8.9", quad9))
        val next = checkNotNull(Adressen.netz("2a07:a8c0::/33"))
        assertTrue(Adressen.imNetz("2a07:a8c0:1234::1", next))
        assertFalse(Adressen.imNetz("2a07:a8c0:8000::1", next))
        assertFalse(Adressen.imNetz("9.9.9.9", next))
        assertNull(Adressen.netz("9.9.9.0/33"))
        assertNull(Adressen.netz("kein netz"))
    }

    @Test
    fun `DNS-Dienste - Adressen, Netze und Namen, nur genaue Google-Adressen, kein CDN von Cloudflare`() {
        assertEquals(Dohdienst.CLOUDFLARE, Dohdienst.zuAdresse("1.1.1.1"))
        assertEquals(Dohdienst.CLOUDFLARE, Dohdienst.zuAdresse("2606:4700:4700:0:0:0:0:1111"))
        assertEquals(Dohdienst.GOOGLE, Dohdienst.zuAdresse("8.8.4.4"))
        assertEquals(Dohdienst.QUAD9, Dohdienst.zuAdresse("149.112.112.12"))
        assertEquals(Dohdienst.NEXTDNS, Dohdienst.zuAdresse("45.90.30.123"))
        assertEquals(Dohdienst.ADGUARD, Dohdienst.zuAdresse("94.140.14.49"))
        assertEquals(Dohdienst.MULLVAD, Dohdienst.zuAdresse("194.242.2.4"))
        assertEquals(Dohdienst.CLEANBROWSING, Dohdienst.zuAdresse("2a0d:2a00:1::"))
        // Googles übriges Netz und das allgemeine Cloudflare-CDN (cloudflare-dns.com) sind kein DNS-Dienst.
        assertNull(Dohdienst.zuAdresse("2001:4860:4860::1"))
        assertNull(Dohdienst.zuAdresse("104.16.248.249"))
        assertNull(Dohdienst.zuAdresse("192.0.2.1"))
        assertNull(Dohdienst.zuAdresse("dns.google"))
        assertEquals(Dohdienst.GOOGLE, Dohdienst.zuName("dns.google."))
        assertEquals(Dohdienst.CLOUDFLARE, Dohdienst.zuName("mozilla.cloudflare-dns.com"))
        assertEquals(Dohdienst.CLOUDFLARE, Dohdienst.zuName("chrome.cloudflare-dns.com"))
        assertEquals(Dohdienst.NEXTDNS, Dohdienst.zuName("firefox.dns.nextdns.io"))
        assertEquals(Dohdienst.QUAD9, Dohdienst.zuName("dns11.quad9.net"))
        assertEquals(Dohdienst.OPENDNS, Dohdienst.zuName("doh.umbrella.com"))
        assertEquals(Dohdienst.ADGUARD, Dohdienst.zuName("family.adguard-dns.com"))
        // Webseiten der Dienste und fremde Namen sind keine DoH-Namen.
        listOf("www.quad9.net", "quad9.net", "www.cloudflare.com", "nextdns.io", "example.com", "google.com")
            .forEach { assertNull(Dohdienst.zuName(it), it) }
        // Jeder Dienst hat ein eindeutiges Kürzel und Etikett; jede Adresse der Liste ist gültig.
        assertEquals(Dohdienst.entries.size, Dohdienst.entries.map { it.kurz }.toSet().size)
        assertEquals(Dohdienst.entries.size, Dohdienst.entries.map { it.text }.toSet().size)
        Dohdienst.entries.forEach { d ->
            assertEquals(d, Dohdienst.zu(d.kurz))
            assertEquals(d, Dohdienst.ausText(d.text))
        }
    }
}
