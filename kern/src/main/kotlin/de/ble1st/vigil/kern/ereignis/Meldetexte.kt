package de.ble1st.vigil.kern.ereignis

/**
 * Klartext einer Meldung (Plan §4.3, E-59; M3-Befund 8 „keine Rohkennungen“).
 *
 * @property titel kurze Überschrift (privat; die öffentliche Fassung sagt nur „Gefahr erkannt“/„Warnung“).
 * @property text was passiert ist – mit App-Namen, **ohne** Paketnamen, Komponenten oder Katalog-IDs.
 * @property wasTun was der Nutzer jetzt tun kann.
 * @property detail Rohkennungen (Paket, Komponente, Fingerabdruck, Katalog-IDs) – nur im Detail, `null` = keine.
 */
data class Meldetext(val titel: String, val text: String, val wasTun: String, val detail: String?) {
    /** Langtext der Benachrichtigung: Text, „Was tun“, Detail. */
    val lang: String get() = listOfNotNull(text, "Was tun: $wasTun", detail?.let { "Detail: $it" }).joinToString("\n")
}

/**
 * **Melder-Klartexte** je Ereignisart (rein, getestet in `MeldetexteTest`): Titel, Text, „was tun“, Detail. Die Arten
 * aus Dl. 3 und M5 haben einen allgemeinen Text, bis ihr Wächter kommt.
 */
object Meldetexte {
    @Suppress("CyclomaticComplexMethod", "LongMethod") // eine Zeile je Ereignisart
    fun fuer(e: Ereignis): Meldetext {
        val n = e.nutzlast
        val name = n[NAME] ?: "Eine App"
        val app = "„$name“"
        val detail = listOfNotNull(n[PAKET]?.let { "Paket $it" }, n[DETAIL]).joinToString(" · ").ifEmpty { null }
        return when (e.art) {
            Ereignisart.BEDIENUNGSHILFE_NEU -> Meldetext(
                "Neue Bedienungshilfe aktiv",
                "$app kann jetzt den Bildschirm lesen und das Gerät bedienen.",
                "Warst du das nicht: Einstellungen → Bedienungshilfen öffnen, den Dienst ausschalten und die App " +
                    "prüfen.",
                detail,
            )
            Ereignisart.ZUGRIFF_NEU -> Meldetext(
                "Neuer Benachrichtigungszugriff",
                "$app kann jetzt alle Benachrichtigungen mitlesen – auch Einmal-Codes.",
                "Warst du das nicht: Einstellungen → Apps → Spezieller App-Zugriff → Benachrichtigungszugriff, " +
                    "Zugriff entziehen.",
                detail,
            )
            Ereignisart.GERAETEADMIN_NEU -> Meldetext(
                "Neuer Geräteadministrator",
                "$app ist jetzt Geräteadministrator und kann etwa das Gerät sperren.",
                "Warst du das nicht: Einstellungen → Sicherheit → Geräteadmin-Apps, die App deaktivieren und " +
                    "entfernen.",
                detail,
            )
            Ereignisart.AUTOFILL_NEU -> Meldetext(
                "Autofill-Dienst gewechselt",
                "$app trägt jetzt Formulare und Passwörter ein und sieht, was du dort eingibst.",
                "Warst du das nicht: Einstellungen → Passwörter und Autofill, den bisherigen Dienst wählen.",
                detail,
            )
            Ereignisart.OVERLAY_NEU -> Meldetext(
                "Neues Overlay-Recht",
                "$app darf jetzt über anderen Apps einblenden – so lassen sich Eingaben abfangen.",
                "Warst du das nicht: Einstellungen → Apps → Spezieller App-Zugriff → Über anderen Apps einblenden, " +
                    "Recht entziehen.",
                detail,
            )
            Ereignisart.APP_AUFFAELLIG -> Meldetext(
                "Auffällige App",
                "$app ${n[BEFUND] ?: "ist auffällig"}.",
                "Hast du das nicht selbst erlaubt: Einstellungen → Apps → Spezieller App-Zugriff → Unbekannte Apps " +
                    "installieren, Erlaubnis entziehen; sonst die App prüfen.",
                detail,
            )
            Ereignisart.ADB_AN -> Meldetext(
                "USB-Debugging ist an",
                "Über USB kann ein Computer das Gerät steuern, Apps installieren und Daten lesen.",
                "Brauchst du es nicht: Entwickleroptionen → USB-Debugging aus, oder in Vigil die ADB-Sperre setzen.",
                n["phase"]?.let { "Phase: $it" },
            )
            Ereignisart.NUTZER_CA_NEU -> Meldetext(
                "Neues Nutzer-Zertifikat",
                "Ein Zertifikat einer Zertifizierungsstelle wurde installiert ($name). Damit lässt sich " +
                    "verschlüsselter Verkehr mitlesen.",
                "Warst du das nicht: Einstellungen → Sicherheit → Verschlüsselung und Anmeldedaten → " +
                    "Nutzer-Zertifikate, entfernen. Sonst in Vigil als bekannt übernehmen (mit PIN).",
                n[SHA256]?.let { "SHA-256 $it" },
            )
            Ereignisart.SICHERHEITSPROTOKOLL -> Meldetext(
                "Sicherheitsprotokoll: ${n[TEXT] ?: "Auffälligkeit"}",
                "${n[TEXT] ?: "Ein auffälliger Eintrag"} (${n[HERKUNFT] ?: "laufend"}).",
                "Prüfe, ob du das warst; das Sicherheitsprotokoll in Vigil zeigt die Einzelheiten.",
                listOfNotNull(n[TAG], n[DETAIL]).joinToString(" · ").ifEmpty { null },
            )
            Ereignisart.STANDARD_APP_GEAENDERT -> Meldetext(
                "Standard-App geändert",
                "Neue Standard-App für ${n[ROLLE] ?: "eine Rolle"}: $app.",
                "Warst du das nicht: Einstellungen → Apps → Standard-Apps prüfen und zurückstellen.",
                n[PAKET]?.let { "Paket $it" },
            )
            Ereignisart.SOLL_ABWEICHUNG -> Meldetext(
                "Schutz weicht vom Soll ab",
                "Richtlinien waren nicht wie eingestellt – ${n["reparatur"] ?: "geprüft"}.",
                "Nichts zu tun, wenn repariert; sonst Vigil öffnen und den Schutz prüfen.",
                n[IDS]?.let { "Richtlinien $it" },
            )
            Ereignisart.PROTOKOLL_BRUCH -> Meldetext(
                "Protokollkette gebrochen",
                "Das Vigil-Protokoll wurde verändert oder beschädigt.",
                "Protokoll exportieren und aufbewahren; Vigil zeigt die Stelle im Protokoll.",
                n[BEFUND],
            )
            else -> Meldetext(
                "Vigil meldet: ${e.art.name.lowercase().replace('_', ' ')}",
                e.quelle,
                "Vigil öffnen und die Meldung ansehen.",
                n.entries.sortedBy { it.key }.joinToString(" · ") { "${it.key}: ${it.value}" }.ifEmpty { null },
            )
        }
    }
}
