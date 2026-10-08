package de.ble1st.vigil.kern.modell

/** Mindest-Komplexität der Displaysperre (`setRequiredPasswordComplexity`: LOW/MEDIUM/HIGH). */
enum class Komplexitaet { NIEDRIG, MITTEL, HOCH }

/** Wartungsfenster für Systemupdates in Minuten nach Mitternacht (Ende vor Start = über Mitternacht). */
data class Updatefenster(val startMinute: Int, val endeMinute: Int)

/** Was an einem Wert nicht stimmt (Text in der Oberfläche). */
enum class Wertmangel { STARKE_AUTH, SPERRZEIT, UPDATEFENSTER, DNS_HOST, PAKET }

/**
 * Die einstellbaren **Maßnahmenwerte** (E-43, Plan §3.4 `Einstellungen`): Vorgaben wie Warden (`WardenSettings`).
 * Gespeichert in `:daten`, gelesen von der Maßnahmen-Tabelle in `:geraet`; zurückgelesen wird gegen **genau**
 * diesen Wert. Nur die festen Auswahlen ([STARKE_AUTH_STUNDEN] …) sind gültig, damit Android keinen Wert still
 * auf seine Grenzen zieht (dann wiche das Rücklesen ab).
 *
 * @property eingabeFreigabe Dritt-Pakete, die trotz `accessibility_ime_allowlist` Tastatur/Bedienungshilfe sein
 *   dürfen.
 */
data class Einstellwerte(
    val starkeAuthStunden: Int = 4,
    val sperrzeitSekunden: Int = 60,
    val komplexitaet: Komplexitaet = Komplexitaet.HOCH,
    val updatefenster: Updatefenster = Updatefenster(FENSTER_START, FENSTER_ENDE),
    val dnsHost: String = "dns.quad9.net",
    val eingabeFreigabe: Set<String> = emptySet(),
) {
    /** Erster Mangel oder `null` = gültig. */
    fun mangel(): Wertmangel? = when {
        starkeAuthStunden !in STARKE_AUTH_STUNDEN -> Wertmangel.STARKE_AUTH
        sperrzeitSekunden !in SPERRZEIT_SEKUNDEN -> Wertmangel.SPERRZEIT
        updatefenster !in UPDATEFENSTER -> Wertmangel.UPDATEFENSTER
        !hostGueltig(dnsHost) -> Wertmangel.DNS_HOST
        eingabeFreigabe.any { !paketGueltig(it) } -> Wertmangel.PAKET
        else -> null
    }

    /** Katalog-IDs, deren Maßnahme einen Wert liest, der sich zwischen diesen Werten und [neu] unterscheidet. */
    fun betroffen(neu: Einstellwerte): Set<KatalogId> = buildSet {
        if (starkeAuthStunden != neu.starkeAuthStunden) add(STARKE_AUTH)
        if (sperrzeitSekunden != neu.sperrzeitSekunden) add(SPERRZEIT)
        if (komplexitaet != neu.komplexitaet) add(KOMPLEXITAET)
        if (updatefenster != neu.updatefenster) add(UPDATES)
        if (dnsHost != neu.dnsHost) add(DNS)
        if (eingabeFreigabe != neu.eingabeFreigabe) add(EINGABE)
    }.toSortedSet()

    companion object {
        val STARKE_AUTH: KatalogId = KatalogId("strong_auth_timeout")
        val SPERRZEIT: KatalogId = KatalogId("max_time_to_lock")
        val KOMPLEXITAET: KatalogId = KatalogId("required_password_complexity")
        val UPDATES: KatalogId = KatalogId("system_updates")
        val DNS: KatalogId = KatalogId("private_dns_enforced")
        val EINGABE: KatalogId = KatalogId("accessibility_ime_allowlist")

        /** Alle IDs mit einstellbarem Wert. */
        val IDS: Set<KatalogId> = sortedSetOf(STARKE_AUTH, SPERRZEIT, KOMPLEXITAET, UPDATES, DNS, EINGABE)

        /** Android: 1 h bis 72 h (`setRequiredStrongAuthTimeout`). */
        val STARKE_AUTH_STUNDEN: List<Int> = listOf(1, 2, 4, 8, 24, 72)
        val SPERRZEIT_SEKUNDEN: List<Int> = listOf(15, 30, 60, 120, 300, 600)
        val UPDATEFENSTER: List<Updatefenster> = listOf(
            Updatefenster(0, 120),
            Updatefenster(120, 240),
            Updatefenster(240, 360),
            Updatefenster(1320, 0),
        )

        private val HOST = Regex("^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")
        private val PAKET = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

        fun hostGueltig(h: String): Boolean = HOST.matches(h)

        fun paketGueltig(p: String): Boolean = p.length <= PAKET_MAX && PAKET.matches(p)

        private const val PAKET_MAX = 255
        private const val FENSTER_START = 120
        private const val FENSTER_ENDE = 240
    }
}
