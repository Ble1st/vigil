package de.ble1st.vigil.kern.nutzer

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.SCHRITT
import de.ble1st.vigil.kern.modell.Anzeigetexte
import de.ble1st.vigil.kern.ports.Uhr

/**
 * Wie Vigil (im Hauptnutzer, als Device Owner) einen Nebennutzer sieht. Vigil merkt sich den Leihnutzer, den es
 * selbst angelegt hat (im Prozess); jeder andere Nebennutzer ist [FREMD].
 */
enum class Leihnutzerstatus {
    /** Kein Nebennutzer auf dem Gerät. */
    KEINER,

    /** Vigils Leihnutzer ist angelegt, läuft aber nicht (Wechsel gescheitert) – Android verwirft ihn beim Neustart. */
    VORHANDEN,

    /** Vigils Leihnutzer läuft (im Hintergrund oder gerade im Wechsel). */
    AKTIV,

    /** Ein Nebennutzer, den Vigil nicht (in diesem Prozess) angelegt hat – Vigil legt dann keinen weiteren an. */
    FREMD,
}

/**
 * Die Lage für den Leihnutzer – jedes Feld `null` heißt **nicht lesbar** (fail-closed: unlesbar ist nie „geht“).
 *
 * @property deviceOwner Vigil ist Device Owner (nur er darf `createAndManageUser`/`switchUser`).
 * @property hauptnutzer Vigil läuft im Systemnutzer (im Leihnutzer selbst ist Vigil nur Profile Owner).
 * @property mehrnutzer `UserManager.supportsMultipleUsers()` – das Gerät kann überhaupt mehrere Nutzer.
 * @property nutzerAnzahl Nutzer auf dem Gerät einschließlich des Hauptnutzers.
 * @property hoechstens Nutzerlimit des Geräts; `null` = unbekannt (Android legt es nicht öffentlich offen – dann
 *   meldet erst das System beim Anlegen „Limit erreicht“, ohne dass etwas geändert ist).
 * @property status siehe [Leihnutzerstatus].
 * @property nutzerwechselGesperrt `no_user_switch` wirkt (strenger Kiosk) – der Rückweg über den Nutzerwechsel fehlte.
 * @property kioskAktiv der Vigil-Kiosk läuft (Lock Task) – ein Nutzerwechsel wäre ein Ausweg aus dem Kiosk.
 * @property addUserImSoll `add_user` steht im Soll. Hindert **nicht**: `createAndManageUser` des Device Owners legt
 *   den Nutzer an der Restriktion vorbei an (AOSP `DevicePolicyManagerService.createAndManageUser` →
 *   `UserManagerInternal.createUserEvenWhenDisallowed`); Vigil hebt `add_user` dafür nie auf. Nur Anzeige.
 */
data class Nutzerlage(
    val deviceOwner: Boolean?,
    val hauptnutzer: Boolean?,
    val mehrnutzer: Boolean?,
    val nutzerAnzahl: Int?,
    val hoechstens: Int?,
    val status: Leihnutzerstatus?,
    val nutzerwechselGesperrt: Boolean?,
    val kioskAktiv: Boolean?,
    val addUserImSoll: Boolean?,
)

/** Warum Vigil keinen Leihnutzer startet (Text in der Oberfläche: „Nicht möglich – Vigil änderte nichts: …“). */
enum class Leihnutzerhindernis {
    /** Ein Wert der [Nutzerlage] ist nicht lesbar. */
    LAGE_UNLESBAR,
    KEIN_DEVICE_OWNER,
    NICHT_HAUPTNUTZER,
    KEIN_MEHRNUTZER,
    NUTZERLIMIT,
    ANDERER_NUTZER,
    NUTZERWECHSEL_GESPERRT,
    KIOSK_AKTIV,
    NAME_UNGUELTIG,

    /** Android lehnte das Anlegen ab (Grund in [Leihnutzerergebnis.NichtMoeglich.detail]). */
    SYSTEM_ABGELEHNT,

