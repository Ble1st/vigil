package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Ein Migrationsschritt von Version `n` auf `n + 1` (nur additiv, Plan §2.7). */
fun interface Migrationsschritt {
    fun anwenden(alt: JsonObject): JsonObject
}

/**
 * Schema-Migration über das Feld `v` jeder Zustandsdatei (Plan §2.7).
 *
 * **Stand M2:** [AKTUELL] = 1, **keine** Schritte – M0 und M1 schrieben keine Zustandsdateien, die Migration
 * M0 → M2 ist leer. Eine Datei ohne `v` oder mit `v` > [aktuell] (von einer neueren Version geschrieben) ist
 * unlesbar: der Speicher meldet einen Fehler statt zu raten (fail-closed beim Soll, Standardwerte nur dort, wo
 * es ausdrücklich steht).
 */
class Migration(val aktuell: Int = AKTUELL, private val schritte: Map<Int, Migrationsschritt> = emptyMap()) {
    fun hochziehen(obj: JsonObject): JsonObject {
        val v = checkNotNull(obj[FELD]?.jsonPrimitive?.intOrNull) { "Schemafeld „v“ fehlt" }
        check(v in 1..aktuell) { "Schema v$v unbekannt (diese Version kennt v1…v$aktuell)" }
        var stand = v
        var o = obj
        while (stand < aktuell) {
            val schritt = checkNotNull(schritte[stand]) { "keine Migration v$stand → v${stand + 1}" }
            stand++
            o = JsonObject(schritt.anwenden(o) + (FELD to JsonPrimitive(stand)))
        }
        return o
    }

    companion object {
        const val FELD: String = "v"
        const val AKTUELL: Int = 1

        /** Die Migrationen von Vigil (M2: keine). */
        val VIGIL: Migration = Migration()
    }
}

/**
 * Eine Zustandsdatei als JSON-Objekt mit Schemafeld `v`, atomar ersetzt ([AtomareDatei]: Temp-Datei, `fsync`,
 * Umbenennen, `fsync` des Verzeichnisses).
 *
 * **Warum kein DataStore** (Plan §2.7 nannte DataStore, Entscheidung M2 Dl. 1): (1) Die `:kern`-Ports sind
 * synchron (`SollSpeicher.schreiben` muss vor der DPM-Wirkung abgeschlossen sein); DataStore ist suspend-basiert
 * und bräuchte `runBlocking` auf dem Strang. (2) Für 1.2.1 ist das `fsync` im Quelltext **nicht belegt** (die
 * Version liegt nicht im Gradle-Cache); in 1.1.7 (`FileWriteScope.writeData`) ruft DataStore `fd.sync()` auf die
 * Temp-Datei und benennt dann um, ein `fsync` des Verzeichnisses fand sich dort nicht. (3) DataStore verlangt
 * genau eine Instanz je Datei im Prozess. Eine eigene atomare Datei ist kleiner, synchron und in jedem Schritt
 * prüfbar.
 *
 * **Ohne fsync-Hook – Re-Check bei Wechsel (V-17, Bericht Abschnitt 5, 09.10.2026):** DataStore persistiert
 * ohne `fsync`-Hook: kein `fsync` des Verzeichnisses nach dem Umbenennen (die Dauerhaftigkeit des Rename
 * bleibt ungesichert), kein commit-Hook. Die Begründung oben trägt deshalb nur, solange DataStore keines
 * davon exponiert – **bei einem Wechsel der DataStore-Version** (oder einer Wiedereinführung von DataStore)
 * ist der Vergleich gegen den Quelltext der neuen Version zu wiederholen
 * (`FileWriteScope`/`OkioWriteScope.writeData`: `sync`/`flush` auf die Temp-Datei, `atomicMove`,
 * Verzeichnis-`fsync`, Single-Instance-Regel) und dieser Absatz neu zu bewerten.
 *
 * Die Speicherformen ([serializer]) gehören zu `:daten`, nicht zum Kern: Aufzählungen stehen als Namen darin,
 * damit unbekannte Werte einer späteren Version lesbar bleiben.
 */
class JsonSpeicher<T>(
    private val datei: AtomareDatei,
    private val serializer: KSerializer<T>,
    private val migration: Migration = Migration.VIGIL,
) {
    /** Der gespeicherte Wert, `null` wenn die Datei fehlt. Wirft bei unlesbarer oder zu neuer Datei. */
    fun lesen(): T? {
        val bytes = datei.lesen() ?: return null
        val obj = json.parseToJsonElement(String(bytes, Charsets.UTF_8)).jsonObject
        return json.decodeFromJsonElement(serializer, migration.hochziehen(obj))
    }

    /** Schreibt atomar mit `fsync`; erst nach Erfolg gilt der Wert als gespeichert. */
    fun schreiben(wert: T): Result<Unit> = runCatching {
        val obj = json.encodeToJsonElement(serializer, wert).jsonObject
        val mitV = JsonObject(obj + (Migration.FELD to JsonPrimitive(migration.aktuell)))
        val text = json.encodeToString(JsonObject.serializer(), mitV)
        datei.schreiben(text.toByteArray(Charsets.UTF_8)).getOrThrow()
    }

    /** Gibt es die Datei? */
    fun vorhanden(): Boolean = datei.datei.isFile

    companion object {
        val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
