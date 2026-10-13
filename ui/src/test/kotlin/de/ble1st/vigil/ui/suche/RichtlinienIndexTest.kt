package de.ble1st.vigil.ui.suche

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Zuordnung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reine JVM-Tests von Bewertung, Fuzzy, Filtern und Sortierung mit einem kleinen Handindex. */
class RichtlinienIndexTest {
    private fun e(
        id: String,
        titel: String,
        zuordnung: Zuordnung = Zuordnung.ALLTAG,
        stichwoerter: List<String> = emptyList(),
        beschreibung: String = "",
        api: String = "",
        aussperr: Boolean = false,
    ) = SuchEintrag(KatalogId(id), zuordnung, aussperr, titel, beschreibung, "Gruppe", stichwoerter, api)

    private val index = RichtlinienIndex(
        listOf(
            e("bluetooth_sharing", "Bluetooth-Teilen sperren", api = "UserManager.DISALLOW_BLUETOOTH_SHARING"),
            e("bluetooth", "Bluetooth sperren", stichwoerter = listOf("funk")),
            e("camera_dpm", "Kamera sperren", stichwoerter = listOf("camera", "fotos"), aussperr = true),
            e("usb_otg", "Wechseldatenträger sperren", Zuordnung.EINZELSCHALTER, listOf("usb", "otg")),
            e("debugging", "USB-Debugging (adb) sperren", Zuordnung.EXPERTE, listOf("adb", "entwickler")),
            e("cellular_2g", "2G sperren", Zuordnung.FESTUNG, listOf("gsm")),
            e("nur_text", "Zeitzone", beschreibung = "Kamera wird hier nur erwähnt"),
        ),
    )
    private val stand = Richtlinienstand(sollAn = true, weichtAb = false, unterstuetzt = true)

    private fun ids(text: String, z: Suchzustand = Suchzustand(), s: (KatalogId) -> Richtlinienstand = { stand }) =
        index.suche(z.copy(text = text), s).map { it.id.wert }

    @Test
    fun `leere und einzeichen Anfrage liefert Katalogreihenfolge`() {
        val alle = ids("")
        assertEquals(7, alle.size)
        assertEquals("bluetooth_sharing", alle.first())
        assertEquals(alle, ids("k"))
    }

    @Test
    fun `exakte Kennung steht zuerst und kuerzerer Titel vor laengerem`() {
        assertEquals("bluetooth", ids("bluetooth").first())
        assertEquals("bluetooth", ids("BLUETOOTH").first())
        assertEquals(listOf("bluetooth", "bluetooth_sharing"), ids("bluetooth"))
        assertEquals("bluetooth_sharing", ids("bluetooth_sharing").first())
        assertEquals("bluetooth_sharing", ids("bluetooth sharing").first())
    }

    @Test
    fun `Stichwort, Android-Schluessel und Beschreibung treffen mit Rangfolge`() {
        assertEquals("debugging", ids("adb").first())
        assertEquals("cellular_2g", ids("2g").first())
        assertEquals(listOf("cellular_2g"), ids("gsm"))
        assertEquals("bluetooth_sharing", ids("no_bluetooth_sharing").first())
        // Titel (camera_dpm) vor Beschreibung (nur_text).
        assertEquals(listOf("camera_dpm", "nur_text"), ids("kamera"))
        assertEquals("nur_text", ids("erwähnt").single())
    }

    @Test
    fun `BF-05 - adb findet nicht das Stichwort adblock, adblock selbst aber schon`() {
        val dns = e("private_dns_enforced", "Privates DNS erzwingen", stichwoerter = listOf("dns", "adblock"))
        val eigener = RichtlinienIndex(listOf(dns, e("debugging", "USB-Debugging (adb) sperren")))
        fun finde(text: String) = eigener.suche(Suchzustand(text = text)) { stand }.map { it.id.wert }
        assertEquals(listOf("debugging"), finde("adb"))
        assertEquals(listOf("private_dns_enforced"), finde("adblock"))
        assertEquals(listOf("private_dns_enforced"), finde("adbl"))
    }

    @Test
    fun `Fuzzy ab fuenf Zeichen mit Abstand eins, kuerzer nur Praefix`() {
        assertEquals("bluetooth", ids("bluetoth").first())
        assertEquals("camera_dpm", ids("kammera").first())
        assertTrue(ids("kamer").contains("camera_dpm"))
        // Vier Zeichen: kein Fuzzy („kmra“ ist keine Teilfolge, „bluu“ kein Präfix).
        assertTrue(ids("bluu").isEmpty())
        assertTrue(ids("xyz").isEmpty())
        // Abstand zwei trifft nicht.
        assertTrue(ids("kammmera").isEmpty())
    }

