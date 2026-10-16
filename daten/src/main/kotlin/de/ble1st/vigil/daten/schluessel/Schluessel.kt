package de.ble1st.vigil.daten.schluessel

import de.ble1st.vigil.kern.ports.Pfeffer
import de.ble1st.vigil.kern.ports.Zufall
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import java.security.Key
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.Certificate
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Wie ein Schlüssel angelegt wird.
 *
 * @property nurEntsperrt `setUnlockedDeviceRequired(true)`, sofern eine sichere Displaysperre besteht (sonst gibt
 *   es keinen gesperrten Zustand, die Auflage brächte nichts; Muster Warden `PinManager.createPepperKeyV3`).
 * @property mitAttestierung V-02: `setAttestationChallenge` mit frischer Zufalls-Challenge bei der Erzeugung;
 *   die entstehende Zertifikatskette wird gegen den Google Hardware Attestation Root verifiziert und das Ergebnis
 *   in der Attestierungsablage gespeichert (V2-Format). Scheitert die Erzeugung mit Challenge, fällt die Quelle
 *   auf die Erzeugung ohne Challenge zurück – der Schlüssel bleibt wichtiger als der Nachweis.
 * @property paar **E-45:** `true` = asymmetrisches Schlüsselpaar (EC P-256, SIGN|VERIFY) statt HMAC-SHA256 –
 *   nur der Protokollschlüssel nutzt das; Pfeffer und Kanarie bleiben HMAC.
 */
data class Schluesselvorgabe(
    val alias: String,
    val nurEntsperrt: Boolean,
    val mitAttestierung: Boolean = false,
    val paar: Boolean = false,
)

/**
 * Zugriff auf den Schlüsselspeicher (Android: [AndroidSchluesselquelle]; Tests: JVM-Schlüssel im Speicher).
 * Beide Methoden dürfen werfen – [HmacSchluessel] fängt das ab.
 */
interface Schluesselquelle {
    /** Der vorhandene Schlüssel (HMAC: `SecretKey`, Paar: `PrivateKey`) oder `null`, wenn es ihn nicht gibt. */
    fun vorhanden(alias: String): Key?

    /** Der öffentliche Schlüssel des Paares [alias] (aus dem Zertifikat); `null` = keiner oder nicht lesbar. */
    fun oeffentlich(alias: String): PublicKey?

    /**
     * **N13:** die Attestierungskette des Paares [alias] (Leaf zuerst, wie Keystore sie liefert); leer = keine
     * oder nicht lesbar. Nur für den Export (`schluessel.json`), geprüft wird sie am PC.
     */
    fun kette(alias: String): List<Certificate> = emptyList()

    /** Erzeugt den Schlüssel neu und prüft ihn mit einer Probe-Rechnung; wirft, wenn keiner nutzbar ist. */
    fun erzeugen(vorgabe: Schluesselvorgabe): Key

    /**
     * Löscht den Schlüssel [alias] (fehlt er, geschieht nichts). In `src/main` nur der E-38/E-45-Ausweg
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
        val schluessel = quelle.vorhanden(vorgabe.alias) as? SecretKey
            ?: if (darfErzeugen()) quelle.erzeugen(vorgabe) as? SecretKey else null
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
 * Port [ProtokollSchluessel] über das Keystore-Schlüsselpaar [ALIAS] (Plan §2.7; **E-45:** ECDSA P-256 statt
 * HMAC – ein HMAC-Schlüssel lieferte auf dem Core-M6 keine Attestierungskette, das Paar attestiert gegen die
 * Google-Wurzel): **ohne** Nutzer-Authentifizierung und **ohne** „nur entsperrt“ – das Protokoll wird auch im
 * Hintergrund und bei gesperrtem Gerät geschrieben (Wächter, Reaktionen, Boot). Erzeugt wird es nur bei leerer
 * Protokolldatei (nach dem E-38/E-45-Ausweg ist sie leer).
 *
 * **V-02:** mit Attestierungs-Challenge erzeugt; die Kette wird gegen den Google-Root verifiziert und in der
 * Attestierungsablage gespeichert (Ergebnis „attestiert“/„nicht attestierbar“).
 */
class KeystoreProtokollSchluessel(
    private val quelle: Schluesselquelle,
    private val darfErzeugen: () -> Boolean,
) : ProtokollSchluessel {
    override fun signieren(daten: ByteArray): ByteArray? = runCatching {
        val privat = quelle.vorhanden(ALIAS) as? PrivateKey
            ?: if (darfErzeugen()) quelle.erzeugen(VORGABE) as? PrivateKey else null
        privat?.let { k ->
            Signature.getInstance(VERFAHREN).run {
                initSign(k)
                update(daten)
                sign()
            }
        }
    }.getOrNull()

    override fun verifizieren(daten: ByteArray, signatur: ByteArray): Boolean? {
        // Schlüssel fehlt ⇒ null (nicht prüfbar); eine ungültige/kaputte Signatur ⇒ false (Bruch).
        val oeffentlich = runCatching { quelle.oeffentlich(ALIAS) }.getOrNull() ?: return null
        return runCatching {
            Signature.getInstance(VERFAHREN).run {
                initVerify(oeffentlich)
                update(daten)
                verify(signatur)
            }
        }.getOrDefault(false)
    }

    companion object {
        /** E-45: ECDSA-Schlüsselpaar (Signaturen statt HMAC). */
        const val ALIAS: String = "vigil_protokoll_sig"

        /** Alt (vor E-45): HMAC-Schlüssel – wird beim Ausweg (E-38/E-45) mit gelöscht. */
        const val ALIAS_ALT: String = "vigil_protokoll_mac"

        /** JCA-Name des Signaturverfahrens (EC P-256 mit SHA-256). */
        const val VERFAHREN: String = "SHA256withECDSA"

        private val VORGABE = Schluesselvorgabe(ALIAS, nurEntsperrt = false, mitAttestierung = true, paar = true)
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
