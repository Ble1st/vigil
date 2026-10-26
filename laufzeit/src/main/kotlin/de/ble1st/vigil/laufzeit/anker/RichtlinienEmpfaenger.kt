package de.ble1st.vigil.laufzeit.anker

import android.app.admin.PolicyUpdateReceiver
import android.app.admin.PolicyUpdateResult
import android.app.admin.TargetUser
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.daten.speicher.Richtlinienpuffer
import de.ble1st.vigil.laufzeit.LaufzeitWirt

/**
 * **N14 Rückrufe der Policy-Engine** (`PolicyUpdateReceiver`, API 34; Manifest von `:laufzeit`, nur das System darf
 * senden: `BIND_DEVICE_ADMIN`). Wie der Device-Admin-Empfänger wird jeder Rückruf **nur eingereiht** (Signal
 * `RICHTLINIE`); bewertet wird auf dem Strang ([Richtlinienrueckruf]).
 *
 * Weitergegeben werden nur der **Policy-Identifier** (`DevicePolicyIdentifiers`, z. B. `userRestriction_no_debugging_
 * features`, `lockTask`, `permissionGrant`) und der Ergebniscode – nie die Zusatzangaben des Bundles (Paket-,
 * Rechte- oder Kontoname) und nie der Zielnutzer.
 *
 * **Welche Richtlinien Rückrufe liefern** [Einschätzung nach AOSP `DevicePolicyEngine` (Android 14–16), nicht im
 * SDK-Quelltext belegt; am Gerät zu prüfen]: nur die, die Android über die Policy-Engine (Coexistence-Framework)
 * verwaltet – Nutzer-Restriktionen (`userRestriction_*`), Lock Task, Rechte-Vergabe, gesperrte/pausierte Pakete,
 * Kamera, Keyguard-Merkmale, Bildschirmaufnahme, automatische Zeit/Zeitzone, USB-Datensignal, Memory Tagging,
 * Sicherheitsprotokoll, Passwort-Komplexität u. a. (`DevicePolicyIdentifiers`). **Keine** Rückrufe kommen für
 * Einstellungen außerhalb der Engine: `Settings.Global/Secure` (ADB, Entwickleroptionen, Private DNS über die
 * Settings), Organisationsname, Netzprotokoll, Support-Meldung, WLAN-/Bluetooth-Schalter. `onPolicySetResult` kommt
 * nach jedem Setzen über die Engine, also auch bei Erfolg (`RESULT_POLICY_SET`); `onPolicyChanged`, wenn eine
 * fremde Stelle (anderer Admin, Rollen-Inhaber, Advanced Protection) den von Vigil gesetzten Wert überstimmt oder
 * aufhebt.
 *
 * **Befund Emulatortest 16.10.2026 (API 35, r8test, B-1):** beim Gerätestart setzt die Policy-Engine die Richtlinien
 * **vor** der Nutzerentsperrung neu und sucht dabei den Empfänger (`DevicePolicyEngine: Couldn't find any receivers
 * that handle ACTION_DEVICE_POLICY_SET_RESULT`, 7 s vor `onUserUnlocking 0`). Der Empfänger war nicht
 * `directBootAware` – diese Boot-Rückrufe gingen verloren.
 *
 * **Behoben am 16.10.2026:** der Empfänger ist `directBootAware`. Ist der Nutzer noch gesperrt
 * ([Direktstart.entsperrt] `false`, CE-Speicher zu), läuft **nur** das Schreiben in den Puffer im Device-Protected-
 * Speicher ([Richtlinienabfluss.puffer], `:daten/Richtlinienpuffer`: Identifier, Code, Art, Zeitstempel – wie bisher
 * nie Zusatzangaben oder Zielnutzer; höchstens 50 Einträge). Kein Strang, keine Laufzeit, kein CE-Zugriff – auch die
 * Application verschiebt ihren Start bis zur Entsperrung ([Direktstart.nachEntsperren]). Nach der Entsperrung leert
 * der Boot-Abgleich (`BOOT_COMPLETED`) den Puffer und gibt die Einträge als normale Rückrufe an den
 * [Richtlinienrueckruf][de.ble1st.vigil.laufzeit.takt.Richtlinienrueckruf] (Schritt „Richtlinien-Rückrufe aus dem
 * Direktstart“). Bei entsperrtem Gerät bleibt der bisherige Weg: direkt einreihen. Das Puffern **ist** im
 * Direktstart das Einreihen (Konsist „Richtlinien-Empfänger reiht nur ein oder puffert“: kein Warten, kein
 * Blockieren, kein Zugriff auf die Laufzeit vor der Prüfung – eine Datei mit höchstens 50 Einträgen).
 */
