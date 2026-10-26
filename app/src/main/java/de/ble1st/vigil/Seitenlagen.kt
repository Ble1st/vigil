package de.ble1st.vigil

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.waechter.AppBewerter
import de.ble1st.vigil.kern.waechter.Browserhaertung
import de.ble1st.vigil.kern.waechter.SicherheitslogBewerter
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.einstellungen.Eingabeart
import de.ble1st.vigil.ui.einstellungen.Eingabeeintrag
import de.ble1st.vigil.ui.einstellungen.Eingabelage
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokolllage
import de.ble1st.vigil.ui.protokoll.Sicherheitszeile
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Appzeile
import de.ble1st.vigil.ui.waechter.Waechterlage
import de.ble1st.vigil.ui.waechter.Waechterlogik
import de.ble1st.vigil.waechter.AppLeser

/**
 * Lagen der M4-Seiten (Wächter, Apps, Eingabe, Sicherheitsprotokoll) aus den [Dienste]n – nur lesend, **auf dem
 * Strang** aufzurufen (`Bedienung.strang`). Werfen ist erlaubt: die Bedienung macht daraus „nicht lesbar“.
 */
internal class Seitenlagen(private val d: Dienste, private val app: Context) {
    /** Gesundheit (#23) und Grundlinien getrennt; nicht im Soll ⇒ „aus“. */
    fun waechter(): Waechterlage {
        val soll = runCatching { d.daten.soll.lesen().ids }.getOrNull()
        val aus = buildSet {
            if (soll != null) {
                if (ZERO_TRUST !in soll) add(Waechter.ZERO_TRUST)
                if (BERECHTIGUNGEN !in soll) add(Waechter.BERECHTIGUNGEN)
                if (SICHERHEITSPROTOKOLL !in soll) add(Waechter.SICHERHEITSPROTOKOLL)
                addAll(automatenAus(soll))
            }
        }
        return Waechterlage(
            gesundheit = d.gesundheit.stand(),
            grundlinien = runCatching { d.daten.grundlinien.lesen() }.getOrNull(),
            // Seit M5 Dl. 4: die Automaten laufen im AutomatikAusfuehrer (Gesundheit je Automat).
            verdrahtet = d.waechter.waechter + Waechterlogik.ABLAEUFE + Waechterlogik.AUTOMATEN,
            uebernehmbar = Waechter.entries.filterTo(mutableSetOf()) { d.waechter.uebernehmbar(it) },
            aus = aus,
            netzwegAusgesetzt = d.daten.besitz.lesen().getOrNull()?.get(Besitzer.NETZWEG)?.isNotEmpty() == true,
            auswege = runCatching { d.auswege.ansehen() }.getOrNull(),
            // F-Netzprotokoll-Auswertung (1.1.0): Lage aus `netzverkehr.json` (Zahlen, Pakete – nie Domains).
            netz = runCatching { d.netz.verkehr.auswertungslage() }.getOrNull(),
            // F-WLAN-Standortrecht (1.1.11): Schalter, Recht, Standortfunktion, Netzname nur zur Anzeige (live).
            wlanOrt = runCatching { Wlanortdienst(app, d).lage() }.getOrNull(),
        )
    }

    /** Automaten ohne Wirkung: Katalog-ID nicht im Soll bzw. Automatik-Einstellung aus (E-86). */
    private fun automatenAus(soll: Set<KatalogId>): Set<Waechter> {
        val w = runCatching { d.daten.werte.lesen() }.getOrNull()
        return buildSet {
            if (USB_AUTOSPERRE !in soll) add(Waechter.USB_AUTOSPERRE)
            if (DIEBSTAHL !in soll) add(Waechter.DIEBSTAHL_SPERRE)
            if (INAKTIVITAET !in soll) add(Waechter.INAKTIVITAET)
            if (TAEGLICH !in soll) add(Waechter.TAEGLICHER_NEUSTART)
            if (WLAN_SCHALTER !in soll && DIEBSTAHL !in soll) add(Waechter.NETZWEG)
            if (d.daten.kiosk.lesen().getOrNull()?.aktiv != true) add(Waechter.KIOSK)
            if (w != null) {
                if (!w.simNotschalter) add(Waechter.SIM_NOTSCHALTER)
                if (w.offlineSchwellen.isEmpty()) add(Waechter.OFFLINE)
                if (!w.funkAusWlan && !w.funkAusBt) add(Waechter.FUNK_AUS)
            }
        }
    }