    /** Android lehnte den Wechsel in den vorhandenen Leihnutzer ab. */
    WECHSEL_ABGELEHNT,
}

/** Was ein Start tun würde: einen neuen Leihnutzer anlegen und hineinwechseln, oder nur in den vorhandenen wechseln. */
enum class Leihnutzerschritt { ANLEGEN, WECHSELN }

/** Urteil über einen Start: [Erlaubt] mit dem Schritt oder [Nicht] mit dem Hindernis. */
sealed interface Leihnutzerurteil {
    data class Erlaubt(val schritt: Leihnutzerschritt, val name: String) : Leihnutzerurteil

    data class Nicht(val hindernis: Leihnutzerhindernis) : Leihnutzerurteil
}

/** Ergebnis von [Leihnutzerstart.starten]. */
sealed interface Leihnutzerergebnis {
    /** Android wechselt in den Leihnutzer; [angelegt] = neu angelegt (sonst der vorhandene). */
    data class Gestartet(val angelegt: Boolean) : Leihnutzerergebnis

    /**
     * Angelegt, aber der Wechsel scheiterte. Vigil entfernt den Nutzer **nicht** (kein Löschcode): er ist ephemer,
     * Android verwirft ihn beim nächsten Neustart; „Leihnutzer starten“ wechselt bis dahin in ihn.
     */
    data object AngelegtOhneWechsel : Leihnutzerergebnis

    /** Nichts geändert. [detail]: technischer Grund des Systems (Ausnahmeklasse, Fehlercode), sonst `null`. */
    data class NichtMoeglich(val hindernis: Leihnutzerhindernis, val detail: String? = null) : Leihnutzerergebnis
}

/** Ablehnung durch Android beim Anlegen (aus `UserManager.UserOperationException` bzw. einer Ausnahme). */
data class Systemablehnung(val nutzerlimit: Boolean, val detail: String)

/**
 * Port (`:geraet/AndroidLeihnutzer`): Lesen, Anlegen, Wechseln. Die Systemaufrufe stehen nur in `:geraet` (Konsist
 * „Systemsetter nur in geraet“). Es gibt bewusst **kein** Entfernen (E-8, Konsist „kein Löschcode“): der Leihnutzer
 * ist ephemer, Android verwirft ihn beim Abmelden/Wechsel und beim Neustart selbst.
 */
interface Leihnutzergeraet {
    /** Gerätelage; Soll- und Kiosk-Felder füllt der Aufrufer ([Leihnutzerstart]). */
    fun lage(): Nutzerlage

    /** `createAndManageUser(…, MAKE_USER_EPHEMERAL | SKIP_SETUP_WIZARD)`; Erfolg = Vigil merkt sich den Nutzer. */
    fun anlegen(name: String): Systemablehnung?

    /** `switchUser` in den gemerkten Leihnutzer; `false` = abgelehnt oder keiner gemerkt. */
    fun wechseln(): Boolean
}

/**
 * **Leihnutzer** (Reise, Werkstatt, Verleihen): ein ephemerer Nebennutzer, den Android beim Abmelden samt Daten
 * verwirft. Reine Regeln – [pruefen] entscheidet **vor** jedem Systemaufruf; was nicht sicher geht, wird nicht
 * versucht (fail-closed, „Vigil änderte nichts“).
 */
object Leihnutzerregel {
    /** Vorgabe für den Namen (Oberfläche). */
    const val NAME_VORGABE: String = "Gast"

    /** Höchstens so viele Zeichen (Code Points) – unter dem Android-Limit, damit nichts still gekürzt wird. */
    const val NAME_MAX: Int = 40