class RichtlinienEmpfaenger : PolicyUpdateReceiver() {
    override fun onPolicySetResult(
        context: Context,
        policyIdentifier: String,
        additionalPolicyParams: Bundle,
        targetUser: TargetUser,
        policyUpdateResult: PolicyUpdateResult,
    ) = einreihen(context, ERGEBNIS, policyIdentifier, policyUpdateResult.resultCode)

    override fun onPolicyChanged(
        context: Context,
        policyIdentifier: String,
        additionalPolicyParams: Bundle,
        targetUser: TargetUser,
        policyUpdateResult: PolicyUpdateResult,
    ) = einreihen(context, GEAENDERT, policyIdentifier, policyUpdateResult.resultCode)

    private fun einreihen(context: Context, art: String, richtlinie: String, code: Int) {
        val wand = System.currentTimeMillis()
        val lauf = SystemClock.elapsedRealtime()
        // B-1: im Direktstart nur in den DE-Puffer – nichts, was den CE-Speicher oder die Laufzeit berührt.
        if (!Direktstart.entsperrt(context)) {
            puffern(context, Richtlinienpuffer.Eintrag(art, name(richtlinie), code, wand, lauf))
            return
        }
        // V-B1 Nebenbefund (1.1.9): entsperrt, aber der Prozessstart wartet noch auf ACTION_USER_UNLOCKED ⇒ zuerst
        // nachholen, damit die Startroutine vor diesem Signal auf dem Strang steht. Sonst ohne Wirkung.
        Direktstart.nachholen(context, "Richtlinien-Rückruf")
        val zusatz = mapOf(ART to art, RICHTLINIE to name(richtlinie), ERGEBNIS_CODE to "$code")
        val e = Systemereignis(Signal.RICHTLINIE, wand, lauf, zusatz)
        // Nur einreihen: die Laufzeit entsteht erst auf dem Strang (ANR-Schutz wie im Device-Admin-Empfänger).
        val wirt = context.applicationContext as? LaufzeitWirt
        if (wirt == null) {
            Log.w(TAG, "ohne Laufzeit: ${e.signal}")
            return
        }
        wirt.strang.einreihen { wirt.laufzeit.verteiler.verteilen(e) }
    }

    /** Direktstart: anhängen und sofort zurück (kein Strang, keine Laufzeit). Scheitert es, bleibt nur das Log. */
    private fun puffern(context: Context, e: Richtlinienpuffer.Eintrag) {
        val r = runCatching { Richtlinienabfluss.puffer(context).anhaengen(e).getOrThrow() }
        Log.i(TAG, "Direktstart: Rückruf ${e.art} ${e.richtlinie} (${e.code}) gepuffert: ${r.isSuccess}")
    }

    companion object {
        /** Zusatz `art`: `geaendert` (`onPolicyChanged`) oder `ergebnis` (`onPolicySetResult`). */
        const val ART: String = "art"
        const val GEAENDERT: String = "geaendert"
        const val ERGEBNIS: String = "ergebnis"

        /** Zusatz: Policy-Identifier (gekürzt, nur `[A-Za-z0-9_.-]`). */
        const val RICHTLINIE: String = "richtlinie"

        /** Zusatz: `PolicyUpdateResult.resultCode` als Text. */
        const val ERGEBNIS_CODE: String = "code"

        /** Codes von `PolicyUpdateResult` (Konstanten des SDK, hier für die reine Bewertung gespiegelt). */
        const val GESETZT: Int = PolicyUpdateResult.RESULT_POLICY_SET
        const val AUFGEHOBEN: Int = PolicyUpdateResult.RESULT_POLICY_CLEARED
        const val KONFLIKT: Int = PolicyUpdateResult.RESULT_FAILURE_CONFLICTING_ADMIN_POLICY
        const val SPEICHERGRENZE: Int = PolicyUpdateResult.RESULT_FAILURE_STORAGE_LIMIT_REACHED
        const val HARDWAREGRENZE: Int = PolicyUpdateResult.RESULT_FAILURE_HARDWARE_LIMITATION
        const val UNBEKANNT: Int = PolicyUpdateResult.RESULT_FAILURE_UNKNOWN
        private const val TAG = "VigilRichtlinie"
        private const val MAX_NAME = 80
        private val UNERLAUBT = Regex("[^A-Za-z0-9_.-]")

        /** Policy-Identifier als Name (kein Nutzerdatum): nur `[A-Za-z0-9_.-]`, höchstens 80 Zeichen, leer ⇒ `?`. */
        fun name(richtlinie: String): String = richtlinie.replace(UNERLAUBT, "").take(MAX_NAME).ifEmpty { "?" }
    }
}
