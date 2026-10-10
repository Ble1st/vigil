package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Nachweisquelle
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.testing.FakeAppablage
import de.ble1st.vigil.testing.FakeBesitzablage
import de.ble1st.vigil.testing.FakeGeraet
import de.ble1st.vigil.testing.FakeKioskablage
import de.ble1st.vigil.testing.FakeKioskgeraet
import de.ble1st.vigil.testing.FakeLaufzeitgeraet
import de.ble1st.vigil.testing.FakePaketgeraet
import de.ble1st.vigil.testing.FakeProtokoll
import de.ble1st.vigil.testing.FakeReaktionsSpeicher
import de.ble1st.vigil.testing.FakeSollSpeicher
import de.ble1st.vigil.testing.FakeUhr
import de.ble1st.vigil.testing.NachweisArt
import de.ble1st.vigil.testing.PfadFall

/** Ein Änderungspfad mit Fakes für alle Ports (Unit- und Eigenschaftstests). */
class PfadWelt(
    soll: Soll = Soll.LEER,
    geraetAn: Set<KatalogId> = emptySet(),
    unterstuetzt: Set<KatalogId> = Katalog.ids,
    var fakten: Fakten? = null,
) {
    val uhr = FakeUhr()
    val geraet = FakeGeraet(unterstuetzt = unterstuetzt, zustand = geraetAn.associateWith { true }.toMutableMap())
    val speicher = FakeSollSpeicher(soll)
    val protokoll = FakeProtokoll()

    /** Fremder Dienst (Bedienungshilfe, Zugriff, Autofill) aktiv – Nachweis nur als Einmal-Token (E-31). */
    var fremderDienst: Boolean = false
    val pin = FrischePin(uhr) { fremderDienst }
    val reaktionsSpeicher = FakeReaktionsSpeicher()

    /** Stand des Prüfstellen-Selbsttests (Standard: bestanden). */
    var selbsttestBestanden: Boolean = true

    /** Apps am Gerät und App-Listen (M4 Dl. 3). */
    val pakete = FakePaketgeraet()
    val apps = FakeAppablage()

    /** Laufzeitwirkungen der Automaten (M5): Restriktionen ohne Katalog-ID und Besitzlisten. */
    val laufzeitgeraet = FakeLaufzeitgeraet()
    val besitz = FakeBesitzablage()

    /** M6: Vigil-Kiosk (Zustand, Lock Task). */
    val kioskablage = FakeKioskablage()
    val kioskgeraet = FakeKioskgeraet()

    /** E-77: gezählte Laufzeitwirkungen; M5-Befund 5: Aufträge, nach denen der Pfad die Termine heilen ließ. */
    val wirkungen: MutableList<String> = mutableListOf()
    val nachRichtlinie: MutableList<Auftrag> = mutableListOf()
    val pfad = Aenderungen(
        geraet,
        speicher,
        protokoll,
        uhr,
        pin,
        Pfadumgebung(reaktionsSpeicher) { selbsttestBestanden },
        Paketumgebung(pakete, apps),
        Laufzeitumgebung(laufzeitgeraet, besitz) { wirkungen += it },
        Kioskumgebung(kioskablage, kioskgeraet, besitz) { ANDROID },
        nachRichtlinie = { nachRichtlinie += it },
    )

    fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe = Freigabe.KEINE): Ergebnis =
        pfad.ausfuehren(auftrag, freigabe) { checkNotNull(fakten) { "Fakten nicht lesbar" } }

    /** Gültiger Nachweis direkt nach einer PIN-Eingabe, optional an [auftrag] gebunden (E-31). */
    fun nachweis(
        umfang: Set<KatalogId> = Katalog.ids,
        auftrag: Auftrag? = null,
        quelle: Nachweisquelle = Nachweisquelle.PIN,
    ): PinNachweis {
        pin.bestaetigt(quelle)
        return checkNotNull(pin.nachweis(umfang, auftrag))
    }

    /** Nachweis der gewünschten Art; `null` bei [NachweisArt.KEINER]. */
    fun nachweis(art: NachweisArt, quelle: Nachweisquelle = Nachweisquelle.PIN): PinNachweis? = when (art) {
        NachweisArt.KEINER -> null
        NachweisArt.GUELTIG -> nachweis(quelle = quelle)
        NachweisArt.ABGELAUFEN -> nachweis(quelle = quelle).also { uhr.weiter(PinNachweis.GUELTIG_MS) }
        NachweisArt.ZU_KLEIN -> nachweis(emptySet(), quelle = quelle)
        NachweisArt.ALTE_EPOCHE -> nachweis(quelle = quelle).also { pin.verfallen() }
        NachweisArt.VERBRAUCHT -> nachweis(quelle = quelle).also { check(pin.einloesen(it, emptySet())) }
    }

    companion object {
        /** Android-Hauptversion der Testwelt (L2C gilt nur unter derselben). */
        const val ANDROID: Int = 15

        /** Freigabe, die jede Rückfrage mit Wort bestätigt. */
        fun allesBestaetigt(n: PinNachweis?): Freigabe =
            Freigabe(nachweis = n, bestaetigt = Pruefcode.entries.toSet(), wort = BESTAETIGUNGSWORT)

        fun aus(f: PfadFall): Pair<PfadWelt, Freigabe> {
            val w = PfadWelt(f.soll, f.geraetAn, f.unterstuetzt, f.fakten)
            w.geraet.ignoriertStill = f.ignoriertStill
            val n = w.nachweis(f.nachweis)
            return w to if (f.allesBestaetigt) allesBestaetigt(n) else Freigabe(nachweis = n)
        }
    }
}
