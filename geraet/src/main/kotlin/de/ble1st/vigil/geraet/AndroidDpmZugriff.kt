package de.ble1st.vigil.geraet

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.app.admin.FactoryResetProtectionPolicy
import android.app.admin.SystemUpdatePolicy
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.UserManager
import android.provider.Settings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * [DpmZugriff] gegen das echte System. Admin-Komponente ist `de.ble1st.vigil/.VigilDeviceAdminReceiver` (nach dem
 * Provisioning fest, nie umbenennen). Konstruktion ohne Binder-Aufruf; jeder Aufruf geht direkt ans System.
 *
 * **Die einzige SDK-Weiche von Vigil** (Plan §6.4 Regel 7, Konzept §5a): Ab API 36 gibt es `setAutoTimePolicy` (sperrt
 * den Schalter, kennt „nicht gesteuert“), auf API 35 nur `setAutoTimeEnabled`; dazu liest Vigil ab API 36 den
 * Erweiterten Schutz (`AdvancedProtectionManager`, M7 Dl. 2) und die Thread-Netzwerk-Restriktion
 * (`UserManager.DISALLOW_THREAD_NETWORK`, V-04) ist erst ab API 36 wirksam – alles wählt dieselbe Weiche
 * ([plattform]). V-07: Die Zeitzone hat ab API 36 eine eigene Richtlinie (`setAutoTimeZonePolicy`); `auto_time`
 * steuert nur noch die Zeit, `auto_time_zone` nur noch die Zone (die Zone wirkt schwächer, Bericht 09.10.).
 * V-06: App Functions (`setAppFunctionsPolicy`, Cross-App-Orchestrierung) sind erst ab API 36 steuerbar.
 *
 * @param vermerken B-7 (Emulatortest Runde 2): bekommt **vor** jedem Setzen einer Nutzer-Restriktion, der Kamera-
 *   oder der Keyguard-Richtlinie deren Policy-Identifier (`DevicePolicyIdentifiers`; Kamera: beide Kennungen, N-1),
 *   damit der N14-Rückruf das Echo der eigenen Änderung von einer fremden unterscheidet
 *   (`:laufzeit/EigeneRichtlinien`). Ein Fehler im Vermerk hält das Setzen nie auf.
 */
