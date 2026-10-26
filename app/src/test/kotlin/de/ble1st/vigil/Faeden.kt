package de.ble1st.vigil

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Test (V-B1, 1.1.9): wartet, bis [einreihen] eine eben eingereihte Aufgabe ausgeführt hat – alles davor ist dann
 * erledigt (ein Faden, der Reihe nach). Der Hauptfaden läuft dazwischen weiter (der Strang kann auf die Fläche warten,
 * T-B1).
 */
internal fun abwarten(einreihen: (() -> Unit) -> Unit, fristMs: Long = 30_000L) {
    val fertig = CountDownLatch(1)
    einreihen { fertig.countDown() }
    val ende = System.currentTimeMillis() + fristMs
    while (!fertig.await(10, TimeUnit.MILLISECONDS)) {
        shadowOf(Looper.getMainLooper()).idle()
        check(System.currentTimeMillis() < ende) { "Faden hängt" }
    }
}

/**
 * Test (V-B1, 1.1.9): seit 1.1.9 liest die Kiosk-Fläche ihren Zustand auf dem Kiosk-Lesefaden, nicht auf dem Strang –
 * wer auf ihre Entscheidung wartet, wartet auf beide (erst Strang, dann Lesefaden) und lässt danach den Hauptfaden
 * laufen.
 */
internal fun lesefadenLeer() = abwarten(Kiosklesefaden::einreihen)
