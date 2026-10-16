package de.ble1st.vigil.kern.waechter

/** Kategorie einer Tracker-Bibliothek ([titel] = deutscher Anzeigename; die UI übersetzt per Schlüssel). */
enum class Trackerkategorie(val titel: String) {
    ANALYTICS("Analyse"),
    WERBUNG("Werbung"),
    CRASH("Absturzberichte"),
    PROFILING("Profilbildung"),
    STANDORT("Standort"),
    IDENTIFIKATION("Identifikation"),
}

/**
 * Eine Signatur: eine bekannte Tracker-Bibliothek, erkannt an Java-Paketpräfixen ihrer Klassen.
 *
 * @property id stabiler Kurzschlüssel (gespeichert im Zwischenspeicher – nie umbenennen, nur anhängen).
 * @property praefixe Paketpräfixe in Punktschreibweise (`com.appsflyer`); ein Treffer verlangt eine ganze
 *   Paketgrenze (`com.appsflyer.x`, nicht `com.appsflyerx`).
 */
data class Trackersignatur(
    val id: String,
    val name: String,
    val kategorie: Trackerkategorie,
    val praefixe: List<String>
)

/**
 * **Die mitgelieferte Signaturliste** des Tracker-Scans – offline, fest im Build, ohne Import (E-7). Quelle: allgemein
 * bekannte Paketnamen verbreiteter SDKs (öffentliche Dokumentation der Anbieter); bewusst **keine** übernommenen
 * Daten von Exodus Privacy (Lizenz) – Exodus war nur das Vorbild der Methode (Klassennamen-Präfixe). Die Liste ist
 * eine Untergrenze: ein Treffer heißt „Bibliothek im Code“, nicht „Tracker aktiv“; ein fehlender Treffer heißt nicht
 * „tracker-frei“ (umbenannte oder verschleierte Pakete erkennt kein Präfixvergleich).
 */
object Trackerliste {
    private fun s(id: String, name: String, k: Trackerkategorie, vararg p: String) =
        Trackersignatur(id, name, k, p.toList())

    private val A = Trackerkategorie.ANALYTICS
    private val W = Trackerkategorie.WERBUNG
    private val C = Trackerkategorie.CRASH
    private val P = Trackerkategorie.PROFILING
    private val S = Trackerkategorie.STANDORT
    private val I = Trackerkategorie.IDENTIFIKATION

