package de.ble1st.vigil.daten.schluessel

import de.ble1st.vigil.kern.ports.Pfeffer
import de.ble1st.vigil.kern.ports.Zufall
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Wie ein HMAC-Schlüssel angelegt wird.
 *
 * @property nurEntsperrt `setUnlockedDeviceRequired(true)`, sofern eine sichere Displaysperre besteht (sonst gibt
 *   es keinen gesperrten Zustand, die Auflage brächte nichts; Muster Warden `PinManager.createPepperKeyV3`).
 * @property mitAttestierung V-02: `setAttestationChallenge` mit frischer Zufalls-Challenge bei der Erzeugung;
 *   die entstehende Zertifikatskette wird gegen den Google Hardware Attestation Root verifiziert und das Ergebnis
 *   in der Attestierungsablage gespeichert (V2-Format). Scheitert die Erzeugung mit Challenge, fällt die Quelle
 *   auf die Erzeugung ohne Challenge zurück – der Schlüssel bleibt wichtiger als der Nachweis.
 */
data class Schluesselvorgabe(val alias: String, val nurEntsperrt: Boolean, val mitAttestierung: Boolean = false)

/**
 * Zugriff auf den Schlüsselspeicher (Android: [AndroidSchluesselquelle]; Tests: JVM-Schlüssel im Speicher).
 * Beide Methoden dürfen werfen – [HmacSchluessel] fängt das ab.
 */
interface Schluesselquelle {
    /** Der vorhandene Schlüssel oder `null`, wenn es ihn nicht gibt. */
    fun vorhanden(alias: String): SecretKey?

    /** Erzeugt den Schlüssel neu und prüft ihn mit einer Probe-Rechnung; wirft, wenn keiner nutzbar ist. */
    fun erzeugen(vorgabe: Schluesselvorgabe): SecretKey

    /**
     * Löscht den Schlüssel [alias] (fehlt er, geschieht nichts). In `src/main` nur der E-38-Ausweg
     * (`Schluesselausweg`, nach PIN und Bestätigungswort); sonst nur der Debug-Build (Konsist).
     */
    fun loeschen(alias: String)
}

/**
 * HMAC-SHA256 mit einem nicht exportierbaren Schlüssel. Liefert `null` statt einer Ausnahme, wenn der Schlüssel
 * fehlt oder nicht rechnet. Einen fehlenden Schlüssel erzeugt er **nur**, wenn [darfErzeugen] es erlaubt – also
 * nur, solange nichts existiert, das mit dem alten Schlüssel berechnet wurde (sonst würde ein neuer Schlüssel
 * alte MACs bzw. PIN-Hashes still entwerten: Protokoll ⇒ falscher Bruch, PIN ⇒ Fehlversuch statt „nicht prüfbar“).
 */
class HmacSchluessel(
    private val quelle: Schluesselquelle,
    private val vorgabe: Schluesselvorgabe,
    private val darfErzeugen: () -> Boolean,
) {
    fun hmac(daten: ByteArray): ByteArray? = runCatching {
        val schluessel = quelle.vorhanden(vorgabe.alias) ?: if (darfErzeugen()) quelle.erzeugen(vorgabe) else null
        schluessel?.let { k ->
            Mac.getInstance(HMAC).run {
                init(k)
                doFinal(daten)
            }
        }
    }.getOrNull()

    companion object {
        const val HMAC: String = "HmacSHA256"
    }
}

/**
 * Port [ProtokollSchluessel] über den Keystore-Schlüssel [ALIAS] (Plan §2.7): **ohne** Nutzer-Authentifizierung
 * und **ohne** „nur entsperrt“ – das Protokoll wird auch im Hintergrund und bei gesperrtem Gerät geschrieben
 * (Wächter, Reaktionen, Boot). Erzeugt wird er nur bei leerer Protokolldatei.
 *
 * **V-02:** mit Attestierungs-Challenge erzeugt; die Kette wird gegen den Google-Root verifiziert und in der
 * Attestierungsablage gespeichert (Ergebnis „attestiert“/„nicht attestierbar“).
 */
class KeystoreProtokollSchluessel(quelle: Schluesselquelle, darfErzeugen: () -> Boolean) : ProtokollSchluessel {
    private val hmac = HmacSchluessel(
        quelle,
        Schluesselvorgabe(ALIAS, nurEntsperrt = false, mitAttestierung = true),
        darfErzeugen,
    )

    override fun mac(daten: ByteArray): ByteArray? = hmac.hmac(daten)

    companion object {
        const val ALIAS: String = "vigil_protokoll_mac"
    }
}

/**
 * Port [Pfeffer] über den Keystore-Schlüssel [ALIAS] (Plan §2.7, E-3, E-28). Entscheidung M2 Dl. 1:
 * * **kein** `setUserAuthenticationRequired`: Die Vigil-PIN ist der Nachweis (E-3) und muss gerade dann prüfbar
 *   sein, wenn die Android-Displaysperre fehlt, entfernt wurde oder geschwächt ist (Displaysperre-Wächter,
 *   Einführung, Emulator ohne Sperre) – ein an die Displaysperre gebundener Schlüssel würde dann ungültig bzw.
 *   unbenutzbar und sperrte den Nutzer aus. Die Ratenbremse (`PinBremse`) übernimmt das Durchprobieren; offline
 *   ist ohne den nicht exportierbaren Schlüssel nichts zu raten.
 * * **„nur entsperrt“** (`setUnlockedDeviceRequired`) wie Warden v3, wenn eine sichere Displaysperre besteht:
 *   Die PIN wird nur in Activities am entsperrten Gerät geprüft (Kachel über `unlockAndRun`, Kiosk läuft
 *   entsperrt); eine Hintergrund-Prüfung gibt es nicht.
 * Erzeugt wird er nur, solange kein PIN- oder Code-Hash gespeichert ist; fehlt er danach, liefert der Port
 * `null` ⇒ „nicht prüfbar“, und der Kern speichert keine PIN (E-28).
 *
 * **V-02:** mit Attestierungs-Challenge erzeugt; die Kette wird gegen den Google-Root verifiziert und in der
 * Attestierungsablage gespeichert (Ergebnis „attestiert“/„nicht attestierbar“).
 */
class KeystorePfeffer(quelle: Schluesselquelle, darfErzeugen: () -> Boolean) : Pfeffer {
    private val hmac = HmacSchluessel(
        quelle,
        Schluesselvorgabe(ALIAS, nurEntsperrt = true, mitAttestierung = true),
        darfErzeugen,
    )

    override fun hmac(wert: ByteArray): ByteArray? = hmac.hmac(wert)

    companion object {
        const val ALIAS: String = "vigil_pin_pfeffer"
    }
}

/**
 * Port [Zufall] über `SecureRandom` (Salz, Wiederherstellungscodes). Erst beim ersten Gebrauch erzeugt: direkt nach
 * dem Hochfahren kann `SecureRandom()` lange brauchen (M6-D1 Befund 3: ANR in `Daten.<init>`).
 */
class SicherZufall : Zufall {
    private val zufall by lazy { SecureRandom() }

    override fun bytes(anzahl: Int): ByteArray = ByteArray(anzahl).also { zufall.nextBytes(it) }
}