@Suppress("TooManyFunctions") // eine Methode je Systemaufruf (Schnittstelle DpmZugriff)
class AndroidDpmZugriff(context: Context, private val vermerken: (String) -> Unit = {}) : DpmZugriff {
    private val app: Context = context.applicationContext
    private val dpmDienst: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)

    /** Jeder DPM-Aufruf geht hier durch: im Debug-Build nie auf dem Hauptfaden (Plan §2.8). */
    private val dpm: DevicePolicyManager
        get() {
            Hauptfadenpruefung.pruefen("DPM")
            return dpmDienst
        }
    private val admin: ComponentName = admin(app)
    private val paket: String = app.packageName

    /** Die eine SDK-Weiche: alles, was es erst ab Android 16 gibt, entsteht nur hier. */
    private val plattform: Plattformwege = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
        Plattformwege(
            ZeitRichtlinie(dpmDienst),
            ZeitZonenRichtlinie(dpmDienst),
            ErweiterterSchutzAb36(app),
            threadNetzwerk = true,
            appFunktionen = AppFunktionenAb36(dpmDienst),
        )
    } else {
        Plattformwege(
            ZeitSchalter(dpmDienst, admin) { runCatching { vermerken(UHR_SPERRE_KENNUNG) } },
            ZeitZonenSchalter(dpmDienst, admin),
            ErweiterterSchutzLeser.OHNE,
            threadNetzwerk = false,
            appFunktionen = AppFunktionenOhne,
        )
    }
    private val zeit: Zeitweg get() = plattform.zeit
    private val zeitzone: Zeitweg get() = plattform.zeitzone

    /** Android 16: Erweiterter Schutz (nur lesen + Callback); Android 15: [ErweiterterSchutzLeser.OHNE]. */
    override val erweiterterSchutz: ErweiterterSchutzLeser get() = plattform.schutz

    override fun istDeviceOwner(): Boolean = dpm.isDeviceOwnerApp(paket)

    /**
     * Ist Vigils Admin-Empfänger aktiv (`isAdminActive`)? Mit [istDeviceOwner] die Lage „Geräteverwaltung bereit“ des
     * Betriebsstarts (M7-Gesamttest Befund 1: `dpm set-device-owner` aktiviert erst den Admin, dann den Device Owner).
     */
    fun adminAktiv(): Boolean = dpm.isAdminActive(admin)

    /** W-11: Zahl der Nutzer des Geräts (Hauptnutzer + Sekundärnutzer, als Device Owner); `null` = nicht lesbar. */
    fun nutzerAnzahl(): Int? = runCatching { dpm.getSecondaryUsers(admin).size + 1 }.getOrNull()

    override fun hauptfaden(): Boolean = Looper.myLooper() == Looper.getMainLooper()

    override fun hatFunktion(funktion: String): Boolean = app.packageManager.hasSystemFeature(funktion)

    override fun restriktionen(): Set<String> {
        val b = dpm.getUserRestrictions(admin)
        return b.keySet().filterTo(sortedSetOf()) { b.getBoolean(it, false) }
    }

    override fun restriktionSetzen(schluessel: String, an: Boolean) {
        vermerk { DevicePolicyIdentifiers.getIdentifierForUserRestriction(schluessel) }
        if (an) {
            dpm.addUserRestriction(admin, schluessel)
            return
        }
        dpm.clearUserRestriction(admin, schluessel)
        // Core-M6 (18.10.2026): wirkt die Restriktion nach dem Aufheben weiter, obwohl Vigil sie nicht mehr setzt,
        // hat der Nutzerdienst die Auflösung nicht übernommen – einmal setzen und aufheben zieht ihn nach.
        val wirksam = restriktionenWirksam() ?: return
        if (schluessel in wirksam && schluessel !in restriktionen()) {
            vermerk { DevicePolicyIdentifiers.getIdentifierForUserRestriction(schluessel) }
            dpm.addUserRestriction(admin, schluessel)
            dpm.clearUserRestriction(admin, schluessel)
        }
    }

    override fun restriktionenWirksam(): Set<String>? = runCatching {
        val b = app.getSystemService(UserManager::class.java).userRestrictions
        b.keySet().filterTo(sortedSetOf()) { b.getBoolean(it, false) }
    }.getOrNull()

    /** B-7: eigene Änderung vermerken; scheitert es, wird trotzdem gesetzt (nur das Protokoll wird lauter). */
    private fun vermerk(identifier: () -> String) {
        runCatching { vermerken(identifier()) }
    }

    override fun threadNetzwerkUnterstuetzt(): Boolean = plattform.threadNetzwerk

    override fun keyguardBits(): Int = dpm.getKeyguardDisabledFeatures(admin)

    override fun keyguardBitsSetzen(bits: Int) {
        vermerk { DevicePolicyIdentifiers.KEYGUARD_DISABLED_FEATURES_POLICY }
        dpm.setKeyguardDisabledFeatures(admin, bits)
    }

    override fun kameraAus(): Boolean = dpm.getCameraDisabled(admin)

    override fun kameraAusSetzen(aus: Boolean) {
        KAMERA_KENNUNGEN.forEach { kennung -> vermerk { kennung() } }
        dpm.setCameraDisabled(admin, aus)
    }

    override fun bildschirmaufnahmeAus(): Boolean = dpm.getScreenCaptureDisabled(admin)

    override fun bildschirmaufnahmeAusSetzen(aus: Boolean) = dpm.setScreenCaptureDisabled(admin, aus)

    override fun sicherheitsprotokoll(): Boolean = dpm.isSecurityLoggingEnabled(admin)

    override fun sicherheitsprotokollSetzen(an: Boolean) = dpm.setSecurityLoggingEnabled(admin, an)

    override fun netzprotokoll(): Boolean = dpm.isNetworkLoggingEnabled(admin)

    override fun netzprotokollSetzen(an: Boolean) = dpm.setNetworkLoggingEnabled(admin, an)

    override fun frpUnterstuetzt(): Boolean {
        // Ohne Persistent-Data-Block (Emulator ohne PDB) wirft das Lesen (Warden FrpUnterstuetzung, Befund 3).
        val pdb = runCatching { dpm.getFactoryResetProtectionPolicy(admin) }
            .exceptionOrNull() !is UnsupportedOperationException
        // FRP erzwingen die Play-Dienste (Warden HardeningManager: ohne sie kein ehrliches „aktiv“).
        val gms = runCatching { app.packageManager.getPackageInfo(GMS, 0) }.isSuccess
        return pdb && gms
    }

    override fun frpAn(): Boolean = dpm.getFactoryResetProtectionPolicy(admin)?.isFactoryResetProtectionEnabled == true

    override fun frpKonten(): List<String> =
        dpm.getFactoryResetProtectionPolicy(admin)?.factoryResetProtectionAccounts.orEmpty()

    override fun frpSetzen(an: Boolean, konten: List<String>) {
        val p = if (an) {
            FactoryResetProtectionPolicy.Builder().setFactoryResetProtectionEnabled(true)
                .setFactoryResetProtectionAccounts(konten).build()
        } else {
            null
        }
        dpm.setFactoryResetProtectionPolicy(admin, p)
    }

    override fun usbAbschaltbar(): Boolean = dpm.canUsbDataSignalingBeDisabled()

    override fun usbDatenAn(): Boolean = dpm.isUsbDataSignalingEnabled

    override fun usbDatenSetzen(an: Boolean) {
        dpm.isUsbDataSignalingEnabled = an
    }

    override fun eingabelisten(): Eingabelisten =
        Eingabelisten(dpm.getPermittedAccessibilityServices(admin), dpm.getPermittedInputMethods(admin))

    override fun eingabelistenSetzen(bedienungshilfen: List<String>?, tastaturen: List<String>?): Boolean {
        val a = dpm.setPermittedAccessibilityServices(admin, bedienungshilfen)
        val t = dpm.setPermittedInputMethods(admin, tastaturen)
        return a && t
    }

    override fun updatevorgabe(): Updatevorgabe? =
        dpm.systemUpdatePolicy?.let { Updatevorgabe(it.policyType, it.installWindowStart, it.installWindowEnd) }

    override fun updatevorgabeSetzen(vorgabe: Updatevorgabe?) {
        val p = when (vorgabe?.typ) {
            null -> null
            SystemUpdatePolicy.TYPE_INSTALL_AUTOMATIC -> SystemUpdatePolicy.createAutomaticInstallPolicy()
            SystemUpdatePolicy.TYPE_INSTALL_WINDOWED ->
                SystemUpdatePolicy.createWindowedInstallPolicy(vorgabe.startMinute, vorgabe.endeMinute)
            // Aufschieben gibt es bewusst nicht (Warden Plan v2 §5.2).
            else -> throw IllegalArgumentException("Systemupdate-Vorgabe ${vorgabe.typ} nicht erlaubt")
        }
        dpm.setSystemUpdatePolicy(admin, p)
    }

    // Laut Javadoc (API 35) genügt der Device Owner; NETWORK_SETTINGS gilt nur für andere Aufrufer (Warden O-05).
    @SuppressLint("MissingPermission")
    override fun dhcpSetzen(flags: Int) = wlan().setSendDhcpHostnameRestriction(flags)

    @SuppressLint("MissingPermission")
    override fun dhcpLesen(warteMs: Long): Int? {
        if (hauptfaden()) return null
        val latch = CountDownLatch(1)
        val wert = AtomicInteger(-1)
        wlan().querySendDhcpHostnameRestriction({ it.run() }) { flags ->
            wert.set(flags)
            latch.countDown()
        }
        return if (latch.await(warteMs, TimeUnit.MILLISECONDS)) wert.get() else null
    }

    override fun wlanMindeststufe(): Int = dpm.minimumRequiredWifiSecurityLevel

    override fun wlanMindeststufeSetzen(stufe: Int) {
        dpm.minimumRequiredWifiSecurityLevel = stufe
    }

    override fun komplexitaet(): Int = dpm.requiredPasswordComplexity

    override fun komplexitaetSetzen(stufe: Int) {
        dpm.requiredPasswordComplexity = stufe
    }

    override fun starkeAuthMs(): Long = dpm.getRequiredStrongAuthTimeout(admin)

    override fun starkeAuthMsSetzen(ms: Long) = dpm.setRequiredStrongAuthTimeout(admin, ms)

    override fun sperrzeitMs(): Long = dpm.getMaximumTimeToLock(admin)

    override fun sperrzeitMsSetzen(ms: Long) = dpm.setMaximumTimeToLock(admin, ms)

    override fun selbstschutz(): Boolean =
        paket in dpm.getUserControlDisabledPackages(admin) && dpm.isUninstallBlocked(admin, paket)

    override fun selbstschutzTeile(): Pair<Boolean, Boolean> =
        (paket in dpm.getUserControlDisabledPackages(admin)) to dpm.isUninstallBlocked(admin, paket)

    override fun backupDienst(): Boolean = dpm.isBackupServiceEnabled(admin)

    override fun backupDienstSetzen(an: Boolean) = dpm.setBackupServiceEnabled(admin, an)

    /**
     * Zwei DPM-Aufrufe, nicht atomar (Befund 7). Scheitert der zweite, wird der erste **best effort** auf den
     * vorherigen Stand zurückgesetzt, damit kein Halbzustand bleibt (der Ist-Wert [selbstschutz] verlangt beide
     * Teile; ein Halbzustand ließe „aus“ stehen, während ein Teil wirkt). Scheitert auch das Zurücksetzen, bleibt
     * der Halbzustand – der Soll-Abgleich liest ihn als „aus“ und versucht es erneut. Die ursprüngliche Ausnahme
     * wird immer weitergereicht.
     */
    @Suppress("TooGenericExceptionCaught") // Rollback best effort, die Ausnahme wird unverändert weitergeworfen
    override fun selbstschutzSetzen(an: Boolean) {
        val vorherListe = runCatching { dpm.getUserControlDisabledPackages(admin) }.getOrNull()
        dpm.setUserControlDisabledPackages(admin, if (an) listOf(paket) else emptyList())
        try {
            dpm.setUninstallBlocked(admin, paket, an)
        } catch (e: Exception) {
            val zurueck = vorherListe ?: if (an) emptyList() else listOf(paket)
            runCatching { dpm.setUserControlDisabledPackages(admin, zurueck) }
            throw e
        }
    }

    override fun dnsModus(): Int = dpm.getGlobalPrivateDnsMode(admin)

    override fun dnsHost(): String? = dpm.getGlobalPrivateDnsHost(admin)

    override fun dnsHostSetzen(host: String): Int = dpm.setGlobalPrivateDnsModeSpecifiedHost(admin, host)

    /** P-05: die Sperre der Private-DNS-Einstellung lösen (nach dem automatischen Zurücksetzen des DNS-Wächters). */
    fun dnsSperreLoesen() = dpm.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_PRIVATE_DNS)

    override fun dnsOpportunistisch(): Int = dpm.setGlobalPrivateDnsModeOpportunistic(admin)

    override fun organisationsname(): String? = dpm.getOrganizationName(admin)?.toString()

    override fun organisationsnameSetzen(name: String?) = dpm.setOrganizationName(admin, name)

    override fun sperrbildschirmText(): String? = dpm.deviceOwnerLockScreenInfo?.toString()

    override fun sperrbildschirmTextSetzen(text: String?) = dpm.setDeviceOwnerLockScreenInfo(admin, text)

    /**
     * Aktives Netz gegen `ConnectivityManager` (lesend, `ACCESS_NETWORK_STATE` aus dem Manifest von `:geraet`).
     * Nie werfend: kein Netz/Fähigkeiten nicht lesbar ⇒ [NetzZustand.KEIN_INTERNET], Ausnahme ⇒ [NetzZustand.UNLESBAR].
     */
    override fun netzZustand(): NetzZustand = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val faehigkeiten = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        when {
            faehigkeiten == null -> NetzZustand.KEIN_INTERNET
            !faehigkeiten.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetzZustand.KEIN_INTERNET
            faehigkeiten.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> NetzZustand.VALIDIERT
            faehigkeiten.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) -> NetzZustand.CAPTIVE_PORTAL
            else -> NetzZustand.DNS_KAPUTT
        }
    }.getOrDefault(NetzZustand.UNLESBAR)

    override fun netzKennung(): String? = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val netz = cm.activeNetwork ?: return@runCatching null
        val c = cm.getNetworkCapabilities(netz)
        val art = when {
            c == null -> "netz"
            c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wlan"
            c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobil"
            else -> "netz"
        }
        "$art-${netz.networkHandle}"
    }.getOrNull()

    override fun standortAn(): Boolean = app.getSystemService(LocationManager::class.java).isLocationEnabled

    override fun standortSetzen(an: Boolean) = dpm.setLocationEnabled(admin, an)

    override fun nearbyGesperrt(): Boolean =
        dpm.nearbyNotificationStreamingPolicy == DevicePolicyManager.NEARBY_STREAMING_DISABLED &&
            dpm.nearbyAppStreamingPolicy == DevicePolicyManager.NEARBY_STREAMING_DISABLED

    override fun nearbySetzen(gesperrt: Boolean) {
        val wert = if (gesperrt) {
            DevicePolicyManager.NEARBY_STREAMING_DISABLED
        } else {
            DevicePolicyManager.NEARBY_STREAMING_NOT_CONTROLLED_BY_POLICY
        }
        dpm.nearbyNotificationStreamingPolicy = wert
        dpm.nearbyAppStreamingPolicy = wert
    }

    override fun autoZeitDurchgesetzt(): Boolean = zeit.durchgesetzt()

    override fun autoZeitSetzen(an: Boolean) = zeit.schalten(an)

    override fun autoZeitzoneDurchgesetzt(): Boolean = zeitzone.durchgesetzt()

    override fun autoZeitzoneSetzen(an: Boolean) = zeitzone.schalten(an)

    override fun appFunktionenUnterstuetzt(): Boolean = plattform.appFunktionen.vorhanden()

    override fun appFunktionenGesperrt(): Boolean = plattform.appFunktionen.gesperrt()

    override fun appFunktionenSetzen(an: Boolean) = plattform.appFunktionen.schalten(an)

    override fun berechtigungsRichtlinie(): Int = dpm.getPermissionPolicy(admin)

    override fun berechtigungsRichtlinieSetzen(richtlinie: Int) = dpm.setPermissionPolicy(admin, richtlinie)

    override fun pausieren(pakete: List<String>, an: Boolean): List<String> =
        dpm.setPackagesSuspended(admin, pakete.toTypedArray(), an).toList()

    override fun pausiert(paket: String): Boolean = dpm.isPackageSuspended(admin, paket)

    @Suppress("DEPRECATION") // protectionLevel: getProtection() liefert dasselbe, PROTECTION_MASK_BASE ist knapper
    override fun gefaehrlicheRechte(paket: String): Map<String, Boolean> {
        val pm = app.packageManager
        val info = pm.getPackageInfo(paket, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        val rechte = info.requestedPermissions.orEmpty()
        val flags = info.requestedPermissionsFlags ?: IntArray(rechte.size)
        return rechte.indices.filter { i ->
            runCatching {
                val schutz = pm.getPermissionInfo(rechte[i], 0).protectionLevel
                schutz and PermissionInfo.PROTECTION_MASK_BASE == PermissionInfo.PROTECTION_DANGEROUS
            }.getOrDefault(false)
        }.associate { i -> rechte[i] to (flags.getOrElse(i) { 0 } and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0) }
    }

    override fun rechtVerweigert(paket: String, recht: String): Boolean =
        dpm.getPermissionGrantState(admin, paket, recht) == DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED

    override fun rechtSetzen(paket: String, recht: String, verweigern: Boolean): Boolean {
        val zustand = if (verweigern) {
            DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED
        } else {
            DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
        }
        return dpm.setPermissionGrantState(admin, paket, recht, zustand)
    }

    override fun mobildatenListe(): List<String> = dpm.getMeteredDataDisabledPackages(admin)

    override fun mobildatenListeSetzen(pakete: List<String>): List<String> =
        dpm.setMeteredDataDisabledPackages(admin, pakete)

    override fun appRestriktionen(paket: String): Map<String, Any> {
        val b = dpm.getApplicationRestrictions(admin, paket)
        // Bundle.get(String): der Typ fremder Schlüssel ist vorher unbekannt, typisierte Getter bräuchten ihn.
        @Suppress("DEPRECATION")
        return Browserbuendel.lesen(b.keySet()) { k -> b.get(k) }
    }

    override fun appRestriktionenSetzen(paket: String, werte: Map<String, Any>) {
        val b = Bundle()
        Browserbuendel.uebertragen(
            werte,
            object : Buendelziel {
                override fun wahrheit(schluessel: String, wert: Boolean) = b.putBoolean(schluessel, wert)

                override fun zahl(schluessel: String, wert: Int) = b.putInt(schluessel, wert)

                override fun text(schluessel: String, wert: String) = b.putString(schluessel, wert)
            },
        )
        dpm.setApplicationRestrictions(admin, paket, b)
    }

    override fun bootZaehler(): Long = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    }.getOrDefault(-1L)

    override fun sperren() = dpm.lockNow()

    override fun neustarten() = dpm.reboot(admin)

    private fun wlan(): WifiManager =
        app.getSystemService(WifiManager::class.java) ?: throw UnsupportedOperationException("kein WLAN-Dienst")

    /** Was die SDK-Weiche wählt: Zeit-/Zeitzonenweg (L8, V-07), Schutz, Thread (V-04), App-Funktionen (V-06). */
    private class Plattformwege(
        val zeit: Zeitweg,
        val zeitzone: Zeitweg,
        val schutz: ErweiterterSchutzLeser,
        val threadNetzwerk: Boolean,
        val appFunktionen: AppFunktionenWeg,
    )

    /** Automatische Zeit bzw. Zeitzone (L8, V-07): Teil der einen SDK-Weiche. */
    private interface Zeitweg {
        fun durchgesetzt(): Boolean

        fun schalten(an: Boolean)
    }

    /**
     * API 36: echte Richtlinie, Aus = „nicht von der Richtlinie gesteuert“. Gebaut wird sie nur in der einen
     * SDK-Weiche oben (`plattform`); deshalb NewApi hier unterdrückt (androidx.annotation ist keine Abhängigkeit).
     * V-07: nur die Zeit – die Zeitzone steuert die eigene Richtlinie [ZeitZonenRichtlinie].
     */
    @SuppressLint("NewApi")
    private class ZeitRichtlinie(private val dpm: DevicePolicyManager) : Zeitweg {
        override fun durchgesetzt(): Boolean =
            dpm.autoTimePolicy == DevicePolicyManager.AUTO_TIME_ENABLED

        override fun schalten(an: Boolean) {
            dpm.autoTimePolicy = if (an) {
                DevicePolicyManager.AUTO_TIME_ENABLED
            } else {
                DevicePolicyManager.AUTO_TIME_NOT_CONTROLLED_BY_POLICY
            }
        }
    }

    /**
     * API 35: nur ein Schalter, kein Zustand „nicht gesteuert“. **An** schaltet die automatische Zeit ein
     * (`setAutoTimeEnabled(admin, true)` schreibt `Settings.Global.AUTO_TIME = 1`); **aus** hebt eine etwaige
     * „required“-Sperre auf (`setAutoTimeRequired(admin, false)`) und lässt die automatische Zeit an –
     * `setAutoTimeEnabled(admin, false)` ginge nicht, das schaltete NTP komplett aus. Ob Vigil sie erzwingt, hält der
     * Gerätemerker fest. Bugfind 11.10.: Die No-Op beim Abschalten ließ die Sperre stehen, „aus“ war wirkungslos.
     *
     * **B-5 (Emulatortest 23.10.2026):** `setAutoTimeEnabled` **sperrt den Schalter nicht** (Emulator API 35: „Set time
     * automatically“ blieb bedienbar und schrieb `auto_time=0`). Die einzige API-35-Sperre ist
     * `setAutoTimeRequired(admin, true)`, und die legt die Policy-Engine ab API 34 als Nutzer-Restriktion
     * `no_config_date_time` (`DISALLOW_CONFIG_DATE_TIME`) ab – das ist genau die eigene Katalog-ID `config_date_time`
     * („Datum und Uhrzeit sperren“, L8, sperrt auch die Zeitzone). Vigil nutzt sie deshalb **nicht** für `auto_time`
     * (zwei IDs auf einem Schlüssel: „aus“ der einen höbe die andere auf). Stattdessen beobachtet `:laufzeit`
     * `AUTO_TIME` und stellt die automatische Zeit sofort wieder her (`Autozeitwache`); die echte Sperre bleibt
     * `config_date_time`. Weil `setAutoTimeRequired(false)` denselben Schlüssel aufhebt (#367 „Richtlinie
     * userRestriction_no_config_date_time aufgehoben“), wird er vorher vermerkt ([vermerken], B-6), und eine von
     * Vigil gesetzte `config_date_time` wird danach sofort wieder gesetzt.
     */
    private class ZeitSchalter(
        private val dpm: DevicePolicyManager,
        private val admin: ComponentName,
        private val vermerken: () -> Unit,
    ) : Zeitweg {
        override fun durchgesetzt(): Boolean = dpm.getAutoTimeEnabled(admin)

        @Suppress("DEPRECATION") // setAutoTimeRequired: einziger Weg, nur die Sperre aufzuheben (siehe oben, 0.9.6)
        override fun schalten(an: Boolean) {
            if (an) {
                dpm.setAutoTimeEnabled(admin, true)
                return
            }
            val uhrGesperrt = dpm.getUserRestrictions(admin).getBoolean(UserManager.DISALLOW_CONFIG_DATE_TIME, false)
            vermerken()
            dpm.setAutoTimeRequired(admin, false)
            // `config_date_time` steht im Soll: die gemeinsame Restriktion gleich wieder setzen (Vigils eigener Wert).
            if (uhrGesperrt) dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_DATE_TIME)
        }
    }

    /**
     * API 36: eigene Richtlinie für die Zeitzone (V-07), Aus = „nicht von der Richtlinie gesteuert“; nur in der
     * einen SDK-Weiche gebaut, deshalb NewApi unterdrückt.
     */
    @SuppressLint("NewApi")
    private class ZeitZonenRichtlinie(private val dpm: DevicePolicyManager) : Zeitweg {
        override fun durchgesetzt(): Boolean =
            dpm.autoTimeZonePolicy == DevicePolicyManager.AUTO_TIME_ZONE_ENABLED

        override fun schalten(an: Boolean) {
            dpm.autoTimeZonePolicy = if (an) {
                DevicePolicyManager.AUTO_TIME_ZONE_ENABLED
            } else {
                DevicePolicyManager.AUTO_TIME_ZONE_NOT_CONTROLLED_BY_POLICY
            }
        }
    }

    /**
     * API 35: nur ein Schalter für die Zeitzone (V-07). Abschalten lässt sie an; ob Vigil sie erzwingt, hält der
     * Gerätemerker fest.
     *
     * Bewusst **anders als [ZeitSchalter]** (Befund 6): die Zeit hat mit `setAutoTimeRequired(admin, false)` ein
     * eigenes Pendant, das genau die von Vigil gesetzte Sperre aufhebt, ohne die Automatik abzuschalten. Für die
     * Zeitzone gibt es auf API 35 keinen solchen „required“-Schalter – `setAutoTimeZoneEnabled(admin, true)` schaltet
     * nur die Einstellung ein, eine eigene Sperre entsteht dabei nicht (die manuelle Änderung sperrt allein
     * `config_date_time`, eigene Katalog-ID). `setAutoTimeZoneEnabled(admin, false)` wäre dagegen falsch: es
     * schaltete die automatische Zeitzone ab. Es gibt also nichts aufzuheben; „aus“ nimmt nur den Merker zurück.
     * (Nicht gegen das AOSP-Framework verifiziert – ohne Gerät/Quelle hier nicht prüfbar.)
     */
    private class ZeitZonenSchalter(private val dpm: DevicePolicyManager, private val admin: ComponentName) : Zeitweg {
        override fun durchgesetzt(): Boolean = dpm.getAutoTimeZoneEnabled(admin)

        override fun schalten(an: Boolean) {
            if (!an) return
            dpm.setAutoTimeZoneEnabled(admin, true)
        }
    }

    /** App Functions (Cross-App-Orchestrierung, V-06): Teil der einen SDK-Weiche. */
    private interface AppFunktionenWeg {
        fun vorhanden(): Boolean

        fun gesperrt(): Boolean

        fun schalten(an: Boolean)
    }

    /**
     * API 36: `setAppFunctionsPolicy` – an = APP_FUNCTIONS_DISABLED, aus = „nicht gesteuert“
     * (APP_FUNCTIONS_DISABLED_CROSS_PROFILE braucht Vigil nicht: voll verwaltetes Gerät ohne Arbeitsprofil).
     * Nur in der einen SDK-Weiche gebaut, deshalb NewApi unterdrückt.
     */
    @SuppressLint("NewApi")
    private class AppFunktionenAb36(private val dpm: DevicePolicyManager) : AppFunktionenWeg {
        override fun vorhanden(): Boolean = true

        override fun gesperrt(): Boolean =
            dpm.appFunctionsPolicy == DevicePolicyManager.APP_FUNCTIONS_DISABLED

        override fun schalten(an: Boolean) {
            dpm.appFunctionsPolicy = if (an) {
                DevicePolicyManager.APP_FUNCTIONS_DISABLED
            } else {
                DevicePolicyManager.APP_FUNCTIONS_NOT_CONTROLLED_BY_POLICY
            }
        }
    }

    /** API 35: App Functions gibt es nicht – nie unterstützt, nie gesetzt. */
    private object AppFunktionenOhne : AppFunktionenWeg {
        override fun vorhanden(): Boolean = false

        override fun gesperrt(): Boolean = false

        override fun schalten(an: Boolean): Unit = throw UnsupportedOperationException("App Functions erst ab API 36")
    }

    companion object {
        /** Klassenname des Device-Admin-Empfängers in `:app` (fest seit dem Provisioning). */
        const val ADMIN_KLASSE: String = "de.ble1st.vigil.VigilDeviceAdminReceiver"
        private const val GMS = "com.google.android.gms"
        private const val NO_CAMERA = "no_camera"

        /** B-6: Kennung der Restriktion `no_config_date_time` (Rückruf nach `setAutoTimeRequired(false)`, API 35). */
        private val UHR_SPERRE_KENNUNG: String
            get() = DevicePolicyIdentifiers.getIdentifierForUserRestriction(UserManager.DISALLOW_CONFIG_DATE_TIME)

        fun admin(context: Context): ComponentName = ComponentName(context.packageName, ADMIN_KLASSE)

        /**
         * N-1 (Emulatortest Runde 3): Für die Kamera gibt es **zwei** Kennungen. `setCameraDisabled` eines Device
         * Owners legt die Policy-Engine ab API 34 als Nutzer-Restriktion `no_camera` ab und meldet den Rückruf als
         * `userRestriction_no_camera`; ältere Pfade (und ein Profil-Owner) melden `cameraDisabled`. Beide werden
         * vermerkt, damit das Echo in jedem Fall als eigene Änderung erkannt wird. Die übrigen vermerkten Setter haben
         * keinen Doppelnamen: Nutzer-Restriktionen kommen genau als `userRestriction_<schlüssel>` zurück, die
         * Keyguard-Merkmale als `keyguardDisabledFeatures` (eigene Richtlinie, keine Restriktion).
         */
        internal val KAMERA_KENNUNGEN: List<() -> String> = listOf(
            { DevicePolicyIdentifiers.CAMERA_DISABLED_POLICY },
            // `UserManager.DISALLOW_CAMERA` ist @hide – der Schlüssel lautet `no_camera`.
            { DevicePolicyIdentifiers.getIdentifierForUserRestriction(NO_CAMERA) },
        )
    }
}
