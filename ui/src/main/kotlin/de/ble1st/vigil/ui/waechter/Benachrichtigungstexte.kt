package de.ble1st.vigil.ui.waechter

import android.content.res.Resources
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.KENNUNG
import de.ble1st.vigil.kern.ereignis.Meldetext
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.SHA256
import de.ble1st.vigil.kern.ereignis.SLOT
import de.ble1st.vigil.kern.ereignis.SPRUNG_MS
import de.ble1st.vigil.kern.ereignis.TAG
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Kerntexte
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.gemeinsam.text

/**
 * **D-1 (Emulator-Nachtest 2, 24.10.2026): Texte der Benachrichtigungen in der Sprache der App** – derselbe Weg wie
 * die Oberfläche, nur ohne Compose (der Melder postet aus Workern, Empfängern und vom Strang; `:app` reicht die
 * [Resources] des Sprachkontexts herein). Titel wie Liste und Detail der Seite Meldungen ([Kerntexte.meldetitel],
 * sonst der übersetzte Kern-Titel), „Was ist passiert“/„Was tun“ aus [Meldetextlokal], freie Kern-Texte (Mitteilungen,
 * Ausfälle, Berichte, Knöpfe) über [Kernuebersetzung].
 *
 * In deutscher App-Sprache ist eine Meldung **wörtlich** `Meldetexte.fuer(e)` (wie bisher); freie Kern-Texte gehen
 * auch dann durch [text] – die deutschen Ressourcen der Vorlagen sind wörtlich die Vorlagen, nur rohe
 * Ereignisart-Namen („Gefahrenmeldungen zusammengefasst … (ADB_AN)“) werden zu ihrem Anzeigenamen.
 */
object Benachrichtigungstexte {
    /** Ist [r] die deutsche Fassung (Kern-Texte unverändert)? */
    fun deutsch(r: Resources): Boolean = r.getString(R.string.ue_sprache) == DEUTSCH

    /** Titel, Text, „Was tun“ und Detail der Meldung [e] in der Sprache von [r]. */
    @Suppress("SpreadOperator") // getString nimmt die Werte nur als vararg
    fun meldung(r: Resources, e: Ereignis): Meldetext {
        val kern = Meldetexte.fuer(e)
        if (deutsch(r)) return kern
        val k = { t: String -> text(r, t) }
        return Meldetext(
            titel = Kerntexte.meldetitel(e)?.text(r, k) ?: k(kern.titel),
            text = Meldetextlokal.text(e, { res, a -> r.getString(res, *a) }, k),
            wasTun = r.getString(Meldetextlokal.wasTun(e)),
            detail = kern.detail?.let { detail(r, e, it, k) },
        )
    }

    /** Ein deutscher Kern-Text in der Sprache von [r]; ohne Zuordnung unverändert. */
    @Suppress("SpreadOperator") // getString nimmt die Werte nur als vararg
    fun text(r: Resources, kern: String): String =
        Kernuebersetzung.uebersetzen(kern, { res, a -> r.getString(res, *a) })

    /**
     * Das Detail (Rohkennungen) beschriftet wie die Detaildaten der Seite Meldungen ([Detailfelder]): die
     * Nutzlast-Felder, deren Wert im Kern-Detail steht, in dessen Reihenfolge („Policies: auto_time“ statt
     * „Richtlinien auto_time“). Passt kein Feld, bleibt das Kern-Detail übersetzt stehen.
     *
     * F-3 (Emulator-Nachtest 4, 24.10.2026): Die Einzelheiten ([DETAIL]) stehen **ohne** eigenes Etikett – die Zeile
     * trägt schon „Detail: …“ (`melder_detail`); sonst „Detail: Details: …“. Wie im deutschen Kern-Detail.
     */
    private fun detail(r: Resources, e: Ereignis, kern: String, k: (String) -> String): String {
        val felder = Meldetexte.anzeigeNutzlast(e).filter { (s, v) -> s in DETAILFELDER && v.isNotEmpty() && v in kern }
            .entries.sortedBy { kern.indexOf(it.value) }
        if (felder.isEmpty()) return k(kern)
        return felder.joinToString(TRENNER) { (s, v) ->
            val name = Detailfelder.feld(s)?.let(r::getString) ?: s
            if (s == DETAIL) k(v) else r.getString(R.string.m_daten_feld, name, k(v))
        }
    }

    /** Nutzlast-Felder, die `Meldetexte` ins Detail schreibt. */
    private val DETAILFELDER = setOf(PAKET, DETAIL, SHA256, TAG, KENNUNG, SPRUNG_MS, IDS, BEFUND, "phase", SLOT)
    private const val TRENNER = " · "
    private const val DEUTSCH = "de"
}
