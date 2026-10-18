package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager

/**
 * [DpmZugriff] im Speicher: verhält sich wie ein gehorsames System (Setzen ändert den gelesenen Wert). Schalter
 * für Fehlerbilder: [deviceOwner], [hauptfaden], [funktionen], [dhcpAntwortet], [eingabeAbgelehnt],
 * [usbAbschaltbar], [frpUnterstuetzt], [threadNetzwerkUnterstuetztWert], [appFunktionenUnterstuetztWert],
 * [lesenWirft], [dnsCode], [eingabeTastaturAbgelehnt], [rechteIgnoriert], [restriktionAbgelehnt],
 * [restriktionVerworfen], [backupUnlesbar]; Anzeigetexte: [orgName], [sperrText].
 */
class FakeDpmZugriff : DpmZugriff {
    var deviceOwner = true
    var hauptfaden = false
    var funktionen = mutableSetOf(
        "android.hardware.wifi",
        "android.hardware.bluetooth",
        "android.hardware.telephony",
        "android.hardware.telephony.euicc",
    )

    /** Restriktionsschlüssel, deren Setzen Android mit einer Ausnahme ablehnt (z. B. flag-gebundenes NFC). */
    val restriktionAbgelehnt = mutableSetOf<String>()

    /** Restriktionsschlüssel, die Android still verwirft (Setzen „gelingt“, Rücklesen fehlt). */
    val restriktionVerworfen = mutableSetOf<String>()
    var backupUnlesbar = false
    var dhcpAntwortet = true

    /** Android lehnt jede **neue** Liste ab (Listen gleich dem aktuellen Stand und `null` gehen durch). */
    var eingabeAbgelehnt = false

    /** Teilerfolg: die Bedienungshilfen-Liste wird übernommen, eine neue Tastaturliste abgelehnt. */
    var eingabeTastaturAbgelehnt = false
    var netzKennungWert: String? = null
    var usbAbschaltbarWert = true
    var frpUnterstuetztWert = true
    var threadNetzwerkUnterstuetztWert = true
    var appFunktionenUnterstuetztWert = true
    var lesenWirft = false
    var dnsCode = DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR
    var netz = NetzZustand.VALIDIERT

    val restriktionen = sortedSetOf<String>()
    var keyguard = 0
    var kamera = false
    var bildschirmaufnahme = false
    var backup: Boolean = true
    var sicherheitslog = false
    var netzlog = false
    var frp = false
    var frpKonten: List<String> = emptyList()
    var usbDaten = true
    var eingabe = Eingabelisten(null, null)
    var update: Updatevorgabe? = null
    var dhcp = 0
    var wlanStufe = DevicePolicyManager.WIFI_SECURITY_OPEN
    var komplex = DevicePolicyManager.PASSWORD_COMPLEXITY_NONE
    var starkeAuth = 0L
    var sperrzeit = 0L
    var schutz = false
    var dns = DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC
    var standort = true
    var nearby = false
    var autoZeit = false
    var autoZeitzone = false
    var berechtigung = DevicePolicyManager.PERMISSION_POLICY_PROMPT
    var appFunktionen = false
    val pausiert = sortedSetOf<String>()
    val nichtPausierbar = mutableSetOf<String>()
    var gesperrt = 0
    var neustarts = 0
    var bootZaehlerWert = -1L

    private fun <T> lies(wert: T): T {
        check(!lesenWirft) { "lesen gestört" }
        return wert
    }

    override fun istDeviceOwner() = deviceOwner

    override fun hauptfaden() = hauptfaden

    override fun hatFunktion(funktion: String) = funktion in funktionen

    override fun restriktionen(): Set<String> = lies(restriktionen.toSet())

    /** Am Nutzer wirksam, ohne dass dieser Admin sie setzt (hängender Rest / Basis); Auffrischen entfernt sie. */
    val haengend: MutableSet<String> = mutableSetOf()

    override fun restriktionenWirksam(): Set<String> = lies(restriktionen.toSet() + haengend)

