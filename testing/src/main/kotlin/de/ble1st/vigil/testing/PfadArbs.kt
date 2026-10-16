package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.constant
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int

/** Wie ein Test den frischen PIN-Nachweis beisteuert (Pfad-Eigenschaften PF1–PF4). */
enum class NachweisArt { KEINER, GUELTIG, ABGELAUFEN, ZU_KLEIN, ALTE_EPOCHE, VERBRAUCHT }

/**
 * Ausgangslage eines Pfad-Falls: gespeicherter Soll, Gerätezustand, unterstützte IDs, Fakten (`null` =
 * unlesbar), Auftrag, Nachweis-Art und ob der Nutzer jede Rückfrage (mit Wort) bestätigt hat.
 */
data class PfadFall(
    val soll: Soll,
    val geraetAn: Set<KatalogId>,
    val unterstuetzt: Set<KatalogId>,
    val fakten: Fakten?,
    val auftrag: Auftrag,
    val nachweis: NachweisArt,
    val allesBestaetigt: Boolean,
    val ignoriertStill: Set<KatalogId>,
)

/** Generatoren für den Änderungspfad: Katalog-IDs aus Aussperr-Relevanz, neutralen IDs und Absicherungen. */
object PfadArbs {
    private const val FLIPS = 3
    private const val UNLESBAR_JE_ZEHN = 1
    private const val ZEHN = 10

    /** Katalog-IDs, an denen etwas Interessantes hängt (L1–L11, `auto_time`, `frp_policy`, neutrale). */
    val ID_AUSWAHL: List<KatalogId> = (
        (Relevanz.AUSSPERR_RELEVANT intersect Katalog.ids) + VigilArbs.NEUTRAL +
            setOf(KatalogId("auto_time"), KatalogId("frp_policy"), KatalogId("lockscreen_lockdown"))
        ).sorted()

    private val id: Arb<KatalogId> = Arb.element(ID_AUSWAHL)

    val soll: Arb<Soll> = arbitrary {
        val wahl = VigilArbs.wahl.bind()
        Soll(wahl, Profile.wirksam(wahl, 1))
    }

    val auftrag: Arb<Auftrag> = Arb.choice(
        arbitrary { Auftrag.Einzeln(id.bind(), Arb.boolean().bind(), Arb.enum<Herkunft>().bind()) },
        arbitrary { Auftrag.Wahl(VigilArbs.wahl.bind(), Arb.enum<Herkunft>().bind()) },
        arbitrary { Auftrag.Abgleich(VigilArbs.teilmenge(ID_AUSWAHL, FLIPS + 1).bind()) },
        Arb.constant(Auftrag.Uebernahme),
    )

    /** Fall mit beliebiger Herkunft; Tests grenzen über [mitHerkunft] ein. */
    val fall: Arb<PfadFall> = arbitrary {
        val s = soll.bind()
        val weg = VigilArbs.teilmenge(ID_AUSWAHL, FLIPS).bind()
        val geraetAn = s.ids - weg + VigilArbs.teilmenge(ID_AUSWAHL, FLIPS).bind()
        val unterstuetzt = Katalog.ids - VigilArbs.teilmenge(ID_AUSWAHL, 1).bind()
        val f = VigilArbs.fakten.bind().copy(katalogAktiv = geraetAn.intersect(unterstuetzt), frpKonten = 1)
        val lesbar = Arb.int(0 until ZEHN).bind() >= UNLESBAR_JE_ZEHN
        PfadFall(
            soll = s,
            geraetAn = geraetAn,
            unterstuetzt = unterstuetzt,
            fakten = f.takeIf { lesbar },
            auftrag = auftrag.bind(),
            nachweis = Arb.enum<NachweisArt>().bind(),
            allesBestaetigt = Arb.boolean().bind(),
            ignoriertStill = VigilArbs.teilmenge(ID_AUSWAHL, 1).bind(),
        )
    }

    /** Derselbe Fall mit fester Herkunft (Abgleich-Aufträge werden zu Einzel-Aufträgen der Herkunft). */
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Auftragsart
    fun mitHerkunft(f: PfadFall, h: Herkunft): PfadFall = f.copy(
        auftrag = when (val a = f.auftrag) {
            is Auftrag.Einzeln -> a.copy(herkunft = h)
            is Auftrag.Wahl -> a.copy(herkunft = h)
            is Auftrag.Abgleich ->
                if (h == Herkunft.ABGLEICH) a else Auftrag.Einzeln(a.ids.firstOrNull() ?: ID_AUSWAHL[0], false, h)
            Auftrag.Uebernahme -> if (h == Herkunft.UEBERNAHME) a else Auftrag.Einzeln(ID_AUSWAHL[0], true, h)
            is Auftrag.Reaktionswahl -> a.copy(herkunft = h)
            is Auftrag.Pakete -> a.copy(herkunft = h)
            is Auftrag.Rechte -> a.copy(herkunft = h)
            is Auftrag.Vertrauen -> a.copy(herkunft = h)
            is Auftrag.Mobildaten -> a.copy(herkunft = h)
            is Auftrag.Browser -> a.copy(herkunft = h)
            // Laufzeitwirkungen haben immer Herkunft REAKTION; andere Herkünfte als Einzel-Auftrag.
            is Auftrag.Laufzeit -> if (h == Herkunft.REAKTION) a else Auftrag.Einzeln(ID_AUSWAHL[0], a.an, h)
            is Auftrag.Kiosk -> a.copy(herkunft = h)
        },
    )
}