    val ALLE: List<Trackersignatur> = listOf(
        // Analyse
        s("google_analytics", "Google Analytics", A, "com.google.android.gms.analytics", "com.google.analytics"),
        s("firebase_analytics", "Google Firebase Analytics", A, "com.google.firebase.analytics",
            "com.google.android.gms.measurement"),
        s("google_tagmanager", "Google Tag Manager", A, "com.google.android.gms.tagmanager"),
        s("facebook_analytics", "Facebook Analytics", A, "com.facebook.appevents"),
        s("mixpanel", "Mixpanel", A, "com.mixpanel"),
        s("amplitude", "Amplitude", A, "com.amplitude"),
        s("segment", "Segment", A, "com.segment.analytics"),
        s("flurry", "Flurry", A, "com.flurry"),
        s("yandex_metrica", "Yandex AppMetrica", A, "com.yandex.metrica", "io.appmetrica"),
        s("umeng", "Umeng", A, "com.umeng"),
        s("huawei_analytics", "Huawei Analytics", A, "com.huawei.hms.analytics"),
        s("localytics", "Localytics", A, "com.localytics"),
        s("comscore", "comScore", A, "com.comscore"),
        s("nielsen", "Nielsen", A, "com.nielsen.app.sdk"),
        s("adobe_analytics", "Adobe Experience Platform", A, "com.adobe.marketing.mobile", "com.adobe.mobile"),
        s("heap", "Heap", A, "com.heapanalytics", "io.heap"),
        s("countly", "Countly", A, "ly.count.android"),
        s("matomo", "Matomo", A, "org.matomo", "org.piwik"),
        s("optimizely", "Optimizely", A, "com.optimizely"),
        // Werbung
        s("google_admob", "Google AdMob", W, "com.google.android.gms.ads", "com.google.ads"),
        s("google_mediation", "Google Ads Mediation", W, "com.google.ads.mediation"),
        s("facebook_ads", "Facebook Audience Network", W, "com.facebook.ads"),
        s("mopub", "MoPub", W, "com.mopub"),
        s("unity_ads", "Unity Ads", W, "com.unity3d.ads", "com.unity3d.services"),
        s("applovin", "AppLovin", W, "com.applovin"),
        s("chartboost", "Chartboost", W, "com.chartboost"),
        s("vungle", "Vungle (Liftoff)", W, "com.vungle"),
        s("ironsource", "ironSource", W, "com.ironsource", "com.supersonicads"),
        s("inmobi", "InMobi", W, "com.inmobi"),
        s("tapjoy", "Tapjoy", W, "com.tapjoy"),
        s("adcolony", "AdColony", W, "com.adcolony"),
        s("yandex_ads", "Yandex Mobile Ads", W, "com.yandex.mobile.ads"),
        s("huawei_ads", "Huawei Ads", W, "com.huawei.hms.ads"),
        s("taboola", "Taboola", W, "com.taboola"),
        s("outbrain", "Outbrain", W, "com.outbrain"),
        s("smaato", "Smaato", W, "com.smaato"),
        s("pubmatic", "PubMatic", W, "com.pubmatic"),
        s("criteo", "Criteo", W, "com.criteo"),
        s("startapp", "Start.io (StartApp)", W, "com.startapp"),
        s("mobfox", "MobFox", W, "com.mobfox"),
        s("fyber", "Fyber (Digital Turbine)", W, "com.fyber", "com.heyzap", "com.inneractive"),
        s("amazon_ads", "Amazon Mobile Ads", W, "com.amazon.device.ads"),
        s("verizon_ads", "Verizon Media Ads", W, "com.verizon.ads", "com.millennialmedia"),
        s("appodeal", "Appodeal", W, "com.appodeal"),
        s("mytarget", "myTarget", W, "com.my.target"),
        s("pangle", "Pangle (ByteDance)", W, "com.bytedance.sdk.openadsdk"),
        s("mintegral", "Mintegral", W, "com.mbridge.msdk", "com.mintegral.msdk"),
        // Absturzberichte und Leistungsdaten
        s("crashlytics", "Crashlytics", C, "com.crashlytics", "com.google.firebase.crashlytics",
            "io.fabric.sdk.android"),
        s("sentry", "Sentry", C, "io.sentry"),
        s("bugsnag", "Bugsnag", C, "com.bugsnag"),
        s("bugly", "Tencent Bugly", C, "com.tencent.bugly"),
        s("appcenter", "Microsoft App Center", C, "com.microsoft.appcenter"),
        s("instabug", "Instabug", C, "com.instabug"),
        s("bugfender", "Bugfender", C, "com.bugfender"),
        s("newrelic", "New Relic", C, "com.newrelic.agent"),
        s("datadog", "Datadog", C, "com.datadog.android"),
        s("hockeyapp", "HockeyApp", C, "net.hockeyapp"),
        s("appdynamics", "AppDynamics", C, "com.appdynamics"),
        // Profilbildung, Attribution, Marketing-Automation, Sitzungsaufzeichnung
        s("appsflyer", "AppsFlyer", P, "com.appsflyer"),
        s("adjust", "Adjust", P, "com.adjust.sdk"),
        s("branch", "Branch", P, "io.branch"),
        s("onesignal", "OneSignal", P, "com.onesignal"),
        s("braze", "Braze (Appboy)", P, "com.braze", "com.appboy"),
        s("airship", "Airship (Urban Airship)", P, "com.urbanairship"),
        s("clevertap", "CleverTap", P, "com.clevertap"),
        s("moengage", "MoEngage", P, "com.moengage"),
        s("leanplum", "Leanplum", P, "com.leanplum"),
        s("kochava", "Kochava", P, "com.kochava"),
        s("singular", "Singular", P, "com.singular.sdk"),
        s("tune", "TUNE (MobileAppTracking)", P, "com.tune", "com.mobileapptracker"),
        s("quantcast", "Quantcast", P, "com.quantcast"),
        s("salesforce_mc", "Salesforce Marketing Cloud", P, "com.salesforce.marketingcloud"),
        s("mparticle", "mParticle", P, "com.mparticle"),
        s("pushwoosh", "Pushwoosh", P, "com.pushwoosh"),
        s("batch", "Batch", P, "com.batch.android"),
        s("airbridge", "Airbridge", P, "co.ab180.airbridge"),
        s("tealium", "Tealium", P, "com.tealium"),
        s("uxcam", "UXCam", P, "com.uxcam"),
        s("smartlook", "Smartlook", P, "com.smartlook"),
        s("appsee", "Appsee", P, "com.appsee"),
        s("fullstory", "FullStory", P, "com.fullstory", "io.fullstory"),
        s("clarity", "Microsoft Clarity", P, "com.microsoft.clarity"),
        s("contentsquare", "Contentsquare", P, "com.contentsquare"),
        // Standort
        s("mapbox_telemetry", "Mapbox Telemetry", S, "com.mapbox.android.telemetry"),
        s("foursquare_pilgrim", "Foursquare Pilgrim", S, "com.foursquare.pilgrim", "com.foursquare.movement"),
        s("radar", "Radar", S, "io.radar"),
        s("cuebiq", "Cuebiq", S, "com.cuebiq"),
        s("safegraph", "SafeGraph", S, "com.safegraph"),
        s("xmode", "X-Mode", S, "com.xmode", "io.xmode", "io.mysdk"),
        s("huq", "Huq", S, "io.huq", "com.huq"),
        s("placed", "Placed", S, "com.placed.client"),
        s("sense360", "Sense360", S, "com.sense360"),
        s("teemo", "Teemo (Databerries)", S, "com.teemo", "com.databerries"),
        s("fidzup", "Fidzup", S, "com.fidzup"),
        s("opensignal", "Opensignal", S, "com.opensignal"),
        s("tutela", "Tutela", S, "com.tutelatechnologies"),
        // Identifikation
        s("google_ad_id", "Google Werbe-ID", I, "com.google.android.gms.ads.identifier"),
    )

