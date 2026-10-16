package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/**
 * **N1 Support-Meldung** (Recherche 2026-10-16, Abschnitt A): der Text, den Android in einer von Vigil gesperrten
 * Einstellung statt „Vom Administrator deaktiviert“ zeigt (`setShortSupportMessage`, höchstens [MAX_KURZ] Zeichen)
 * bzw. in den Details der Geräteverwaltung (`setLongSupportMessage`). Keine Katalog-ID, immer an; kein
 * Änderungspfad, weil die Meldung nichts am Schutz ändert (sie erklärt ihn nur). Die Texte enthalten nie
 * Nutzerdaten.
 */
interface Supportmeldung {
    /** Beide Texte anbringen und die kurze Meldung zur Bestätigung zurücklesen; wirft nie. */
    fun anbringen(kurz: String, lang: String): Supportergebnis

    companion object {
        /** Grenze von `setShortSupportMessage` (längere Texte kürzt Android selbst ab). */
        const val MAX_KURZ: Int = 200

        /** Kurzen Text auf [MAX_KURZ] Zeichen begrenzen (an einer Wortgrenze, mit Auslassungszeichen). */
        fun begrenzen(text: String): String {
            val t = text.trim()
            if (t.length <= MAX_KURZ) return t
            val kopf = t.take(MAX_KURZ - 1)
            val wort = kopf.lastIndexOf(' ').takeIf { it > MAX_KURZ / 2 } ?: kopf.length
            return kopf.take(wort).trimEnd() + "…"
        }
    }
}

/**
 * Ergebnis von [Supportmeldung.anbringen].
 *
 * @property angebracht beide Setter liefen ohne Ausnahme.
 * @property bestaetigt Rücklesen der kurzen Meldung stimmt (`null` = nicht lesbar). Nur für das Log, nie fail-closed.
 * @property grund Ausnahmeklasse, wenn [angebracht] `false` ist (ohne Rolle lehnt DPM mit `SecurityException` ab).
 */
data class Supportergebnis(val angebracht: Boolean, val bestaetigt: Boolean?, val grund: String? = null) {
    fun text(): String = when {
        !angebracht -> "nicht angebracht (${grund ?: "?"})"
        bestaetigt == true -> "angebracht, rückgelesen"
        bestaetigt == false -> "angebracht, Rücklesen weicht ab"
        else -> "angebracht, Rücklesen nicht möglich"
    }
}

/** Android-Implementierung über `DevicePolicyManager` (API 24, jeder aktive Admin; auf dem Strang aufrufen). */
class AndroidSupportmeldung(context: Context) : Supportmeldung {
    private val app: Context = context.applicationContext
    private val admin: ComponentName = AndroidDpmZugriff.admin(app)
    private val dpm: DevicePolicyManager
        get() {
            Hauptfadenpruefung.pruefen("Supportmeldung")
            return app.getSystemService(DevicePolicyManager::class.java)
        }

    override fun anbringen(kurz: String, lang: String): Supportergebnis {
        val k = Supportmeldung.begrenzen(kurz)
        val gesetzt = runCatching {
            val d = dpm
            d.setShortSupportMessage(admin, k)
            d.setLongSupportMessage(admin, lang.trim())
        }
        return gesetzt.fold(
            onSuccess = {
                val zurueck = runCatching { dpm.getShortSupportMessage(admin)?.toString() }.getOrNull()
                Supportergebnis(true, zurueck?.let { it == k })
            },
            onFailure = { Supportergebnis(false, null, it.javaClass.simpleName) },
        )
    }
}
