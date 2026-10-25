package de.ble1st.vigil.ui.gemeinsam

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.auswertung.Dohdienst
import de.ble1st.vigil.kern.auswertung.Netzbefund
import de.ble1st.vigil.kern.auswertung.Netzerkennung
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.ui.R

/**
 * **F-Netzprotokoll-Auswertung (1.1.0):** Anzeigetexte der Etiketten (Nutzlast `befund`, `dienst`; Wächter-Detail,
 * Seite Netzverkehr). Deutsch wörtlich der Kern-Text; vollständiges `when` ohne `else` (ein neuer Wert bricht den Bau,
 * bis er Texte hat). Eigennamen der Dienste lauten in beiden Sprachen gleich.
 */
object Netzauswertungstexte {
    @StringRes
    fun befund(b: Netzbefund): Int = when (b) {
        Netzbefund.NEUE_ZIELE -> R.string.na_bf_neue_ziele
        Netzbefund.STILLE_APP -> R.string.na_bf_stille_app
        Netzbefund.OHNE_NAMEN -> R.string.na_bf_ohne_namen
        Netzbefund.SPERRE_ANSTIEG -> R.string.na_bf_sperre_anstieg
        Netzbefund.SPERRE_NEU -> R.string.na_bf_sperre_neu
        Netzbefund.DOT -> R.string.na_bf_dot
        Netzbefund.DOH_ADRESSE -> R.string.na_bf_doh_adresse
        Netzbefund.DOH_NAME -> R.string.na_bf_doh_name
    }

    @StringRes
    fun dienst(d: Dohdienst): Int = when (d) {
        Dohdienst.GOOGLE -> R.string.na_d_google
        Dohdienst.CLOUDFLARE -> R.string.na_d_cloudflare
        Dohdienst.QUAD9 -> R.string.na_d_quad9
        Dohdienst.OPENDNS -> R.string.na_d_opendns
        Dohdienst.ADGUARD -> R.string.na_d_adguard
        Dohdienst.NEXTDNS -> R.string.na_d_nextdns
        Dohdienst.CLEANBROWSING -> R.string.na_d_cleanbrowsing
        Dohdienst.DNS_SB -> R.string.na_d_dns_sb
        Dohdienst.MULLVAD -> R.string.na_d_mullvad
        Dohdienst.CONTROLD -> R.string.na_d_controld
        Dohdienst.DNS4EU -> R.string.na_d_dns4eu
        Dohdienst.UNBEKANNT -> R.string.na_d_unbekannt
    }

    @StringRes
    fun erkennung(e: Netzerkennung): Int = when (e) {
        Netzerkennung.NEUE_ZIELE -> R.string.na_e_neue_ziele
        Netzerkennung.BEI_SPERRE -> R.string.na_e_bei_sperre
        Netzerkennung.DNS_UMGEHUNG -> R.string.na_e_dns_umgehung
        Netzerkennung.OHNE_NAMEN -> R.string.na_e_ohne_namen
    }

    @StringRes
    fun stufe(s: Meldestufe): Int = when (s) {
        Meldestufe.HINWEIS -> R.string.na_s_hinweis
        Meldestufe.WARNUNG -> R.string.na_s_warnung
        Meldestufe.GEFAHR -> R.string.na_s_gefahr
    }
}

/** F-Netzprotokoll-Auswertung (1.1.0): Erkennungen übersetzt, „ · “ getrennt (Wächter-Detail, Seite Netzverkehr). */
@Composable
fun erkennungsliste(e: Set<Netzerkennung>): String =
    e.sorted().map { stringResource(Netzauswertungstexte.erkennung(it)) }.joinToString(" · ")
