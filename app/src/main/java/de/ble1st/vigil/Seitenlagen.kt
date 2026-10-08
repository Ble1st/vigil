package de.ble1st.vigil

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.waechter.AppBewerter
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
            }
        }
        return Waechterlage(
            gesundheit = d.gesundheit.stand(),
            grundlinien = runCatching { d.daten.grundlinien.lesen() }.getOrNull(),
            verdrahtet = d.waechter.waechter + Waechterlogik.ABLAEUFE,
            uebernehmbar = Waechter.entries.filterTo(mutableSetOf()) { d.waechter.uebernehmbar(it) },
            aus = aus,
        )
    }

    /** Dritt-Apps (ohne System und Vigil) mit Appstand, Pausier-Rücklesen und Befunden der App-Prüfung. */
    fun apps(): Appslage {
        val stand = d.daten.apps.lesen()
        val alle = AppLeser(app).lesen()
        val zeilen = alle.filter { !it.system && it.paket != app.packageName }.map { a ->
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
            )
        }
        return Appslage(zeilen, ZERO_TRUST in d.daten.soll.lesen().ids)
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
        return Sicherheitsprotokolllage(SICHERHEITSPROTOKOLL in d.daten.soll.lesen().ids, zeilen)
    }

    private fun system(info: ApplicationInfo): Boolean =
        (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

    private companion object {
        val ZERO_TRUST = KatalogId("app_allowlist_suspension")
        val BERECHTIGUNGEN = KatalogId("permission_guard")
        val SICHERHEITSPROTOKOLL = KatalogId("security_logging")
        val EINGABE = KatalogId("accessibility_ime_allowlist")
    }
}