    override fun restriktionAuffrischen(schluessel: String) {
        restriktionSetzen(schluessel, true)
        restriktionSetzen(schluessel, false)
        haengend -= schluessel
    }

    override fun restriktionSetzen(schluessel: String, an: Boolean) {
        require(schluessel !in restriktionAbgelehnt) { "Restriktion $schluessel abgelehnt" }
        if (schluessel in restriktionVerworfen) return
        if (an) restriktionen += schluessel else restriktionen -= schluessel
    }

    override fun threadNetzwerkUnterstuetzt() = threadNetzwerkUnterstuetztWert

    override fun appFunktionenUnterstuetzt() = appFunktionenUnterstuetztWert

    override fun appFunktionenGesperrt() = lies(appFunktionen)

    override fun appFunktionenSetzen(an: Boolean) {
        appFunktionen = an
    }

    override fun keyguardBits() = lies(keyguard)

    override fun keyguardBitsSetzen(bits: Int) {
        keyguard = bits
    }

    override fun kameraAus() = lies(kamera)

    override fun kameraAusSetzen(aus: Boolean) {
        kamera = aus
    }

    override fun bildschirmaufnahmeAus() = lies(bildschirmaufnahme)

    override fun bildschirmaufnahmeAusSetzen(aus: Boolean) {
        bildschirmaufnahme = aus
    }

    override fun backupDienst(): Boolean? = if (backupUnlesbar) null else lies(backup)

    override fun backupDienstSetzen(an: Boolean) {
        backup = an
    }

    override fun sicherheitsprotokoll() = lies(sicherheitslog)

    override fun sicherheitsprotokollSetzen(an: Boolean) {
        sicherheitslog = an
    }

    override fun netzprotokoll() = lies(netzlog)

    override fun netzprotokollSetzen(an: Boolean) {
        netzlog = an
    }

    override fun frpUnterstuetzt() = frpUnterstuetztWert

    override fun frpAn() = lies(frp)

    override fun frpKonten() = lies(frpKonten)

    override fun frpSetzen(an: Boolean, konten: List<String>) {
        frp = an
        frpKonten = konten
    }

    override fun usbAbschaltbar() = usbAbschaltbarWert

    override fun usbDatenAn() = lies(usbDaten)

    override fun usbDatenSetzen(an: Boolean) {
        check(usbAbschaltbarWert || an) { "USB-HAL" }
        usbDaten = an
    }

    override fun eingabelisten() = lies(eingabe)

    override fun eingabelistenSetzen(bedienungshilfen: List<String>?, tastaturen: List<String>?): Boolean {
        val aOk = !(eingabeAbgelehnt && bedienungshilfen != null && bedienungshilfen != eingabe.bedienungshilfen)
        val tOk = !((eingabeAbgelehnt || eingabeTastaturAbgelehnt) &&
            tastaturen != null && tastaturen != eingabe.tastaturen)
        if (aOk) eingabe = eingabe.copy(bedienungshilfen = bedienungshilfen)
        if (tOk) eingabe = eingabe.copy(tastaturen = tastaturen)
        return aOk && tOk
    }

    override fun updatevorgabe() = lies(update)

    override fun updatevorgabeSetzen(vorgabe: Updatevorgabe?) {
        update = vorgabe
    }

    override fun dhcpSetzen(flags: Int) {
        dhcp = flags
    }

    override fun dhcpLesen(warteMs: Long): Int? = if (dhcpAntwortet && !hauptfaden) lies(dhcp) else null

    override fun wlanMindeststufe() = lies(wlanStufe)

    override fun wlanMindeststufeSetzen(stufe: Int) {
        wlanStufe = stufe
    }

    override fun komplexitaet() = lies(komplex)

    override fun komplexitaetSetzen(stufe: Int) {
        komplex = stufe
    }

    override fun starkeAuthMs() = lies(starkeAuth)

    override fun starkeAuthMsSetzen(ms: Long) {
        starkeAuth = ms
    }

