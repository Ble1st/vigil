package de.ble1st.vigil.ui

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.waechter.Appbefund
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.Eingabeart
import de.ble1st.vigil.ui.einstellungen.Eingabeeintrag
import de.ble1st.vigil.ui.einstellungen.Eingabelage
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokolllage
import de.ble1st.vigil.ui.protokoll.Sicherheitszeile
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Appzeile
import de.ble1st.vigil.ui.waechter.Waechterlage

/** Beispieldaten der M4-Seiten (Wächter, Meldungen, Apps, Eingabe, Sicherheitsprotokoll) – nur Tests und Bilder. */
object M4Beispiele {
    const val T: Long = 1_760_000_000_000L
    const val KAMERA = "android.permission.CAMERA"
    const val KONTAKTE = "android.permission.READ_CONTACTS"

    /** Bedienungshilfen: Zustand in Ordnung, aber Ausfall (konnte zuletzt nicht lesen); ADB: gemeldet. */
    val waechter = Waechterlage(
        gesundheit = Gesundheitsstand(
            Waechter.entries.associate { it.name to Gesundheitseintrag(T, T) } +
                (
                    Waechter.BEDIENUNGSHILFEN.name to
                        Gesundheitseintrag(T + 60_000, T, "Bedienungshilfen nicht lesbar", T)
                    ),
        ),
        grundlinien = Grundlinien(
            mapOf(
                Waechter.BEDIENUNGSHILFEN.name to Grundlinie(
                    setOf("com.android.talkback/.TalkBackService"),
                    namen = mapOf("com.android.talkback/.TalkBackService" to "TalkBack"),
                    gesetztWandMs = T,
                ),
                Waechter.ADB.name to Grundlinie(setOf("adb"), setOf("nach Einführung"), gesetztWandMs = T),
                Waechter.OVERLAY.name to Grundlinie((1..20).map { "app.$it" }.toSet(), gesetztWandMs = T),
            ),
        ),
        verdrahtet = Waechter.entries.toSet(),
        uebernehmbar = setOf(Waechter.BEDIENUNGSHILFEN, Waechter.OVERLAY),
        aus = setOf(Waechter.ZERO_TRUST, Waechter.BERECHTIGUNGEN),
    )

    private fun ereignis(n: Long, art: Ereignisart, stufe: Meldestufe = art.stufe): Kettenzeile {
        val e = Ereignis(
            art, T + n, n, Waechter.BENACHRICHTIGUNGSZUGRIFF.titel,
            art.pflicht.associateWith { "com.example.fremd" } + ("name" to "Fremd-App"), stufe,
        )
        return Beispielprotokoll.zeile(n, Eintragstyp.EREIGNIS, Eintraege.json.encodeToString(Ereignis.serializer(), e))
    }

    /** Protokoll: Gefahr, Warnung, Hinweis (nie Meldung), Wächter-Zustand. */
    val zeilen: List<Kettenzeile> = listOf(
        ereignis(1, Ereignisart.ZUGRIFF_NEU),
        ereignis(2, Ereignisart.OVERLAY_NEU),
        ereignis(3, Ereignisart.KENNUNG_GEAENDERT),
        Beispielprotokoll.zeile(
            4,
            Eintragstyp.WAECHTER,
            Eintraege.json.encodeToString(
                Waechterbefund.serializer(),
                Waechterbefund(Waechter.BENACHRICHTIGUNGSZUGRIFF.titel, Befundart.ZUSTAND, "nicht mehr da: X", T, 4),
            ),
        ),
        ereignis(5, Ereignisart.AUTOFILL_NEU),
    )

    val app = Appzeile(
        paket = "de.ble1st.vigil.testapp",
        name = "Vigil-Testapp",
        quelle = Appquelle.SIDELOAD,
        installer = "com.android.shell",
        pausiert = true,
        vonVigilPausiert = true,
        freigegeben = false,
        vertraut = false,
        befunde = setOf(Appbefund.SIDELOAD),
        angefordert = setOf(KAMERA, KONTAKTE),
        gewaehrt = emptySet(),
        entzogen = setOf(KAMERA, KONTAKTE),
    )

    val apps = Appslage(
        listOf(
            app,
            app.copy(paket = "org.example.notizen", name = "Notizen", quelle = Appquelle.STORE, pausiert = false,
                vonVigilPausiert = false, befunde = emptySet(), entzogen = emptySet(), vertraut = true),
        ),
        zeroTrustAn = false,
    )

    val eingabe = Eingabelage(
        listOf(
            Eingabeeintrag("com.android.inputmethod.latin", "AOSP-Tastatur", Eingabeart.TASTATUR, system = true),
            Eingabeeintrag("org.example.tastatur", "Fremd-Tastatur", Eingabeart.TASTATUR, system = false),
            Eingabeeintrag("com.android.talkback", "TalkBack", Eingabeart.BEDIENUNGSHILFE, system = true),
            Eingabeeintrag("org.example.helfer", "Helfer", Eingabeart.BEDIENUNGSHILFE, system = false),
        ),
        aktiveIme = "org.example.tastatur",
        idAktiv = true,
    )

    private fun sl(i: Long, tag: Sicherheitstag, vararg d: String) =
        Sicherheitslogeintrag(i, tag.nummer, (T + i * 1000) * 1_000_000L, d.toList())

    val sicherheit = Sicherheitsprotokolllage(
        imSoll = false,
        zeilen = listOf(
            Sicherheitszeile(sl(1, Sicherheitstag.LOGGING_STOPPED), Meldestufe.GEFAHR, vorNeustart = true),
            Sicherheitszeile(sl(2, Sicherheitstag.ADB_SHELL_CMD, "ls"), Meldestufe.HINWEIS, vorNeustart = false),
            Sicherheitszeile(sl(3, Sicherheitstag.KEYGUARD_DISMISSED), null, vorNeustart = false),
            Sicherheitszeile(sl(4, Sicherheitstag.CERT_AUTHORITY_INSTALLED, "1", "CN=Test"), Meldestufe.WARNUNG, false),
        ),
    )
}
