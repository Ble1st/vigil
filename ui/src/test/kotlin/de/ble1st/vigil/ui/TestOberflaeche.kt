package de.ble1st.vigil.ui

import android.net.Uri
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.sicherheit.Nachweislage
import de.ble1st.vigil.kern.sicherheit.Nachweisstelle
import de.ble1st.vigil.kern.sicherheit.PinSetzung
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.testing.FakeBremsAblage
import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakePinAblage
import de.ble1st.vigil.testing.FakeUhr
import de.ble1st.vigil.testing.FakeZufall
import de.ble1st.vigil.ui.nachweis.Biometriezugang
import de.ble1st.vigil.ui.start.Einfuehrungslage
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.Stufenvorschau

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
    var protokoll: Kettenbefund? = Kettenbefund.Intakt(3)

    override val bildschirmschutz: Boolean = true

    override suspend fun lage() = Lage(
        deviceOwner = deviceOwner,
        einfuehrungOffen = !abgeschlossen,
        stufe = stufe,
        offen = 0,
        letzterExportWandMs = if (exportiert) uhr.wand else null,
        protokoll = protokoll,
    )

    override suspend fun nachweislage(): Nachweislage = nachweis.lage()

    override suspend fun pinPruefen(pin: CharArray): Pinantwort = nachweis.pinPruefen(pin)

    override suspend fun biometrieZugelassen() = false

    override suspend fun biometrieVorbereiten(): Biometriezugang = Biometriezugang.Aus

    override suspend fun biometrieBestanden(kryptoProbe: () -> Unit) = nachweis.biometrieBestanden(kryptoProbe)

    override fun nachweisAusstellen(umfang: Set<KatalogId>, auftrag: Auftrag?): PinNachweis? =
        frischePin.nachweis(umfang, auftrag)

    override suspend fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe): Ergebnis {
        auftraege += auftrag to freigabe
        val e = antworten.removeFirstOrNull() ?: Ergebnis.Ausgefuehrt(emptyList(), true)
        if (e is Ergebnis.Ausgefuehrt && auftrag is Auftrag.Wahl) stufe = auftrag.wahl.stufe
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

    override suspend fun vorschau(stufe: Stufe): Stufenvorschau {
        val wahl = Richtlinienwahl(stufe = stufe)
        return Stufenvorschau(stufe, Profile.wirksam(wahl, 0), emptySet(), Auftrag.Wahl(wahl, Herkunft.OBERFLAECHE))
    }

    override suspend fun biometrieSetzen(an: Boolean) = false

    override suspend fun abschliessen(): Boolean = true.also { abgeschlossen = true }
}
