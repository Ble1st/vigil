package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefregel
import de.ble1st.vigil.kern.modell.ids

/**
 * Aussperr-relevante IDs je Regel (Warden `relevanz.rs`): nur beim Einschalten dieser IDs kann ein Urteil
 * ≠ „erlaubt“ entstehen; ein solches Urteil nennt nur IDs aus [AUSSPERR_RELEVANT] (Eigenschaft P4).
 *
 * Gegenüber Warden fehlen (Liste `AUSNAHMEN` im Vektor-Adapter): `password_quality` (Vigil kennt nur
 * `required_password_complexity`, Konzept §2.2), `unknown_sources`/`unknown_sources_global` und `auto_time`
 * (in Warden nur für den Kotlin-Notbetrieb gelistet, keine Regel nennt sie). `date_time` heißt in Vigil
 * `config_date_time` (Plan §4.1).
 */
object Relevanz {
    /** L1: Rückbau-Trio. */
    val TRIO: Set<KatalogId> = ids("factory_reset", "safe_boot", "debugging")

    /** L1 ADB: Sperren, die adb kappen und allein schon das Wort verlangen. */
    val ADB: Set<KatalogId> = ids("debugging", "usb_data_signaling")

    /** L3: Zero-Trust pausiert neue Apps. */
    val ZERO_TRUST: KatalogId = KatalogId("app_allowlist_suspension")

    /** L4: Bedienungshilfen und Tastaturen begrenzen. */
    val EINGABE_FREIGABE: KatalogId = KatalogId("accessibility_ime_allowlist")

    /** L5: die WLAN-Schalter-Sperre … */
    val WLAN_SCHALTER: KatalogId = KatalogId("wifi_state")

    /**
     * … und die Sperren, die den Mobilfunk-Datenweg einfrieren können. **`airplane_mode` und `cellular_config` sind
     * reserviert:** keine Katalog-ID (kein Soll, keine Maßnahme – der Änderungspfad weist sie als „unbekannte
     * Katalog-ID“ ab, die Laufzeitwirkung der Diebstahl-Sperre setzt die Restriktionen `no_airplane_mode` /
     * `no_config_mobile_networks` ohne Katalog-ID). Sie bleiben in der Zielmenge von L5, weil die eingefrorenen
     * Warden-Vektoren (`relevanz.json`, `l5_netzweg.json`) sie als aussperr-relevant führen und die Prüfstelle sie so
     * bewertet, falls eine Anfrage sie nennt (Eigenschaft P4, KatalogTest „nur Laufzeit-Restriktionen“).
     */
    val NETZ: Set<KatalogId> = ids("wifi_state", "airplane_mode", "cellular_config")

    /** L6: Displaysperre-Komplexität (einziger Weg in Vigil). */
    val KOMPLEXITAET: KatalogId = KatalogId("required_password_complexity")

    /** L7: Installationssperre (sperrt auch den Device Owner, also das Selbstupdate). */
    val INSTALL: KatalogId = KatalogId("install_apps")

    /** L7: Installations-, Deinstallations- und App-Steuerungssperre – nur einzeln mit Wort. */
    val INSTALL_SPERREN: Set<KatalogId> = ids("install_apps", "uninstall_apps", "apps_control")

    /** L7: Selbstschutz, der zusammen mit der Installationssperre das Selbstupdate trifft. */
    val SELBSTSCHUTZ: KatalogId = KatalogId("self_protection")

    /** L8: Datum/Uhrzeit sperren … */
    val UHR_SPERRE: KatalogId = KatalogId("config_date_time")

    /** … ohne erzwungene automatische Zeit. */
    val AUTO_ZEIT: KatalogId = KatalogId("auto_time")

    /** L11: Berechtigungs-Auto-Deny. */
    val AUTO_DENY: KatalogId = KatalogId("permission_policy_auto_deny")

    /** IDs je Regel; nur L2 hängt nicht an IDs (Kiosk-Anfrage). L9 entfällt (E-22). */
    val JE_REGEL: Map<Pruefregel, Set<KatalogId>> = mapOf(
        Pruefregel.L1_TRIO to TRIO,
        Pruefregel.L1_ADB to ADB,
        Pruefregel.L3_PAKETE to setOf(ZERO_TRUST),
        Pruefregel.L4_EINGABE to setOf(EINGABE_FREIGABE),
        Pruefregel.L5_NETZWEG to NETZ,
        Pruefregel.L6_KOMPLEXITAET to setOf(KOMPLEXITAET),
        Pruefregel.L7_UPDATE to INSTALL_SPERREN + SELBSTSCHUTZ,
        Pruefregel.L8_UHR to setOf(UHR_SPERRE),
        Pruefregel.L11_FREIGABEN to setOf(AUTO_DENY),
    )

    val AUSSPERR_RELEVANT: Set<KatalogId> = JE_REGEL.values.flatten().toSortedSet()

    fun istRelevant(id: KatalogId): Boolean = id in AUSSPERR_RELEVANT

    /** Regeln, die beim Einschalten von [id] anschlagen können. */
    fun regelnFuer(id: KatalogId): Set<Pruefregel> = JE_REGEL.filterValues { id in it }.keys
}
