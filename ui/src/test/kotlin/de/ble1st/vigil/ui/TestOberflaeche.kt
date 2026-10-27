package de.ble1st.vigil.ui

import android.net.Uri
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.frist.Fristantwort
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.frist.Fristbericht
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.plan.Planung
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.protokoll.Lesemarke
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Handneustart
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.sicherheit.Nachweislage
import de.ble1st.vigil.kern.sicherheit.Nachweisstelle
import de.ble1st.vigil.kern.sicherheit.NotfallSetzung
import de.ble1st.vigil.kern.sicherheit.PinAenderung
import de.ble1st.vigil.kern.sicherheit.PinNeuMitCode
import de.ble1st.vigil.kern.sicherheit.PinSetzung
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.testing.FakeBremsAblage
import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakePinAblage
import de.ble1st.vigil.testing.FakeUhr
import de.ble1st.vigil.testing.FakeZufall
import de.ble1st.vigil.ui.einstellungen.Codeserneuerung
import de.ble1st.vigil.ui.einstellungen.Eingabelage
import de.ble1st.vigil.ui.einstellungen.Einstellungslage
import de.ble1st.vigil.ui.nachweis.Biometriezugang
import de.ble1st.vigil.ui.nachweis.Kachellage
import de.ble1st.vigil.ui.nachweis.Neustartantwort
import de.ble1st.vigil.ui.protokoll.Exportbild
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokolllage
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Schutzlage
import de.ble1st.vigil.ui.schutz.Stufenlogik
import de.ble1st.vigil.ui.start.Einfuehrungslage
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.Stufenvorschau
import de.ble1st.vigil.ui.waechter.Automatikstand
import de.ble1st.vigil.ui.waechter.Notfallantwort
import de.ble1st.vigil.ui.waechter.Waechterlage

/**
 * Oberfläche für Tests: **echte** `Nachweisstelle` und `FrischePin` aus `:kern` über Fakes aus `:testing`
 * (PIN-Hash mit Testpfeffer, Bremse, Uhr), dazu ein Skript für den Änderungspfad ([antworten], der Reihe nach)
 * und ein Merkzettel für den Einführungsstand. Kein Android außer dem `Uri`-Typ.
 */
