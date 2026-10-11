package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import de.ble1st.vigil.testing.Beispiele.JETZT
import de.ble1st.vigil.testing.Beispiele.TAG
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.constant
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.orNull

/**
 * Generatoren für Eigenschaftstests (Muster Warden `eigenschaften.rs`): IDs aus Relevanz und einigen
 * neutralen Katalog-IDs, Pakete teils kritisch, teils fremd, alle nullbaren Fakten auch `null`.
 */
object VigilArbs {
    private const val ARTEN = 3
    private const val OHNE_STUFE = 0.15
    private const val EIN_HOECHSTENS = 4
    private const val AUS_HOECHSTENS = 3

    /** Neutrale IDs (keine Regel schlägt an). */
    val NEUTRAL: Set<KatalogId> = ids("camera_dpm", "bluetooth", "usb_file_transfer", "credentials")

    val PAKETE: List<String> = listOf(
        "com.android.emergency", "com.crosscall.fota", "com.google.android.apps.safetyhub", Beispiele.VIGIL,
        "com.android.settings", "com.android.systemui", Beispiele.LAUNCHER, Beispiele.DIALER,
        "com.touchtype.swiftkey", "org.example.spiel", "org.example.chat",
    )
    val SYSTEM_IMES: List<String> = listOf(Beispiele.GBOARD, "com.android.inputmethod.latin")
    val NOTFALL: List<String> =
        listOf("com.android.emergency", "com.crosscall.fota", "com.google.android.apps.safetyhub")

    private val ID_AUSWAHL: List<KatalogId> = (Relevanz.AUSSPERR_RELEVANT + NEUTRAL).sorted()

    /** Teilmenge aus einer kleinen Auswahl (ohne `Arb.set`, das bei kleinen Mengen scheitern kann). */
    fun <T> teilmenge(werte: Collection<T>, hoechstens: Int): Arb<Set<T>> =
        Arb.list(Arb.element(werte), 0..hoechstens).map { it.toSet() }

    fun ids(hoechstens: Int = 8): Arb<Set<KatalogId>> = teilmenge(ID_AUSWAHL, hoechstens)

    val paket: Arb<String> = Arb.element(PAKETE)

    private val export: Arb<Long?> = Arb.choice(
        Arb.constant(null),
        Arb.int(-3..12).map { JETZT - it * TAG },
        Arb.constant(JETZT - 7 * TAG),
        Arb.constant(JETZT - 7 * TAG + 1),
        Arb.long(),
    )

    val fakten: Arb<Fakten> = arbitrary {
        Fakten(
            katalogAktiv = ids().bind(),
            kioskEigene = teilmenge(ids("factory_reset", "safe_boot"), 2).bind(),
            codesUebrig = Arb.int(0..5).orNull(0.2).bind(),
            letzterExportWandMs = export.bind(),
            jetztWandMs = JETZT + Arb.int(-2..2).bind() * TAG,
            pinGesetzt = Arb.boolean().bind(),
            pinSpeicherLesbar = Arb.boolean().orNull(0.2).bind(),
            biometrieKlasse3 = Arb.boolean().orNull(0.2).bind(),
            displaysperre = Arb.boolean().orNull(0.2).bind(),
            aktiveIme = paket.orNull(0.15).bind(),
            imeAllowlist = teilmenge(PAKETE + SYSTEM_IMES, 3).orNull(0.15).bind(),
            launcher = paket.orNull(0.1).bind(),
            dialer = paket.orNull(0.1).bind(),
            eigenesPaket = Beispiele.VIGIL,
            installer = paket.orNull(0.1).bind(),
            notrufBestaetigt = Arb.boolean().bind(),
            apm = Arb.boolean().orNull(0.5).bind(),
            komplexitaetNeueSperre = Arb.boolean().orNull(0.2).bind(),
            notfallPakete = teilmenge(NOTFALL, 3).orNull(0.15).bind(),
            systemImes = teilmenge(SYSTEM_IMES, 2).orNull(0.15).bind(),
            mobileDatenAn = Arb.boolean().orNull(0.2).bind(),
            flugmodusAn = Arb.boolean().orNull(0.2).bind(),
            simBereit = Arb.boolean().orNull(0.2).bind(),
            notfallRechteFehlen = teilmenge(NOTFALL, 2).orNull(0.2).bind(),
            frpKonten = Arb.int(0..2).orNull(0.2).bind(),
            // N1: nur der lesbare Bereich (true/false); `null` (unlesbar ⇒ fail-closed) ist in
            // M7PruefstelleTest einzeln gepinnt und würde die meisten Eigenschaften verletzen.
            selbstupdateOffen = Arb.boolean().bind(),
        )
    }

    val aenderung: Arb<Aenderung> = arbitrary {
        Aenderung(ids().bind(), ids().bind())
    }

    val kiosk: Arb<Anfrage.KioskScharf> = arbitrary {
        Anfrage.KioskScharf(
            strenge = Arb.enum<KioskStrenge>().bind(),
            setzt = teilmenge(ids("factory_reset", "safe_boot"), 2).bind(),
            fremdApp = paket.orNull(0.8).bind(),
            ueberKachel = Arb.boolean().bind(),
        )
    }

    /** Die drei Änderungsarten (Einzeln, Profil, Reaktion) über derselben Änderung. */
    fun aenderungsanfrage(a: Aenderung, art: Int): Anfrage = when (art % ARTEN) {
        0 -> Anfrage.Einzeln(a)
        1 -> Anfrage.Profil(a)
        else -> Anfrage.Reaktion(a)
    }

    val anfrage: Arb<Anfrage> = Arb.choice(
        aenderung.map { Anfrage.Einzeln(it) },
        aenderung.map { Anfrage.Profil(it) },
        aenderung.map { Anfrage.Reaktion(it) },
        kiosk,
        Arb.constant(Anfrage.KioskBoot),
        teilmenge(PAKETE, 3).map { Anfrage.PaketeSperren(it) },
    )

    /** Wahl aus Stufe, Zusatz und einzelnen IDs (Einzelschalter/Experte ein, Stufen-IDs aus). */
    val wahl: Arb<Richtlinienwahl> = arbitrary {
        val stufe = Arb.enum<Stufe>().orNull(OHNE_STUFE).bind()
        val einzeln = Katalog.mit(Zuordnung.EINZELSCHALTER) + Katalog.mit(Zuordnung.EXPERTE)
        val ein = teilmenge(einzeln, EIN_HOECHSTENS).bind()
        val aus = teilmenge(Profile.FESTUNG, AUS_HOECHSTENS).bind() - ein
        Richtlinienwahl(stufe, teilmenge(Zusatz.entries, 1).bind(), ein, aus)
    }
}