    /** Typ-Deskriptor-Präfix (`Lcom/appsflyer/`) → Signatur; ein Präfix gehört genau einer Signatur. */
    private val JE_PRAEFIX: Map<String, Trackersignatur> = buildMap {
        ALLE.forEach { sig ->
            sig.praefixe.forEach { p ->
                val d = "L" + p.replace('.', '/') + "/"
                check(put(d, sig) == null) { "Präfix doppelt: $p" }
            }
        }
    }

    private val TIEFSTE: Int = JE_PRAEFIX.keys.maxOf { k -> k.count { it == '/' } }

    private val JE_ID: Map<String, Trackersignatur> = ALLE.associateBy { it.id }

    /** Signatur zu [id]; `null` = unbekannte ID (älterer/neuerer Zwischenspeicher). */
    fun zu(id: String): Trackersignatur? = JE_ID[id]

    /**
     * Signatur eines Typ-Deskriptors (`Lcom/appsflyer/AppsFlyerLib;`) oder `null`. Der **längste** passende Präfix
     * gewinnt (`…gms.ads.identifier` vor `…gms.ads`). Höchstens so viele Tabellenzugriffe wie Paketebenen.
     */
    fun finden(deskriptor: String): Trackersignatur? {
        if (deskriptor.length < 2 || deskriptor[0] != 'L') return null
        var treffer: Trackersignatur? = null
        var ebene = 0
        var i = deskriptor.indexOf('/')
        while (i > 0 && ebene < TIEFSTE) {
            JE_PRAEFIX[deskriptor.substring(0, i + 1)]?.let { treffer = it }
            ebene++
            i = deskriptor.indexOf('/', i + 1)
        }
        return treffer
    }
}
