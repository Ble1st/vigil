package de.ble1st.vigil.kern.modell

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Anzeige auf dem Sperrbildschirm (0.9.7, Offen 22): Regeln, Grenzen und „nie der Klartext“. */
class AnzeigetexteTest {
    @Test
    fun `leer ist gueltig - Systemstandard`() {
        assertNull(Anzeigetexte.mangelName(""))
        assertNull(Anzeigetexte.mangelText(""))
        assertNull(Einstellwerte().mangel())
    }

    @Test
    fun `Name - Grenze 60 Zeichen, 61 ist zu lang`() {
        assertNull(Anzeigetexte.mangelName("x".repeat(60)))
        assertEquals(Anzeigemangel.ZU_LANG, Anzeigetexte.mangelName("x".repeat(61)))
    }

    @Test
    fun `Text - Grenze 200 Zeichen, 201 ist zu lang, Zeilenumbrueche zaehlen mit`() {
        assertNull(Anzeigetexte.mangelText("x".repeat(200)))
        assertEquals(Anzeigemangel.ZU_LANG, Anzeigetexte.mangelText("x".repeat(201)))
        // 99 + \n + 99 + \n + 1 = 201 Zeichen in 3 Zeilen
        assertEquals(Anzeigemangel.ZU_LANG, Anzeigetexte.mangelText("a".repeat(99) + "\n" + "b".repeat(99) + "\nc"))
        assertNull(Anzeigetexte.mangelText("a".repeat(99) + "\n" + "b".repeat(98) + "\nc"))
    }

    @Test
    fun `Laenge zaehlt Unicode-Zeichen, ein Emoji ist eines`() {
        val emoji = "😀" // 😀 = zwei UTF-16-Einheiten, ein Zeichen
        assertEquals(1, Anzeigetexte.zeichen(emoji))
        assertNull(Anzeigetexte.mangelName(emoji.repeat(60)))
        assertEquals(Anzeigemangel.ZU_LANG, Anzeigetexte.mangelName(emoji.repeat(61)))
    }