    override fun sperrzeitMs() = lies(sperrzeit)

    override fun sperrzeitMsSetzen(ms: Long) {
        sperrzeit = ms
    }

    override fun bootZaehler() = bootZaehlerWert

    override fun selbstschutz() = lies(schutz)

    override fun selbstschutzSetzen(an: Boolean) {
        schutz = an
    }

    override fun dnsModus() = lies(dns)

    var dnsAnbieter: String? = null

    override fun dnsHost() = lies(dnsAnbieter)

    override fun dnsHostSetzen(host: String): Int {
        if (dnsCode == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) {
            dns = DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME
            dnsAnbieter = host
        }
        return dnsCode
    }

    override fun dnsOpportunistisch(): Int {
        dns = DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC
        return DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR
    }

    var orgName: String? = null
    var sperrText: String? = null

    /** Der Fake gibt zurück, was gesetzt wurde (`null` = Systemstandard); Fehlerbild: [lesenWirft]. */
    override fun organisationsname(): String? {
        if (orgNameVerweigert) throw SecurityException("Device Owner darf den Namen nicht lesen")
        return lies(orgName)
    }

    /** BF-02: Android verweigert dem Device Owner das Rücklesen des Organisationsnamens. */
    var orgNameVerweigert = false

    override fun organisationsnameSetzen(name: String?) {
        orgName = name
    }

    override fun sperrbildschirmText() = lies(sperrText)

    override fun sperrbildschirmTextSetzen(text: String?) {
        sperrText = text
    }

    override fun netzZustand(): NetzZustand = netz

    override fun netzKennung(): String? = netzKennungWert

    override fun standortAn() = lies(standort)

    override fun standortSetzen(an: Boolean) {
        standort = an
    }

    override fun nearbyGesperrt() = lies(nearby)

    override fun nearbySetzen(gesperrt: Boolean) {
        nearby = gesperrt
    }

    override fun autoZeitDurchgesetzt() = lies(autoZeit)

    override fun autoZeitSetzen(an: Boolean) {
        if (an) autoZeit = true
    }

    override fun autoZeitzoneDurchgesetzt() = lies(autoZeitzone)

    override fun autoZeitzoneSetzen(an: Boolean) {
        if (an) autoZeitzone = true
    }

    override fun berechtigungsRichtlinie() = lies(berechtigung)

    override fun berechtigungsRichtlinieSetzen(richtlinie: Int) {
        berechtigung = richtlinie
    }

    override fun pausieren(pakete: List<String>, an: Boolean): List<String> {
        val nicht = pakete.filter { it in nichtPausierbar }
        (pakete - nicht.toSet()).forEach { if (an) pausiert += it else pausiert -= it }
        return nicht
    }

    override fun pausiert(paket: String) = lies(paket in pausiert)

    /** Gefährliche Rechte je Paket → gewährt; [verweigertRechte] = von der Verwaltung verweigert. */
    val rechte = mutableMapOf<String, MutableMap<String, Boolean>>()
    val verweigertRechte = mutableMapOf<String, MutableSet<String>>()

    /** Rechte, deren `setPermissionGrantState` „angenommen“ meldet, ohne den Zustand zu ändern (C-07). */
    val rechteIgnoriert = mutableSetOf<String>()

    /** Jeder `setPermissionGrantState` als (Paket, Recht, verweigern). */
    val rechtAufrufe = mutableListOf<Triple<String, String, Boolean>>()

    override fun gefaehrlicheRechte(paket: String): Map<String, Boolean> = lies(rechte[paket].orEmpty().toMap())

    override fun rechtVerweigert(paket: String, recht: String): Boolean =
        lies(recht in verweigertRechte[paket].orEmpty())

    override fun rechtSetzen(paket: String, recht: String, verweigern: Boolean): Boolean {
        rechtAufrufe += Triple(paket, recht, verweigern)
        if (recht in rechteIgnoriert) return true
        val v = verweigertRechte.getOrPut(paket) { mutableSetOf() }
        if (verweigern) {
            v += recht
            rechte[paket]?.set(recht, false)
        } else {
            v -= recht
        }
        return true
    }