    /**
     * Der feste **Grundschutz im Leihnutzer** (Vigil ist dort Profile Owner und setzt nur diese Restriktionen, lokal
     * für den Leihnutzer – nie etwas am Hauptnutzer). Schlüssel = Werte der `UserManager.DISALLOW_*`-Konstanten:
     * * `no_install_unknown_sources` – keine Apps aus Dateien (Sideload) im geliehenen Gerät,
     * * `no_debugging_features` – keine Entwickleroptionen/kein Debugging aus dem Leihnutzer heraus,
     * * `no_config_credentials` – keine Nutzer-CA-Zertifikate oder Anmeldedaten (kein Mitlesen per eigenem Zertifikat).
     *
     * Bewusst **nicht**: `no_usb_file_transfer` (darf nur der Eigentümer des Hauptnutzers setzen; gilt geräteweit über
     * den Soll des Hauptnutzers), `no_modify_accounts` (Konten verschwinden mit dem Leihnutzer; ohne Konto wäre er
     * beim Verleihen kaum nutzbar), `no_install_apps` (gleicher Grund).
     */
    val GRUNDSCHUTZ: List<String> =
        listOf("no_install_unknown_sources", "no_debugging_features", "no_config_credentials")

    /** Bereinigter Name (leer ⇒ [NAME_VORGABE]); `null` = ungültig (Steuerzeichen, mehrzeilig, zu lang). */
    fun name(eingabe: String): String? {
        val n = Anzeigetexte.bereinigtName(eingabe).ifEmpty { NAME_VORGABE }
        val laenge = n.codePointCount(0, n.length)
        return n.takeIf { laenge <= NAME_MAX && Anzeigetexte.mangelName(it) == null }
    }

    /**
     * Zulässigkeit eines Starts, in fester Reihenfolge: Rolle (Device Owner im Hauptnutzer), Mehrnutzer-Fähigkeit,
     * Kiosk/Nutzerwechsel-Sperre (sonst fehlte der Rückweg), vorhandener Nebennutzer, Nutzerlimit, Name. Ein
     * vorhandener **eigener** Leihnutzer wird nicht verdoppelt – der Start wechselt in ihn. `add_user` im Soll
     * hindert nicht ([Nutzerlage.addUserImSoll]).
     */
    @Suppress("CyclomaticComplexMethod") // eine flache Prüfkette, je Hindernis ein Zweig
    fun pruefen(l: Nutzerlage, eingabe: String): Leihnutzerurteil {
        val hindernis = when {
            l.deviceOwner == null || l.hauptnutzer == null || l.mehrnutzer == null || l.status == null ||
                l.nutzerwechselGesperrt == null || l.kioskAktiv == null -> Leihnutzerhindernis.LAGE_UNLESBAR
            !l.hauptnutzer -> Leihnutzerhindernis.NICHT_HAUPTNUTZER
            !l.deviceOwner -> Leihnutzerhindernis.KEIN_DEVICE_OWNER
            !l.mehrnutzer -> Leihnutzerhindernis.KEIN_MEHRNUTZER
            l.kioskAktiv -> Leihnutzerhindernis.KIOSK_AKTIV
            l.nutzerwechselGesperrt -> Leihnutzerhindernis.NUTZERWECHSEL_GESPERRT
            l.status == Leihnutzerstatus.FREMD -> Leihnutzerhindernis.ANDERER_NUTZER
            l.status == Leihnutzerstatus.KEINER && limitErreicht(l) -> Leihnutzerhindernis.NUTZERLIMIT
            else -> null
        }
        val name = name(eingabe)
        val schritt = if (l.status == Leihnutzerstatus.KEINER) Leihnutzerschritt.ANLEGEN else Leihnutzerschritt.WECHSELN
        return when {
            hindernis != null -> Leihnutzerurteil.Nicht(hindernis)
            name == null -> Leihnutzerurteil.Nicht(Leihnutzerhindernis.NAME_UNGUELTIG)
            else -> Leihnutzerurteil.Erlaubt(schritt, name)
        }
    }