    /**
     * Alle Apps außer Vigil mit Appstand, Pausier-Rücklesen und Befunden der App-Prüfung. **System-Apps** stehen mit
     * `system = true` in der Liste (die Seite blendet sie ohne Filter „System“ aus): auch vorinstallierte Apps lassen
     * sich pausieren, ihre Mobilfunkdaten sperren und – bei Chromium-Browsern wie Chrome im Google-Image oder
     * Vanadium – härten; die Prüfstelle L3 schützt dabei unverändert die kritischen Pakete.
     */
    fun apps(): Appslage {
        val stand = d.daten.apps.lesen()
        val alle = AppLeser(app).lesen()
        // Eine Liste für alle Pakete: einmal lesen; `null` = nicht lesbar (nie „nicht gesperrt“).
        val mobil = d.pakete.mobildatenListe()
        // Pro-App-Menü: L3 (öffentliche Prüfstelle) urteilt, ob die App überhaupt pausiert/eingeschränkt werden darf.
        val f = runCatching { d.fakten.fakten() }.getOrNull()
        val zeilen = alle.filter { it.paket != app.packageName }.map { a ->
            Appzeile(
                paket = a.paket,
                name = a.name,
                quelle = a.quelle,
                installer = a.installer,
                pausiert = runCatching { d.pakete.pausiert(a.paket) }.getOrNull(),
                vonVigilPausiert = a.paket in stand.pausiert,
                freigegeben = a.paket in stand.freigegeben,
                vertraut = a.paket in stand.vertraut,
                befunde = AppBewerter.befunde(a, null),
                angefordert = a.angefordert,
                gewaehrt = a.gewaehrt,
                entzogen = stand.entzogen[a.paket].orEmpty(),
                geschuetzt = f != null &&
                    Pruefstelle.bewerten(Anfrage.PaketeSperren(setOf(a.paket)), f) !is Urteil.Erlaubt,
                mobildatenGesperrt = a.paket in stand.mobildatenGesperrt,
                mobildatenIst = mobil?.let { a.paket in it },
                browserGehaertet = a.paket in stand.browserGehaertet,
                browserIst = browserIst(a.paket),
                system = a.system,
                zurueckgegeben = stand.zurueckgegeben[a.paket].orEmpty(),
            )
        }
        return Appslage(zeilen, ZERO_TRUST in d.daten.soll.lesen().ids)
    }

    /** Rücklesen der Härtung (nur unterstützte Browser): volles Profil gesetzt? `null` = nicht lesbar/kein Browser. */
    private fun browserIst(paket: String): Boolean? = if (Browserhaertung.unterstuetzt(paket)) {
        d.pakete.browserRestriktionen(paket)?.let { Browserhaertung.gehaertet(paket, it) }
    } else {
        null
    }

    /** Installierte Tastaturen und Bedienungshilfen mit `FLAG_SYSTEM`, aktive Tastatur, ID im Soll. */
    fun eingabe(): Eingabelage {
        val pm = app.packageManager
        val imes = app.getSystemService(InputMethodManager::class.java).inputMethodList.map { i ->
            val info = i.serviceInfo.applicationInfo
            Eingabeeintrag(i.packageName, i.loadLabel(pm).toString(), Eingabeart.TASTATUR, system(info))
        }
        val dienste = app.getSystemService(AccessibilityManager::class.java)
            .installedAccessibilityServiceList.map { s: AccessibilityServiceInfo ->
                val si = s.resolveInfo.serviceInfo
                Eingabeeintrag(
                    si.packageName,
                    s.resolveInfo.loadLabel(pm).toString(),
                    Eingabeart.BEDIENUNGSHILFE,
                    system(si.applicationInfo),
                )
            }
        return Eingabelage(
            eintraege = (imes + dienste).distinctBy { it.art to it.paket },
            aktiveIme = runCatching { d.system.aktiveIme() }.getOrNull(),
            idAktiv = EINGABE in d.daten.soll.lesen().ids,
        )
    }

    /** Gesicherte Einträge mit Stufe (Tag → Stufe-Tabelle); Herkunft „vor Neustart“ aus der Vor-Neustart-Ablage. */
    fun sicherheitsprotokoll(): Sicherheitsprotokolllage {
        val vor = d.daten.vorNeustart.lesen().mapTo(HashSet()) { it.zeitNs to it.tag }
        val zeilen = d.daten.sicherheitsprotokoll.eintraege().map { e ->
            val stufe = runCatching { SicherheitslogBewerter.einordnen(e, app.packageName)?.stufe }.getOrNull()
            Sicherheitszeile(e, stufe, (e.zeitNs to e.tag) in vor)
        }
        val netz = runCatching { d.netz.lage() }.getOrNull()
        return Sicherheitsprotokolllage(SICHERHEITSPROTOKOLL in d.daten.soll.lesen().ids, zeilen, netz)
    }

    private fun system(info: ApplicationInfo): Boolean =
        (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

    private companion object {
        val ZERO_TRUST = KatalogId("app_allowlist_suspension")
        val BERECHTIGUNGEN = KatalogId("permission_guard")
        val SICHERHEITSPROTOKOLL = KatalogId("security_logging")
        val EINGABE = KatalogId("accessibility_ime_allowlist")
        val USB_AUTOSPERRE = KatalogId("usb_autolock_on_screen_off")
        val DIEBSTAHL = KatalogId("lockscreen_lockdown")
        val INAKTIVITAET = KatalogId("inactivity_reboot")
        val TAEGLICH = KatalogId("daily_reboot")
        val WLAN_SCHALTER = KatalogId("wifi_state")
    }
}
