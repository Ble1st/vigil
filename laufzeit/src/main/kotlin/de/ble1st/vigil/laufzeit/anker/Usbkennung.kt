package de.ble1st.vigil.laufzeit.anker

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager

/**
 * Kennungen angesteckter USB-Geräte (#26, Warden `UsbAccessoryAllowlist.deviceKey`/`accessoryKey`): OTG-Gerät
 * `vendorId:productId`, AOA-Zubehör `Hersteller|Modell`. **Keine Seriennummern** (auch nicht im Protokoll). Ein PC,
 * an dem das Telefon als Gerät hängt, erscheint hier nie.
 *
 * **Nicht beweisend (W-01):** Hersteller und Modell eines AOA-Zubehörs sendet der USB-Host selbst; ein Forensik-Host
 * kann ein vertrautes Zubehör vortäuschen. Die Kennung senkt deshalb nur die Meldestufe (HINWEIS), sie nimmt der
 * Reaktion bei USB-Verbindung am gesperrten Gerät (BFU-Neustart) nichts weg.
 */
object Usbkennung {
    fun geraet(d: UsbDevice): Pair<String, String> {
        val name = runCatching { listOfNotNull(d.manufacturerName, d.productName).joinToString(" ") }.getOrNull()
        return "${d.vendorId}:${d.productId}" to (name?.ifBlank { null } ?: "USB-Gerät")
    }

    fun zubehoer(a: UsbAccessory): Pair<String, String> =
        "${a.manufacturer.orEmpty().trim()}|${a.model.orEmpty().trim()}" to
            (listOfNotNull(a.manufacturer, a.model).joinToString(" ").ifBlank { "USB-Zubehör" })

    /** Zusatz des Signals `USB_GERAET`/`USB_ZUBEHOER`: `schluessel`, `name` (leer, wenn kein Gerät im Intent). */
    fun zusatz(intent: Intent): Map<String, String> {
        val k = when (intent.action) {
            UsbManager.ACTION_USB_DEVICE_ATTACHED ->
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)?.let(::geraet)
            UsbManager.ACTION_USB_ACCESSORY_ATTACHED ->
                intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)?.let(::zubehoer)
            else -> null
        }
        return k?.let { (s, n) -> mapOf("schluessel" to s, "name" to n) } ?: emptyMap()
    }

    /** Schlüssel aller gerade verbundenen USB-Geräte und AOA-Zubehöre (unlesbar ⇒ leer). */
    fun verbunden(context: Context): List<String> {
        val usb = context.getSystemService(UsbManager::class.java) ?: return emptyList()
        val geraete = runCatching { usb.deviceList.values.map { geraet(it).first } }.getOrDefault(emptyList())
        val zubehoer = runCatching { usb.accessoryList.orEmpty().map { zubehoer(it).first } }.getOrDefault(emptyList())
        return geraete + zubehoer
    }
}
