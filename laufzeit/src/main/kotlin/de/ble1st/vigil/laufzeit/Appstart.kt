package de.ble1st.vigil.laufzeit

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import de.ble1st.vigil.kern.ereignis.Meldeziel

/**
 * **P-B1 (Feature-Test 6, 1.1.6): der eine Intent auf die Haupt-Activity.** Jede Mitteilung (Meldung, Gefahr, Ausfall,
 * Reaktion samt Knopf „Freigeben“, Bericht, Sammelmitteilung) und die Kacheln öffnen die App mit **derselben**
 * Intent-Form wie der Launcher: `ACTION_MAIN` + `CATEGORY_LAUNCHER` + Komponente, **ohne** Paket
 * (`Intent.makeMainActivity`), dazu [FLAGS] und optional das Ziel ([Meldeziel.EXTRA]; Extras und Flags zählen für
 * `Intent.filterEquals` nicht).
 *
 * Bis 1.1.5 kam der Mitteilungs-Intent aus `getLaunchIntentForPackage` – der trägt zusätzlich das Paket. Android
 * übernahm ihn beim Antippen (CLEAR_TOP + SINGLE_TOP an die Wurzel) als Identität des Tasks (`Task.setIntent`); jeder
 * folgende Launcher-Start passte nicht mehr (`Task.isSameIntentFilter` falsch) und legte eine weitere `MainActivity`
 * obenauf – im Feature-Test 6 fünf Instanzen, ein Zurück von der Startseite verließ die App nicht mehr. Seit 1.1.6 ist
 * die Haupt-Activity zusätzlich `singleTask` (Manifest: genau eine Instanz, auch bei fremden Intents wie `am start`);
 * die gleiche Form hier hält die Identität des Tasks gleich der des Launchers („Zuletzt verwendet“).
 */
object Appstart {
    /** Neuer Task nur, wenn keiner da ist; sonst die bestehende Instanz an der Wurzel (`onNewIntent`). */
    const val FLAGS: Int =
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

    /**
     * Der Intent auf die Haupt-Activity [haupt]; [ziel] = Meldeziel oder `null` (nur öffnen). Für `:app`, das die
     * Activity kennt (ohne Paketabfrage, etwa im Hauptfaden der Kachel).
     */
    fun intent(haupt: ComponentName, ziel: String? = null): Intent =
        mitZiel(Intent.makeMainActivity(haupt), ziel)

    /**
     * Wie oben, die Haupt-Activity aus dem Launcher-Eintrag des eigenen Pakets ([hauptActivity]). Ohne Eintrag (nur in
     * Modultests) dieselbe Aktion und Kategorie, auf das Paket beschränkt.
     */
    fun intent(context: Context, ziel: String? = null): Intent = hauptActivity(context)?.let { intent(it, ziel) }
        ?: mitZiel(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName),
            ziel,
        )

    /** Die Launcher-Activity des eigenen Pakets (`:app`: `MainActivity`); `null` ohne Launcher-Eintrag. */
    fun hauptActivity(context: Context): ComponentName? = runCatching {
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
    }.getOrNull()

    private fun mitZiel(i: Intent, ziel: String?): Intent {
        ziel?.let { i.putExtra(Meldeziel.EXTRA, it) }
        return i.addFlags(FLAGS)
    }
}
