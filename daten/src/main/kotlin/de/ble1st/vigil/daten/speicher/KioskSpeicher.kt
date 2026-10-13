package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.automatik.Kioskablage
import de.ble1st.vigil.kern.automatik.Kioskanlass
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.modell.KioskStrenge
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Port [Kioskablage] (M6, #46–#48): `zustand/kiosk.json` – aktiv, Strenge, Anlass, Vorgabe der Kachel, die
 * Notruf-Bestätigung (L2C, mit Android-Version) und die Wachhund-Marken und -Auslösungen (#47, K-06). Fehlt die
 * Datei ⇒ Kiosk aus;
 * unlesbar ⇒ Fehler (der Pfad schaltet dann nicht ein, der Austritt heftet nicht wieder an). Unbekannte Namen einer
 * späteren Version ⇒ unlesbar (fail-closed, nie „aus“ geraten).
 */
class KioskSpeicher(datei: File) : Kioskablage {
    private val speicher = JsonSpeicher(AtomareDatei(datei), KioskForm.serializer())

    override fun lesen(): Result<Kioskstand> = runCatching {
        val f = speicher.lesen() ?: return@runCatching Kioskstand()
        Kioskstand(
            aktiv = f.aktiv,
            strenge = KioskStrenge.valueOf(f.strenge),
            anlass = f.anlass?.let(Kioskanlass::valueOf),
            seitWandMs = f.seitWandMs,
            boot = f.boot,
            vorgabe = KioskStrenge.valueOf(f.vorgabe),
            notrufSdk = f.notrufSdk,
            notrufWandMs = f.notrufWandMs,
            wachhundBoot = f.wachhundBoot,
            wachhundLaufMs = f.wachhundLaufMs,
            wachhundAusloesungen = f.wachhundAusloesungen,
        )
    }

    @Synchronized
    override fun schreiben(stand: Kioskstand): Result<Unit> = speicher.schreiben(
        KioskForm(
            aktiv = stand.aktiv,
            strenge = stand.strenge.name,
            anlass = stand.anlass?.name,
            seitWandMs = stand.seitWandMs,
            boot = stand.boot,
            vorgabe = stand.vorgabe.name,
            notrufSdk = stand.notrufSdk,
            notrufWandMs = stand.notrufWandMs,
            wachhundBoot = stand.wachhundBoot,
            wachhundLaufMs = stand.wachhundLaufMs,
            wachhundAusloesungen = stand.wachhundAusloesungen,
        ),
    )

    @Serializable
    internal data class KioskForm(
        val aktiv: Boolean = false,
        val strenge: String = KioskStrenge.STANDARD.name,
        val anlass: String? = null,
        val seitWandMs: Long? = null,
        val boot: Long? = null,
        val vorgabe: String = KioskStrenge.STANDARD.name,
        val notrufSdk: Int? = null,
        val notrufWandMs: Long? = null,
        val wachhundBoot: Long? = null,
        val wachhundLaufMs: List<Long> = emptyList(),
        val wachhundAusloesungen: Int = 0,
    )
}
