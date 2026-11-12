package de.ble1st.vigil.daten.export

import de.ble1st.vigil.daten.schluessel.Attestierungspruefung
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.daten.schluessel.Schluesselquelle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.PublicKey
import java.security.cert.Certificate
import java.util.Base64

/**
 * **N13 `schluessel.json`:** öffentlicher Schlüssel und Attestierungskette des Protokollschlüsselpaars
 * `vigil_protokoll_sig`, damit ein PC die Echtheit prüfen kann (`tools/protokoll-pruefen.kts`: jede `sig` und die
 * Export-Signatur gegen [publicKey], die Kette gegen die gepinnten Google-Wurzeln). Google empfiehlt, Attestierungen
 * **nicht** auf dem Gerät zu verifizieren – ein kompromittiertes System könnte das Ergebnis fälschen.
 *
 * **Ein Schlüssel je Export:** Es gibt immer nur ein Protokollschlüsselpaar. Der Schlüsselwechsel (E-38/E-45) löscht
 * das alte Paar vor dem neuen (`Daten.ausweg`), sein öffentlicher Schlüssel ist danach nicht mehr lesbar; archivierte
 * Ketten bleiben „unprüfbar archiviert“. [id] (SHA-256 über den DER-`SubjectPublicKeyInfo`) benennt den Schlüssel.
 *
 * **Keine Nutzerdaten:** Vigil fordert keine ID-Attestierung an (kein `setDevicePropertiesAttestationIncluded`,
 * keine `setAttestationIds`, kein `setUniqueIdIncluded`) – die Key-Description enthält deshalb keine Geräte-IDs
 * (Seriennummer, IMEI, Modell). Challenge und Alias sind Vigil-eigen.
 *
 * @property v Schema (1). Felder neu ⇒ additiv; ältere Exporte ohne diese Datei bleiben lesbar.
 * @property publicKey Base64 des DER-`SubjectPublicKeyInfo` (X.509-Kodierung, `PublicKey.encoded`).
 * @property kette Base64-DER je Zertifikat, Leaf zuerst, Wurzel zuletzt; leer = keine Kette lesbar.
 */
@Serializable
data class Schluesselbeleg(
    val v: Int = SCHEMA,
    val alias: String,
    val verfahren: String,
    val id: String,
    val publicKey: String,
    val kette: List<String> = emptyList(),
) {
    companion object {
        const val SCHEMA: Int = 1

        /** Dateiname im Export-ZIP (im Manifest wie jede Inhaltsdatei). */
        const val DATEI: String = "schluessel.json"

        private val json = Json { encodeDefaults = true }
        private val lesenJson = Json { ignoreUnknownKeys = true }

        /** Der Beleg zu [oeffentlich] und [kette]. */
        fun von(oeffentlich: PublicKey, kette: List<Certificate>, alias: String): Schluesselbeleg = Schluesselbeleg(
            alias = alias,
            verfahren = KeystoreProtokollSchluessel.VERFAHREN,
            id = Attestierungspruefung.wurzelSha256(oeffentlich),
            publicKey = Base64.getEncoder().encodeToString(oeffentlich.encoded),
            kette = Attestierungspruefung.zertifikateBase64(kette),
        )

        /**
         * `schluessel.json` des Protokollschlüssels aus [quelle]; `null` = kein öffentlicher Schlüssel lesbar (dann
         * fehlt die Datei im Export, wie bei Exporten vor N13). Wirft nie.
         */
        fun datei(quelle: Schluesselquelle, alias: String = KeystoreProtokollSchluessel.ALIAS): ByteArray? =
            runCatching {
                val oeffentlich = quelle.oeffentlich(alias) ?: return@runCatching null
                val kette = runCatching { quelle.kette(alias) }.getOrDefault(emptyList())
                text(von(oeffentlich, kette, alias))
            }.getOrNull()

        /**
         * Die Schlüssel-ID ([id] von `schluessel.json`) des Schlüssels [alias] aus [quelle] – auch für die Seite
         * „Export“ (SA-03, `--geraeteschluessel`), damit beide dieselbe Ableitung nutzen; `null` = kein öffentlicher
         * Schlüssel lesbar. Wirft nie.
         */
        fun id(quelle: Schluesselquelle, alias: String = KeystoreProtokollSchluessel.ALIAS): String? = runCatching {
            quelle.oeffentlich(alias)?.let { Attestierungspruefung.wurzelSha256(it) }
        }.getOrNull()

        fun text(b: Schluesselbeleg): ByteArray = json.encodeToString(serializer(), b).toByteArray(Charsets.UTF_8)

        fun lesen(bytes: ByteArray): Schluesselbeleg? = runCatching {
            lesenJson.decodeFromString(serializer(), String(bytes, Charsets.UTF_8))
        }.getOrNull()
    }
}