    @Test
    fun `Teilstring trifft Komposita ab drei Zeichen`() {
        assertEquals("usb_otg", ids("datentraeger").first())
        assertEquals("usb_otg", ids("wechsel").first())
        assertEquals("usb_otg", ids("traeger").first())
    }

    @Test
    fun `alle Woerter muessen treffen und Stoppwort allein ist gedaempft`() {
        assertEquals(listOf("bluetooth_sharing"), ids("bluetooth teilen"))
        assertTrue(ids("bluetooth kamera").isEmpty())
        // „sperren“ steht in sechs Titeln: allein trotzdem alle, aber nie vor einem echten Treffer.
        assertEquals(6, ids("sperren").size)
        assertEquals(listOf("bluetooth", "bluetooth_sharing"), ids("sperren bluetooth"))
    }

    @Test
    fun `Filter Gruppe, Soll, Abweichung, Aussperr und nicht unterstuetzt`() {
        val s: (KatalogId) -> Richtlinienstand = { id ->
            when (id.wert) {
                "camera_dpm" -> stand.copy(weichtAb = true)
                "bluetooth" -> stand.copy(sollAn = false)
                "usb_otg" -> stand.copy(unterstuetzt = false)
                else -> stand
            }
        }
        assertEquals(listOf("cellular_2g"), ids("", Suchzustand(gruppen = setOf(Zuordnung.FESTUNG)), s))
        assertEquals(listOf("bluetooth"), ids("", Suchzustand(soll = SollFilter.AUS), s))
        assertEquals(6, ids("", Suchzustand(soll = SollFilter.AN), s).size)
        assertEquals(listOf("camera_dpm"), ids("", Suchzustand(nurAbweichend = true), s))
        assertEquals(listOf("camera_dpm"), ids("", Suchzustand(nurAussperrRelevant = true), s))
        assertEquals(listOf("usb_otg"), ids("", Suchzustand(nurNichtUnterstuetzt = true), s))
        // Ohne Filter bleibt die nicht unterstützte ID sichtbar.
        assertTrue(ids("usb", Suchzustand(), s).contains("usb_otg"))
        // Kombination Text x Filter.
        assertEquals(listOf("camera_dpm"), ids("kamera", Suchzustand(nurAbweichend = true), s))
        assertTrue(ids("bluetooth", Suchzustand(nurAbweichend = true), s).isEmpty())
    }

    @Test
    fun `Sortierung ist deterministisch und Teilmenge des Index`() {
        val a = ids("sperren")
        assertEquals(a, ids("sperren"))
        assertTrue(a.all { it in ids("") })
    }

    @Test
    fun `Zustandsflags`() {
        assertFalse(Suchzustand().aktiv)
        assertFalse(Suchzustand(text = "a").aktiv)
        assertTrue(Suchzustand(text = "2g").anfrageAktiv)
        assertTrue(Suchzustand(nurAbweichend = true).aktiv)
        assertEquals(Suchzustand(text = "x"), Suchzustand(text = "x", nurAbweichend = true).ohneFilter())
        assertEquals(
            SollFilter.EGAL,
            Suchzustand(soll = SollFilter.AN).sollUmschalten(SollFilter.AN).soll,
        )
    }

    @Test
    fun `API-Namen werden zu Android-Schluesseln und Methoden`() {
        assertEquals(
            listOf("no_config_location"),
            ApiNamen.restriktionen("DevicePolicyManager.setLocationEnabled, UserManager.DISALLOW_CONFIG_LOCATION"),
        )
        assertEquals(
            listOf("setLocationEnabled"),
            ApiNamen.methoden("DevicePolicyManager.setLocationEnabled, UserManager.DISALLOW_CONFIG_LOCATION"),
        )
        assertTrue(ApiNamen.methoden("App-Logik (Gerätemerker), DevicePolicyManager.reboot").contains("reboot"))
        assertTrue(
            ApiNamen.methoden("Keyguard-Bit KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS")
                .contains("KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS"),
        )
        assertTrue(ApiNamen.restriktionen("App-Logik (Gerätemerker), USB-Restriktion beim Sperren").isEmpty())
    }
}