    override fun sperren() {
        gesperrt++
    }

    override fun neustarten() {
        neustarts++
    }

    /** Mobilfunkdaten-Sperrliste; [mobildatenAbgelehnt] lehnt Android ab (Rückgabe, nicht gespeichert). */
    val mobildaten = sortedSetOf<String>()
    val mobildatenAbgelehnt = mutableSetOf<String>()

    override fun mobildatenListe(): List<String> = lies(mobildaten.toList())

    override fun mobildatenListeSetzen(pakete: List<String>): List<String> {
        val nicht = pakete.filter { it in mobildatenAbgelehnt }
        mobildaten.clear()
        mobildaten += pakete - nicht.toSet()
        return nicht
    }

    /** App-Restriktionen je Paket (wie gespeichert). */
    val appRestriktionen = mutableMapOf<String, Map<String, Any>>()

    override fun appRestriktionen(paket: String): Map<String, Any> = lies(appRestriktionen[paket].orEmpty())

    override fun appRestriktionenSetzen(paket: String, werte: Map<String, Any>) {
        Browserbuendel.pruefen(werte)
        appRestriktionen[paket] = werte.toSortedMap()
    }
}

/** Gerätemerker im Speicher; [wirft] simuliert eine unlesbare Datei. */
class FakeGeraetemerker(var wirft: Boolean = false) : Geraetemerker {
    var merker: Set<String> = emptySet()

    override fun lesen(): Set<String> {
        check(!wirft) { "Merker unlesbar" }
        return merker
    }

    override fun schreiben(merker: Set<String>): Result<Unit> {
        if (wirft) return Result.failure(IllegalStateException("Merker nicht schreibbar"))
        this.merker = merker
        return Result.success(Unit)
    }
}

/** [Systemlage] mit festen Werten; IDs in [wirft] werfen beim Lesen. */
class FakeSystemlage : Systemlage {
    var wand = 1_800_000_000_000L
    var telefonieWert = true
    var installiertePakete = setOf("com.android.emergency")
    var fehlendeRechte = mapOf<String, Set<String>>()
    var wirft: Set<String> = emptySet()

    private fun <T> w(name: String, wert: T): T {
        check(name !in wirft) { "$name unlesbar" }
        return wert
    }

    override fun wandMs() = w("wandMs", wand)

    override fun displaysperre() = w("displaysperre", true)

    var biometrie = false

    override fun biometrieKlasse3() = w("biometrieKlasse3", biometrie)

    override fun aktiveIme() = w("aktiveIme", GBOARD)

    override fun systemImes() = w("systemImes", setOf(GBOARD))

    override fun launcher() = w("launcher", "com.android.launcher3")

    override fun dialer() = w("dialer", "com.android.dialer")

    override fun installer() = w("installer", "com.google.android.packageinstaller")

    override fun installiert(paket: String) = w("installiert", paket in installiertePakete)

    override fun fehlendeNotfallRechte(paket: String) = w("fehlendeNotfallRechte", fehlendeRechte[paket].orEmpty())

    override fun telefonie() = w("telefonie", telefonieWert)

    override fun mobileDatenAn() = w("mobileDatenAn", true)

    override fun flugmodusAn() = w("flugmodusAn", false)

    override fun simBereit() = w("simBereit", true)

    override fun erreichteKomplexitaet() = w("erreichteKomplexitaet", DevicePolicyManager.PASSWORD_COMPLEXITY_MEDIUM)

    override fun fremdeBedienungshilfe() = w("fremdeBedienungshilfe", false)

    var fremderZugriff = false

    override fun fremderBenachrichtigungszugriff() = w("fremderBenachrichtigungszugriff", fremderZugriff)

    override fun fremderAutofill() = w("fremderAutofill", fremderZugriff)

    companion object {
        const val GBOARD = "com.google.android.inputmethod.latin"
    }
}
