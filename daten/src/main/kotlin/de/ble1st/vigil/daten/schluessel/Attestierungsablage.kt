package de.ble1st.vigil.daten.schluessel

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.speicher.JsonSpeicher
import de.ble1st.vigil.daten.speicher.Migration
import de.ble1st.vigil.daten.speicher.Migrationsschritt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * **V-02: gespeichertes Ergebnis der Key-Attestierung** je Schlüssel (`vigil_protokoll_mac`,
 * `vigil_pin_pfeffer`, `vigil_kanarie`) – das attestierte Zertifikat (als Base64-DER-Kette) und sein
 * SHA-256-Fingerabdruck, plus die Keystore-Stufe zum Zeitpunkt der Erzeugung.
 *
 * **Format V2** (Schemafeld `v`, wie jede Zustandsdatei, Plan §2.7): `{"eintraege": {alias: Eintrag}, "v": 2}`.
 * Die Migration ist **additiv** – `v: 1` (Einträge ohne Attestierungsfelder, also Schlüssel, die vor V-02
 * ohne Challenge erzeugt wurden) bleibt lesbar und wird beim Lesen auf V2 angehoben (`attestiert = false`).
 * **Ein Schlüssel ohne Datensatz ist ein V1-Schlüssel:** Er bleibt voll funktionsfähig (seine MACs und
 * PIN-Hashes gelten weiter), die Attestierung ist nur unbekannt – kein Fehler, kein Ersatz, kein Absturz.
 *
 * Ablageort: `zustand/attestierung.json` (unter `DatenOrte.zustand`), geschrieben nur bei der Erzeugung
 * eines Schlüssels (selten, auf dem Strang, nie auf dem Hauptfaden).
 */
@Serializable
data class Attestierungseintrag(
    val alias: String,
    /** Kette gegen den Google-Root verifiziert und Challenge geechoet. */
    val attestiert: Boolean = false,
    /** Keystore-Stufe bei der Erzeugung (`TEE`/`STRONGBOX`/`SOFTWARE`/…), `null` = nicht gelesen. */
    val sicherheitsstufe: String? = null,
    /** SHA-256 (hex) des attestierten Leaf-Zertifikats; nur bei `attestiert = true` gesetzt. */
    val zertifikatFingerabdruck: String? = null,
    /** Die attestierte Kette als Base64-DER je Zertifikat (Leaf zuerst); nur bei `attestiert = true`. */
    val zertifikate: List<String> = emptyList(),
    /** Wandzeit der Erzeugung (reiner Merkwert, kein Sicherheitsmerkmal – die Uhr ist nicht vertrauenswürdig). */
    val erstelltWandMs: Long = 0L,
    /**
     * `verifiedBootState` aus der Key-Description (`VERIFIED`/`SELF_SIGNED`/`UNVERIFIED`/`FAILED`, siehe
     * [Bootzustand.kennung]); `null` = nicht gelesen oder nicht attestiert. **Info, nicht blockierend** – additives
     * Feld ohne Migration (fehlt in älteren Dateien ⇒ `null`).
     */
    val verifiedBootState: String? = null,
)

/**
 * Wurzel der Datei: die Einträge je Alias. Das Schemafeld `v` hängt [JsonSpeicher] an und streift es beim
 * Lesen wieder ab (`ignoreUnknownKeys`) – Muster wie in jedem anderen Speicher eine `Form` je Datei.
 */
@Serializable
private data class Attestierungsform(
    val eintraege: Map<String, Attestierungseintrag> = emptyMap(),
)

/**
 * Ablage der Attestierungseinträge (eine Datei, Schlüssel = Alias). Lesen und Merken werfen nie:
 * ein unlesbarer oder fehlender Datensatz ist `null` bzw. `Result.failure` – die Attestierung ist ein
 * Nachweis, dessen Fehlen den Betrieb nicht stören darf (V-02: kein Absturz, kein Ausfall).
 */
class Attestierungsablage(datei: File) {
    private val speicher = JsonSpeicher(
        AtomareDatei(datei),
        Attestierungsform.serializer(),
        MIGRATION,
    )

    /** Der gespeicherte Eintrag zu [alias]; `null` = kein Datensatz (V1-Schlüssel) oder unlesbar. */
    fun lesen(alias: String): Attestierungseintrag? =
        runCatching { speicher.lesen()?.eintraege?.get(alias) }.getOrNull()

    /** Merkt [eintrag] (ersetzt einen vorhandenen Eintrag desselben Alias); wirft nie. */
    fun merken(eintrag: Attestierungseintrag): Result<Unit> = runCatching {
        val alt = speicher.lesen()?.eintraege ?: emptyMap()
        speicher.schreiben(Attestierungsform(alt + (eintrag.alias to eintrag))).getOrThrow()
    }

    /** Entfernt den Eintrag zu [alias] (nach `loeschen` des Schlüssels); wirft nie. */
    fun entfernen(alias: String): Result<Unit> = runCatching {
        val alt = speicher.lesen()?.eintraege ?: return@runCatching
        if (alias in alt) speicher.schreiben(Attestierungsform(alt - alias)).getOrThrow()
    }

    companion object {
        /**
         * V2-Format: Schritt `v1 → v2` trägt die Attestierungsfelder additiv nach (Default-Werte), ein
         * V1-Eintrag bleibt lesbar und bedeutet „Schlüssel ohne Attestierung“. Die globale
         * `Migration.VIGIL` (aktuell 1) bleibt unberührt – diese Datei ist die erste mit eigener Stufe.
         */
        val MIGRATION: Migration = Migration(
            aktuell = 2,
            schritte = mapOf(
                1 to Migrationsschritt { alt ->
                    val eintraege = alt["eintraege"]?.jsonObject ?: JsonObject(emptyMap())
                    val angehoben = eintraege.mapValues { (_, eintrag) ->
                        JsonObject(
                            eintrag.jsonObject + listOf(
                                "attestiert" to JsonPrimitive(false),
                                "sicherheitsstufe" to JsonNull,
                                "zertifikatFingerabdruck" to JsonNull,
                                "zertifikate" to JsonArray(emptyList()),
                                "erstelltWandMs" to JsonPrimitive(0L),
                            ),
                        )
                    }
                    JsonObject(alt.filterKeys { it != "eintraege" } + ("eintraege" to JsonObject(angehoben)))
                },
            ),
        )
    }
}