class TestOberflaeche(
    var antworten: MutableList<Ergebnis> = mutableListOf(),
) : Oberflaeche {
    val uhr = FakeUhr()
    val ablage = FakePinAblage()
    val bremse = FakeBremsAblage()
    val frischePin = FrischePin(uhr)
    val nachweis = Nachweisstelle(ablage, bremse, FakePfeffer(), FakeZufall(), uhr, { 1L }, frischePin) {
        Result.success(Unit)
    }

    /** Aufträge mit Freigabe, wie sie beim Pfad ankamen. */
    val auftraege = mutableListOf<Pair<Auftrag, Freigabe>>()
    var codesNotiert = false
    var exportiert = false
    var stufe: Stufe? = null
    var abgeschlossen = false
    var deviceOwner = true

    /** M6-D2 Befund 2: Änderungszähler der Lage (Startseite beobachtet ihn). */
    val lageZaehler = kotlinx.coroutines.flow.MutableStateFlow(0L)
    override val lageStand: kotlinx.coroutines.flow.StateFlow<Long> get() = lageZaehler
    var protokoll: Kettenbefund? = Kettenbefund.Intakt(3)

    /** Wächter mit Ausfall in der Lage der Startseite (Statusbanner „Ausfall“, Feature-Test 4 §16). */
    var ausfaelle: List<de.ble1st.vigil.kern.waechter.Waechter> = emptyList()

    override val bildschirmschutz: Boolean = true

    override suspend fun lage() = Lage(
        deviceOwner = deviceOwner,
        einfuehrungOffen = !abgeschlossen,
        stufe = stufe,
        offen = 0,
        letzterExportWandMs = if (exportiert) uhr.wand else null,
        protokoll = protokoll,
        adbSperreOffen = Stufenlogik.adbOffen(wahl, sollIds),
        codesUebrig = ablage.stand.codes?.uebrig ?: 0,
        ausfaelle = ausfaelle,
    )

    override suspend fun nachweislage(): Nachweislage = nachweis.lage()

    override suspend fun pinPruefen(pin: CharArray): Pinantwort = nachweis.pinPruefen(pin)

    override suspend fun biometrieZugelassen() = biometrieZu

    override suspend fun biometrieVorbereiten(): Biometriezugang = Biometriezugang.Aus

    override suspend fun biometrieBestanden(kryptoProbe: () -> Unit) = nachweis.biometrieBestanden(kryptoProbe)

    override fun nachweisAusstellen(umfang: Set<KatalogId>, auftrag: Auftrag?): PinNachweis? =
        frischePin.nachweis(umfang, auftrag)

    override suspend fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe): Ergebnis {
        auftraege += auftrag to freigabe
        val e = antworten.removeFirstOrNull() ?: Ergebnis.Ausgefuehrt(emptyList(), true)
        if (e is Ergebnis.Ausgefuehrt) wirken(auftrag)
        return e
    }

    override suspend fun einfuehrungslage(): Einfuehrungslage {
        val s = ablage.stand
        return Einfuehrungslage(
            pinGesetzt = s.pin != null,
            codesVorhanden = s.codes != null,
            codesNotiert = codesNotiert,
            exportiert = exportiert,
            stufe = stufe,
            abgeschlossen = abgeschlossen,
            codesUebrig = s.codes?.uebrig ?: 0,
            biometrieMoeglich = false,
            biometrieAn = false,
        )
    }

    override suspend fun pinSetzen(pin: CharArray, wiederholung: CharArray): PinSetzung =
        nachweis.pinSetzen(pin, wiederholung)

    override suspend fun codesErzeugen(ersetzen: Boolean): List<String>? = nachweis.codesErzeugen(ersetzen)

    override suspend fun codesNotiert(): Boolean = true.also { codesNotiert = true }

    override suspend fun exportieren(ziel: Uri): Boolean = true.also { exportiert = true }

    override suspend fun vorschau(stufe: Stufe, adbSperre: Boolean): Stufenvorschau {
        val w = Stufenlogik.adb(Richtlinienwahl(stufe = stufe), adbSperre)
        return Stufenvorschau(stufe, Profile.wirksam(w, 0), emptySet(), Auftrag.Wahl(w, Herkunft.OBERFLAECHE))
    }

    // --- Schutz: gespeicherte Wahl, Soll = wirksam, Ist = Soll (außer [istAbweichend]) ---

    var wahl = Richtlinienwahl(stufe = null)
    var schutzLesbar = true
    val istAbweichend = mutableMapOf<KatalogId, Boolean?>()
    val sollIds: Set<KatalogId> get() = Profile.wirksam(wahl, 0)

    /** BF-03: Anzahl der Schutzlage-Lesungen (die Richtlinienseite liest nach einer Fristaktion neu). */
    var schutzlageLesungen = 0

    override suspend fun schutzlage(): Schutzlage? {
        schutzlageLesungen++
        return schutzlageBauen()
    }

    private fun schutzlageBauen(): Schutzlage? = if (!schutzLesbar) {
        null
    } else {
        Schutzlage(
            wahl = wahl,
            soll = sollIds,
            offen = emptySet(),
            ist = Katalog.ids.associateWith { istAbweichend.getOrElse(it) { it in sollIds } },
            unterstuetzt = Katalog.ids,
            frpKonten = 0,
        )
    }

    /** Wirkung eines ausgeführten Auftrags auf die gespeicherte Wahl (wie der Pfad, ohne Gerät). */
    private fun wirken(a: Auftrag) {
        when (a) {
            is Auftrag.Wahl -> {
                wahl = a.wahl
                stufe = a.wahl.stufe
            }
            is Auftrag.Einzeln -> wahl = Planung.einzeln(wahl, a.id, a.an)
            is Auftrag.Reaktionswahl -> belegung = belegung?.mit(a.art, a.reaktionen)
            else -> Unit
        }
    }

    override suspend fun biometrieSetzen(an: Boolean) = false

    override suspend fun abschliessen(): Boolean = true.also { abgeschlossen = true }

    // --- Einstellungen: echte Nachweisstelle, Werte im Speicher ---

    var werte: Einstellwerte? = Einstellwerte()
    var hinweise = true
    private var vorherige: Einstellwerte? = null

    override suspend fun einstellungslage() = Einstellungslage(
        hinweise = hinweise,
        biometrieMoeglich = false,
        biometrieAn = false,
        codesUebrig = ablage.stand.codes?.uebrig ?: 0,
        werte = werte,
        soll = sollIds,
        letzterExportWandMs = if (exportiert) uhr.wand else null,
        version = "0.3.0 (3)",
        commit = "abcdef1234",
    )

    override suspend fun hinweiseSetzen(an: Boolean) = true.also { hinweise = an }

    override suspend fun pinAendern(alt: CharArray, neu: CharArray, wiederholung: CharArray): PinAenderung =
        nachweis.pinAendern(alt, neu, wiederholung)

    override suspend fun codesNeu(pin: CharArray): Codeserneuerung {
        var codes: List<String>? = null
        val a = nachweis.mitPin(pin) { codes = nachweis.codesErzeugen(ersetzen = true) }
        return Codeserneuerung(a, codes)
    }

    override suspend fun biometrieMitPin(pin: CharArray, an: Boolean): Pinantwort = nachweis.mitPin(pin) {}

    override suspend fun werteMitPin(pin: CharArray, neu: Einstellwerte, basis: Einstellwerte?): Pinantwort =
        nachweis.mitPin(pin) {
            vorherige = werte
            werte = basis?.let { b -> werte?.mitAenderungen(b, neu) } ?: neu
        }

    override suspend fun werteZuruecknehmen(): Boolean {
        val v = vorherige ?: return false
        werte = v
        vorherige = null
        return true
    }

    // --- Code und Protokoll ---

    override suspend fun codePruefen(code: CharArray): Pinantwort = nachweis.codePruefen(code)

    var zeilen: List<Kettenzeile>? = emptyList()

    override suspend fun protokollZeilen(): List<Kettenzeile>? = zeilen

    override suspend fun protokollBefund(): Kettenbefund? = protokoll

    var protokollGeloescht = false

    /** E-108/M1: nur mit frischer PIN im selben Vorgang (wie `:app`). */
    override suspend fun protokollLoeschenMitPin(pin: CharArray): Pinantwort = nachweis.mitPin(pin) {
        protokollGeloescht = true
        zeilen = emptyList()
    }

    override suspend fun codeVorpruefen(code: CharArray): Pinantwort = nachweis.codeVorpruefen(code)

    override suspend fun pinMitCode(code: CharArray, neu: CharArray, wiederholung: CharArray): PinNeuMitCode =
        nachweis.pinMitCode(code, neu, wiederholung)

    // --- Kachel-Entschärfen: Keyguard, Lage und Neustart im Speicher ---

    var gesperrt = false
    var kachelstand = Kachelstand.AKTIV
    var anruf: Boolean? = false
    val neustarts = mutableListOf<String>()

    override fun geraetGesperrt(): Boolean = gesperrt

    override suspend fun kachellage(art: Kachelart): Kachellage = Kachellage(kachelstand, anruf)

    var biometrieZu = false

    override suspend fun neustartMitBiometrie(kryptoProbe: () -> Unit): Neustartantwort {
        if (!nachweis.biometrieBestanden(kryptoProbe)) return Neustartantwort(Pinantwort.NichtPruefbar, null)
        neustarts += "neustart-biometrie"
        return Neustartantwort(Pinantwort.Bestanden, Handneustart.AUSGELOEST)
    }

    override suspend fun neustartMitPin(pin: CharArray): Neustartantwort {
        var n: Handneustart? = null
        val a = nachweis.mitPin(pin) {
            n = if (anruf != false) Handneustart.ANRUF else Handneustart.AUSGELOEST.also { neustarts += "neustart" }
        }
        return Neustartantwort(a, n)
    }

    // --- M4 Dl. 4: Wächter, Meldungen, Apps, Eingabe, Sicherheitsprotokoll ---

    var waechter: Waechterlage? = Waechterlage(
        Gesundheitsstand(),
        Grundlinien(),
        Waechter.entries.toSet(),
        setOf(Waechter.BEDIENUNGSHILFEN),
    )
    var gesamtlaeufe = 0
    val uebernommen = mutableListOf<Waechter>()
    var marken: Set<Lesemarke> = emptySet()

    /** Laufnummern der gelesenen Marken (Tests). */
    val gelesenNr: Set<Long> get() = marken.map { it.n }.toSet()
    var apps: Appslage? = Appslage(emptyList(), zeroTrustAn = false)
    var eingabe: Eingabelage? = Eingabelage(emptyList(), null, idAktiv = false)
    var sicherheit: Sicherheitsprotokolllage? = Sicherheitsprotokolllage(imSoll = false, zeilen = emptyList())

    /** Y-B5 (1.1.12): wie `:app/Bedienung` – die letzte Ablehnung der Standortrecht-Anfrage im Speicher. */
    val wlananfrage = de.ble1st.vigil.ui.waechter.Wlananfragegedaechtnis()

    override suspend fun waechterlage(): Waechterlage? =
        waechter?.let { l -> l.copy(wlanOrt = l.wlanOrt?.let(wlananfrage::anwenden)) }.also { lagelesungen++ }

    override suspend fun wlanAnfrageMerken(ablehnung: de.ble1st.vigil.ui.waechter.Wlanablehnung?) =
        wlananfrage.merken(ablehnung)

    /**
     * F-WLAN-Hintergrund (1.1.14): wie `:app/Bedienung` – einschalten ohne PIN nur mit „Immer zulassen“
     * ([hintergrundRecht]), ausschalten nur mit frischer PIN (`mitPin`).
     */
    var hintergrundRecht = false
    var hintergrundAn = false

    override suspend fun wlanHintergrundEinschalten(): Boolean = hintergrundRecht.also { if (it) hintergrundAn = true }

    override suspend fun wlanHintergrundAusMitPin(pin: CharArray): Pinantwort =
        nachweis.mitPin(pin) { hintergrundAn = false }

    override suspend fun wlanHintergrundAnfrageMerken(ablehnung: de.ble1st.vigil.ui.waechter.Wlanablehnung?) =
        wlananfrage.hintergrundMerken(ablehnung)

    /** AA-A1 (1.1.15): wie `:app/Bedienung` – Zähler der Läufe des WLAN-Wächters ([waechterlage] liest danach neu). */
    val wlanZaehler = kotlinx.coroutines.flow.MutableStateFlow(0L)
    override val wlanStand: kotlinx.coroutines.flow.StateFlow<Long> get() = wlanZaehler

    /** AA-A1: wie oft die Wächter-Seiten ihre Lage lasen. */
    var lagelesungen = 0

    override suspend fun gesamtlauf(): Int = (++gesamtlaeufe).let { Waechter.entries.size }

    override suspend fun grundlinieUebernehmen(w: Waechter, pin: CharArray): Pinantwort =
        nachweis.mitPin(pin) { uebernommen += w }

    /** 16.10.2026: bestätigte Einträge (Installer-Herkunft je App). */
    val bestaetigt = mutableListOf<Pair<Waechter, String>>()

    override suspend fun eintragBestaetigen(w: Waechter, schluessel: String, pin: CharArray): Pinantwort =
        nachweis.mitPin(pin) { bestaetigt += w to schluessel }

    /** Beobachtung Feature-Test 3 (1.1.3): hält [gelesen] an (der Stand wird vorher gelesen – wie auf dem Strang). */
    var gelesenWarten: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    override suspend fun gelesen(): Set<Lesemarke> {
        val stand = marken
        gelesenWarten?.await()
        return stand
    }

    override suspend fun gelesenSetzen(marken: Set<Lesemarke>): Boolean = true.also { this.marken = marken }

    /** B-6 (1.1.1): entfernte Mitteilungen gelesener Meldungen (`null` = alle). */
    val entfernt: MutableList<Set<String>?> = mutableListOf()

    override suspend fun mitteilungenEntfernen(sachen: Set<String>?): Int = 0.also { entfernt += sachen }

    override suspend fun appslage(): Appslage? = apps

    override suspend fun eingabelage(): Eingabelage? = eingabe

    override suspend fun sicherheitsprotokoll(): Sicherheitsprotokolllage? = sicherheit

    // --- M5 Dl. 4: Reaktionen ---

    var belegung: Belegung? = Belegung.STANDARD

    override suspend fun reaktionsbelegung(): Belegung? = belegung

    // --- M5 Dl. 4: Automatik (echte Nachweisstelle für Haupt- und Notfall-PIN) ---

    var automatik: Automatikstand? = Automatikstand(
        soll = emptySet(),
        werte = Einstellwerte(),
        zubehoer = listOf(
            Zubehoer("Vigil|Testradio", "Vigil Testradio"),
            Zubehoer("1234:5678", "USB-Stick"),
        ),
        usbAbschaltbar = true,
        besitz = emptyMap(),
        notfallGesetzt = false,
    )
    val vertrautGesetzt = mutableListOf<String>()

    override suspend fun automatikstand(): Automatikstand? = automatik?.copy(
        soll = sollIds,
        werte = werte,
        notfallGesetzt = ablage.stand.notfall != null,
    )

    override suspend fun automatikMitPin(pin: CharArray, neu: Einstellwerte, basis: Einstellwerte?): Pinantwort =
        nachweis.mitPin(pin) { werte = basis?.let { b -> werte?.mitAenderungen(b, neu) } ?: neu }

    override suspend fun zubehoerVertrauen(pin: CharArray, schluessel: String): Pinantwort =
        nachweis.mitPin(pin) { vertrautGesetzt += schluessel }

    override suspend fun zubehoerEntfernen(schluessel: String): Boolean = automatik?.let { a ->
        automatik = a.copy(zubehoer = a.zubehoer.filterNot { it.schluessel == schluessel })
        true
    } ?: false

    override suspend fun notfallMitPin(pin: CharArray, neu: CharArray, wiederholung: CharArray): Notfallantwort {
        var s: NotfallSetzung? = null
        val a = nachweis.mitPin(pin) { s = nachweis.notfallSetzen(neu, wiederholung) }
        return Notfallantwort(a, s)
    }

    override suspend fun notfallEntfernen(pin: CharArray): Pinantwort =
        nachweis.mitPin(pin) { nachweis.notfallEntfernen() }

    // --- M6: Kiosk ---

    var kiosk: de.ble1st.vigil.ui.waechter.Kioskbild? = de.ble1st.vigil.ui.waechter.Kioskbild(
        deviceOwner = true,
        aktiv = false,
        strenge = de.ble1st.vigil.kern.modell.KioskStrenge.STANDARD,
        anlass = null,
        seitWandMs = null,
        vorgabe = de.ble1st.vigil.kern.modell.KioskStrenge.STANDARD,
        notrufBestaetigt = false,
    )
    var kioskGezeigt = 0

    override suspend fun kioskbild(): de.ble1st.vigil.ui.waechter.Kioskbild? = kiosk

    override suspend fun kioskVorgabeMitPin(
        pin: CharArray,
        strenge: de.ble1st.vigil.kern.modell.KioskStrenge,
    ): Pinantwort = nachweis.mitPin(pin) { kiosk = kiosk?.copy(vorgabe = strenge) }

    override suspend fun notrufMitPin(pin: CharArray, bestaetigt: Boolean): Pinantwort =
        nachweis.mitPin(pin) { kiosk = kiosk?.copy(notrufBestaetigt = bestaetigt) }

    override fun kioskZeigen() {
        kioskGezeigt++
    }

    // --- M6 Dl. 2: Export ---

    var exportbildWert: Exportbild? = null
    var pruefbefund: de.ble1st.vigil.kern.protokoll.Exportbefund? = null
    var schluesselNeuWort: String? = null

    override suspend fun exportbild(): Exportbild? = exportbildWert

    /** Wochenberichte (M6 Dl. 3). */
    var berichteWert: MutableList<de.ble1st.vigil.kern.bericht.Berichtsform>? = mutableListOf()
    var neuerBericht: de.ble1st.vigil.kern.bericht.Berichtsform? = null

    override suspend fun wochenberichte(): List<de.ble1st.vigil.kern.bericht.Berichtsform>? = berichteWert?.toList()

    override suspend fun wochenberichtErstellen(): de.ble1st.vigil.kern.bericht.Berichtsform? =
        neuerBericht?.also { berichteWert?.add(0, it) }

    override suspend fun exportPruefen(quelle: Uri): de.ble1st.vigil.kern.protokoll.Exportbefund? = pruefbefund

    override suspend fun schluesselNeuMitPin(pin: CharArray, wort: String): Pinantwort {
        schluesselNeuWort = wort
        return nachweis.mitPin(pin) {}
    }

    // --- M7: Update und Info ---

    var updatebild: de.ble1st.vigil.ui.einstellungen.Updatebild? = de.ble1st.vigil.ui.einstellungen.Updatebild(
        versionName = "0.7.0", versionCode = 7, deviceOwner = true, pruefung = null, letztes = null, start = null,
        sitzungOffen = false,
    )
    var updatepruefung: de.ble1st.vigil.kern.update.Updatepruefung? = null
    var installiert = 0

    // --- F1: befristete Lockerung ---

    /** Befristete Aufträge (Auftrag, Freigabe, Frist) wie sie beim Pfad ankamen. */
    val befristete = mutableListOf<Triple<Auftrag, Freigabe, Frist>>()
    var offeneFristen: List<Fristanzeige>? = emptyList()
    val fristAktionen = mutableListOf<String>()
    var fristAntwort: Fristantwort = Fristantwort.Erledigt

    override suspend fun befristetLockern(auftrag: Auftrag, freigabe: Freigabe, frist: Frist): Ergebnis {
        befristete += Triple(auftrag, freigabe, frist)
        return ausfuehren(auftrag, freigabe)
    }

    override suspend fun offeneFristen(): List<Fristanzeige>? = offeneFristen

    override suspend fun fristNachweisbedarf(nr: Long): Pair<Set<KatalogId>, Auftrag>? =
        offeneFristen?.firstOrNull { it.nr == nr }?.let { f ->
            f.ids to Auftrag.Einzeln(f.ids.first(), an = false, herkunft = Herkunft.OBERFLAECHE)
        }

    override suspend fun fristAbbrechen(nr: Long, freigabe: Freigabe): Fristantwort {
        fristAktionen += "abbrechen $nr nachweis=${freigabe.nachweis != null}"
        return fristAntwort
    }

    override suspend fun fristVerlaengern(nr: Long, frist: Frist, freigabe: Freigabe): Fristantwort {
        fristAktionen += "verlaengern $nr ${frist.name} nachweis=${freigabe.nachweis != null}"
        return fristAntwort
    }

    override suspend fun fristJetztZuruecknehmen(nr: Long): Fristbericht {
        fristAktionen += "jetzt $nr"
        return Fristbericht(zurueckgenommen = listOf(nr))
    }

    override suspend fun updatebild(): de.ble1st.vigil.ui.einstellungen.Updatebild? =
        updatebild?.copy(pruefung = updatepruefung)

    override suspend fun updatePruefen(quelle: Uri): de.ble1st.vigil.kern.update.Updatepruefung? = updatepruefung

    override suspend fun updateInstallierenMitPin(pin: CharArray): Pinantwort = nachweis.mitPin(pin) { installiert++ }

    override suspend fun updateVerwerfen() {
        updatepruefung = null
    }

    var betriebsbild: de.ble1st.vigil.ui.einstellungen.Betriebsbild? = null

    override suspend fun betriebsbild(): de.ble1st.vigil.ui.einstellungen.Betriebsbild? = betriebsbild
}
