package de.ble1st.vigil.waechter

import android.content.Context
import android.provider.Settings
import de.ble1st.vigil.kern.waechter.Adbstand
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **#1 Bedienungshilfen** (Warden `AccessibilityWatch`): `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` – je
 * Dienst ein Element (Schlüssel = Komponente). Gelesen wird die Einstellung selbst, nicht nur die gebundenen Dienste:
 * Ein Eintrag ist auch dann verdächtig, wenn `ACCESSIBILITY_ENABLED` gerade 0 ist (er wird beim nächsten Einschalten
 * aktiv). Beobachter: `Anker` (Signal `BEDIENUNGSHILFEN`).
 */
class BedienungshilfenLeser(context: Context, private val lage: Paketlage) : WaechterLeser<List<Element>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<Element> {
        val roh = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val fremd = lage.fremdPruefer()
        return Komponenten.zerlegen(roh).map { (paket, komponente) -> lage.element(paket, fremd, komponente) }
    }
}

/**
 * **#2 Benachrichtigungszugriff** (Warden `AccessWatch.checkListeners`): Secure-Wert
 * `enabled_notification_listeners` (Konstante im SDK versteckt), je Paket ein Element.
 */
class BenachrichtigungszugriffLeser(context: Context, private val lage: Paketlage) : WaechterLeser<List<Element>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<Element> {
        val roh = Settings.Secure.getString(app.contentResolver, BENACHRICHTIGUNGSZUGRIFF)
        val fremd = lage.fremdPruefer()
        return Komponenten.zerlegen(roh).map { it.first }.distinct().map { lage.element(it, fremd) }
    }

    companion object {
        /** `Settings.Secure.ENABLED_NOTIFICATION_LISTENERS` (versteckt). */
        const val BENACHRICHTIGUNGSZUGRIFF: String = "enabled_notification_listeners"
    }
}

/** **#7 USB-Debugging** (Warden `AdbWatch.lage`): `ADB_ENABLED`, `DEVELOPMENT_SETTINGS_ENABLED`. */
class AdbLeser(context: Context) : WaechterLeser<Adbstand> {
    private val app: Context = context.applicationContext

    override fun lesen(): Adbstand = Adbstand(
        adb = Settings.Global.getInt(app.contentResolver, Settings.Global.ADB_ENABLED, 0) != 0,
        entwickler = Settings.Global.getInt(app.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0,
    )
}
