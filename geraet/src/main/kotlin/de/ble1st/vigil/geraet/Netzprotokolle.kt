package de.ble1st.vigil.geraet

import android.app.admin.ConnectEvent
import android.app.admin.DevicePolicyManager
import android.app.admin.DnsEvent
import android.content.Context
import de.ble1st.vigil.kern.protokoll.Netzeintrag

/**
 * **Netzprotokoll des Device Owners** (#58, E-14) – die **einzige** Stelle mit `retrieveNetworkLogs` (Konsist). Holt
 * einen Stapel genau einmal über das Batch-Token aus `onNetworkLogsAvailable` und macht daraus Metadaten ohne
 * Nutzdaten: DNS (angefragter Name, Zahl der Antworten – die Adressen nicht), Verbindung (Adresse, Port). Nie auf dem
 * Hauptfaden. `null` = Android liefert nichts (Token abgelaufen, Netzprotokoll aus).
 *
 * **Verbindung ohne DNS-Namen** (Auswerter „Netzverkehr“): eine Verbindung, deren Zieladresse unter den
 * DNS-Antworten **desselben Stapels** fehlt, bekommt `ohneName = true` – fest eingetragene Adressen, eigenes DoH einer
 * App, oder eine Antwort aus einem früheren Stapel. Die Antwortadressen werden dafür nur hier im Speicher verglichen,
 * nie gespeichert. Verbindungen zu Loopback/Any-Adressen zählen nicht.
 */
class Netzprotokolle(context: Context) {
    private val app: Context = context.applicationContext
    private val dpm: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)

    fun abholen(token: Long): List<Netzeintrag>? {
        Hauptfadenpruefung.pruefen("Netzprotokoll")
        val stapel = dpm.retrieveNetworkLogs(AndroidDpmZugriff.admin(app), token) ?: return null
        val aufgeloest = stapel.filterIsInstance<DnsEvent>()
            .flatMapTo(HashSet()) { d -> d.inetAddresses.orEmpty().mapNotNull { it?.hostAddress } }
        return stapel.mapNotNull { e ->
            when (e) {
                is DnsEvent -> Netzeintrag(
                    t = e.timestamp,
                    paket = e.packageName,
                    art = Netzeintrag.DNS,
                    ziel = e.hostname.orEmpty(),
                    antworten = e.totalResolvedAddressCount,
                )
                is ConnectEvent -> Netzeintrag(
                    t = e.timestamp,
                    paket = e.packageName,
                    art = Netzeintrag.VERBINDUNG,
                    ziel = e.inetAddress?.hostAddress.orEmpty(),
                    port = e.port,
                    ohneName = e.inetAddress?.let { a ->
                        if (a.isLoopbackAddress || a.isAnyLocalAddress) null else a.hostAddress.orEmpty() !in aufgeloest
                    },
                )
                else -> null
            }
        }
    }
}