    @Test
    fun `Name - Zeilenumbrueche und Steuerzeichen sind abgelehnt`() {
        listOf("a\nb", "a\rb", "a\tb", "a\u0000b", "a\u0007b", "a\u001Bb", "a\u007Fb", "a\u0085b").forEach {
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName(it), it)
        }
    }

    @Test
    fun `Text - Zeilenumbruch erlaubt, andere Steuerzeichen nicht`() {
        assertNull(Anzeigetexte.mangelText("a\nb"))
        listOf("a\tb", "a\u0000b", "a\u0007b", "a\u001Bb", "a\u007Fb").forEach {
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelText(it), it)
        }
    }

    @Test
    fun `Format- Trenn- und Privatzeichen sind nicht druckbar, der Joiner der Emoji-Sequenzen schon`() {
        // Richtungsumkehr (RLO), Null-Breite-Leerzeichen, Zeilen-/Absatztrenner, Privatnutzung, nicht zugewiesen, BOM
        listOf("‮", "​", " ", " ", "", "﻿", "⁦", "͸").forEach {
            val u = "U+" + it.codePointAt(0).toString(16)
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("a${it}b"), u)
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelText("a${it}b"))
        }
        // unpaariges Ersatzzeichen
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("a\uD83Db"))
        // Familie = Person ZWJ Person …
        val familie = "👨‍👩‍👧"
        assertNull(Anzeigetexte.mangelName(familie))
    }

    @Test
    fun `Umlaute, Leerzeichen innen und gaengige Satzzeichen sind erlaubt`() {
        assertNull(Anzeigetexte.mangelName("Familie Müller & Söhne – Köln (Süd)"))
        assertNull(Anzeigetexte.mangelText("Gefunden? Bitte melden:\n+49 170 1234567"))
    }

    @Test
    fun `Text - hoechstens 3 Zeilen`() {
        assertNull(Anzeigetexte.mangelText("1\n2\n3"))
        assertEquals(Anzeigemangel.ZEILEN, Anzeigetexte.mangelText("1\n2\n3\n4"))
        // Leerzeilen in der Mitte zaehlen als Zeilen
        assertEquals(Anzeigemangel.ZEILEN, Anzeigetexte.mangelText("1\n\n\n4"))
    }

    @Test
    fun `bereinigt - trimmt, normalisiert Zeilenenden und entfernt Leerzeilen am Rand`() {
        assertEquals("Name", Anzeigetexte.bereinigtName("  Name \t"))
        assertEquals("a\nb", Anzeigetexte.bereinigtText("\n\n  a  \r\n b \r\n\n"))
        assertEquals("a\n\nb", Anzeigetexte.bereinigtText("a\r\n\r\nb"))
        assertEquals("a\nb", Anzeigetexte.bereinigtText("a\rb"))
    }

    @Test
    fun `nicht bereinigte Werte werden als Mangel gemeldet, nie still uebernommen`() {
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelName(" a"))
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelName("a "))
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelText("a \nb"))
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelText("a\r\nb"))
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelText("\na"))
    }

    @Test
    fun `Vermerk - nie der Klartext, nur Laenge und Pruefwert`() {
        assertEquals("leer", Anzeigetexte.vermerk(""))
        val v = Anzeigetexte.vermerk("Familie Muster")
        assertFalse(v.contains("Muster"))
        assertTrue(v.startsWith("Länge 14 ‹"))
        assertEquals(v, Anzeigetexte.vermerk("Familie Muster"))
        assertNotEquals(v, Anzeigetexte.vermerk("Familie Muster2"))
        // 16 Hex-Zeichen wie bei Kennungen und Konten
        assertTrue(Regex("Länge 14 ‹[0-9a-f]{16}›").matches(v))
    }

    @Test
    fun `Einstellwerte - Mangel, betroffene IDs und toString ohne Klartext`() {
        val w = Einstellwerte(organisationsname = "Geheim GmbH", sperrbildschirmText = "Bitte Geheimnis zurückgeben")
        assertNull(w.mangel())
        assertEquals(Wertmangel.ORGANISATIONSNAME, Einstellwerte(organisationsname = "a\nb").mangel())
        assertEquals(Wertmangel.SPERRBILDSCHIRM_TEXT, Einstellwerte(sperrbildschirmText = "1\n2\n3\n4").mangel())
        assertEquals(
            setOf(Einstellwerte.ORGANISATIONSNAME_ID),
            Einstellwerte().betroffen(Einstellwerte(organisationsname = "X")),
        )
        assertEquals(
            setOf(Einstellwerte.SPERRBILDSCHIRM_ID),
            Einstellwerte().betroffen(Einstellwerte(sperrbildschirmText = "X")),
        )
        assertEquals(emptySet<KatalogId>(), w.betroffen(w))
        val s = w.toString()
        assertFalse(s.contains("Geheim"), s)
        assertTrue(s.contains("Länge 11"), s)
        assertEquals(" · Organisationsname ${Anzeigetexte.vermerk("Neu")}", w.copy(organisationsname = "Neu").let {
            w.anzeigevermerk(it)
        })
        assertEquals("", w.anzeigevermerk(w))
        assertFalse(w.anzeigevermerk(w.copy(sperrbildschirmText = "Neuer Text")).contains("Neuer Text"))
    }

    @Test
    fun `Anzeige-IDs stehen nicht in IDS der Maßnahmenwerte-Seite und sind Katalog-IDs`() {
        assertTrue(Einstellwerte.ANZEIGE_IDS.none { it in Einstellwerte.IDS })
        assertTrue(Einstellwerte.ANZEIGE_IDS.all { de.ble1st.vigil.kern.katalog.Katalog.finde(it) != null })
        assertTrue(Einstellwerte().anzeigeLeer(Einstellwerte.ORGANISATIONSNAME_ID))
        assertFalse(Einstellwerte(organisationsname = "a").anzeigeLeer(Einstellwerte.ORGANISATIONSNAME_ID))
        assertFalse(Einstellwerte(sperrbildschirmText = "a").anzeigeLeer(Einstellwerte.SPERRBILDSCHIRM_ID))
    }

    @Test
    fun `B-04 - NFC - zerlegt und zusammengesetzt ergeben denselben Wert`() {
        val zerlegt = "Mu\u0308ller"
        assertEquals("M\u00FCller", Anzeigetexte.bereinigtName(zerlegt))
        assertEquals("M\u00FCller", Anzeigetexte.bereinigtText(zerlegt))
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelName(zerlegt))
        assertNull(Anzeigetexte.mangelName(Anzeigetexte.bereinigtName(zerlegt)))
        assertEquals(
            Anzeigetexte.vermerk(Anzeigetexte.bereinigtName(zerlegt)),
            Anzeigetexte.vermerk(Anzeigetexte.bereinigtName("M\u00FCller")),
        )
    }

    @Test
    fun `B-04 - innere Leerraum-Varianten werden zu U+0020`() {
        assertEquals("a b c d", Anzeigetexte.bereinigtName("a\u00A0b\u2003c\u3000d"))
        assertEquals("a b\nc d", Anzeigetexte.bereinigtText("a\u00A0b\r\nc\u2003d"))
        assertEquals(Anzeigemangel.NICHT_BEREINIGT, Anzeigetexte.mangelName("a\u3000b"))
    }

    @Test
    fun `B-03 - unsichtbare Leerglyphen sind abgelehnt`() {
        listOf(0x2800, 0x3164, 0xFFA0, 0x115F, 0x1160, 0x034F, 0x17B4, 0x17B5, 0x180B, 0x180C, 0x180D).forEach {
            val u = "U+" + it.toString(16)
            val z = String(Character.toChars(it))
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName(z.repeat(60)), u)
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("a${z}b"), u)
            assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelText("a${z}b"), u)
        }
    }

    @Test
    fun `B-03 - ein nichtleerer Text braucht ein sichtbares Zeichen`() {
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("\u200D"))
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("\u0301"))
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelText("\u0301\n\u0301"))
        assertNull(Anzeigetexte.mangelName("\u0301a"))
    }

    @Test
    fun `B-03 - der Joiner steht nur zwischen zwei Zeichen`() {
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("\u200Da"))
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("a\u200D"))
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("a\u200D\u200Db"))
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("a \u200D b"))
        // Regenbogenflagge: Flagge, Variation Selector-16, ZWJ, Regenbogen
        assertNull(Anzeigetexte.mangelName("\uD83C\uDFF3\uFE0F\u200D\uD83C\uDF08"))
    }

    @Test
    fun `B-04 - Combining Marks sind je Zeichen begrenzt`() {
        val marke = "\u0301"
        assertNull(Anzeigetexte.mangelName("x" + marke.repeat(Anzeigetexte.MARKEN_MAX)))
        assertEquals(Anzeigemangel.ZEICHEN, Anzeigetexte.mangelName("x" + marke.repeat(Anzeigetexte.MARKEN_MAX + 1)))
        // die Folge zaehlt je Basiszeichen neu
        assertNull(Anzeigetexte.mangelName(("x" + marke.repeat(Anzeigetexte.MARKEN_MAX)).repeat(3)))
    }

    @Test
    fun `B-08 - kuerzen zerreisst weder Surrogate noch Zeichen mit Combining Marks`() {
        val emoji = "\uD83D\uDE00"
        assertEquals(emoji.repeat(3), Anzeigetexte.kuerzen(emoji.repeat(10), 3))
        assertEquals("ab", Anzeigetexte.kuerzen("ab", 5))
        // y + Marke bleibt zusammen: entweder ganz drin oder ganz draussen
        assertEquals("xy\u0301", Anzeigetexte.kuerzen("xy\u0301z", 3))
        assertEquals("x", Anzeigetexte.kuerzen("xy\u0301z", 2))
        assertEquals("", Anzeigetexte.kuerzen("xy", 0))
    }

    @Test
    fun `B-01 - tolerantes Lesen - gueltig wird bereinigt, ungueltig ist null`() {
        assertEquals("M\u00FCller", Anzeigetexte.gelesenerName(" Mu\u0308ller "))
        assertEquals("", Anzeigetexte.gelesenerName(""))
        assertNull(Anzeigetexte.gelesenerName("a\nb"))
        assertNull(Anzeigetexte.gelesenerName("x".repeat(61)))
        assertNull(Anzeigetexte.gelesenerText("1\n2\n3\n4"))
        assertEquals("a\nb", Anzeigetexte.gelesenerText("a \r\nb"))
    }

    @Test
    fun `B-07 - mitAenderungen uebernimmt nur die gegenueber der Basis geaenderten Felder`() {
        val basis = Einstellwerte()
        val aktuell = basis.copy(fehlversuchSchwelle = 3, organisationsname = "Neu")
        // Die Seite hat nur den Sperrbildschirm-Text angefasst; der Rest ihres Snapshots ist veraltet.
        val seite = basis.copy(sperrbildschirmText = "Text")
        val ergebnis = aktuell.mitAenderungen(basis, seite)
        assertEquals(aktuell.copy(sperrbildschirmText = "Text"), ergebnis)
        // ohne Aenderung bleibt alles beim aktuellen Stand
        assertEquals(aktuell, aktuell.mitAenderungen(basis, basis))
        // jedes Feld: ein geaendertes Feld der Seite gewinnt
        assertEquals(
            aktuell.copy(dnsHost = "dns.example.org"),
            aktuell.mitAenderungen(basis, basis.copy(dnsHost = "dns.example.org")),
        )
    }
}