    /** Limit bekannt und erreicht; unbekannte Anzahl bei bekanntem Limit zählt als erreicht (fail-closed). */
    private fun limitErreicht(l: Nutzerlage): Boolean {
        val max = l.hoechstens ?: return false
        return (l.nutzerAnzahl ?: Int.MAX_VALUE) >= max
    }
}

/**
 * Der Start-Ablauf (auf dem Strang, nach bestandener frischer PIN – `Nachweisstelle.mitPin` im Aufrufer):
 * [Leihnutzerregel.pruefen] gegen die frisch gelesene Lage, dann **anlegen** (nur wenn keiner da ist) und
 * **wechseln**. Jeder Schritt mit Wirkung erzeugt ein Ereignis `LEIHNUTZER` (Hinweis, Protokoll): „angelegt“ und
 * „gestartet“. Scheitert das Anlegen, ist nichts geändert; scheitert der Wechsel nach dem Anlegen, bleibt der
 * ephemere Nutzer bis zum Neustart (nie entfernt).
 *
 * @param ergaenzen füllt Soll-/Kiosk-Felder der Gerätelage (`add_user` im Soll, Kiosk aktiv).
 * @param melden gibt ein Ereignis in die Pipeline (`Verteiler.ereignis`).
 */
class Leihnutzerstart(
    private val geraet: Leihnutzergeraet,
    private val uhr: Uhr,
    private val ergaenzen: (Nutzerlage) -> Nutzerlage,
    private val melden: (Ereignis) -> Unit,
) {
    /** Die aktuelle Lage (Seite „Leihnutzer“); eine Ausnahme beim Lesen ⇒ alles `null` (unlesbar). */
    fun lage(): Nutzerlage = runCatching { ergaenzen(geraet.lage()) }.getOrDefault(UNLESBAR)

    @Suppress("ReturnCount") // nicht zulässig, Anlegen abgelehnt, Wechsel abgelehnt, gestartet
    fun starten(eingabe: String): Leihnutzerergebnis {
        val urteil = Leihnutzerregel.pruefen(lage(), eingabe)
        if (urteil is Leihnutzerurteil.Nicht) return Leihnutzerergebnis.NichtMoeglich(urteil.hindernis)
        val erlaubt = urteil as Leihnutzerurteil.Erlaubt
        val angelegt = erlaubt.schritt == Leihnutzerschritt.ANLEGEN
        if (angelegt) {
            val ablehnung = runCatching { geraet.anlegen(erlaubt.name) }
                .getOrElse { Systemablehnung(false, it.javaClass.simpleName) }
            if (ablehnung != null) {
                val h = if (ablehnung.nutzerlimit) {
                    Leihnutzerhindernis.NUTZERLIMIT
                } else {
                    Leihnutzerhindernis.SYSTEM_ABGELEHNT
                }
                return Leihnutzerergebnis.NichtMoeglich(h, ablehnung.detail)
            }
            ereignis(ANGELEGT)
        }
        if (!runCatching { geraet.wechseln() }.getOrDefault(false)) {
            return if (angelegt) {
                Leihnutzerergebnis.AngelegtOhneWechsel
            } else {
                Leihnutzerergebnis.NichtMoeglich(Leihnutzerhindernis.WECHSEL_ABGELEHNT)
            }
        }
        ereignis(GESTARTET)
        return Leihnutzerergebnis.Gestartet(angelegt)
    }

    private fun ereignis(schritt: String) {
        runCatching {
            melden(Ereignis(Ereignisart.LEIHNUTZER, uhr.wandMs(), uhr.laufMs(), QUELLE, mapOf(SCHRITT to schritt)))
        }
    }

    companion object {
        /** Quelle der Ereignisse (Protokoll). */
        const val QUELLE: String = "Leihnutzer"

        /** Werte der Nutzlast [SCHRITT]. */
        const val ANGELEGT: String = "angelegt"
        const val GESTARTET: String = "gestartet"

        val UNLESBAR: Nutzerlage = Nutzerlage(null, null, null, null, null, null, null, null, null)
    }
}
